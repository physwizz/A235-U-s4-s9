package com.projectzest.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Designs for the Internal / SD card tiles at the top of the list.
 * CLASSIC = the tile the app always had; the others are the 15 mockups shown in the chat.
 * Chosen in Settings > Design > Storage tiles, remembered in the "storageStyle" preference.
 */
enum class StorageStyle(val key: String, val en: String, val ar: String) {
    CLASSIC("classic", "Classic (current)", "الشكل الحالي"),
    RING("ring", "Ring with percentage", "دايرة بنسبة مئوية"),
    MINIMAL("minimal", "Minimal thin line", "خط رفيع من غير كارت"),
    SEGMENTED("segmented", "Segmented blocks", "مربعات متقطعة"),
    LIQUID("liquid", "Liquid fill", "الكارت بيتملي"),
    PILL("pill", "Compact pill", "كبسولة في سطر واحد"),
    SOLID("solid", "Solid colours", "ألوان مليانة"),
    NEON("neon", "Neon glow", "إضاءة نيون"),
    GAUGE("gauge", "Half-circle gauge", "عدّاد نص دايرة"),
    BADGE("badge", "Icon badge", "أيقونة في مربع"),
    BATTERY("battery", "Vertical battery", "عمود رأسي"),
    GRADIENT("gradient", "Gradient", "تدرج لوني"),
    DOTS("dots", "Dots", "نقط"),
    PERCENT("percent", "Big percentage", "رقم كبير"),
    HEADER("header", "Coloured header", "شريط عنوان ملوّن"),
    RULER("ruler", "Ruler marker", "مسطرة بعلامة");

    companion object {
        fun of(k: String): StorageStyle = entries.firstOrNull { it.key == k } ?: CLASSIC
    }
}

private fun pctText(frac: Float) = "${(frac * 100).toInt()}%"

@Composable
private fun SBar(frac: Float, color: Color, track: Color, h: androidx.compose.ui.unit.Dp = 6.dp, brush: Brush? = null) {
    Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(h / 2)).background(track)) {
        val m = Modifier.fillMaxWidth(frac).height(h)
        Box(if (brush != null) m.background(brush) else m.background(color))
    }
}

@Composable
private fun SAmount(v: PanelVol, fg: Color, size: Int = 19, mono: Boolean = false) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontSize = size.sp, fontWeight = FontWeight.Medium, color = fg, fontFamily = if (mono) FontFamily.Monospace else null)) { append(fmtVol(v.used)) }
            withStyle(SpanStyle(fontSize = 12.sp, color = fg.copy(alpha = 0.75f))) { append(" " + tr("of ", "من ") + fmtVol(v.total)) }
        },
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SLabel(text: String, fg: Color) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)

