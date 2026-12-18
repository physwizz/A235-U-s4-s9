package com.projectzest.downloader

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val Bg = Color(0xFF0A0C18)

/** تفاصيل الشكل الزيادة على ألوان Material: تدرّج الأزرار، توهّج، لون الدوك، وكُرات الخلفية. */
@androidx.compose.runtime.Immutable
internal class ZestFx(
    val fancy: Boolean,
    val gradient: androidx.compose.ui.graphics.Brush,
    val onGradient: Color,
    val dock: Color,
    val edge: Color,
    /** لون، مكان أفقي (0..1)، مكان رأسي (0..1)، نصف القطر كنسبة من أصغر بُعد */
    val orbs: List<FxOrb>,
    /** حركة الخلفية (جزيئات فوق الكُرات المتحركة). null = كُرات بس. */
    val motion: FxMotion? = null,
)

internal class FxOrb(val color: Color, val x: Float, val y: Float, val r: Float)

internal val LocalZestFx = androidx.compose.runtime.staticCompositionLocalOf {
    ZestFx(false, androidx.compose.ui.graphics.SolidColor(Color.Unspecified), Color.Unspecified, Color.Unspecified, Color.Transparent, emptyList())
}

private fun grad(vararg c: Long) = androidx.compose.ui.graphics.Brush.linearGradient(c.map { Color(it) })

private class Look(val scheme: androidx.compose.material3.ColorScheme, val fx: ZestFx)

