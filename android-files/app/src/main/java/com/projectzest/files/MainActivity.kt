package com.projectzest.files

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

class MainActivity : ComponentActivity() {
    private val vm: FilesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DisplayFont.init(this); UiFont.init(this); Comfort.init(this)
        enableEdgeToEdge()
        // arm the 15-minute low-space / data-limit job (does nothing when both are off)
        val appCtx = applicationContext
        kotlin.concurrent.thread { Watch.schedule(appCtx) }
        // opened from another app / shortcut with a folder (only on a fresh start, not after rotation)
        if (savedInstanceState == null) handleIntent(intent)
        setContent { ZestFilesTheme(vm) { FilesRoot(vm) } }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        LangState.tick++ // the activity handles locale changes itself (configChanges), so tr() texts must be told
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullScreen(this, vm.fullScreen, vm.fullNav)
    }

    // the app is already running and another app asks it to open a path
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        pathFromIntent(i, vm.base)?.let { p ->
            vm.openPathFromIntent(p)
            // a home-screen shortcut to a file: open the file itself, not only its folder
            if (i?.getBooleanExtra(HomeShortcuts.EXTRA_OPEN_FILE, false) == true) {
                val f = java.io.File(p)
                if (f.isFile) vm.openWith(FileItem(f.name, p, false, f.length(), f.lastModified()))
            }
        }
        // home-screen widget: open this tool directly
        i?.getStringExtra(WidgetKit.EXTRA_TOOL)?.let { n -> runCatching { Sub.valueOf(n) }.getOrNull()?.let { vm.sub = it } }
    }
}

/**
 * The folder another app wants us to show:
 *  - extra "path" (action com.projectzest.files.action.OPEN_PATH, adb, Tasker ...)
 *  - file:// uri
 *  - content://com.android.externalstorage.documents uri ("primary:Download" -> /storage/emulated/0/Download)
 */
internal fun pathFromIntent(i: Intent?, base: String): String? {
    if (i == null) return null
    i.getStringExtra("path")?.takeIf { it.startsWith("/") }?.let { return it }
    val u = i.data ?: return null
    return when (u.scheme) {
        "file" -> u.path
        "content" -> {
            if (u.authority != "com.android.externalstorage.documents") return null
            val id = runCatching { DocumentsContract.getDocumentId(u) }.getOrNull()
                ?: runCatching { DocumentsContract.getTreeDocumentId(u) }.getOrNull()
                ?: return null
            val vol = id.substringBefore(':')
            val rel = id.substringAfter(':', "")
            val root = if (vol == "primary") base else "/storage/$vol"
            if (rel.isEmpty()) root else "$root/$rel"
        }
        else -> null
    }
}

/** Theme (system / light / dark) and text size both come from the in-app settings. */
@Composable
fun ZestFilesTheme(vm: FilesViewModel, content: @Composable () -> Unit) {
    val style = ZileStyle.of(vm.designStyle)
    val sysDark = isSystemInDarkTheme()
    val dyn = vm.dynamicColor && Build.VERSION.SDK_INT >= 31
    // with dynamic colour the design's own light-only / dark-only lock does not apply
    val chosenDark = scheduledDark() ?: when (vm.themeMode) {
        "dark" -> true
        "light" -> false
        else -> sysDark
    }
    val dark = if (dyn) chosenDark else style.darkOnly || (!style.lightOnly && chosenDark)
    val ctx = LocalContext.current
    val accentKey = vm.accent
    // built once per (design, dark, dynamic, accent): before, every recomposition of the root rebuilt the colour scheme and typography
    val look = remember(style, dark, dyn, accentKey, ctx) {
        val look0 = styleTheme(style, dark)
        // accent colour (not with dynamic colour: Material You already picks the colours) and one fixed danger colour for every theme
        val base = if (dyn) (if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)) else Accent.apply(look0.scheme, accentKey, dark)
        StyleTheme(Semantic.apply(base, dark), look0.shapes, look0.typography)
    }
    val typo = remember(look.typography) {
        UiFont.apply(look.typography).let { t ->
            t.copy(bodySmall = t.bodySmall.copy(fontFeatureSettings = "tnum"), labelSmall = t.labelSmall.copy(fontFeatureSettings = "tnum"))
        }
    }

    // status / navigation bar icons must follow the chosen theme, not the system one
    val activity = ctx as? ComponentActivity
    // only when one of these really changes (a SideEffect re-ran enableEdgeToEdge + a window relayout on every recomposition)
    val fullScreen = vm.fullScreen
    val fullNav = vm.fullNav
    DisposableEffect(dark, fullScreen, fullNav) {
        val t = Color.Transparent.toArgb()
        val barStyle = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        activity?.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        activity?.let { applyFullScreen(it, fullScreen, fullNav) }
        onDispose { }
    }

    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * (if (Comfort.dense) 0.92f else 1f), d.fontScale * vm.fontScale)) {
        MaterialTheme(colorScheme = look.scheme, shapes = look.shapes, typography = typo, content = content)
    }
}

