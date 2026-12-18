package com.projectzest.site

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.toArgb
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistryOwner
import android.content.ContextWrapper
import java.util.Locale

/** Where a launcher shortcut, a notification (extra "dest") or a link to one of the site's pages should land in the app. */
fun destFromIntent(i: Intent?): Dest? {
    if (i == null) return null
    val named = i.getStringExtra("dest")
    if (named != null) Dest.entries.firstOrNull { it.name == named }?.let { return it }
    val p = i.data?.path?.lowercase() ?: return null
    return when {
        p.startsWith("/changelog") -> Dest.Changelog
        p.startsWith("/download") -> Dest.Download
        p.startsWith("/features") -> Dest.Features
        p.startsWith("/screenshots") -> Dest.Shots
        p.startsWith("/settings") -> Dest.RomSettings
        p.startsWith("/supported") -> Dest.Supported
        p.startsWith("/install") -> Dest.Install
        p.startsWith("/about") -> Dest.About
        p.startsWith("/credit") -> Dest.Credits
        p.startsWith("/chat") -> Dest.Chat
        p.startsWith("/addons") -> Dest.Addons
        p.startsWith("/community") -> Dest.Community
        p.startsWith("/privacy") -> Dest.Privacy
        else -> null
    }
}

class MainActivity : ComponentActivity() {
    private val linkDest = mutableStateOf<Dest?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        destFromIntent(intent)?.let { linkDest.value = it }
    }

    /** Immersive mode: bars are hidden and a swipe from the screen edge shows them briefly. */
    private fun applyFullscreen(on: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullscreen(Settings.get(this).getBoolean("fullscreen", true))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // draw into the notch / camera cut-out too
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also { it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        if (savedInstanceState == null) linkDest.value = destFromIntent(intent)
        val settings = Settings(Settings.get(this))
        UpdateScheduler.sync(this, settings.alerts)
        // warm up OkHttp (DNS + TLS) and refresh the saved ROM list while the first screen is still drawing
        val appCtx = applicationContext
        CoroutineScope(Dispatchers.IO).launch { Api.roms(appCtx) }
        setContent {
            LaunchedEffect(settings.fullscreen) { applyFullscreen(settings.fullscreen) }
            // status / navigation bar icons and the window behind the page follow the theme chosen in Settings
            // (not only the phone's own dark mode), so light and dark both stay readable
            val systemDark = isSystemInDarkTheme()
            val dark = when (settings.theme) { "light" -> false; "dark", "amoled" -> true; else -> systemDark }
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                )
                onDispose { }
            }
            ZestTheme(settings) {
                val pageBg = MaterialTheme.colorScheme.background
                SideEffect { window.setBackgroundDrawable(ColorDrawable(pageBg.toArgb())) }
                LocalizedContent(settings) { ZestApp(settings, linkDest.value) { linkDest.value = null } }
            }
        }
    }
}

/** Applies the language chosen in Settings (or follows the system) and flips the layout direction to match. */
@Composable
fun LocalizedContent(settings: Settings, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val ctx = remember(settings.lang, base) {
        if (settings.lang == "system") base else {
            val cfg = Configuration(base.resources.configuration)
            cfg.setLocale(Locale.forLanguageTag(settings.lang))
            base.createConfigurationContext(cfg)
        }
    }
    val dir = when (settings.lang) {
        "ar" -> LayoutDirection.Rtl
        "en" -> LayoutDirection.Ltr
        else -> LocalLayoutDirection.current
    }
    // createConfigurationContext() returns a context that no longer wraps the Activity, so Compose can't find the
    // ActivityResultRegistryOwner from it (rememberLauncherForActivityResult then crashes). Provide it explicitly.
    val registryOwner = remember(base) {
        var c: Context? = base
        while (c is ContextWrapper) { if (c is ActivityResultRegistryOwner) break; c = c.baseContext }
        c as? ActivityResultRegistryOwner
    }
    val locals = buildList<ProvidedValue<*>> {
        add(LocalContext provides ctx)
        add(LocalLayoutDirection provides dir)
        registryOwner?.let { add(LocalActivityResultRegistryOwner provides it) }
    }
    CompositionLocalProvider(*locals.toTypedArray()) { content() }
}

fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) { /* no browser installed */ }
}

