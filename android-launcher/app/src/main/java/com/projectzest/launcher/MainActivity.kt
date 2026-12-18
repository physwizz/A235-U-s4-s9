package com.projectzest.launcher

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        // للقياس بس: بيقفل البلور عشان نقارن الأداء قبل/بعد (راجع macrobenchmark)
        BlurSwitch.off = intent?.getBooleanExtra("zest_no_blur", false) == true
        setContent { LauncherRoot(vm) }
    }

    /** زرار Home وإحنا جوه اللانشر: اقفل أي حاجة مفتوحة وارجع للرئيسية. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.closeAll()
    }
}

@Composable
fun LauncherRoot(vm: LauncherViewModel) {
    val design = designById(vm.design)
    val p = design?.palette ?: PALETTES.getOrElse(vm.theme) { PALETTES[0] }
    val ctx = LocalContext.current
    val accent = design?.accentColor ?: if (vm.accent == ACCENT_SYSTEM && Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx).primary else accentColor(vm.accent)
    val raised = if (p.light) Color.White else lerp(p.bg, Color.White, 0.10f)
    // أيقونات شريط الحالة والتنقل: غامقة على الثيم الفاتح (إلا مع خلفية الجهاز)
    val barView = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        val w = (barView.context as? android.app.Activity)?.window
        if (w != null) {
            val c = androidx.core.view.WindowCompat.getInsetsController(w, barView)
            val lightBars = p.light && !vm.wallpaper
            c.isAppearanceLightStatusBars = lightBars
            c.isAppearanceLightNavigationBars = lightBars
        }
    }
    val you = if (vm.youIcons && Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx) else null
    // منتقي الصور واحد بس لكل التطبيقات (مش واحد لكل أيقونة)
    var iconKey by rememberSaveable { mutableStateOf<String?>(null) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val k = iconKey
        iconKey = null
        if (uri != null && k != null) vm.setCustomIcon(k, uri)
    }
    SideEffect { vm.iconPicker = { key -> iconKey = key; pickImage.launch("image/*") } }
    CompositionLocalProvider(LocalLook provides Look(p, accent, vm.wallpaper, vm.iconShape, vm.dim / 100f, vm.themedIcons, design?.glass ?: vm.glassStyle, vm.glassLevel / 100f, vm.liquidMotion, you?.primary, you?.primaryContainer, design?.scene ?: SCENE_NONE, frosted = design != null && !design.sky)) {
        MaterialTheme(
            colorScheme = if (p.light) lightColorScheme(
                primary = accent, background = p.bg, surface = p.bg,
                onBackground = p.onBg, onSurface = p.onBg, onSurfaceVariant = p.onVariant,
                surfaceContainer = raised, surfaceContainerHigh = raised, outline = p.onVariant,
            ) else darkColorScheme(
                primary = accent, background = p.bg, surface = p.bg,
                onBackground = p.onBg, onSurface = p.onBg, onSurfaceVariant = p.onVariant,
                surfaceContainer = raised, surfaceContainerHigh = raised, outline = p.onVariant,
            ),
        ) {
            val look0 = LocalLook.current
            AuroraBackground(paused = vm.drawerOpen || vm.settingsOpen || !vm.onboarded) {
                // Liquid على أندرويد ١٢+: الرئيسية بتتطمّس ورا قايمة التطبيقات
                val blurHome = look0.glass == GLASS_LIQUID && blurOn() && vm.drawerOpen
                // بالخلفية الحقيقية: الرئيسية فوق الخلفية مش جواها، فبنطمّس الخلفية نفسها على مستوى النافذة (أندرويد ١٢+)
                val view = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.DisposableEffect(blurHome && vm.wallpaper) {
                    val on = blurHome && vm.wallpaper
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching { (view.context as? android.app.Activity)?.window?.setBackgroundBlurRadius(if (on) 60 else 0) }
                    }
                    onDispose {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { (view.context as? android.app.Activity)?.window?.setBackgroundBlurRadius(0) }
                    }
                }
                // الرئيسية بتتراجع شوية (تصغير وخفوت) لما القايمة تفتح، بنطّة زنبركية ناعمة
                val homeScale by androidx.compose.animation.core.animateFloatAsState(
                    if (vm.drawerOpen) 0.94f else 1f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 320f), label = "homeScale",
                )
                Box(
                    (if (blurHome) Modifier.blur(26.dp) else Modifier)
                        .graphicsLayer { scaleX = homeScale; scaleY = homeScale; alpha = 1f - (1f - homeScale) * 4f }
                        .fillMaxSize(),
                ) { ReadableOnWallpaper { HomeScreen(vm) } }
                AnimatedVisibility(
                    visible = vm.drawerOpen,
                    enter = slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 380f)) { it / 5 } +
                        fadeIn(androidx.compose.animation.core.tween(200)) +
                        scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 380f), initialScale = 0.93f),
                    exit = slideOutVertically(androidx.compose.animation.core.tween(180)) { it / 6 } +
                        fadeOut(androidx.compose.animation.core.tween(160)) +
                        scaleOut(androidx.compose.animation.core.tween(180), targetScale = 0.96f),
                ) { DrawerScreen(vm) }
                AnimatedVisibility(
                    visible = vm.editOpen,
                    enter = fadeIn(androidx.compose.animation.core.tween(180)) + scaleIn(androidx.compose.animation.core.tween(220), initialScale = 1.06f),
                    exit = fadeOut(androidx.compose.animation.core.tween(140)) + scaleOut(androidx.compose.animation.core.tween(160), targetScale = 1.04f),
                ) { OneUiEditMode(vm) }
                if (vm.settingsOpen) SettingsSheet(vm)
                if (!vm.onboarded) Welcome(vm)
                // الرجوع على اللانشر: يقفل اللي مفتوح، ومش بيخرج من الرئيسية
                BackHandler(enabled = true) {
                    when {
                        !vm.onboarded -> vm.finishOnboarding()
                        vm.settingsOpen -> vm.settingsOpen = false
                        vm.editOpen -> vm.editOpen = false
                        vm.drawerOpen -> if (vm.query.isNotEmpty()) vm.query = "" else vm.closeDrawer()
                        else -> Unit
                    }
                }
            }
        }
    }
}

/** مع خلفية الجهاز: ظل خفيف للنص، والنص الثانوي بيبقى أفتح. */
@Composable
private fun ReadableOnWallpaper(content: @Composable () -> Unit) {
    val look = LocalLook.current
    if (!look.wallpaper) {
        content()
        return
    }
    val p = look.p
    // على خلفية الجهاز النص لازم يبقى فاتح حتى لو الثيم فاتح (سماوي)
    val onWall = if (p.light) Color.White else p.onBg
    val bright = Palette(p.ar, p.en, p.bg, p.glow, onWall, onWall.copy(alpha = 0.90f))
    CompositionLocalProvider(
        LocalLook provides Look(bright, look.accent, true, look.iconShape, look.dim, look.themedIcons, look.glass, look.glassLevel, look.motion, look.youIcon, look.youFolder, SCENE_NONE),
        LocalTextStyle provides LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 1f), 6f)),
        content = content,
    )
}

