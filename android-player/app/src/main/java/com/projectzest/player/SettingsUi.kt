package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** كارت قسم في الإعدادات: أيقونة + عنوان + المحتوى. */
@Composable
fun SettingsCard(title: String, icon: ImageVector, header: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().settingsSurface().padding(horizontal = 16.dp, vertical = 12.dp)) {
        // في صفحة القسم العنوان موجود فوق، فمش بنكرره جوه الكارت
        if (header) Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Aurora.Accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Aurora.Accent, modifier = Modifier.size(18.dp))
            }
            Text(title, color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.title, modifier = Modifier.padding(start = 10.dp))
        }
        content()
    }
}

/** اختيار الثيم: 0 = داكن، 1 = AMOLED، 2 = فاتح. كل خيار بطاقة بمعاينة مصغّرة. */
@Composable
fun ThemePicker(mode: Int, onPick: (Int) -> Unit) {
    val items = listOf(
        Triple(0, R.string.theme_dark, Aurora.Bg),
        Triple(1, R.string.theme_amoled, Color.Black),
        Triple(2, R.string.theme_light, Aurora.LightBg),
        Triple(3, R.string.theme_system, Aurora.Bg),
    )
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (id, label, bg) ->
            val sel = mode == id
            val shape = RoundedCornerShape(Aurora.rMd)
            Column(
                Modifier.weight(1f).clip(shape)
                    .border(if (sel) 2.dp else 1.dp, if (sel) Aurora.Accent else AuroraTone.edge, shape)
                    .clickable { onPick(id) }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(10.dp)).then(
                        if (id == 3) Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Aurora.Bg, .5f to Aurora.Bg, .5f to Aurora.LightBg, 1f to Aurora.LightBg))
                        else Modifier.background(bg),
                    ),
                ) {
                    val line = if (id == 2) Color.Black.copy(alpha = .14f) else Color.White.copy(alpha = .16f)
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.fillMaxWidth(.7f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(line))
                        Box(Modifier.fillMaxWidth(.45f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(line))
                    }
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(6.dp).size(10.dp).clip(CircleShape)
                            .background(if (id == 2) Aurora.LightAccent else Aurora.DarkAccent),
                    )
                }
                Text(
                    stringResource(label), color = if (sel) Aurora.Accent else Aurora.Sub, fontSize = ZestSize.caption,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** عنوان + القيمة الحالية على اليمين + وصف اختياري، وتحتهم السلايدر. */
@Composable
fun SliderBlock(title: String, subtitle: String?, valueLabel: String, slider: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Aurora.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(valueLabel, color = Aurora.Accent, fontSize = ZestSize.body, fontWeight = FontWeight.Medium)
        }
        if (subtitle != null) Text(subtitle, color = Aurora.Sub, fontSize = ZestSize.caption)
        slider()
    }
}

@Composable
fun auroraSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = Aurora.Accent,
    activeTrackColor = Aurora.Accent,
    inactiveTrackColor = AuroraTone.fill,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

/** سطر نصيحة: أيقونة + عنوان + شرح. */
@Composable
fun TipRow(icon: ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Icon(icon, null, tint = Aurora.Sub, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = Aurora.Text, fontWeight = FontWeight.SemiBold)
            Text(text, color = Aurora.Sub, fontSize = ZestSize.body, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** صف أداة في الإعدادات (بيفتح شاشة): عنوان + وصف + سهم بيتعكس في RTL. */
@Composable
fun ToolRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Aurora.Text, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Aurora.Sub, fontSize = ZestSize.caption, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Aurora.Sub)
    }
}

/** صفحات الإعدادات: الرئيسية + صفحة لكل قسم. */
/** يوزر تليجرام المطوّر. */
internal const val DEVELOPER_USERNAME = "A_BODA_0"
internal const val DEVELOPER_TELEGRAM = "@$DEVELOPER_USERNAME"

/** يفتح محادثة المطوّر في تليجرام، ولو مش متسطّب يفتح t.me في المتصفح. */
internal fun openDeveloperTelegram(ctx: android.content.Context) {
    fun view(uri: String) = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(view("tg://resolve?domain=$DEVELOPER_USERNAME"))
    } catch (e: Exception) {
        try { ctx.startActivity(view("https://t.me/$DEVELOPER_USERNAME")) } catch (e2: Exception) { /* مفيش متصفح ولا تليجرام */ }
    }
}

internal enum class SettingsPage(val title: Int) {
    HUB(R.string.settings), LOOK(R.string.section_look), PLAYBACK(R.string.section_playback),
    LIBRARY(R.string.section_library), ADVANCED(R.string.section_advanced),
}