enum class Dest(val titleRes: Int, val icon: ImageVector) {
    Home(R.string.nav_home, Icons.Outlined.Home),
    Download(R.string.nav_download, Icons.Outlined.Download),
    Changelog(R.string.nav_changelog, Icons.Outlined.History),
    Features(R.string.nav_features, Icons.Outlined.AutoAwesome),
    Shots(R.string.nav_screens, Icons.Outlined.Image),
    RomSettings(R.string.nav_rom_settings, Icons.Outlined.Tune),
    Supported(R.string.nav_supported, Icons.Outlined.PhoneAndroid),
    Install(R.string.nav_install, Icons.Outlined.MenuBook),
    About(R.string.nav_about, Icons.Outlined.Person),
    Credits(R.string.nav_credits, Icons.Outlined.Favorite),
    Chat(R.string.nav_chat, Icons.Outlined.ChatBubbleOutline),
    Suggest(R.string.nav_suggest, Icons.Outlined.Lightbulb),
    Addons(R.string.nav_addons, Icons.Outlined.Extension),
    Community(R.string.nav_community, Icons.Outlined.Groups),
    Privacy(R.string.nav_privacy, Icons.Outlined.PrivacyTip),
    Settings(R.string.nav_settings, Icons.Outlined.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZestApp(settings: Settings, link: Dest? = null, onLinkHandled: () -> Unit = {}) {
    var dest by rememberSaveable { mutableStateOf(Dest.Home) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = menuOpen) { menuOpen = false }
    BackHandler(enabled = dest != Dest.Home && !menuOpen) { dest = Dest.Home }
    LaunchedEffect(link) {
        if (link != null) { dest = link; menuOpen = false; onLinkHandled() }
    }
    val go: (Dest) -> Unit = { dest = it }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Box(Modifier.fillMaxSize()) {
        AuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                Surface(
                    color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                    shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
                ) {
                    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ic_zest_launcher), null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(if (dest == Dest.Home) R.string.app_name else dest.titleRes), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        Surface(
                            onClick = { menuOpen = true }, modifier = Modifier.size(ZDim.Touch), shape = RoundedCornerShape(14.dp),
                            color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Menu, stringResource(R.string.menu)) } }
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (dest) {
                    Dest.Home -> HomeScreen(go, settings)
                    Dest.Download -> DownloadScreen(settings)
                    Dest.Changelog -> ChangelogScreen(settings)
                    Dest.Features -> FeaturesScreen()
                    Dest.Shots -> ShotsScreen()
                    Dest.RomSettings -> RomSettingsScreen()
                    Dest.Supported -> SupportedScreen(go)
                    Dest.Install -> InstallScreen(go)
                    Dest.About -> AboutScreen()
                    Dest.Credits -> CreditsScreen()
                    Dest.Chat -> ChatScreen(settings)
                    Dest.Suggest -> SuggestScreen()
                    Dest.Addons -> AddonsScreen()
                    Dest.Community -> CommunityScreen()
                    Dest.Privacy -> PrivacyScreen()
                    Dest.Settings -> SettingsScreen(settings)
                }
            }
        }
        }
        // Floating chat button (replaces the old bottom bar): a round bubble on the right edge of the screen.
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        AnimatedVisibility(
            visible = dest != Dest.Chat && !menuOpen,
            modifier = Modifier.align(if (rtl) Alignment.BottomStart else Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            Surface(
                onClick = { dest = Dest.Chat }, modifier = Modifier.size(60.dp), shape = CircleShape,
                color = MaterialTheme.colorScheme.primary, contentColor = Color.White, shadowElevation = 8.dp,
            ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Chat, stringResource(R.string.nav_chat), Modifier.size(28.dp)) } }
        }
        AnimatedVisibility(visible = menuOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menuOpen = false },
            )
        }
        AnimatedVisibility(
            visible = menuOpen, modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
        ) {
            TopMenu(dest, settings, onPick = { dest = it; menuOpen = false }, onClose = { menuOpen = false })
        }
    }
    }
}

@Composable
private fun TopMenu(dest: Dest, settings: Settings, onPick: (Dest) -> Unit, onClose: () -> Unit) {
    val isAr = if (settings.lang == "system") Locale.getDefault().language == "ar" else settings.lang == "ar"
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f),
        shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
        color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground, border = glassBorder(),
    ) {
        Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onClose, modifier = Modifier.size(ZDim.Touch), shape = RoundedCornerShape(14.dp),
                    color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, stringResource(R.string.menu)) } }
                ZChip(selected = false, onClick = { settings.updateLang(if (isAr) "en" else "ar") }, label = { Text(if (isAr) "AR" else "EN", fontWeight = FontWeight.Bold) })
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Image(painterResource(R.drawable.ic_zest_launcher), null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
            }
            Spacer(Modifier.height(8.dp))
            Dest.entries.forEach { d ->
                NavigationDrawerItem(
                    label = { Text(stringResource(d.titleRes), fontSize = 17.sp, maxLines = 1) },
                    icon = { Icon(d.icon, null) },
                    selected = d == dest,
                    onClick = { onPick(d) },
                    shape = RoundedCornerShape(50),
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = primary.copy(alpha = 0.85f),
                        selectedIconColor = Color.White, selectedTextColor = Color.White,
                        unselectedContainerColor = Color.Transparent,
                        unselectedIconColor = MaterialTheme.colorScheme.onBackground, unselectedTextColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = { onPick(Dest.Download) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50),
                color = primary.copy(alpha = 0.14f), contentColor = MaterialTheme.colorScheme.onSurface, border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(primary), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Download, null, tint = Color.White) }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.nav_download) + " " + stringResource(R.string.app_name), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.copyright), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.not_affiliated), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
