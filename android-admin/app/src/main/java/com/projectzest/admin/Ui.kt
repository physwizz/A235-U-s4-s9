@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.projectzest.admin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Shapes
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- theme (same look as the ProjectZesT app)

/** The accent colours of the ProjectZesT app, in the same order. */
val ACCENTS: List<Pair<String, Color>> = listOf(
    "blue" to Color(0xFF5B8CFF), "purple" to Color(0xFF8B5CF6), "green" to Color(0xFF22C55E),
    "gray" to Color(0xFF94A3B8), "red" to Color(0xFFEF4444), "orange" to Color(0xFFF97316), "teal" to Color(0xFF14B8A6),
)

fun accentColor(name: String): Color = ACCENTS.firstOrNull { it.first == name }?.second ?: ACCENTS[0].second

/** True when the chosen theme (or the phone, for "auto") is dark. */
@Composable
fun isAppDark(): Boolean {
    val system = isSystemInDarkTheme()
    return when (Prefs.theme) { "light" -> false; "dark", "amoled" -> true; else -> system }
}

@Composable
fun AdminTheme(content: @Composable () -> Unit) {
    val dark = isAppDark()
    val accent = accentColor(Prefs.accent)
    val ctx = LocalContext.current
    val useDynamic = Prefs.dynamic && android.os.Build.VERSION.SDK_INT >= 31
    val scheme = if (useDynamic) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else if (dark) {
        val am = Prefs.theme == "amoled"
        darkColorScheme(
            primary = accent, onPrimary = Color.White,
            background = if (am) Color.Black else Color(0xFF020617),
            surface = if (am) Color(0xFF050505) else Color(0xFF0B1220),
            surfaceVariant = if (am) Color(0xFF0D0D0D) else Color(0xFF111A2E),
            surfaceContainer = if (am) Color(0xFF0A0A0A) else Color(0xFF0E1627),
            surfaceContainerLow = if (am) Color(0xFF080808) else Color(0xFF0B1220),
            surfaceContainerHigh = if (am) Color(0xFF121212) else Color(0xFF111A2E),
            onBackground = Color(0xFFE2E8F0), onSurface = Color(0xFFE2E8F0), onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF334155), outlineVariant = Color(0xFF1E293B),
            secondaryContainer = Color(0xFF1B2745), onSecondaryContainer = Color(0xFFE2E8F0),
            error = Color(0xFFFF6B6B), onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = accent, onPrimary = Color.White,
            background = Color(0xFFF8FAFC), surface = Color.White, surfaceVariant = Color(0xFFEEF2F7),
            surfaceContainer = Color(0xFFF1F5F9), surfaceContainerLow = Color(0xFFF8FAFC), surfaceContainerHigh = Color(0xFFE9EEF5),
            onBackground = Color(0xFF0F172A), onSurface = Color(0xFF0F172A), onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1), outlineVariant = Color(0xFFE2E8F0),
            secondaryContainer = Color(0xFFE0E7FF), onSecondaryContainer = Color(0xFF0F172A),
            error = Color(0xFFDC2626), onError = Color.White,
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}

// ---- Aurora Glass helpers (identical to the ProjectZesT app)

@Composable
fun glassColor() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)

@Composable
fun glassBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))

/** Soft blue / purple glow behind the page content. */
@Composable
fun AuroraBackground(content: @Composable BoxScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val glowA = primary.copy(alpha = if (dark) 0.34f else 0.20f)
    val glowB = Color(0xFF8B5CF6).copy(alpha = if (dark) 0.22f else 0.12f)
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).drawBehind {
            drawRect(Brush.radialGradient(listOf(glowA, Color.Transparent), center = Offset(size.width * 0.9f, 0f), radius = size.width * 1.0f))
            drawRect(Brush.radialGradient(listOf(glowB, Color.Transparent), center = Offset(0f, size.height * 0.28f), radius = size.width * 0.95f))
        },
        content = content,
    )
}