private fun lookFor(mode: ThemeMode): Look? = when (mode) {
    ThemeMode.AURORA -> Look(
        darkColorScheme(
            primary = Color(0xFF9D8CFF), onPrimary = Color(0xFF140B3A),
            primaryContainer = Color(0xFF3B2A8F), onPrimaryContainer = Color(0xFFE6E0FF), secondaryContainer = Color(0xFF3B2A8F), onSecondaryContainer = Color(0xFFE6E0FF),
            secondary = Color(0xFFFF7AD9), tertiary = Color(0xFF3DD6FF),
            background = Color(0xFF0B0720), onBackground = Color(0xFFF4F2FF),
            surface = Color(0x14FFFFFF), onSurface = Color(0xFFF4F2FF),
            surfaceVariant = Color(0x1FFFFFFF), onSurfaceVariant = Color(0xFFA9A3CE),
            surfaceContainerLowest = Color(0xFF0B0720), surfaceContainerLow = Color(0xFF140E33),
            surfaceContainer = Color(0xFF1A1238), surfaceContainerHigh = Color(0xFF221A4A), surfaceContainerHighest = Color(0xFF2A2058),
            outline = Color(0x4DFFFFFF), outlineVariant = Color(0x24FFFFFF), error = Color(0xFFFF7A8E),
        ),
        ZestFx(true, grad(0xFF7C8BFF, 0xFFA66BFF, 0xFFFF7AD9), Color(0xFF140B3A), Color(0xD91E1640), Color(0x2EFFFFFF),
            listOf(FxOrb(Color(0xA67C5CFF), 0.85f, 0.0f, 0.9f), FxOrb(Color(0x59FF5CAA), 0.0f, 0.4f, 0.8f), FxOrb(Color(0x4D3DD6FF), 1.0f, 0.85f, 0.9f)),
            FxMotion(MotionStyle.TWINKLE, listOf(Color(0xFFD8D0FF), Color(0xFFFFB3EA), Color(0xFF9BE8FF)), 30)),
    )
    ThemeMode.GOLD -> Look(
        darkColorScheme(
            primary = Color(0xFFD8B36A), onPrimary = Color(0xFF1B1405),
            primaryContainer = Color(0xFF3A2E12), onPrimaryContainer = Color(0xFFF3DDA3), secondaryContainer = Color(0xFF3A2E12), onSecondaryContainer = Color(0xFFF3DDA3),
            secondary = Color(0xFFE8CB8C), tertiary = Color(0xFFA8823A),
            background = Color(0xFF09090A), onBackground = Color(0xFFF5EFE2),
            surface = Color(0xFF111113), onSurface = Color(0xFFF5EFE2),
            surfaceVariant = Color(0xFF1A1A1E), onSurfaceVariant = Color(0xFF9C947F),
            surfaceContainerLowest = Color(0xFF09090A), surfaceContainerLow = Color(0xFF0E0E10),
            surfaceContainer = Color(0xFF131315), surfaceContainerHigh = Color(0xFF1A1A1E), surfaceContainerHighest = Color(0xFF222226),
            outline = Color(0x66D8B36A), outlineVariant = Color(0x33D8B36A), error = Color(0xFFE58A8A),
        ),
        ZestFx(true, grad(0xFFF6E3AE, 0xFFD8B36A, 0xFFA8823A), Color(0xFF1B1405), Color(0xF2101012), Color(0x38D8B36A),
            listOf(FxOrb(Color(0x2ED8B36A), 0.5f, -0.05f, 0.9f), FxOrb(Color(0x1FA8823A), 0.1f, 0.95f, 0.8f)),
            FxMotion(MotionStyle.DUST, listOf(Color(0xFFF6E3AE), Color(0xFFD8B36A)), 26)),
    )
    ThemeMode.LIME -> Look(
        darkColorScheme(
            primary = Color(0xFFC6F432), onPrimary = Color(0xFF10150A),
            primaryContainer = Color(0xFF2B3A0B), onPrimaryContainer = Color(0xFFD6FA5C), secondaryContainer = Color(0xFF2B3A0B), onSecondaryContainer = Color(0xFFD6FA5C),
            secondary = Color(0xFFFFE45C), tertiary = Color(0xFFE8FF8A),
            background = Color(0xFF0A0C08), onBackground = Color(0xFFF5FFE0),
            surface = Color(0xFF14170F), onSurface = Color(0xFFF5FFE0),
            surfaceVariant = Color(0xFF1F2418), onSurfaceVariant = Color(0xFF9AA37F),
            surfaceContainerLowest = Color(0xFF0A0C08), surfaceContainerLow = Color(0xFF101309),
            surfaceContainer = Color(0xFF14170F), surfaceContainerHigh = Color(0xFF1B2014), surfaceContainerHighest = Color(0xFF232A1A),
            outline = Color(0x66C6F432), outlineVariant = Color(0x29C6F432), error = Color(0xFFFF7B6B),
        ),
        ZestFx(true, grad(0xFFD4FA4A, 0xFFB5E81E), Color(0xFF10150A), Color(0xF214170F), Color(0x40C6F432),
            listOf(FxOrb(Color(0x29C6F432), 1.0f, 0.0f, 0.8f), FxOrb(Color(0x12FFE45C), 0.0f, 1.0f, 0.8f)),
            FxMotion(MotionStyle.BUBBLES, listOf(Color(0xFFC6F432), Color(0xFFFFE45C)), 14)),
    )
    ThemeMode.PEARL -> Look(
        androidx.compose.material3.lightColorScheme(
            primary = Color(0xFF3F51D8), onPrimary = Color.White,
            primaryContainer = Color(0xFFE4E8FF), onPrimaryContainer = Color(0xFF0A1050), secondaryContainer = Color(0xFFE4E8FF), onSecondaryContainer = Color(0xFF0A1050),
            secondary = Color(0xFF5B7CFF), tertiary = Color(0xFFFF8FB8),
            background = Color(0xFFEEF1FA), onBackground = Color(0xFF12163A),
            surface = Color.White, onSurface = Color(0xFF12163A),
            surfaceVariant = Color(0xFFEBEEFB), onSurfaceVariant = Color(0xFF5B6089),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F7FE),
            surfaceContainer = Color(0xFFF1F3FC), surfaceContainerHigh = Color(0xFFEBEEFB), surfaceContainerHighest = Color(0xFFE3E7F8),
            outline = Color(0x383F51D8), outlineVariant = Color(0x143F51D8), error = Color(0xFFE0485A),
        ),
        ZestFx(true, grad(0xFF3F51D8, 0xFF4A63E8), Color.White, Color(0xFFFFFFFF), Color(0x143F51D8),
            listOf(FxOrb(Color(0x476C8CFF), 1.0f, 0.0f, 0.8f), FxOrb(Color(0x33FFAAC8), 0.0f, 0.55f, 0.8f)),
            FxMotion(MotionStyle.DRIFT, listOf(Color(0xFF6C8CFF), Color(0xFFFFAAC8)), 7)),
    )
    ThemeMode.EMERALD -> Look(
        darkColorScheme(
            primary = Color(0xFF3CF2B0), onPrimary = Color(0xFF022418),
            primaryContainer = Color(0xFF0F3B2F), onPrimaryContainer = Color(0xFF6FF7C6), secondaryContainer = Color(0xFF0F3B2F), onSecondaryContainer = Color(0xFF6FF7C6),
            secondary = Color(0xFFFFC857), tertiary = Color(0xFF19B987),
            background = Color(0xFF04110E), onBackground = Color(0xFFE6FFF6),
            surface = Color(0xFF0B1F1A), onSurface = Color(0xFFE6FFF6),
            surfaceVariant = Color(0xFF12302A), onSurfaceVariant = Color(0xFF7FA99B),
            surfaceContainerLowest = Color(0xFF04110E), surfaceContainerLow = Color(0xFF08171A),
            surfaceContainer = Color(0xFF0B1F1A), surfaceContainerHigh = Color(0xFF102823), surfaceContainerHighest = Color(0xFF16342D),
            outline = Color(0x4D6EFFC8), outlineVariant = Color(0x1A6EFFC8), error = Color(0xFFFF8F7A),
        ),
        ZestFx(true, grad(0xFF3CF2B0, 0xFF19B987), Color(0xFF022418), Color(0xF20B1F1A), Color(0x4D6EFFC8),
            listOf(FxOrb(Color(0x2E3CF2B0), 0.0f, 0.0f, 0.9f), FxOrb(Color(0x17FFC857), 1.0f, 0.9f, 0.9f)),
            FxMotion(MotionStyle.FIREFLY, listOf(Color(0xFF3CF2B0), Color(0xFFFFC857)), 16)),
    )
    else -> null
}