@Composable
private fun Welcome(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    Column(
        Modifier.fillMaxSize().background(look.p.bg)
            // بيبلع اللمس عشان الإيماءات متوصلش للرئيسية اللي تحت
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars).padding(24.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text(tr("أهلاً في Zest", "Welcome to Zest"), color = look.p.onBg, fontSize = 30.sp, fontWeight = FontWeight.Medium)
            Gesture(Icons.Outlined.KeyboardArrowUp, tr("اسحب لفوق", "Swipe up"), tr("كل التطبيقات", "All apps"))
            Gesture(Icons.Outlined.KeyboardArrowDown, tr("اسحب لتحت", "Swipe down"), tr("الإشعارات", "Notifications"))
            Gesture(Icons.Outlined.Settings, tr("ضغطة طويلة على فراغ", "Long-press empty space"), tr("الإعدادات", "Settings"))
            Gesture(Icons.Outlined.TouchApp, tr("ضغطة طويلة على تطبيق", "Long-press an app"), tr("خيارات التطبيق", "App options"))
        }
        Button(onClick = { vm.finishOnboarding(); openHomeSettings(ctx) }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("اجعله الافتراضي", "Set as default"))
        }
        TextButton(onClick = { vm.finishOnboarding() }, modifier = Modifier.fillMaxWidth()) { Text(tr("ابدأ", "Start")) }
    }
}

@Composable
private fun Gesture(icon: ImageVector, title: String, result: String) {
    val look = LocalLook.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(52.dp).glass(CircleShape, 0.10f, 0f), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = look.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = look.p.onBg, fontSize = 16.sp)
            Text(result, color = look.p.onVariant, fontSize = 14.sp)
        }
    }
}
