package com.projectzest.files

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Quick places for root mode: module folders and two files people edit often. Only the ones that exist are shown. */
object RootShortcuts {
    /** path to chip label */
    val dirs = listOf("/data/adb/modules" to "adb modules", "/data/adb" to "/data/adb")
    val files = listOf("/system/etc/hosts" to "hosts", "/vendor/build.prop" to "vendor build.prop")

    fun isFile(path: String) = files.any { it.first == path }
}

class AppLite(val label: String, val icon: Bitmap?)

/** Turns a package-named folder (in /data/data, /data/user/0, Android/data ...) into the app's name and icon. */
object AppNames {
    private val pkgRe = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val none = Any()
    private val cache = ConcurrentHashMap<String, Any>()

    private val appDataParents = setOf("/data/data", "/data/user/0", "/data/user_de/0")

    fun isAppDir(item: FileItem): Boolean {
        if (!item.isDir || !pkgRe.matches(item.name)) return false
        val parent = item.path.substringBeforeLast('/')
        return parent in appDataParents || parent.endsWith("/Android/data") ||
            parent.endsWith("/Android/obb") || parent.endsWith("/Android/media")
    }

    fun cached(pkg: String): AppLite? = cache[pkg] as? AppLite

    fun lookup(ctx: Context, pkg: String): AppLite? {
        val hit = cache[pkg]
        if (hit != null) return hit as? AppLite
        val found = runCatching {
            val pm = ctx.packageManager
            val ai = pm.getApplicationInfo(pkg, 0)
            val icon = runCatching { ai.loadIcon(pm).toBitmap(96, 96) }.getOrNull()
            AppLite(pm.getApplicationLabel(ai).toString(), icon)
        }.getOrNull()
        cache[pkg] = found ?: none
        return found
    }
}

/** The app behind a package-named folder, or null for any other item (and while it is still loading). */
@Composable
fun rememberAppLite(item: FileItem): AppLite? {
    if (!AppNames.isAppDir(item)) return null
    val ctx = LocalContext.current
    val app by produceState<AppLite?>(AppNames.cached(item.name), item.name) {
        if (value == null) value = withContext(Dispatchers.IO) { AppNames.lookup(ctx, item.name) }
    }
    return app
}