internal fun browserLayoutNameRes(m: BrowserLayout): Int = when (m) {
    BrowserLayout.GLASS -> R.string.layout_glass
    BrowserLayout.IMMERSIVE -> R.string.layout_immersive
    BrowserLayout.THEMED -> R.string.layout_themed
    BrowserLayout.BOTTOM -> R.string.layout_bottom
}

internal fun themeNameRes(m: ThemeMode): Int = when (m) {
    ThemeMode.AURORA -> R.string.theme_aurora
    ThemeMode.GOLD -> R.string.theme_gold
    ThemeMode.LIME -> R.string.theme_lime
    ThemeMode.PEARL -> R.string.theme_pearl
    ThemeMode.EMERALD -> R.string.theme_emerald
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.AMOLED -> R.string.theme_amoled
    ThemeMode.DYNAMIC -> R.string.theme_dynamic
}

/** [backdrop] = false لنافذة المشاركة: نافذتها شفافة ومينفعش نرسم عليها خلفية. */
@Composable
fun ZestTheme(mode: ThemeMode = ThemeMode.AURORA, backdrop: Boolean = true, animated: Boolean = true, content: @Composable () -> Unit) {
    val dark = mode.isDark(androidx.compose.foundation.isSystemInDarkTheme())
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        // أيقونات شريط الحالة والتنقّل لازم تتماشى مع شكل التطبيق مش مع شكل النظام
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                val c = androidx.core.view.WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val ctx = LocalContext.current
    val look = lookFor(mode)
    val scheme = look?.scheme ?: if (mode == ThemeMode.DYNAMIC && android.os.Build.VERSION.SDK_INT >= 31) {
            if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx)
        } else if (mode == ThemeMode.AMOLED) darkColorScheme(
            primary = Color(0xFF8C9BFF), onPrimary = Color.Black,
            primaryContainer = Color(0xFF2A3180), onPrimaryContainer = Color(0xFFE0E3FF), secondaryContainer = Color(0xFF2A3180), onSecondaryContainer = Color(0xFFE0E3FF),
            background = Color.Black, onBackground = Color(0xFFE8EAFF),
            surface = Color.Black, onSurface = Color(0xFFE8EAFF), surfaceContainer = Color.Black,
            surfaceVariant = Color(0xFF101014), onSurfaceVariant = Color(0xFFB4B8D8),
        ) else if (dark) darkColorScheme(
            primary = Color(0xFF8C9BFF), onPrimary = Bg,
            primaryContainer = Color(0xFF2A3180), onPrimaryContainer = Color(0xFFE0E3FF), secondaryContainer = Color(0xFF2A3180), onSecondaryContainer = Color(0xFFE0E3FF),
            background = Bg, onBackground = Color(0xFFE8EAFF),
            surface = Color(0xFF12152A), onSurface = Color(0xFFE8EAFF),
            surfaceVariant = Color(0xFF1B1F3A), onSurfaceVariant = Color(0xFFB4B8D8),
            error = Color(0xFFFF8A8A),
        ) else androidx.compose.material3.lightColorScheme(
            primary = Color(0xFF3F51D8), onPrimary = Color.White,
            primaryContainer = Color(0xFFDDE1FF), onPrimaryContainer = Color(0xFF0A1050), secondaryContainer = Color(0xFFDDE1FF), onSecondaryContainer = Color(0xFF0A1050),
            background = Color(0xFFF7F8FF), onBackground = Color(0xFF14172B),
            surface = Color.White, onSurface = Color(0xFF14172B),
            surfaceVariant = Color(0xFFE9EBFA), onSurfaceVariant = Color(0xFF454A6B),
            error = Color(0xFFB3261E),
        )
    val fx = look?.fx ?: ZestFx(
        false, androidx.compose.ui.graphics.SolidColor(scheme.primary), scheme.onPrimary,
        scheme.surfaceVariant, Color.Transparent, emptyList(),
    )
    // نفس الحواف في كل الثيمات (الفاتح والغامق وAMOLED كانوا بياخدوا حواف Material الافتراضية)
    val shapes = androidx.compose.material3.Shapes(
        extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(22.dp),
        large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(34.dp),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalZestFx provides fx) {
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = zestTypography(MaterialTheme.typography, androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "ar")) {
            // أي نص برّه Surface كان بياخد الأسود (القيمة الافتراضية) فيختفي على الخلفية الغامقة،
            // فبنثبّت لون المحتوى الافتراضي على onBackground بتاع الثيم المختار.
            androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
            if (fx.fancy && backdrop) {
                // الخلفية المتدرّجة: كُرات ضوء بتتحرك ببطء + جزيئات حسب الثيم. الشاشات شفافة فوقها.
                AnimatedBackdrop(scheme.background, fx, animated && !remember(ctx) { MotionGuard.powerSave(ctx) }) { content() }
            } else content()
            }
        }
    }
}

