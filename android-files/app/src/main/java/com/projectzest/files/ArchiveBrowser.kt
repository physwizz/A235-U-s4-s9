@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile

/** One entry inside an archive. [path] uses "/" and has no leading or trailing slash. */
data class ArcEntry(val path: String, val isDir: Boolean, val size: Long)

/** State of the in-app archive browser. [cwd] is "" at the top, otherwise "dir/sub/" (always ends with "/"). */
data class ArcState(
    val item: FileItem,
    val file: File,
    val entries: List<ArcEntry>,
    val cwd: String = "",
    val sel: Set<String> = emptySet(),
    /** Still reading the archive (tar.gz / xz / bz2 show what is found so far while this is true). */
    val listing: Boolean = false,
)

/** Reads and extracts zip, tar (.gz/.bz2/.xz) and 7z archives without any external app. */
object ArcReader {
    private fun lower(name: String) = name.lowercase()

    fun isSevenZ(name: String) = lower(name).endsWith(".7z")
    fun isTarAny(name: String): Boolean {
        val n = lower(name)
        return n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz") ||
            n.endsWith(".tar.bz2") || n.endsWith(".tbz2") || n.endsWith(".tbz") ||
            n.endsWith(".tar.xz") || n.endsWith(".txz")
    }

    fun supported(name: String) = Archive.isZip(name) || isTarAny(name) || isSevenZ(name)

    /** Folder name to extract into: the archive name without its extension(s). */
    fun baseName(name: String): String {
        var n = name
        val l = lower(name)
        for (ext in listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tgz", ".tbz2", ".tbz", ".txz", ".tar", ".zip", ".7z")) {
            if (l.endsWith(ext)) { n = name.substring(0, name.length - ext.length); break }
        }
        return n.ifEmpty { "archive" }
    }

    /** Cleans an entry name: "/" separators, no "./" or leading/trailing slash. */
    fun norm(raw: String): String {
        var n = raw.replace('\\', '/')
        while (n.startsWith("./")) n = n.substring(2)
        return n.trim('/')
    }

    /**
     * Every folder's children at once (key = cwd, "" = top), sorted like [children].
     * Built once per archive, so moving between folders of a huge archive no longer walks all entries each time.
     */
    fun index(all: List<ArcEntry>): Map<String, List<ArcEntry>> {
        val dirs = HashMap<String, LinkedHashMap<String, ArcEntry>>()
        fun bucket(cwd: String) = dirs.getOrPut(cwd) { LinkedHashMap() }
        bucket("")
        for (e in all) {
            val parts = e.path.split('/')
            var cwd = ""
            for (i in 0 until parts.size - 1) {
                val dir = cwd + parts[i]
                val b = bucket(cwd)
                if (!b.containsKey(dir)) b[dir] = ArcEntry(dir, true, 0L)
                cwd = "$dir/"
            }
            val b = bucket(cwd)
            if (e.isDir) { if (!b.containsKey(e.path)) b[e.path] = e; bucket(e.path + "/") }
            else b[e.path] = e
        }
        val cmp = compareBy<ArcEntry>({ !it.isDir }, { it.path.lowercase() })
        return dirs.mapValues { (_, v) -> v.values.sortedWith(cmp) }
    }

