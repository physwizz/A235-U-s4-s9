package com.projectzest.site

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

/** Favorite builds, kept by ROM id in SharedPreferences. */
object Favs {
    fun all(ctx: Context): Set<String> = Settings.get(ctx).getStringSet("favs", emptySet())?.toSet() ?: emptySet()

    /** Flips the favorite flag and returns the new state (true = now a favorite). */
    fun toggle(ctx: Context, id: String): Boolean {
        val s = all(ctx).toMutableSet()
        val added = s.add(id)
        if (!added) s.remove(id)
        Settings.get(ctx).edit().putStringSet("favs", s).apply()
        return added
    }
}

/** Last uncaught exception, kept locally so the person can send it from Settings. Nothing is uploaded automatically. */
object CrashLog {
    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val text = "Project Zest ${BuildConfig.VERSION_NAME}\n" +
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "Thread: ${t.name}\n\n$sw"
                Settings.get(app).edit().putString("lastCrash", text.take(8000)).commit()
            } catch (_: Throwable) { /* never throw from the handler */ }
            prev?.uncaughtException(t, e)
        }
    }

    fun last(ctx: Context): String? = Settings.get(ctx).getString("lastCrash", null)
    fun clear(ctx: Context) { Settings.get(ctx).edit().remove("lastCrash").apply() }
}

fun qrBitmap(text: String, size: Int = 640): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

@Composable
fun QrDialog(title: String, text: String, onClose: () -> Unit) {
    val bmp = remember(text) { qrBitmap(text).asImageBitmap() }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        title = { Text(title) },
        text = {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White).padding(8.dp)) {
                Image(bmp, null, Modifier.fillMaxWidth())
            }
        },
    )
}