/** صف قسم في الرئيسية: أيقونة + عنوان + ملخص القيم الحالية + سهم (بيتعكس في RTL). */
@Composable
internal fun HubRow(title: String, summary: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Aurora.Accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Aurora.Accent, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.section)
            Text(summary, color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Aurora.Accent)
    }
}

@Composable
internal fun HubDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(AuroraTone.edge))
}

/** مفتاح في «وصول سريع»: الصف كله قابل للضغط، وTalkBack بيقراه كمفتاح واحد. */
@Composable
internal fun QuickRow(title: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Aurora.Accent, modifier = Modifier.size(20.dp))
        Text(title, color = Aurora.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            modifier = Modifier.padding(vertical = 8.dp),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Aurora.Accent,
                uncheckedThumbColor = Aurora.Sub, uncheckedTrackColor = AuroraTone.fill, uncheckedBorderColor = AuroraTone.edge,
            ),
        )
    }
}

// ───────── بحث الإعدادات: كل قسم ليه قايمة بنصوصه (العنوان + عناوين وأوصاف الصفوف) ─────────

internal val LOOK_IDS = intArrayOf(
    R.string.section_look, R.string.theme_dark, R.string.theme_amoled, R.string.theme_light, R.string.theme_system,
    R.string.cover_theme_title, R.string.cover_theme_sub, R.string.animated_theme_title, R.string.animated_theme_sub, R.string.locate_pill_title, R.string.locate_pill_sub, R.string.dynamic_color_title, R.string.dynamic_color_sub, R.string.waveform_title, R.string.waveform_sub,
    R.string.visualizer_title, R.string.visualizer_sub, R.string.car_mode_title, R.string.car_mode_sub,
    R.string.album_grid_title, R.string.album_grid_sub,
)
internal val PLAYBACK_IDS = intArrayOf(
    R.string.section_playback, R.string.crossfade_title, R.string.crossfade_sub, R.string.normalize_title, R.string.normalize_sub,
    R.string.headset_autoplay, R.string.headset_autoplay_sub, R.string.mono_title, R.string.mono_sub, R.string.balance_title,
)
internal val LIBRARY_IDS = intArrayOf(
    R.string.section_library, R.string.min_length_title, R.string.all_audio_title, R.string.all_audio_sub,
    R.string.hide_recordings_title, R.string.hide_recordings_sub, R.string.lyrics_folder_title, R.string.lyrics_folder_sub,
    R.string.hidden_folders, R.string.delete_action_title, R.string.delete_action_sub,
)
internal val ADVANCED_IDS = intArrayOf(
    R.string.section_advanced, R.string.duplicates, R.string.duplicates_sub, R.string.section_sleep, R.string.sleep_hint,
    R.string.section_gestures, R.string.gestures_hint, R.string.gesture_hint_reset_title, R.string.gesture_hint_reset_sub,
    R.string.clear_play_data_title, R.string.clear_play_data_sub,
)

/** true لو [q] فاضي أو مطابق لأي نص من [ids] (بحث بيتجاهل التشكيل/الهمزات زي بحث المكتبة). */
@Composable
internal fun settingHit(q: String, vararg ids: Int): Boolean {
    if (q.isBlank()) return true
    val labels = ids.map { stringResource(it) }.toTypedArray()
    return matches(q, *labels)
}

/** صف جوه قسم: بيظهر لو البحث فاضي، أو مطابق لعنوان القسم نفسه (فتظهر كل صفوفه)، أو لنص الصف. */
@Composable
internal fun rowHit(q: String, sectionId: Int, vararg ids: Int): Boolean =
    q.isBlank() || settingHit(q, sectionId) || settingHit(q, *ids)

/** نافذة الـ Dialog مستقلة عن نافذة التطبيق، فلازم نمدّها ورا شريط الحالة والتنقل (وإلا بيطلع شريط أسود). */
@Suppress("DEPRECATION")
@androidx.compose.runtime.Composable
internal fun EdgeToEdgeDialogWindow(lightBars: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return
    androidx.compose.runtime.SideEffect {
        window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.setDimAmount(0f)
        // من غير دول نافذة الـ Dialog بتقف تحت شريط الحالة على بعض الأجهزة
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply { fitInsetsTypes = 0 }
        }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
}

/** سطح كروت الإعدادات: لون ثابت (مش زجاج) عشان التوهّج ورا ما يغيّرش لون كل كارت. */
internal fun Modifier.settingsSurface(): Modifier {
    val s = RoundedCornerShape(Aurora.rLg)
    return if (AuroraMode.light) glass(Aurora.rLg) else clip(s).background(DockSurface).border(1.dp, AuroraTone.edge, s)
}