/** زرار رئيسي: بتدرّج في الثيمات الجديدة، وزرار Material عادي في الباقي. */
@Composable
internal fun ZestButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val fx = LocalZestFx.current
    if (!fx.fancy) {
        Button(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val bg = if (enabled) Modifier.background(fx.gradient) else Modifier.background(scheme.onSurface.copy(alpha = 0.12f))
    Row(
        modifier.heightIn(min = 48.dp).clip(shape).then(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalContentColor provides (if (enabled) fx.onGradient else scheme.onSurface.copy(alpha = 0.38f)),
        ) {
            androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) { content() }
        }
    }
}

/** حالة البارات في وضع المتصفح الغامر: بتختفي مع السكرول لتحت وترجع مع السكرول لفوق. */
internal object ImmersiveBars {
    var visible by mutableStateOf(true)
    /** ارتفاع الدوك التحتاني بالبكسل (بيتقاس) عشان الصفحة متتغطاش بيه. */
    var dockH by mutableStateOf(0)
    /** لون خلفية الصفحة الحالية (للتصميم C: البارات بلون الصفحة). */
    var pageColor by mutableStateOf<Color?>(null)
    fun onScroll(y: Int, oldY: Int) {
        val dy = y - oldY
        if (y <= 8 || dy < -6) visible = true else if (dy > 6) visible = false
    }
}

