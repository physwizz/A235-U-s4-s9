package com.projectzest.admin

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import android.graphics.drawable.ColorDrawable
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class AdminApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Prefs.load()
        Io.app = applicationContext
    }
}

/** File save / pick through the system file picker (no storage permission needed). */
object Io {
    lateinit var app: Context
    var saveLauncher: ((String) -> Unit)? = null
    var pickLauncher: ((Array<String>) -> Unit)? = null
    private var pending: ByteArray? = null
    private var pickCb: ((Uri?) -> Unit)? = null

    fun save(name: String, text: String) = save(name, text.toByteArray(Charsets.UTF_8))
    fun save(name: String, bytes: ByteArray) { pending = bytes; saveLauncher?.invoke(name) }

    fun onSaved(uri: Uri?) {
        val b = pending; pending = null
        if (uri == null || b == null) return
        try {
            app.contentResolver.openOutputStream(uri)?.use { it.write(b) }
            say(tr("اتحفظ الملف ✅", "File saved ✅"))
        } catch (e: Exception) { say(tr("تعذر حفظ الملف", "Could not save the file"), true) }
    }

    fun pick(types: Array<String>, cb: (Uri?) -> Unit) { pickCb = cb; pickLauncher?.invoke(types) }
    fun onPicked(uri: Uri?) { val cb = pickCb; pickCb = null; cb?.invoke(uri) }

    fun readBytes(uri: Uri): ByteArray = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)

    fun name(uri: Uri): String = try {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
    } catch (e: Exception) { "file" }

    fun size(uri: Uri): Long = try {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else 0L } ?: 0L
    } catch (e: Exception) { 0L }
}

/** Local device notifications (health alerts found by the monitor while the app is open). */
object Notify {
    var requestPermission: (() -> Unit)? = null
    private const val CH = "zadmin_alerts"

    fun granted(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, title: String, body: String) {
        if (!granted(ctx)) return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel(CH, "Zest Admin alerts", NotificationManager.IMPORTANCE_DEFAULT))
            }
            val n = NotificationCompat.Builder(ctx, CH)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title).setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true).build()
            NotificationManagerCompat.from(ctx).notify(4242, n)
        } catch (e: SecurityException) { /* permission revoked meanwhile */ }
    }
}

class MainActivity : FragmentActivity() {
    private val saveL = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { Io.onSaved(it) }
    private val pickL = registerForActivityResult(ActivityResultContracts.OpenDocument()) { Io.onPicked(it) }
    private val notifL = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) say(tr("الإذن اترفض، مش هتوصلك إشعارات", "Permission denied, notifications are off"), true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Admin screens must not show up in screenshots or the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        // draw into the notch / camera cut-out too (same as the ProjectZesT app)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also { it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        Io.app = applicationContext
        Io.saveLauncher = { name -> saveL.launch(name) }
        Io.pickLauncher = { types -> pickL.launch(types) }
        Notify.requestPermission = { if (Build.VERSION.SDK_INT >= 33) notifL.launch(Manifest.permission.POST_NOTIFICATIONS) }
        setContent {
            // status / navigation bar icons and the window behind the page follow the theme chosen in Appearance
            val dark = isAppDark()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                )
                onDispose { }
            }
            AdminTheme {
                val pageBg = MaterialTheme.colorScheme.background
                SideEffect { window.setBackgroundDrawable(ColorDrawable(pageBg.toArgb())) }
                AdminApp(onFullscreen = { applyFullscreen(it) })
            }
        }
    }

    private fun applyFullscreen(on: Boolean) {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }
}