    // Archives listed recently (key = path|size|time), so opening the same one again is instant.
    private val listCache = object : LinkedHashMap<String, List<ArcEntry>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ArcEntry>>?) = size > 6
    }

    fun cached(key: String): List<ArcEntry>? = synchronized(listCache) { listCache[key] }
    fun store(key: String, list: List<ArcEntry>) {
        if (list.size <= 200_000) synchronized(listCache) { listCache[key] = list }
    }

    /** Entries of the folder [cwd] only (""= top). Folders that only exist through file paths are made up. */
    fun children(all: List<ArcEntry>, cwd: String): List<ArcEntry> {
        val out = LinkedHashMap<String, ArcEntry>()
        for (e in all) {
            if (!e.path.startsWith(cwd) || e.path.length == cwd.length) continue
            val rest = e.path.substring(cwd.length)
            val slash = rest.indexOf('/')
            if (slash >= 0) {
                val dir = cwd + rest.substring(0, slash)
                if (!out.containsKey(dir)) out[dir] = ArcEntry(dir, true, 0L)
            } else {
                out[e.path] = e
            }
        }
        return out.values.sortedWith(compareBy<ArcEntry>({ !it.isDir }, { it.path.lowercase() }))
    }

    private fun tarStream(file: File): TarArchiveInputStream {
        val n = lower(file.name)
        val raw = BufferedInputStream(file.inputStream(), 64 * 1024)
        val s: InputStream = when {
            n.endsWith(".gz") || n.endsWith(".tgz") -> GZIPInputStream(raw, 64 * 1024)
            n.endsWith(".bz2") || n.endsWith(".tbz2") || n.endsWith(".tbz") -> BZip2CompressorInputStream(raw)
            n.endsWith(".xz") || n.endsWith(".txz") -> XZCompressorInputStream(raw)
            else -> raw
        }
        return TarArchiveInputStream(s)
    }

    @android.annotation.SuppressLint("NewApi") // guarded below
    private fun sevenZ(file: File): SevenZFile {
        // SDK_INT is 0 only in JVM unit tests, where 7z works; every real device reports 23 or more
        if (Build.VERSION.SDK_INT in 1..23) throw UnsupportedOperationException("7z needs Android 7.0 or newer")
        // closing the SevenZFile closes the channel, so the RandomAccessFile is not leaked
        val raf = RandomAccessFile(file, "r")
        return try { SevenZFile(raf.channel) } catch (e: Throwable) { raf.close(); throw e }
    }

    /** [onPartial] (tar only) gets the entries found so far, at most every ~400 ms, while the archive is still being read. */
    fun list(file: File, onPartial: ((List<ArcEntry>) -> Unit)? = null): List<ArcEntry> {
        val out = ArrayList<ArcEntry>()
        when {
            Archive.isZip(file.name) -> ZipFile(file).use { z ->
                for (e in z.entries()) {
                    val p = norm(e.name)
                    if (p.isNotEmpty()) out.add(ArcEntry(p, e.isDirectory, e.size.coerceAtLeast(0L)))
                    if (out.size > ExtractBudget.MAX_ENTRIES) throw SecurityException("Too many entries in the archive")
                }
            }
            // 7z keeps one index of all names, read when the file is opened. Walking with nextEntry would also set up
            // a decoder for every compressed block, which only extracting needs and which is slow on big archives.
            isSevenZ(file.name) -> sevenZ(file).use { z ->
                for (e in z.entries) {
                    val p = norm(e.name)
                    if (p.isNotEmpty()) out.add(ArcEntry(p, e.isDirectory, e.size.coerceAtLeast(0L)))
                }
            }
            else -> tarStream(file).use { t ->
                var last = System.nanoTime()
                var e = t.nextTarEntry
                while (e != null) {
                    val p = norm(e.name)
                    if (p.isNotEmpty()) out.add(ArcEntry(p, e.isDirectory, e.size.coerceAtLeast(0L)))
                    if (out.size > ExtractBudget.MAX_ENTRIES) throw SecurityException("Too many entries in the archive")
                    if (onPartial != null) {
                        val now = System.nanoTime()
                        if (now - last > 400_000_000L) { onPartial(ArrayList(out)); last = now }
                    }
                    e = t.nextTarEntry
                }
            }
        }
        return out
    }

    private fun wanted(path: String, sel: Set<String>?) =
        sel == null || sel.any { path == it || path.startsWith("$it/") }

    /** Writes [path] (a file or empty folder) into [dest], refusing anything that would land outside it (zip-slip). */
    private fun target(dest: File, canon: String, path: String): File {
        val out = File(dest, path)
        val oc = out.canonicalPath
        if (oc != canon && !oc.startsWith(canon + File.separator)) throw SecurityException("Blocked unsafe path: $path")
        return out
    }

    private fun write(dest: File, canon: String, budget: ExtractBudget, path: String, isDir: Boolean, src: InputStream?) {
        val out = target(dest, canon, path)
        budget.entry(path)
        if (isDir) { out.mkdirs(); return }
        out.parentFile?.mkdirs()
        if (src != null) out.outputStream().use { budget.copy(src, it, path) } else out.createNewFile()
    }

    /** Extracts everything ([only] = null) or just the picked files/folders into [dest]. Returns an error text or null. */
    fun extract(file: File, dest: File, only: Set<String>?): String? = try {
        dest.mkdirs()
        val canon = dest.canonicalPath
        val budget = ExtractBudget(dest)
        when {
            Archive.isZip(file.name) -> ZipFile(file).use { z ->
                for (e in z.entries()) {
                    val p = norm(e.name)
                    if (p.isEmpty() || !wanted(p, only)) continue
                    if (e.isDirectory) write(dest, canon, budget, p, true, null)
                    else z.getInputStream(e).use { write(dest, canon, budget, p, false, it) }
                }
            }
            isSevenZ(file.name) -> sevenZ(file).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val p = norm(e.name)
                    if (p.isNotEmpty() && wanted(p, only)) {
                        if (e.isDirectory) write(dest, canon, budget, p, true, null)
                        else {
                            val sevenZ = z
                            val stream = object : InputStream() {
                                override fun read(): Int = sevenZ.read()
                                override fun read(b: ByteArray, off: Int, len: Int): Int = sevenZ.read(b, off, len)
                            }
                            write(dest, canon, budget, p, false, stream)
                        }
                    }
                    e = z.nextEntry
                }
            }
            else -> tarStream(file).use { t ->
                var e = t.nextTarEntry
                while (e != null) {
                    val p = norm(e.name)
                    // links and special files are skipped: only real files and folders are written
                    if (p.isNotEmpty() && wanted(p, only) && (e.isDirectory || e.isFile)) {
                        if (e.isDirectory) write(dest, canon, budget, p, true, null) else write(dest, canon, budget, p, false, t)
                    }
                    e = t.nextTarEntry
                }
            }
        }
        null
    } catch (t: Exception) {
        t.message ?: "extract error"
    }
}

