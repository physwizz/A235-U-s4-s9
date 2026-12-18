package com.projectzest.files

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

/**
 * Launcher icons the person can pick in Settings > App icon.
 * Each one is an `<activity-alias>` in AndroidManifest.xml (".Icon" + [alias]) that points at MainActivity and carries its own
 * LAUNCHER filter + icon. Exactly one alias is enabled at a time; [AppIcons.set] flips them with PackageManager.
 */
enum class AppIcon(val key: String, val alias: String, val res: Int, val en: String, val ar: String) {
    CLASSIC("classic", "IconClassic", R.mipmap.ic_launcher, "Classic", "كلاسيك"),
    PAPER("paper", "IconPaper", R.mipmap.ic_launcher_a_paper, "Paper", "ورق"),
    MIDNIGHT("midnight", "IconMidnight", R.mipmap.ic_launcher_a_midnight, "Midnight", "منتصف الليل"),
    SUNSET("sunset", "IconSunset", R.mipmap.ic_launcher_a_sunset, "Sunset", "غروب"),
    FOREST("forest", "IconForest", R.mipmap.ic_launcher_a_forest, "Forest", "غابة"),
    TERMINAL("terminal", "IconTerminal", R.mipmap.ic_launcher_a_terminal, "Terminal", "ترمنال"),
    FOLDER("folder", "IconFolder", R.mipmap.ic_launcher_a_folder, "Folder", "مجلد"),
    MONO("mono", "IconMono", R.mipmap.ic_launcher_a_mono, "Minimal", "بسيط"),
    NEON("neon", "IconNeon", R.mipmap.ic_launcher_a_neon, "Neon", "نيون"),
    OCEAN("ocean", "IconOcean", R.mipmap.ic_launcher_a_ocean, "Ocean", "محيط"),
    ROYAL("royal", "IconRoyal", R.mipmap.ic_launcher_a_royal, "Royal", "ملكي"),
    SKY("sky", "IconSky", R.mipmap.ic_launcher_a_sky, "Sky", "سما"),
    NAVY("navy", "IconNavy", R.mipmap.ic_launcher_a_navy, "Navy", "كحلي"),
    COBALT("cobalt", "IconCobalt", R.mipmap.ic_launcher_a_cobalt, "Cobalt", "كوبالت"),
    DIAMOND("diamond", "IconDiamond", R.mipmap.ic_launcher_a_diamond, "Diamond", "ألماس"),
    STRIPES("stripes", "IconStripes", R.mipmap.ic_launcher_a_stripes, "Stripes", "خطوط"),
    ORBIT("orbit", "IconOrbit", R.mipmap.ic_launcher_a_orbit, "Orbit", "مدار"),
    SHIELD("shield", "IconShield", R.mipmap.ic_launcher_a_shield, "Shield", "درع"),
    BOLT("bolt", "IconBolt", R.mipmap.ic_launcher_a_bolt, "Bolt", "برق"),
    DUSK("dusk", "IconDusk", R.mipmap.ic_launcher_a_dusk, "Dusk", "شفق");

    companion object {
        /** The alias that is enabled in the manifest before anyone picks anything. */
        val DEFAULT = CLASSIC
    }
}

object AppIcons {
    private const val NS = "com.projectzest.files."

    private fun component(ctx: Context, icon: AppIcon) = ComponentName(ctx.packageName, NS + icon.alias)

    /** The alias that is enabled now. Nothing explicitly enabled means the manifest default (Classic). */
    fun current(ctx: Context): AppIcon {
        val pm = ctx.packageManager
        for (i in AppIcon.entries) {
            val state = runCatching { pm.getComponentEnabledSetting(component(ctx, i)) }
                .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return i
        }
        return AppIcon.DEFAULT
    }

    /** Turns [icon] on first, then every other alias off, so the app never has zero launcher entries. */
    fun set(ctx: Context, icon: AppIcon): Boolean = runCatching {
        val pm = ctx.packageManager
        pm.setComponentEnabledSetting(component(ctx, icon), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (other in AppIcon.entries) {
            if (other != icon) {
                pm.setComponentEnabledSetting(component(ctx, other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }.isSuccess
}

internal fun appIconTitle(): String = tr("App icon", "أيقونة التطبيق")

/** The launcher icon drawn the way the launcher will show it (adaptive icons are masked by the system). */
@Composable
private fun IconPreview(icon: AppIcon, size: androidx.compose.ui.unit.Dp) {
    val ctx = LocalContext.current
    val bmp = remember(icon) {
        runCatching { ContextCompat.getDrawable(ctx, icon.res)?.toBitmap(256, 256)?.asImageBitmap() }.getOrNull()
    }
    if (bmp != null) Image(bmp, null, Modifier.size(size))
    else Box(Modifier.size(size).clip(RoundedCornerShape(16.dp)).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(16.dp)))
}

/** Settings > Design group: the current icon, tap to open the picker. */
@Composable
fun AppIconEntryRow(vm: FilesViewModel) {
    val ctx = LocalContext.current
    // read when the row is drawn, so coming back from the picker shows the new choice
    val now = remember(vm.sub) { AppIcons.current(ctx) }
    Row(
        Modifier.fillMaxWidth().clickable { vm.sub = Sub.APPICON }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconPreview(now, 48.dp)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(appIconTitle(), style = MaterialTheme.typography.titleMedium)
            Text(
                tr(now.en, now.ar) + " · " + tr("${AppIcon.entries.size} icons for the home screen", "${AppIcon.entries.size} أيقونات لشاشة الموبايل"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun AppIconScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(AppIcons.current(ctx)) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text(tr("Current: ", "الحالي: ") + tr(now.en, now.ar), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    tr(
                        "Changes the icon on the home screen and in the app drawer. Some launchers need a few seconds, and a few close the app for a moment while they refresh.",
                        "بيغيّر أيقونة التطبيق على الشاشة الرئيسية وفي قايمة التطبيقات. بعض اللانشرات بتاخد كام ثانية، وبعضها بيقفل التطبيق لحظة وهو بيحدّث.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(AppIcon.entries.toList(), key = { it.key }) { ic ->
            val picked = ic == now
            val shape = RoundedCornerShape(14.dp)
            val cs = MaterialTheme.colorScheme
            Column(
                Modifier.fillMaxWidth().clip(shape)
                    .border(BorderStroke(if (picked) 2.dp else 1.dp, if (picked) cs.primary else cs.outlineVariant), shape)
                    .clickable {
                        if (picked) return@clickable
                        if (AppIcons.set(ctx, ic)) {
                            now = ic
                            vm.message = tr("Icon changed to ${ic.en}", "الأيقونة اتغيّرت إلى ${ic.ar}")
                        } else {
                            vm.message = tr("Could not change the icon", "معرفتش أغيّر الأيقونة")
                        }
                    }
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    IconPreview(ic, 72.dp)
                    if (picked) {
                        Box(
                            Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(cs.primary),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = cs.onPrimary) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(ic.en, ic.ar), maxLines = 1, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge, color = if (picked) cs.primary else cs.onSurface,
                )
            }
        }
    }
}