/** Pill-shaped filter chip: accent tint when selected. */
@Composable
fun ZChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(50)) {
    val primary = MaterialTheme.colorScheme.primary
    FilterChip(
        selected = selected, onClick = onClick, label = label, modifier = modifier, shape = shape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = glassColor(),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = primary.copy(alpha = 0.22f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/** Small accent-tinted label (like the "New" / "Beta" pills in the app). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

val OkColor = Color(0xFF3DDC84)
val WarnColor = Color(0xFFFFC145)
val BadColor = Color(0xFFFF6B6B)

fun stateColor(s: String): Color = when (s) {
    "ok" -> OkColor
    "warn", "warning" -> WarnColor
    "bad", "critical" -> BadColor
    else -> Color(0xFF6C5CB8)
}

// ---------------------------------------------------------------- running actions

class Runner(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
    operator fun invoke(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { sayErr(e) } finally { busy = false }
        }
    }
}

@Composable
fun rememberRunner(): Runner {
    val scope = rememberCoroutineScope()
    return remember { Runner(scope) }
}

@Composable
fun rememberCopier(): (String) -> Unit {
    val cb = LocalClipboardManager.current
    return { text -> cb.setText(AnnotatedString(text)); say(tr("اتنسخ", "Copied")) }
}

// ---------------------------------------------------------------- layout pieces

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
        if (scroll.value > 600) {
            SmallFloatingActionButton(
                onClick = { scope.launch { scroll.animateScrollTo(0) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White,
            ) { Icon(Icons.Filled.KeyboardArrowUp, null) }
        }
    }
}

/** Glass card: translucent fill + hairline border, 24dp corners. */
@Composable
fun Card2(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

/** Section heading placed above a card (like "Appearance" in the app's Settings). */
@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier) {
    SelectionContainer {
        Text(text, modifier = modifier, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Buttons(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

enum class BK { Primary, Tonal, Danger, Outline }

@Composable
fun Btn(text: String, onClick: () -> Unit, kind: BK = BK.Tonal, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val primary = MaterialTheme.colorScheme.primary
    when (kind) {
        BK.Primary -> Button(onClick, modifier, enabled, shape = shape, colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color.White)) { Text(text, fontWeight = FontWeight.SemiBold) }
        BK.Tonal -> FilledTonalButton(
            onClick, modifier, enabled, shape = shape,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = primary.copy(alpha = 0.16f), contentColor = primary),
        ) { Text(text, fontWeight = FontWeight.SemiBold) }
        BK.Danger -> Button(onClick, modifier, enabled, shape = shape, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)) { Text(text, fontWeight = FontWeight.SemiBold) }
        BK.Outline -> OutlinedButton(onClick, modifier, enabled, shape = shape, border = glassBorder()) { Text(text, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    ltr: Boolean = false, password: Boolean = false, multiline: Boolean = false, number: Boolean = false,
    maxLen: Int = 0, enabled: Boolean = true, placeholder: String = "", readOnly: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (maxLen == 0 || it.length <= maxLen) onChange(it) },
        label = { Text(label) },
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        singleLine = !multiline,
        minLines = if (multiline) 4 else 1,
        maxLines = if (multiline) 14 else 1,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when { password -> KeyboardType.Password; number -> KeyboardType.Decimal; ltr -> KeyboardType.Uri; else -> KeyboardType.Text },
        ),
        textStyle = LocalTextStyle.current.copy(textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content),
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = glassColor(), unfocusedContainerColor = glassColor(), disabledContainerColor = glassColor(),
            unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
        ),
    )
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, icon: String? = null, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Text(icon, modifier = Modifier.padding(end = 10.dp))
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, Modifier.weight(1f))
    }
}

@Composable
fun Dropdown(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, label: String? = null, modifier: Modifier = Modifier.fillMaxWidth()) {
    var open by remember { mutableStateOf(false) }
    val cur = options.firstOrNull { it.first == selected }?.second ?: ""
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), border = glassBorder()) {
            Text((if (label != null) "$label: " else "") + cur, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(" ▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, v) ->
                DropdownMenuItem(text = { Text(v) }, onClick = { onSelect(k); open = false })
            }
        }
    }
}

/** A small glass tile: label, big value, note. */
@Composable
fun Tile(label: String, value: String, note: String = "", state: String = "neutral", modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier, shape = RoundedCornerShape(18.dp),
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Muted(label)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = if (state == "neutral") MaterialTheme.colorScheme.primary else stateColor(state))
            if (note.isNotEmpty()) Muted(note)
        }
    }
}