@Composable
fun DownloaderApp(vm: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf(vm.startTab) }
    val items by Downloads.items.collectAsState()
    val active = items.count { it.status.active }
    LaunchedEffect(vm.showDownloads) {
        if (vm.showDownloads) { tab = 2; vm.showDownloads = false }
    }
    LaunchedEffect(tab) { ImmersiveBars.visible = true }
    val msgCtx = LocalContext.current
    LaunchedEffect(vm.subMsg) {
        vm.subMsg?.let { Toast.makeText(msgCtx, it, Toast.LENGTH_LONG).show(); vm.subMsg = null }
    }
    val screen = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(active > 0) { screen.keepScreenOn = active > 0 }
    DoneHaptic(items.count { it.status == Status.DONE })
    if (vm.locked) { LockScreen(vm); return }
    Onboarding()
    if (vm.cleanCandidates.isNotEmpty()) FileCleanDialog(vm)
    val fx = LocalZestFx.current
    val pageBg = if (fx.fancy) Color.Transparent else MaterialTheme.colorScheme.background
    val layout = vm.browserLayout
    // overlay: الصفحة ملية الشاشة والبارات فوقها. THEMED: التخطيط العادي بس البارات بلون الصفحة.
    val overlay = tab == 1 && layout != BrowserLayout.THEMED
    val chrome = if (tab == 1 && layout == BrowserLayout.THEMED) ImmersiveBars.pageColor else null
    val themeDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val iconsLight = chrome?.let { it.luminance() > 0.5f } ?: !themeDark
    val barsView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        (barsView.context as? android.app.Activity)?.window?.let { w ->
            val c = androidx.core.view.WindowCompat.getInsetsController(w, barsView)
            c.isAppearanceLightStatusBars = iconsLight
            c.isAppearanceLightNavigationBars = iconsLight
        }
    }
    Scaffold(
        containerColor = chrome ?: pageBg,
        snackbarHost = { androidx.compose.material3.SnackbarHost(Undo.host) },
        bottomBar = {
            if (!overlay) Column(Modifier.background(chrome ?: pageBg)) {
                MiniPlayer()
                FloatingDock(tab, active) { tab = it }
            }
        },
    ) { pad ->
        Box((if (overlay) Modifier else Modifier.padding(pad)).fillMaxSize()) {
            // شاشة عريضة (تابلت / أفقي): اللينك والتحميلات جنب بعض بدل ما تتنقّل بينهم
            val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
            if (wide && (tab == 0 || tab == 2)) Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) { NewTab(vm, onStarted = { }) }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    DownloadsTab(items, vm.dlWindow, vm.parallel, { vm.setParallel(it) }) { tab = 0 }
                }
            } else when (tab) {
                0 -> NewTab(vm, onStarted = { tab = 2 })
                1 -> BrowserTab(vm, onDownload = { tab = 0 }, onGoTab = { tab = it })
                2 -> DownloadsTab(items, vm.dlWindow, vm.parallel, { vm.setParallel(it) }) { tab = 0 }
                else -> SettingsTab(vm)
            }
            val dockShown = layout != BrowserLayout.IMMERSIVE || ImmersiveBars.visible
            val dockP by androidx.compose.animation.core.animateFloatAsState(if (dockShown) 1f else 0f, label = "dock")
            if (overlay && layout != BrowserLayout.BOTTOM) Column(
                Modifier.align(Alignment.BottomCenter).onSizeChanged { ImmersiveBars.dockH = it.height }
                    .graphicsLayer { translationY = size.height * (1f - dockP); alpha = dockP },
            ) {
                MiniPlayer()
                FloatingDock(tab, active, glass = true) { tab = it }
            }
            if (overlay && layout == BrowserLayout.BOTTOM) Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp)) {
                MiniPlayer()
            }
            FullPlayer()
        }
    }
}

