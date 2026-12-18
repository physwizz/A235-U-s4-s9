package com.projectzest.files

import android.content.ClipData
import android.content.Context
import android.net.Uri
import android.view.View
import androidx.core.content.FileProvider
import java.io.File

/**
 * Drag a file (or the selected files) out of Zile and drop it into another app that is on screen at the same
 * time (split screen, pop-up window, desktop mode): WhatsApp, a browser upload box, a mail app ...
 *
 * [plan] is pure logic (what may be dragged and what may not) so it is unit-tested on a plain JVM.
 * [clipOf] builds the ClipData of content:// uris the other app reads; the screen part is in DragScreens.kt.
 */
object DragOut {
    /** Android 7.0 (API 24) is the first version with system-wide drag and drop. */
    const val MIN_SDK = 24

    const val MAX_FILES = 30

    /** In root mode every file is first copied to the app cache, on the thread that handles the touch, so keep it small. */
    const val ROOT_MAX_BYTES = 32L * 1024 * 1024

    /** GLOBAL = the drop may land in another app; GLOBAL_URI_READ = that app is allowed to read our content:// uris. */
    const val FLAGS = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ

    enum class Reason { ONLY_FOLDERS, TOO_MANY, ROOT_TOO_BIG }

    sealed interface Plan {
        data class Go(val files: List<FileItem>, val skippedFolders: Int) : Plan
        data class No(val reason: Reason) : Plan
    }

    /**
     * What goes with the finger. If the dragged row is part of the selection, the whole selection goes (in the order
     * of the list); otherwise only that row. A content:// uri is one file, so folders are left out.
     */
    fun plan(dragged: FileItem, rows: List<FileItem>, selected: Set<String>, root: Boolean): Plan {
        val picked = if (dragged.path in selected) rows.filter { it.path in selected }.ifEmpty { listOf(dragged) } else listOf(dragged)
        val files = picked.filter { !it.isDir }
        val folders = picked.size - files.size
        if (files.isEmpty()) return Plan.No(Reason.ONLY_FOLDERS)
        if (files.size > MAX_FILES) return Plan.No(Reason.TOO_MANY)
        if (root && files.sumOf { it.size.coerceAtLeast(0L) } > ROOT_MAX_BYTES) return Plan.No(Reason.ROOT_TOO_BIG)
        return Plan.Go(files, folders)
    }

    fun reasonText(r: Reason): String = when (r) {
        Reason.ONLY_FOLDERS -> tr("Folders can't be dragged out - share the files inside", "المجلدات مينفعش تتسحب - اسحب الملفات اللي جواها")
        Reason.TOO_MANY -> tr("Too many files to drag at once (max $MAX_FILES)", "ملفات كتير للسحب مرة واحدة (الحد $MAX_FILES)")
        Reason.ROOT_TOO_BIG -> tr(
            "Too big to drag in root mode (max ${ROOT_MAX_BYTES / (1024 * 1024)} MB) - use Share",
            "كبير على السحب في وضع الروت (الحد ${ROOT_MAX_BYTES / (1024 * 1024)} ميجا) - استخدم المشاركة",
        )
    }

    /** Label of the dragged clip (some apps show it): the name for one file, a count for several. */
    fun labelOf(files: List<FileItem>): String =
        if (files.size == 1) files[0].name else "${files.size} files"

    /**
     * ClipData with one content:// uri per file. In root mode each file is first copied to cache/drag/<n>/<name>
     * (own folder per file so two files with the same name cannot overwrite each other); returns null if a copy fails.
     */
    fun clipOf(ctx: Context, files: List<FileItem>, root: Boolean): ClipData? {
        val cr = ctx.contentResolver
        val authority = "${ctx.packageName}.files"
        val cacheRoot = File(ctx.cacheDir, "drag")
        if (root) cacheRoot.deleteRecursively() // the previous drag is long finished
        var clip: ClipData? = null
        files.forEachIndexed { i, f ->
            val uri: Uri = try {
                val file = if (root) {
                    val dir = File(cacheRoot, i.toString()).apply { mkdirs() }
                    val tmp = File(dir, f.name)
                    val r = Shell.run("cp ${Shell.q(f.path)} ${Shell.q(tmp.path)} && chmod 666 ${Shell.q(tmp.path)}", true)
                    if (!r.ok) return null
                    tmp
                } else {
                    File(f.path)
                }
                FileProvider.getUriForFile(ctx, authority, file)
            } catch (e: Exception) {
                return null
            }
            if (clip == null) clip = ClipData.newUri(cr, labelOf(files), uri) else clip!!.addItem(cr, ClipData.Item(uri))
        }
        return clip
    }
}
