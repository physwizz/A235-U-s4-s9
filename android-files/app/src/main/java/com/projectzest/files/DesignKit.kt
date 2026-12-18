package com.projectzest.files

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatColorReset
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Small design kit shared by every screen:
 *  - [Semantic]: one danger colour that no theme can change (confirm dialogs, root pills, delete buttons)
 *  - [Accent]: a colour chosen on top of ANY theme (instead of 50 near-identical themes)
 *  - [FileKind] + [kindColor]: the same colour for the same kind of file in every theme
 *  - [EmptyState]: icon + one sentence + a hint, instead of a bare line of grey text
 *  - [DisplayFont]: the serif used for titles; drop a font file into res/font to replace the system serif
 */

// ---------------------------------------------------------------------------------------------- danger

object Semantic {
    // Material 3 baseline error roles: contrast is fine on every surface the themes use
    private val ErrorL = Color(0xFFB3261E)
    private val OnErrorL = Color(0xFFFFFFFF)
    private val ErrorContL = Color(0xFFF9DEDC)
    private val OnErrorContL = Color(0xFF410E0B)
    private val ErrorD = Color(0xFFF2B8B5)
    private val OnErrorD = Color(0xFF601410)
    private val ErrorContD = Color(0xFF8C1D18)
    private val OnErrorContD = Color(0xFFF9DEDC)

    fun danger(dark: Boolean) = if (dark) ErrorD else ErrorL

    fun apply(s: ColorScheme, dark: Boolean): ColorScheme =
        if (dark) s.copy(error = ErrorD, onError = OnErrorD, errorContainer = ErrorContD, onErrorContainer = OnErrorContD)
        else s.copy(error = ErrorL, onError = OnErrorL, errorContainer = ErrorContL, onErrorContainer = OnErrorContL)
}

// ---------------------------------------------------------------------------------------------- accent

class AccentSpec(
    val key: String, val en: String, val ar: String,
    val light: Long, val lightContainer: Long, val lightOnContainer: Long,
    val dark: Long, val darkOnPrimary: Long, val darkContainer: Long, val darkOnContainer: Long,
)

object Accent {
    /** Empty key = the theme's own colours. */
    val all: List<AccentSpec> = listOf(
        AccentSpec("blue", "Blue", "أزرق", 0xFF2156AB, 0xFFD2E1F9, 0xFF0D2245, 0xFF90B2EA, 0xFF08152B, 0xFF1C355E, 0xFFD2E1F9),
        AccentSpec("indigo", "Indigo", "نيلي", 0xFF2821AB, 0xFFD4D2F9, 0xFF100D45, 0xFF9490EA, 0xFF0A082B, 0xFF1F1C5E, 0xFFD4D2F9),
        AccentSpec("violet", "Violet", "بنفسجي", 0xFF6121AB, 0xFFE4D2F9, 0xFF270D45, 0xFFBA90EA, 0xFF18082B, 0xFF3B1C5E, 0xFFE4D2F9),
        AccentSpec("pink", "Pink", "وردي", 0xFFAB2166, 0xFFF9D2E6, 0xFF450D29, 0xFFEA90BD, 0xFF2B081A, 0xFF5E1C3D, 0xFFF9D2E6),
        AccentSpec("red", "Red", "أحمر", 0xFFAB2A21, 0xFFF9D4D2, 0xFF45110D, 0xFFEA9690, 0xFF2B0A08, 0xFF5E201C, 0xFFF9D4D2),
        AccentSpec("orange", "Orange", "برتقالي", 0xFFAB5421, 0xFFF9E0D2, 0xFF45210D, 0xFFEAB190, 0xFF2B1508, 0xFF5E341C, 0xFFF9E0D2),
        AccentSpec("amber", "Amber", "عسلي", 0xFF96691D, 0xFFF9EBD2, 0xFF45300D, 0xFFEAC990, 0xFF2B1E08, 0xFF5E461C, 0xFFF9EBD2),
        AccentSpec("lime", "Olive", "زيتوني", 0xFF5E7C18, 0xFFEDF9D2, 0xFF34450D, 0xFFCFEA90, 0xFF202B08, 0xFF4B5E1C, 0xFFEDF9D2),
        AccentSpec("green", "Green", "أخضر", 0xFF18813F, 0xFFD2F9E0, 0xFF0D4521, 0xFF90EAB1, 0xFF082B15, 0xFF1C5E34, 0xFFD2F9E0),
        AccentSpec("cyan", "Cyan", "سماوي", 0xFF1C7A92, 0xFFD2F1F9, 0xFF0D3945, 0xFF90D8EA, 0xFF08242B, 0xFF1C515E, 0xFFD2F1F9),
        AccentSpec("slate", "Slate", "رمادي", 0xFF546378, 0xFFE0E5EB, 0xFF212830, 0xFFA9B9D1, 0xFF15191E, 0xFF343C46, 0xFFE0E5EB),
    )