@Composable
fun TileGrid(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(), maxItemsInEachRow = 2,
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** A glass row with a coloured stripe (ok / warn / bad) used for findings, alerts and checks. */
@Composable
fun StateRow(title: String, sub: String = "", state: String = "neutral", trailing: (@Composable () -> Unit)? = null) {
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
    ) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(stateColor(state)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                if (sub.isNotEmpty()) Muted(sub)
            }
            if (trailing != null) Box(Modifier.padding(end = 8.dp)) { trailing() }
        }
    }
}

@Composable
fun Bar(fraction: Float) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
    )
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.height(28.dp).width(28.dp), strokeWidth = 3.dp) }
}

@Composable
fun Empty(text: String) { Muted(text) }

/** Downloads and decodes a picture (for the site background preview). Null while loading or on failure. */
@Composable
fun rememberRemoteBitmap(url: String?): Bitmap? {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        bmp = null
        if (url.isNullOrEmpty()) return@LaunchedEffect
        bmp = withContext(Dispatchers.IO) {
            try {
                val req = okhttp3.Request.Builder().url(url).build()
                Http.client.newCall(req).execute().use { r ->
                    val bytes = r.body?.bytes() ?: return@use null
                    val o = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                }
            } catch (e: Exception) { null }
        }
    }
    return bmp
}

@Composable
fun PreviewBox(bitmap: Bitmap?) {
    Box(
        Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)).background(glassColor()),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Muted("—")
    }
}

// ---------------------------------------------------------------- global message bar and dialogs

@Composable
fun MessageBar() {
    LaunchedEffect(Msg.stamp) {
        val s = Msg.stamp
        delay(7000)
        if (Msg.stamp == s && !Msg.err) Msg.text = ""
    }
    if (Msg.text.isNotEmpty()) {
        val c = if (Msg.err) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                .background(c.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                .clickable { Msg.text = "" }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (Msg.err) "⚠️" else "✅", modifier = Modifier.padding(end = 8.dp))
            Text(Msg.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun DialogHost() {
    val p = Dlg.prompt
    if (p != null) {
        var text by remember(p) { mutableStateOf(p.initial) }
        AlertDialog(
            onDismissRequest = { p.result.complete(null); Dlg.prompt = null },
            title = { Text(p.title) },
            text = { Field(p.hint.ifEmpty { " " }, text, { text = it }, password = p.password, ltr = p.password) },
            confirmButton = { TextButton(onClick = { p.result.complete(text); Dlg.prompt = null }) { Text(tr("تأكيد", "OK")) } },
            dismissButton = { TextButton(onClick = { p.result.complete(null); Dlg.prompt = null }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }
    val c = Dlg.confirm
    if (c != null) {
        AlertDialog(
            onDismissRequest = { c.result.complete(false); Dlg.confirm = null },
            text = { Text(c.text) },
            confirmButton = { TextButton(onClick = { c.result.complete(true); Dlg.confirm = null }) { Text(tr("موافق", "Yes")) } },
            dismissButton = { TextButton(onClick = { c.result.complete(false); Dlg.confirm = null }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }
    val i = Dlg.info
    if (i != null) {
        val copy = rememberCopier()
        AlertDialog(
            onDismissRequest = { Dlg.info = null },
            title = { Text(i.title) },
            text = { SelectionContainer { Text(i.text, fontFamily = FontFamily.Monospace) } },
            confirmButton = { TextButton(onClick = { Dlg.info = null }) { Text(tr("إغلاق", "Close")) } },
            dismissButton = { TextButton(onClick = { copy(i.text) }) { Text(tr("نسخ", "Copy")) } },
        )
    }
}

/**
 * A long list inside a [Page]: the page already scrolls, so a LazyColumn cannot go there. Only the first [step] rows are
 * composed, then a "Show more" button adds the next [step]. Short lists look exactly as before.
 */
@Composable
fun <T> Capped(items: List<T>, step: Int = 40, row: @Composable (T) -> Unit) {
    var n by remember { mutableStateOf(step) }
    items.take(n).forEach { row(it) }
    if (items.size > n) Btn(tr("اعرض المزيد (${items.size - n})", "Show more (${items.size - n})"), { n += step })
}