/** One storage tile drawn in a non-classic design. */
@Composable
fun StyledStorageTile(style: StorageStyle, v: PanelVol, active: Boolean, custom: Int, multi: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val accent = if (custom != 0) Color(custom) else cs.primary
    val onAccent = if (custom != 0) onBarColor(accent) else cs.onPrimary
    val frac = (v.used.toFloat() / v.total.toFloat()).coerceIn(0f, 1f)
    val card = cs.surfaceContainerLowest
    val fg = cs.onSurface
    val track = cs.surfaceContainerHighest
    val edge: BorderStroke = if (active) BorderStroke(2.dp, accent) else BorderStroke(1.dp, cs.outlineVariant)
    val pad = Modifier.padding(horizontal = 16.dp, vertical = if (multi) 12.dp else 14.dp)
    val icon = if (v.primary) Icons.Rounded.Storage else Icons.Rounded.SdCard

    @Composable
    fun shell(shape: androidx.compose.ui.graphics.Shape, color: Color, border: BorderStroke?, mod: Modifier = Modifier, content: @Composable () -> Unit) {
        Surface(
            modifier = modifier.then(mod).clip(shape).clickable(onClick = onClick),
            shape = shape, color = color, contentColor = fg, border = border, content = content,
        )
    }

    when (style) {
        StorageStyle.RING -> shell(RoundedCornerShape(22.dp), card, edge) {
            Row(pad, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 5.dp.toPx()
                        val s = Size(size.width - w, size.height - w)
                        drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w))
                        drawArc(accent, -90f, 360f * frac, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Text(pctText(frac), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg)
                }
                Column {
                    SLabel(v.label, fg)
                    SAmount(v, fg)
                }
            }
        }

        StorageStyle.MINIMAL -> Column(
            modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            SLabel(v.label, fg)
            SAmount(v, fg)
            Spacer(Modifier.height(6.dp))
            SBar(frac, accent, track, 3.dp)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(if (active) 3.dp else 2.dp).background(if (active) accent else cs.outlineVariant))
        }

        StorageStyle.SEGMENTED -> shell(RoundedCornerShape(14.dp), card, edge) {
            Column(pad) {
                SLabel(v.label, fg)
                SAmount(v, fg)
                Spacer(Modifier.height(7.dp))
                val on = Math.round(frac * 10f)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (i in 0 until 10) {
                        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(2.dp)).background(if (i < on) accent else track))
                    }
                }
            }
        }

        StorageStyle.LIQUID -> shell(RoundedCornerShape(22.dp), card, edge) {
            Box {
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(accent.copy(alpha = if (active) 0.45f else 0.22f)))
                }
                Column(pad) {
                    SLabel(v.label, fg)
                    SAmount(v, fg, 22)
                }
            }
        }

        StorageStyle.PILL -> {
            val bg = if (active) accent else card
            val ink = if (active) onAccent else fg
            shell(RoundedCornerShape(50), bg, if (active) null else BorderStroke(1.dp, cs.outlineVariant)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(ink.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(14.dp), tint = ink)
                    }
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(v.label) }
                            withStyle(SpanStyle(fontSize = 12.sp, color = ink.copy(alpha = 0.75f))) { append("  " + fmtVol(v.used) + " / " + fmtVol(v.total)) }
                        },
                        color = ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(Modifier.width(30.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(ink.copy(alpha = 0.2f))) {
                        Box(Modifier.fillMaxWidth(frac).height(5.dp).background(ink))
                    }
                }
            }
        }

        StorageStyle.SOLID -> {
            val bg = if (v.primary) (if (custom != 0) accent else cs.primaryContainer) else cs.tertiaryContainer
            val ink = if (v.primary) (if (custom != 0) onAccent else cs.onPrimaryContainer) else cs.onTertiaryContainer
            shell(RoundedCornerShape(26.dp), bg, if (active) BorderStroke(3.dp, ink) else null) {
                Column(pad) {
                    SLabel(v.label, ink)
                    SAmount(v, ink)
                    Spacer(Modifier.height(6.dp))
                    SBar(frac, ink, ink.copy(alpha = 0.25f))
                }
            }
        }

        StorageStyle.NEON -> {
            val shape = RoundedCornerShape(16.dp)
            shell(
                shape, card, if (active) BorderStroke(1.5.dp, accent) else BorderStroke(1.dp, cs.outlineVariant),
                mod = if (active) Modifier.shadow(10.dp, shape, ambientColor = accent, spotColor = accent) else Modifier,
            ) {
                Column(pad) {
                    SLabel(v.label.uppercase(), fg)
                    SAmount(v, fg, mono = true)
                    Spacer(Modifier.height(6.dp))
                    SBar(frac, accent, track, brush = Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), accent)))
                }
            }
        }

        StorageStyle.GAUGE -> shell(RoundedCornerShape(22.dp), card, edge) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(96.dp).height(52.dp), contentAlignment = Alignment.BottomCenter) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 8.dp.toPx()
                        val s = Size(size.width - w, size.width - w)
                        drawArc(track, 180f, 180f, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round))
                        drawArc(accent, 180f, 180f * frac, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Text(pctText(frac), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = fg)
                }
                SLabel(v.label, fg)
                SAmount(v, fg)
            }
        }

        StorageStyle.BADGE -> shell(RoundedCornerShape(22.dp), card, edge) {
            Row(pad, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (active) accent else accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (active) onAccent else accent)
                }
                Column(Modifier.weight(1f)) {
                    SLabel(v.label, fg)
                    SAmount(v, fg)
                    Spacer(Modifier.height(5.dp))
                    SBar(frac, accent, track, 4.dp)
                }
            }
        }

        StorageStyle.BATTERY -> shell(RoundedCornerShape(22.dp), card, edge) {
            Row(pad.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.width(10.dp).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(track), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(frac).background(accent))
                }
                Column {
                    SLabel(v.label, fg)
                    SAmount(v, fg)
                    Text(pctText(frac) + tr(" used", " مستخدم"), style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.7f))
                }
            }
        }

        StorageStyle.GRADIENT -> shell(
            RoundedCornerShape(22.dp), card, edge,
        ) {
            Box(Modifier.background(Brush.linearGradient(listOf(if (active) accent.copy(alpha = 0.55f) else accent.copy(alpha = 0.25f), card)))) {
                Column(pad) {
                    SLabel(v.label, fg)
                    SAmount(v, fg)
                    Spacer(Modifier.height(6.dp))
                    SBar(frac, accent, track)
                }
            }
        }

        StorageStyle.DOTS -> shell(RoundedCornerShape(22.dp), card, edge) {
            Column(pad) {
                SLabel(v.label, fg)
                SAmount(v, fg)
                Spacer(Modifier.height(8.dp))
                val on = Math.round(frac * 12f)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in 0 until 12) Box(Modifier.size(9.dp).clip(CircleShape).background(if (i < on) accent else track))
                }
            }
        }

        StorageStyle.PERCENT -> shell(RoundedCornerShape(22.dp), card, edge) {
            Row(pad, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(pctText(frac), fontSize = 30.sp, fontWeight = FontWeight.Medium, color = accent, maxLines = 1, softWrap = false)
                Column {
                    SLabel(v.label, fg)
                    Text(fmtVol(v.used) + " / " + fmtVol(v.total), fontSize = 13.sp, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        StorageStyle.HEADER -> shell(RoundedCornerShape(18.dp), card, edge) {
            Column {
                Box(Modifier.fillMaxWidth().background(if (active) accent else track).padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(v.label, style = MaterialTheme.typography.labelMedium, color = if (active) onAccent else fg.copy(alpha = 0.75f), fontWeight = if (active) FontWeight.SemiBold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    SAmount(v, fg)
                    Spacer(Modifier.height(6.dp))
                    SBar(frac, accent, track)
                }
            }
        }

        StorageStyle.RULER -> shell(RoundedCornerShape(18.dp), card, edge) {
            Column(pad) {
                SLabel(v.label, fg)
                SAmount(v, fg)
                Spacer(Modifier.height(8.dp))
                val tick = cs.outlineVariant
                Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                    for (i in 0..10) {
                        val x = size.width * i / 10f
                        drawLine(tick, Offset(x, 0f), Offset(x, 6.dp.toPx()), 1.dp.toPx())
                    }
                    val y = size.height - 3.dp.toPx()
                    drawLine(accent, Offset(0f, y), Offset(size.width * frac, y), 3.dp.toPx(), StrokeCap.Round)
                    drawCircle(accent, 5.dp.toPx(), Offset(size.width * frac, y))
                }
            }
        }

        StorageStyle.CLASSIC -> {}
    }
}

/** Settings > Design > Storage tiles: every design drawn with sample volumes. */
@Composable
fun StorageStyleDialog(vm: FilesViewModel, onDismiss: () -> Unit) {
    val gb = 1_073_741_824L
    val internal = PanelVol(tr("Internal storage", "التخزين الداخلي"), "/", "/", true, 109 * gb, 61 * gb)
    val sd = PanelVol(tr("SD card", "كارت الميموري"), "/", "/", false, 15 * gb, 9 * gb)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Storage tiles", "كروت التخزين")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                StorageStyle.entries.forEachIndexed { n, s ->
                    Column(
                        Modifier.fillMaxWidth().selectable(selected = vm.storageStyle == s.key, role = Role.RadioButton) { vm.storageStyle = s.key; vm.saveSettings(); onDismiss() },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = vm.storageStyle == s.key, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text("${n + 1} - " + tr(s.en, s.ar), style = MaterialTheme.typography.bodyLarge)
                        }
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(internal to false, sd to true).forEach { (v, act) ->
                                val m = Modifier.weight(1f)
                                if (s == StorageStyle.CLASSIC) StorageTile(v, act, false, vm.storageColor, true, m, StorageStyle.CLASSIC) {}
                                else StyledStorageTile(s, v, act, vm.storageColor, true, m) {}
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "إغلاق")) } },
    )
}

/** Settings row: shows the current tile design and opens the picker. */
@Composable
fun StorageStyleRow(vm: FilesViewModel) {
    var open by remember { mutableStateOf(false) }
    if (open) StorageStyleDialog(vm) { open = false }
    val s = StorageStyle.of(vm.storageStyle)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("Storage tiles", "كروت التخزين"), style = MaterialTheme.typography.titleMedium)
        Text(tr(s.en, s.ar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