    fun of(key: String): AccentSpec? = all.firstOrNull { it.key == key }

    /** Re-colours the primary / secondary slots of any scheme. Surfaces, text and shapes stay the theme's own. */
    fun apply(s: ColorScheme, key: String, dark: Boolean): ColorScheme {
        val a = of(key) ?: return s
        return if (dark) s.copy(
            primary = Color(a.dark), onPrimary = Color(a.darkOnPrimary),
            primaryContainer = Color(a.darkContainer), onPrimaryContainer = Color(a.darkOnContainer),
            secondary = Color(a.dark), onSecondary = Color(a.darkOnPrimary),
            secondaryContainer = Color(a.darkContainer), onSecondaryContainer = Color(a.darkOnContainer),
        ) else s.copy(
            primary = Color(a.light), onPrimary = Color.White,
            primaryContainer = Color(a.lightContainer), onPrimaryContainer = Color(a.lightOnContainer),
            secondary = Color(a.light), onSecondary = Color.White,
            secondaryContainer = Color(a.lightContainer), onSecondaryContainer = Color(a.lightOnContainer),
        )
    }
}

/** One row of colour dots: the first resets to the theme's own colours. */
@Composable
fun AccentRow(vm: FilesViewModel) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    Column {
        Text(tr("Accent colour", "لون التمييز"), style = MaterialTheme.typography.titleSmall)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val none = vm.accent.isEmpty() || Accent.of(vm.accent) == null
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .semantics { role = Role.RadioButton; selected = none; contentDescription = tr("Theme colours", "ألوان الثيم") }
                    .clickable { vm.accent = ""; vm.saveSettings() },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).border(BorderStroke(if (none) 3.dp else 1.dp, if (none) cs.onSurface else cs.outline), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.FormatColorReset, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant) }
            }
            Accent.all.forEach { a ->
                val picked = vm.accent == a.key
                val c = Color(if (dark) a.dark else a.light)
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .semantics { role = Role.RadioButton; selected = picked; contentDescription = tr(a.en, a.ar) }
                        .clickable { vm.accent = a.key; vm.saveSettings() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(c)
                            .then(if (picked) Modifier.border(BorderStroke(3.dp, cs.onSurface), CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (picked) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color(if (dark) a.darkOnPrimary else 0xFFFFFFFF))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- file kinds

enum class FileKind { DIR, IMAGE, VIDEO, AUDIO, DOC, ARCHIVE, APK, CODE, OTHER }

fun kindOf(item: FileItem): FileKind {
    if (item.isDir) return FileKind.DIR
    val n = item.name.lowercase()
    val ext = n.substringAfterLast('.', "")
    return when {
        ext == "apk" || ext == "xapk" || ext == "apks" -> FileKind.APK
        Archive.isZip(n) || Archive.isTar(n) || ext in setOf("rar", "7z", "gz") -> FileKind.ARCHIVE
        ext == "pdf" || ext in setOf("doc", "docx", "odt", "txt", "md", "xls", "xlsx", "ppt", "pptx", "csv", "rtf") -> FileKind.DOC
        Cat.AUDIO.matches(n) -> FileKind.AUDIO
        Cat.VIDEO.matches(n) -> FileKind.VIDEO
        Cat.IMAGES.matches(n) -> FileKind.IMAGE
        ext in setOf("sh", "kt", "java", "js", "py", "xml", "json", "gradle", "rc", "te") -> FileKind.CODE
        else -> FileKind.OTHER
    }
}

/** Fixed colours (checked for 3:1 or better on the themes' surfaces), not taken from the theme, so a PDF looks the same everywhere. */
fun kindColor(k: FileKind, dark: Boolean, fallback: Color): Color = when (k) {
    FileKind.IMAGE -> if (dark) Color(0xFF67D4E8) else Color(0xFF0E7490)
    FileKind.VIDEO -> if (dark) Color(0xFFC3A6FF) else Color(0xFF7B4FC9)
    FileKind.AUDIO -> if (dark) Color(0xFFFF9CC8) else Color(0xFFC2347A)
    FileKind.DOC -> if (dark) Color(0xFF8FB4FF) else Color(0xFF2563EB)
    FileKind.ARCHIVE -> if (dark) Color(0xFFF2C46B) else Color(0xFF9A6A12)
    FileKind.APK -> if (dark) Color(0xFF8BD48F) else Color(0xFF2E7D32)
    FileKind.CODE -> if (dark) Color(0xFFFDA36B) else Color(0xFFC2410C)
    FileKind.DIR, FileKind.OTHER -> fallback
}

// ---------------------------------------------------------------------------------------------- empty states

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String? = null, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(androidx.compose.ui.res.colorResource(R.color.ic_launcher_bg)), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(88.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (hint != null) {
            Spacer(Modifier.height(8.dp))
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(12.dp))
            action()
        }
    }
}

/** Full-screen version for tool screens (same padding rule as [Note]). */
@Composable
fun EmptyScreen(pad: PaddingValues, icon: ImageVector, title: String, hint: String? = null) {
    Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { EmptyState(icon, title, hint) }
}

// ---------------------------------------------------------------------------------------------- display font

/**
 * Titles in the Paper theme use this family. By default it is the system serif.
 * To use a real font, add `res/font/display_serif.ttf` (for example Newsreader or Fraunces, both SIL OFL):
 * it is found by name at start-up, so nothing else changes and the build still works without the file.
 */
object UiFont {
    /** Null until res/font/arabic_ui.ttf is added to the project. */
    @Volatile var family: FontFamily? = null

    fun init(ctx: Context) {
        val id = ctx.resources.getIdentifier("arabic_ui", "font", ctx.packageName)
        if (id != 0) family = runCatching { FontFamily(Font(id, FontWeight.Normal)) }.getOrNull()
    }

    fun apply(t: androidx.compose.material3.Typography): androidx.compose.material3.Typography {
        val f = family ?: return t
        return t.copy(
            titleMedium = t.titleMedium.copy(fontFamily = f), titleSmall = t.titleSmall.copy(fontFamily = f),
            bodyLarge = t.bodyLarge.copy(fontFamily = f), bodyMedium = t.bodyMedium.copy(fontFamily = f),
            bodySmall = t.bodySmall.copy(fontFamily = f), labelLarge = t.labelLarge.copy(fontFamily = f),
            labelMedium = t.labelMedium.copy(fontFamily = f), labelSmall = t.labelSmall.copy(fontFamily = f),
        )
    }
}

object DisplayFont {
    @Volatile var family: FontFamily = FontFamily.Serif

    fun init(ctx: Context) {
        val id = ctx.resources.getIdentifier("display_serif", "font", ctx.packageName)
        if (id != 0) family = runCatching { FontFamily(Font(id, FontWeight.Normal), Font(id, FontWeight.Bold)) }.getOrDefault(FontFamily.Serif)
    }
}