/**
 * In a full-screen Dialog the navigation-bar inset is often reported as 0 (the 3-button bar is drawn over the content),
 * so bottom buttons ended up under the bar. Never less than a 3-button bar (48dp), plus some air above it.
 */
@Composable
internal fun dialogBottomLift(): Dp =
    maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), 48.dp) + 12.dp

// ============================================================================ dialog: archive browser

@Composable
fun ArchiveBrowserDialog(vm: FilesViewModel, st: ArcState) {
    val ctx = LocalContext.current
    val index = remember(st.entries) { ArcReader.index(st.entries) }
    val shown = remember(index, st.cwd) { index[st.cwd] ?: ArcReader.children(st.entries, st.cwd) }
    val up = { vm.arcUp() }
    Dialog(onDismissRequest = { vm.arc = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            BackHandler { up() }
            Column(Modifier.statusBarsPadding()) {
                TopAppBar(
                    title = {
                        Column {
                            Text(st.item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "/" + st.cwd,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { up() }) {
                            if (st.cwd.isEmpty()) Icon(Icons.Rounded.Close, stringResource(R.string.close))
                            else Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.up))
                        }
                    },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (st.listing) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                    } else if (shown.isEmpty()) {
                        Text(tr("Empty", "فاضي"), Modifier.padding(16.dp))
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown, key = { it.path }, contentType = { it.isDir }) { e ->
                            val name = e.path.substringAfterLast('/')
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { if (e.isDir) vm.arcEnter(e.path) else vm.arcToggle(e.path) }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(checked = e.path in st.sel, onCheckedChange = { vm.arcToggle(e.path) })
                                Icon(
                                    if (e.isDir) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile, null,
                                    tint = if (e.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!e.isDir) Text(
                                        Formatter.formatShortFileSize(ctx, e.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = dialogBottomLift()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { vm.arcExtract(false) }, Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Unarchive, null)
                        Text(tr("Extract all", "فك الكل"), Modifier.padding(start = 8.dp))
                    }
                    Button(onClick = { vm.arcExtract(true) }, Modifier.weight(1f), enabled = st.sel.isNotEmpty()) {
                        Text(tr("Extract selected (${st.sel.size})", "فك المحدد (${st.sel.size})"))
                    }
                }
            }
        }
    }
}
