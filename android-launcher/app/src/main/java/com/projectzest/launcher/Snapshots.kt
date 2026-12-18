package com.projectzest.launcher

import android.content.Context
import java.io.File

/** نسخ الإعدادات التلقائية: ملفات JSON جوه مخزن التطبيق (بتتمسح مع إزالته، هدفها التراجع عن إعادة الضبط أو استرجاع غلط). */
object Snapshots {
    private fun dir(ctx: Context) = File(ctx.filesDir, "snapshots").apply { mkdirs() }

    fun latest(ctx: Context): File? = dir(ctx).listFiles()?.filter { isSnapshot(it.name) }?.maxByOrNull { it.name }

    fun save(ctx: Context, json: String) {
        val d = dir(ctx)
        File(d, snapshotName(System.currentTimeMillis())).writeText(json)
        snapshotsToDelete(d.list().orEmpty().toList()).forEach { File(d, it).delete() }
    }

    fun readLatest(ctx: Context): String? = runCatching { latest(ctx)?.readText() }.getOrNull()
}