/** Immersive mode: status and navigation bars hidden, a swipe from the edge shows them for a moment. Also draws into the notch area. */
internal fun applyFullScreen(a: Activity, on: Boolean, hideNav: Boolean = true) {
    if (Build.VERSION.SDK_INT >= 28) {
        a.window.attributes = a.window.attributes.apply {
            layoutInDisplayCutoutMode = if (on) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        }
    }
    val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
    if (on) {
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.statusBars())
        if (hideNav) c.hide(WindowInsetsCompat.Type.navigationBars()) else c.show(WindowInsetsCompat.Type.navigationBars())
    } else {
        c.show(WindowInsetsCompat.Type.systemBars())
    }
}

private fun hasFilesAccess(ctx: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

@Composable
fun FilesRoot(vm: FilesViewModel) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(hasFilesAccess(ctx)) }
    val legacyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasFilesAccess(ctx)
    }
    // coming back from the system "All files access" screen
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasFilesAccess(ctx) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.setVisible(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.setVisible(false) }
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(granted) { if (granted) { vm.load(); asked = true } }
    // tells Android (and the startup benchmark / baseline profile) when the app is really ready: the folder list,
    // its empty or error screen, or the permission screen is showing, not just the first frame
    ReportDrawnWhen { !granted || vm.error != null || vm.visible.isNotEmpty() || (asked && !vm.loading) }

    // ---- device lock window (PIN / pattern / fingerprint) for locked folders and root mode
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val action = vm.authAction
        vm.authAction = null
        if (r.resultCode == Activity.RESULT_OK) action?.invoke()
    }
    LaunchedEffect(vm.authAction) {
        val action = vm.authAction ?: return@LaunchedEffect
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val intent = if (km.isDeviceSecure) {
            km.createConfirmDeviceCredentialIntent(
                tr("Zile", "Zile"),
                tr("Confirm it's you", "أكّد إن ده أنت"),
            )
        } else null
        if (intent == null) {
            // no screen lock on this phone: nothing to ask, so the action just runs
            vm.authAction = null
            vm.message = tr("No screen lock is set, so this is not protected", "مفيش قفل شاشة على الجهاز، فالحماية دي مش شغالة")
            action()
        } else {
            authLauncher.launch(intent)
        }
    }

    // ---- hand a file to another app: open / share / open with
    LaunchedEffect(vm.toOpen) {
        val f = vm.toOpen ?: return@LaunchedEffect
        launchSafely(ctx, vm) { Fs.openIntent(ctx, f) }
        vm.toOpen = null
    }
    LaunchedEffect(vm.toShare) {
        val f = vm.toShare ?: return@LaunchedEffect
        launchSafely(ctx, vm) { Fs.shareIntent(ctx, f) }
        vm.toShare = null
    }
    LaunchedEffect(vm.toOpenWith) {
        val f = vm.toOpenWith ?: return@LaunchedEffect
        launchSafely(ctx, vm) { Fs.openWithIntent(ctx, f) }
        vm.toOpenWith = null
    }

    if (granted || vm.rootMode) {
        FilesScreen(vm)
    } else {
        PermissionScreen(
            onGrant = {
                if (Build.VERSION.SDK_INT >= 30) {
                    try {
                        ctx.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                        )
                    } catch (e: Exception) {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                } else {
                    legacyLauncher.launch(
                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    )
                }
            },
            onRoot = { vm.setRoot(true) },
        )
    }
}

private inline fun launchSafely(ctx: Context, vm: FilesViewModel, make: () -> Intent) {
    try {
        ctx.startActivity(make())
    } catch (e: Exception) {
        vm.message = ctx.getString(R.string.cant_open)
    }
}
