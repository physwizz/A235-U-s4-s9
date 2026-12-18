package com.projectzest.files

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.io.File

/**
 * Listings of the last [MAX_FOLDERS] folders you opened, kept on disk, so after a restart they show at once
 * (the real listing still runs right after and replaces the copy). One small plain-text file per folder:
 * first line = the cache key ("0|/path" or "1|/path"), then one `d|size|mtime|path` line per entry.
 * The file's own time says when it was last used; the least recently used one is dropped first.
 */
object DirDiskCache {
    private const val DIR = "dirs"
    private const val MAX_FOLDERS = 10
    // big folders (camera, WhatsApp media) are kept too: the saved copy shows at once and the real listing replaces it
    private const val MAX = 12000
    private val lock = Any()
    private var lastUse = 0L

    // content hash of what is already saved (or was just read) per cache file, so an unchanged listing is not rewritten
    private val saved = HashMap<String, Int>()

    private fun fileOf(cacheDir: File, key: String): File {
        val hash = java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8))
        return File(File(cacheDir, DIR), hash.joinToString("") { "%02x".format(it) })
    }

    private fun touch(f: File) {
        lastUse = maxOf(System.currentTimeMillis(), lastUse + 1)
        f.setLastModified(lastUse)
    }

    fun read(cacheDir: File, key: String): List<FileItem>? {
        synchronized(lock) {
            return try {
                val f = fileOf(cacheDir, key)
                if (!f.isFile) return null
                val items = f.bufferedReader().use { br ->
                    if (br.readLine() != key) return null
                    br.lineSequence().mapNotNull { line ->
                        val p = line.split("|", limit = 4)
                        if (p.size < 4 || p[3].isEmpty()) return@mapNotNull null
                        val path = p[3]
                        FileItem(
                            name = path.substringAfterLast('/'),
                            path = path,
                            isDir = p[0] == "1",
                            size = p[1].toLongOrNull() ?: 0L,
                            modified = p[2].toLongOrNull() ?: 0L,
                        )
                    }.toList()
                }
                touch(f)
                saved[f.path] = items.hashCode()
                items
            } catch (e: Throwable) {
                null
            }
        }
    }

    fun write(cacheDir: File, key: String, items: List<FileItem>) {
        if (key.contains('\n')) return
        // too big to keep: an older, smaller copy would only be wrong
        if (items.size > MAX) { remove(cacheDir, key); return }
        synchronized(lock) {
            try {
                val target = fileOf(cacheDir, key)
                val hash = items.hashCode()
                if (target.isFile && saved[target.path] == hash) { touch(target); return } // same listing as on disk: only mark it as just used
                File(cacheDir, "lastdir.txt").delete() // the one-folder cache of earlier versions
                val dir = File(cacheDir, DIR).apply { mkdirs() }
                val tmp = File(cacheDir, "dir.tmp")
                tmp.bufferedWriter().use { w ->
                    w.write(key); w.write("\n")
                    for (e in items) {
                        if (e.path.contains('\n')) continue
                        w.write(if (e.isDir) "1" else "0"); w.write("|")
                        w.write(e.size.toString()); w.write("|")
                        w.write(e.modified.toString()); w.write("|")
                        w.write(e.path); w.write("\n")
                    }
                }
                val f = target
                if (!tmp.renameTo(f)) return
                saved[f.path] = hash
                touch(f)
                dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_FOLDERS)?.forEach { it.delete() }
            } catch (e: Throwable) {
            }
        }
    }

    fun remove(cacheDir: File, key: String) {
        synchronized(lock) { val f = fileOf(cacheDir, key); saved.remove(f.path); f.delete() }
    }
}

/** How long a finger may rest on a folder before it counts as "about to open it" rather than the start of a scroll. */
private const val WARM_DELAY_MS = 60L

/**
 * One touch watcher for a whole list (instead of one per folder row): when a finger touches a folder it starts reading
 * it, before the tap is even finished, so by the time it opens the listing is usually there. [hit] gives the path of the
 * item under the finger (or null). Watches only, never consumes the touch. A touch that starts moving (a scroll or
 * fling) reads nothing: only a tap or a short rest does.
 */
internal fun Modifier.warmOnPress(vm: FilesViewModel, hit: (Offset) -> String?): Modifier =
    this.pointerInput(vm) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val path = hit(down.position)
            if (path == null) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            // true = the finger moved (scroll); false = lifted; null = still resting after the delay
            val scrolled = withTimeoutOrNull(WARM_DELAY_MS) {
                var moved = false
                var watching = true
                while (watching) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                    if (ch == null || !ch.pressed) watching = false
                    else if ((ch.position - down.position).getDistance() > slop) { moved = true; watching = false }
                }
                moved
            }
            if (scrolled != true) vm.warmIfDir(path)
        }
    }

/** Path (the item key) of the list row under [pos], or null. */
internal fun hitList(state: LazyListState, pos: Offset): String? =
    state.layoutInfo.visibleItemsInfo.firstOrNull { pos.y >= it.offset && pos.y < it.offset + it.size }?.key as? String

/** Path (the item key) of the grid cell under [pos], or null. */
internal fun hitGrid(state: LazyGridState, pos: Offset): String? =
    state.layoutInfo.visibleItemsInfo.firstOrNull {
        pos.x >= it.offset.x && pos.x < it.offset.x + it.size.width && pos.y >= it.offset.y && pos.y < it.offset.y + it.size.height
    }?.key as? String

/**
 * Tells [Thumbs] when the list is being flung: while it is, thumbnails that are not decoded yet wait
 * (and are dropped when their cell scrolls away), so the decoder only works for what the user stops on.
 * [index] is the first visible item, [scrolling] says a scroll is in progress.
 */
@Composable
internal fun TrackFastScroll(fastItems: Int, index: () -> Int, scrolling: () -> Boolean) {
    LaunchedEffect(Unit) {
        snapshotFlow { scrolling() }.collectLatest { on ->
            if (!on) { Thumbs.fast = false; return@collectLatest }
            var last = index()
            try {
                while (true) {
                    delay(100)
                    val i = index()
                    Thumbs.fast = kotlin.math.abs(i - last) >= fastItems
                    last = i
                }
            } finally {
                Thumbs.fast = false
            }
        }
    }
}

/**
 * Timing for the slow paths. Silent unless switched on: `adb shell setprop log.tag.ZilePerf DEBUG`, then
 * `adb logcat -s ZilePerf`. Costs one flag check when off.
 */
internal object Perf {
    const val TAG = "ZilePerf"
    val on: Boolean get() = try { android.util.Log.isLoggable(TAG, android.util.Log.DEBUG) } catch (e: Throwable) { false }

    inline fun <T> time(label: String, block: () -> T): T {
        if (!on) return block()
        val t0 = System.nanoTime()
        try {
            return block()
        } finally {
            android.util.Log.d(TAG, "$label: ${(System.nanoTime() - t0) / 1000} us")
        }
    }

    /** Logs the time since [startNanos] (taken with System.nanoTime()). */
    fun since(label: String, startNanos: Long) {
        if (on) android.util.Log.d(TAG, "$label: ${(System.nanoTime() - startNanos) / 1000} us")
    }
}