/** الدوك العايم: شريط للتبويبات التانية وزرار منفصل لصفحة التحميل. */
@Composable
internal fun FloatingDock(tab: Int, active: Int, glass: Boolean = false, onTab: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fx = LocalZestFx.current
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            Modifier.weight(1f), shape = RoundedCornerShape(32.dp),
            color = (if (fx.fancy) fx.dock else scheme.surfaceVariant).let { if (glass) it.copy(alpha = maxOf(it.alpha, 0.95f)) else it },
            border = if (fx.fancy) BorderStroke(1.dp, fx.edge) else null,
            shadowElevation = 10.dp,
        ) {
            Row(Modifier.padding(6.dp)) {
                listOf(
                    Triple(1, Icons.Rounded.Language, R.string.tab_browser),
                    Triple(2, androidx.compose.material.icons.Icons.Rounded.Folder, R.string.tab_downloads),
                    Triple(3, Icons.Rounded.Settings, R.string.tab_settings),
                ).forEach { (i, icon, label) ->
                    val on = tab == i
                    val color = if (on) (if (fx.fancy) fx.onGradient else scheme.onPrimaryContainer) else scheme.onSurfaceVariant
                    val fill = if (on) (if (fx.fancy) Modifier.background(fx.gradient) else Modifier.background(scheme.primaryContainer)) else Modifier
                    Column(
                        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(26.dp)).then(fill)
                            .selectable(selected = on, role = Role.Tab) { onTab(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BadgedBox(badge = { if (i == 2 && active > 0) Badge { Text(zestNum(active)) } }) {
                            Icon(icon, null, tint = color)
                        }
                        Text(stringResource(label), color = color, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        val label = stringResource(R.string.tab_new)
        val on0 = tab == 0
        Surface(
            modifier = Modifier.size(68.dp).semantics { selected = on0; role = Role.Tab },
            onClick = { onTab(0) },
            shape = RoundedCornerShape(24.dp),
            color = if (fx.fancy) (if (on0) Color.Transparent else fx.dock.let { if (glass) it.copy(alpha = minOf(it.alpha, 0.78f)) else it }) else if (on0) scheme.primary else scheme.primaryContainer.let { if (glass) it.copy(alpha = 0.85f) else it },
            contentColor = if (fx.fancy) (if (on0) fx.onGradient else scheme.primary) else if (on0) scheme.onPrimary else scheme.onPrimaryContainer,
            border = if (fx.fancy && !on0) BorderStroke(1.dp, fx.edge) else null,
            shadowElevation = 10.dp,
        ) {
            Box(
                if (fx.fancy && on0) Modifier.background(fx.gradient) else Modifier,
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.material.icons.Icons.Rounded.Add, label, Modifier.size(32.dp)) }
        }
    }
}

internal fun sizeSuffix(bytes: Long): String = if (bytes > 0) " · ~" + FormatLogic.formatSize(bytes) else ""

/** محتوى نافذة المشاركة (ShareActivity). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareSheet(vm: MainViewModel, onClose: () -> Unit, onOpenApp: () -> Unit) {
    // المقبض والسحب لتحت والضغط برّه جاهزين من ModalBottomSheet
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val app = LocalContext.current.applicationContext
            val added = {
                Toast.makeText(app, R.string.added_to_downloads, Toast.LENGTH_SHORT).show()
                onClose()
            }
            LaunchedEffect(vm.autoStarted) { if (vm.autoStarted) added() }
            var pickQuality by rememberSaveable { mutableStateOf(false) }
            val info = vm.info
            if (info != null) {
                InfoCard(info)
                if (vm.pendingWasDuplicate) Text(stringResource(R.string.already_have), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (pickQuality) {
                    ChoicePicker(vm)
                    Button(onClick = { if (vm.startDownload()) added() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(stringResource(R.string.download))
                    }
                } else QuickShareButtons(vm, onStarted = added, onPick = { pickQuality = true })
            } else if (vm.error != null) {
                Text(vm.error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { vm.fetch() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(stringResource(R.string.try_again))
                }
            } else {
                // التحليل لسه شغّال: الهيكل + اختيار النوع والجودة يظهروا فورًا، والتحميل يبدأ أول ما العنوان يوصل
                Skeleton()
                FetchStatusLine()
                if (pickQuality) {
                    ChoicePicker(vm)
                    PendingDownloadButton(vm)
                } else QuickShareButtons(vm, onStarted = added, onPick = { pickQuality = true })
            }
            TextButton(onClick = onOpenApp, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_app)) }
        }
    }
}

@Composable
private fun QuickShareButtons(vm: MainViewModel, onStarted: () -> Unit, onPick: () -> Unit) {
    // آخر اختيار هو المليان؛ بنثبّته عشان الشكل ما يتبدّلش تحت صباعك
    val last = rememberSaveable { vm.kind }
    listOf(Kind.AUDIO to R.string.quick_mp3, Kind.VIDEO to R.string.quick_best_video).forEach { (k, label) ->
        val colors = if (k == last) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
        Button(onClick = { if (vm.quickDownload(k)) onStarted() }, modifier = Modifier.fillMaxWidth().height(52.dp), colors = colors) {
            if (vm.startWhenReady && vm.kind == k) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                Text(stringResource(R.string.waiting_ready), Modifier.padding(start = 10.dp))
            } else Text(stringResource(label))
        }
    }
    TextButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.pick_quality)) }
}

internal fun openSource(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, R.string.no_app_to_open, Toast.LENGTH_SHORT).show()
    }
}

/**
 * تحميل صورة مصغّرة بسيط (من غير مكتبة Coil) مع كاش في الذاكرة.
 * [placeholder]: أيقونة النوع بتظهر مكان الصورة لحد ما توصل، والصورة بتظهر بـ fade مش فجأة.
 * الفك بيتم على قد حجم المربع الفعلي (مش inSampleSize ثابت)، فالغلاف الكبير حاد والصغير خفيف.
 */
@Composable
internal fun RemoteImage(url: String?, modifier: Modifier, placeholder: ImageVector? = null) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val targetPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 480
        var bmp by remember(url, targetPx) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(url, targetPx) {
            if (url != null) bmp = withContext(Dispatchers.IO) { ImageCache.load(url, targetPx)?.asImageBitmap() }
        }
        val alpha by androidx.compose.animation.core.animateFloatAsState(if (bmp != null) 1f else 0f, androidx.compose.animation.core.tween(220), label = "img")
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            if (placeholder != null && alpha < 1f) Icon(
                placeholder, null, Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
        bmp?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }, contentScale = ContentScale.Crop) }
    }
}

internal object ImageCache {
    private val cache = LruCache<String, Bitmap>(60)

    /** أكبر قوة لـ 2 تفضل معاها الصورة >= [targetPx] عرض. */
    internal fun sampleFor(width: Int, targetPx: Int): Int {
        var n = 1
        val want = targetPx.coerceIn(64, 1600)
        while (width / (n * 2) >= want) n *= 2
        return n
    }

    private fun bucket(targetPx: Int): Int = Integer.highestOneBit(targetPx.coerceIn(64, 1600))

    fun load(url: String, targetPx: Int = 480): Bitmap? {
        val key = url + "@" + bucket(targetPx)
        cache.get(key)?.let { return it }
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            val bytes = c.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0) return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, targetPx) })
                ?.also { cache.put(key, it) }
        } catch (_: Exception) {
            null
        }
    }

    /** متوسط لون الغلاف (للخلفية المتدرّجة في المشغّل) من غير مكتبة Palette. */
    fun averageColor(bmp: Bitmap): Int = Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0)
}
