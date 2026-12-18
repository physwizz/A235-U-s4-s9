package com.projectzest.files

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The design options the user can switch between in Settings > Design.
 * A = clean, B = terminal, C = paper (default), D = bento, E = pastel, F = brutal, G = forest, H = ocean, I = sunset, J = mono, K = neon, L = rose, M = amoled, N = retro, O = midnight, P = mocha, Q = lime, R = slate, S = candy, T = volcano, U = galaxy, V..AJ = cherry, plum, jade, royal, ice, coral, olive, steel, chalk, hacker, citrus, arctic, denim, wine, mint (see the enum), AK..AX = sand, lilac, lagoon, indigo, orchid, honey, crimson, graphite, cloud, moss, sakura, cobalt, dune, aurora, AY..BF = obsidian, void, ember, abyss, noir, ink, carbon, eclipse (all dark-only).
 * Terminal, Bento, Forest, Neon, Amoled, Midnight, Volcano, Galaxy, Chalk, Hacker, Arctic, Wine, Crimson, Graphite, Moss, Cobalt, Aurora and the AY..BF set are dark-only looks; Brutal, Retro, Royal, Ice, Cloud, Sakura and Dune are light-only, so they ignore the theme choice.
 */
enum class ZileStyle(
    val key: String, val en: String, val ar: String, val darkOnly: Boolean, val roundedCards: Boolean,
    val lightOnly: Boolean = false,
) {
    CLEAN("clean", "A · Clean", "A · نضيف", false, false),
    TERMINAL("terminal", "B · Terminal", "B · تيرمنال", true, false),
    PAPER("paper", "C · Paper", "C · ورقي", false, true),
    BENTO("bento", "D · Bento", "D · بلاطات", true, true),
    PASTEL("pastel", "E · Pastel", "E · باستيل", false, true),
    BRUTAL("brutal", "F · Brutal", "F · حاد", false, false, lightOnly = true),
    FOREST("forest", "G · Forest", "G · غابة", true, true),
    OCEAN("ocean", "H · Ocean", "H · محيط", false, true),
    SUNSET("sunset", "I · Sunset", "I · غروب", false, true),
    MONO("mono", "J · Mono", "J · أبيض وأسود", false, false),
    NEON("neon", "K · Neon", "K · نيون", true, false),
    ROSE("rose", "L · Rose", "L · وردي", false, true),
    AMOLED("amoled", "M · Amoled", "M · أسود كامل", true, false),
    RETRO("retro", "N · Retro", "N · ريترو", false, false, lightOnly = true),
    MIDNIGHT("midnight", "O · Midnight", "O · منتصف الليل", true, true),
    MOCHA("mocha", "P · Mocha", "P · موكا", false, true),
    LIME("lime", "Q · Lime", "Q · ليموني", false, true),
    SLATE("slate", "R · Slate", "R · رمادي أزرق", false, false),
    CANDY("candy", "S · Candy", "S · حلوى", false, true),
    VOLCANO("volcano", "T · Volcano", "T · بركان", true, false),
    GALAXY("galaxy", "U · Galaxy", "U · مجرة", true, true),
    CHERRY("cherry", "V · Cherry", "V · كرز", false, true),
    PLUM("plum", "W · Plum", "W · برقوق", false, true),
    JADE("jade", "X · Jade", "X · يشم", false, false),
    ROYAL("royal", "Y · Royal", "Y · ملكي", false, false, lightOnly = true),
    ICE("ice", "Z · Ice", "Z · جليد", false, true, lightOnly = true),
    CORAL("coral", "AA · Coral", "AA · مرجان", false, true),
    OLIVE("olive", "AB · Olive", "AB · زيتوني", false, false),
    STEEL("steel", "AC · Steel", "AC · فولاذ", false, false),
    CHALK("chalk", "AD · Chalk", "AD · سبورة", true, true),
    HACKER("hacker", "AE · Hacker", "AE · هاكر", true, false),
    CITRUS("citrus", "AF · Citrus", "AF · حمضيات", false, true),
    ARCTIC("arctic", "AG · Arctic", "AG · قطبي", true, true),
    DENIM("denim", "AH · Denim", "AH · جينز", false, false),
    WINE("wine", "AI · Wine", "AI · نبيذ", true, true),
    MINT("mint", "AJ · Mint", "AJ · نعناع", false, true),
    SAND("sand", "AK · Sand", "AK · رمل", false, true),
    LILAC("lilac", "AL · Lilac", "AL · ليلكي", false, true),
    LAGOON("lagoon", "AM · Lagoon", "AM · بحيرة", false, true),
    INDIGO("indigo", "AN · Indigo", "AN · نيلي", false, false),
    ORCHID("orchid", "AO · Orchid", "AO · أوركيد", false, true),
    HONEY("honey", "AP · Honey", "AP · عسل", false, true),
    CRIMSON("crimson", "AQ · Crimson", "AQ · قرمزي", true, false),
    GRAPHITE("graphite", "AR · Graphite", "AR · جرافيت", true, false),
    CLOUD("cloud", "AS · Cloud", "AS · سحاب", false, true, lightOnly = true),
    MOSS("moss", "AT · Moss", "AT · طحلب", true, true),
    SAKURA("sakura", "AU · Sakura", "AU · ساكورا", false, true, lightOnly = true),
    COBALT("cobalt", "AV · Cobalt", "AV · كوبالت", true, false),
    DUNE("dune", "AW · Dune", "AW · كثيب", false, false, lightOnly = true),
    AURORA("aurora", "AX · Aurora", "AX · شفق", true, true),
    OBSIDIAN("obsidian", "AY · Obsidian", "AY · سبج", true, true),
    VOID("void", "AZ · Void", "AZ · فراغ", true, false),
    EMBER("ember", "BA · Ember", "BA · جمر", true, false),
    ABYSS("abyss", "BB · Abyss", "BB · أعماق", true, true),
    NOIR("noir", "BC · Noir", "BC · نوار", true, false),
    INK("ink", "BD · Ink", "BD · حبر", true, true),
    CARBON("carbon", "BE · Carbon", "BE · كربون", true, false),
    ECLIPSE("eclipse", "BF · Eclipse", "BF · كسوف", true, true);

    companion object {
        // looked up for every file row, so a map instead of scanning all designs each time (first entry wins, as before)
        private val byKey: Map<String, ZileStyle> by lazy { HashMap<String, ZileStyle>().also { m -> for (e in entries) m.putIfAbsent(e.key, e) } }
        fun of(key: String): ZileStyle = byKey[key] ?: PAPER
    }
}

class StyleTheme(val scheme: ColorScheme, val shapes: Shapes, val typography: Typography)

private val CleanLight = lightColorScheme(
    primary = Color(0xFF2563EB), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF17409E),
    secondaryContainer = Color(0xFFDCE7FF), onSecondaryContainer = Color(0xFF17409E),
    tertiaryContainer = Color(0xFFFDECEA),
    error = Color(0xFFB42318), errorContainer = Color(0xFFFDECEA),
    background = Color(0xFFFAFBFE), surface = Color(0xFFFAFBFE), onSurface = Color(0xFF171B26),
    surfaceVariant = Color(0xFFEEF1F8), onSurfaceVariant = Color(0xFF5B6475),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF3F5FB),
    surfaceContainer = Color(0xFFEEF1F8), surfaceContainerHigh = Color(0xFFE8ECF5), surfaceContainerHighest = Color(0xFFE1E6F1),
    outline = Color(0xFF8790A3), outlineVariant = Color(0xFFDDE2EE),
)

private val CleanDark = darkColorScheme(
    primary = Color(0xFF60A5FA), background = Color(0xFF0F172A), surface = Color(0xFF0F172A),
)

private val TerminalDark = darkColorScheme(
    primary = Color(0xFF4ADE80), onPrimary = Color(0xFF06210F),
    primaryContainer = Color(0xFF16241C), onPrimaryContainer = Color(0xFF86EFAC),
    secondary = Color(0xFF4ADE80), onSecondary = Color(0xFF06210F),
    secondaryContainer = Color(0xFF10261A), onSecondaryContainer = Color(0xFF86EFAC),
    tertiary = Color(0xFFFBBF24), tertiaryContainer = Color(0xFF3A1517),
    error = Color(0xFFF87171), onError = Color(0xFF3A0A0A), errorContainer = Color(0xFF3A1517), onErrorContainer = Color(0xFFFCA5A5),
    background = Color(0xFF0B0F14), onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF0B0F14), onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF121820), onSurfaceVariant = Color(0xFF8B98A8),
    surfaceContainerLowest = Color(0xFF0B0F14), surfaceContainerLow = Color(0xFF0F161D),
    surfaceContainer = Color(0xFF121A23), surfaceContainerHigh = Color(0xFF16202B), surfaceContainerHighest = Color(0xFF1B2733),
    outline = Color(0xFF4A5868), outlineVariant = Color(0xFF1F2833),
)

private val BentoDark = darkColorScheme(
    primary = Color(0xFF8B8CFF), onPrimary = Color(0xFF0E0F26),
    primaryContainer = Color(0xFF262A44), onPrimaryContainer = Color(0xFFC4C3FF),
    secondary = Color(0xFFFFB84D), onSecondary = Color(0xFF2A1B00),
    secondaryContainer = Color(0xFF2F3458), onSecondaryContainer = Color(0xFFE8E9F8),
    tertiary = Color(0xFFFFB4A8), tertiaryContainer = Color(0xFF3A1B1B),
    error = Color(0xFFFFB4A8), onError = Color(0xFF3A0A0A), errorContainer = Color(0xFF3A1B1B), onErrorContainer = Color(0xFFFFB4A8),
    background = Color(0xFF11131F), onBackground = Color(0xFFECEEFB),
    surface = Color(0xFF11131F), onSurface = Color(0xFFECEEFB),
    surfaceVariant = Color(0xFF1A1D2E), onSurfaceVariant = Color(0xFF9FA3BF),
    surfaceContainerLowest = Color(0xFF1A1D2E), surfaceContainerLow = Color(0xFF1A1D2E),
    surfaceContainer = Color(0xFF232744), surfaceContainerHigh = Color(0xFF262A44), surfaceContainerHighest = Color(0xFF2F3458),
    outline = Color(0xFF4F5578), outlineVariant = Color(0xFF2F3458),
)

private val PastelLight = lightColorScheme(
    primary = Color(0xFF5B4BDB), onPrimary = Color.White,
    primaryContainer = Color(0xFFE4D9FF), onPrimaryContainer = Color(0xFF3F31B5),
    secondary = Color(0xFF5B4BDB), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4D9FF), onSecondaryContainer = Color(0xFF3F31B5),
    tertiary = Color(0xFFB45309), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFD9E2), onTertiaryContainer = Color(0xFF7A1633),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFFD9E2), onErrorContainer = Color(0xFF7A1633),
    background = Color(0xFFF7F5FF), onBackground = Color(0xFF1E1B2E),
    surface = Color(0xFFF7F5FF), onSurface = Color(0xFF1E1B2E),
    surfaceVariant = Color(0xFFE9E5FA), onSurfaceVariant = Color(0xFF5A5578),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEEEAFB), surfaceContainerHigh = Color(0xFFE9E5FA), surfaceContainerHighest = Color(0xFFE4E0F5),
    outline = Color(0xFF8A84AD), outlineVariant = Color(0xFFE3DEF7),
)

private val PastelDark = darkColorScheme(
    primary = Color(0xFFC6BDFF), onPrimary = Color(0xFF241A7A),
    primaryContainer = Color(0xFF3F31B5), onPrimaryContainer = Color(0xFFE4D9FF),
    secondary = Color(0xFFC6BDFF), secondaryContainer = Color(0xFF3F31B5), onSecondaryContainer = Color(0xFFE4D9FF),
    tertiary = Color(0xFFFFB5C8), tertiaryContainer = Color(0xFF7A1633), onTertiaryContainer = Color(0xFFFFD9E2),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF7A1633), onErrorContainer = Color(0xFFFFD9E2),
    background = Color(0xFF16132A), onBackground = Color(0xFFEAE6FF),
    surface = Color(0xFF16132A), onSurface = Color(0xFFEAE6FF),
    surfaceVariant = Color(0xFF28234A), onSurfaceVariant = Color(0xFFC3BEE0),
    surfaceContainerLowest = Color(0xFF1D1A36), surfaceContainerLow = Color(0xFF1D1A36),
    surfaceContainer = Color(0xFF241F42), surfaceContainerHigh = Color(0xFF28234A), surfaceContainerHighest = Color(0xFF322C5A),
    outline = Color(0xFF8A84AD), outlineVariant = Color(0xFF3A3466),
)

/** Brutal: white, thick black lines, flat yellow / red / blue / green accents. Light only. */
private val BrutalLight = lightColorScheme(
    primary = Color(0xFF3A5BFF), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE14D), onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF111111), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE14D), onSecondaryContainer = Color(0xFF111111),
    tertiary = Color(0xFFFF4D3D), onTertiary = Color(0xFF111111), tertiaryContainer = Color(0xFFFF9B8F), onTertiaryContainer = Color(0xFF111111),
    error = Color(0xFFFF4D3D), onError = Color(0xFF111111), errorContainer = Color(0xFFFF9B8F), onErrorContainer = Color(0xFF111111),
    background = Color.White, onBackground = Color(0xFF111111),
    surface = Color.White, onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFE0E6FF), onSurfaceVariant = Color(0xFF3A3A3A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFE0E6FF), surfaceContainerHigh = Color(0xFFFFE14D), surfaceContainerHighest = Color(0xFF7CF29A),
    outline = Color(0xFF111111), outlineVariant = Color(0xFF111111),
)

/** Forest: deep green-black with mint accent, sand and coral as secondary colours. Dark only. */
private val ForestDark = darkColorScheme(
    primary = Color(0xFF7BE0A4), onPrimary = Color(0xFF07271A),
    primaryContainer = Color(0xFF18382B), onPrimaryContainer = Color(0xFFA8F0C6),
    secondary = Color(0xFFE9D8A6), onSecondary = Color(0xFF2B2A18),
    secondaryContainer = Color(0xFF24443A), onSecondaryContainer = Color(0xFFC9E5D4),
    tertiary = Color(0xFFFF9E8A), onTertiary = Color(0xFF3A1E1A), tertiaryContainer = Color(0xFF3A1E1A), onTertiaryContainer = Color(0xFFFFB8A8),
    error = Color(0xFFFF9E8A), onError = Color(0xFF3A1E1A), errorContainer = Color(0xFF3A1E1A), onErrorContainer = Color(0xFFFFB8A8),
    background = Color(0xFF0D1914), onBackground = Color(0xFFE8F3EC),
    surface = Color(0xFF0D1914), onSurface = Color(0xFFE8F3EC),
    surfaceVariant = Color(0xFF152720), onSurfaceVariant = Color(0xFF93AA9F),
    surfaceContainerLowest = Color(0xFF152720), surfaceContainerLow = Color(0xFF152720),
    surfaceContainer = Color(0xFF18382B), surfaceContainerHigh = Color(0xFF1C332A), surfaceContainerHighest = Color(0xFF24443A),
    outline = Color(0xFF6F8A7D), outlineVariant = Color(0xFF1C332A),
)

/** Short builders for the colour schemes of designs H..N (same slots as the hand-written ones above). */
private fun softLight(
    primary: Long, container: Long, onContainer: Long, accent: Long, accentContainer: Long,
    bg: Long, ink: Long, variant: Long, muted: Long, card: Long, high: Long, highest: Long, outline: Long, line: Long,
) = lightColorScheme(
    primary = Color(primary), onPrimary = Color.White, primaryContainer = Color(container), onPrimaryContainer = Color(onContainer),
    secondary = Color(primary), onSecondary = Color.White, secondaryContainer = Color(container), onSecondaryContainer = Color(onContainer),
    tertiary = Color(accent), onTertiary = Color.White, tertiaryContainer = Color(accentContainer), onTertiaryContainer = Color(ink),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(accentContainer), onErrorContainer = Color(ink),
    background = Color(bg), onBackground = Color(ink), surface = Color(bg), onSurface = Color(ink),
    surfaceVariant = Color(variant), onSurfaceVariant = Color(muted),
    surfaceContainerLowest = Color(card), surfaceContainerLow = Color(card), surfaceContainer = Color(variant),
    surfaceContainerHigh = Color(high), surfaceContainerHighest = Color(highest),
    outline = Color(outline), outlineVariant = Color(line),
)

private fun softDark(
    primary: Long, onPrimary: Long, container: Long, onContainer: Long, accent: Long, accentContainer: Long,
    bg: Long, ink: Long, variant: Long, muted: Long, low: Long, mid: Long, high: Long, highest: Long, outline: Long, line: Long,
) = darkColorScheme(
    primary = Color(primary), onPrimary = Color(onPrimary), primaryContainer = Color(container), onPrimaryContainer = Color(onContainer),
    secondary = Color(primary), onSecondary = Color(onPrimary), secondaryContainer = Color(container), onSecondaryContainer = Color(onContainer),
    tertiary = Color(accent), onTertiary = Color(bg), tertiaryContainer = Color(accentContainer), onTertiaryContainer = Color(accent),
    error = Color(0xFFFF8A80), onError = Color(0xFF3A0A0A), errorContainer = Color(accentContainer), onErrorContainer = Color(accent),
    background = Color(bg), onBackground = Color(ink), surface = Color(bg), onSurface = Color(ink),
    surfaceVariant = Color(variant), onSurfaceVariant = Color(muted),
    surfaceContainerLowest = Color(low), surfaceContainerLow = Color(low), surfaceContainer = Color(mid),
    surfaceContainerHigh = Color(high), surfaceContainerHighest = Color(highest),
    outline = Color(outline), outlineVariant = Color(line),
)

// H · Ocean: cool blue and teal on pale sky
private val OceanLight = softLight(0xFF0369A1, 0xFFD6EEFA, 0xFF024A6E, 0xFF0D9488, 0xFFD1F5EF,
    0xFFF2F9FD, 0xFF0B2533, 0xFFE3F1F9, 0xFF4B6A7C, 0xFFFFFFFF, 0xFFDCEBF4, 0xFFD2E3EE, 0xFF7F9DAE, 0xFFCFE2EE)
private val OceanDark = softDark(0xFF5CC3F0, 0xFF00263A, 0xFF0B4767, 0xFFCDEBFA, 0xFF5EEAD4, 0xFF0F3D3A,
    0xFF0A1A24, 0xFFE4F2FA, 0xFF14293A, 0xFF9DB7C8, 0xFF0E2230, 0xFF132C3D, 0xFF173449, 0xFF1D4058, 0xFF5B7C90, 0xFF1D3A4E)

// I · Sunset: warm orange and coral on peach
private val SunsetLight = softLight(0xFFE2571E, 0xFFFFE0D0, 0xFF7A2A08, 0xFFC2255C, 0xFFFFD9E4,
    0xFFFFF7F1, 0xFF33190F, 0xFFFDEBDF, 0xFF7A5545, 0xFFFFFFFF, 0xFFFBE2D2, 0xFFF7D8C4, 0xFFB38C79, 0xFFF3D9C9)
private val SunsetDark = softDark(0xFFFF9A62, 0xFF3D1500, 0xFF6A2B0E, 0xFFFFDCC8, 0xFFFF7EA8, 0xFF5A1A33,
    0xFF1E1210, 0xFFFBEAE2, 0xFF2D1B16, 0xFFC9A99C, 0xFF251612, 0xFF2D1B16, 0xFF36211B, 0xFF42291F, 0xFF8F6E61, 0xFF45291F)

// J · Mono: black and white, one grey, nothing else
private val MonoLight = softLight(0xFF111111, 0xFFE8E8E8, 0xFF111111, 0xFF555555, 0xFFEFEFEF,
    0xFFFFFFFF, 0xFF111111, 0xFFF3F3F3, 0xFF666666, 0xFFFFFFFF, 0xFFEBEBEB, 0xFFE2E2E2, 0xFF8A8A8A, 0xFFE0E0E0)
private val MonoDark = softDark(0xFFFFFFFF, 0xFF111111, 0xFF2A2A2A, 0xFFF2F2F2, 0xFFBBBBBB, 0xFF2A2A2A,
    0xFF0E0E0E, 0xFFF2F2F2, 0xFF1A1A1A, 0xFF9A9A9A, 0xFF141414, 0xFF1A1A1A, 0xFF222222, 0xFF2C2C2C, 0xFF6A6A6A, 0xFF2A2A2A)

// K · Neon: near-black with magenta and cyan. Dark only.
private val NeonDark = softDark(0xFFFF2BD6, 0xFF2A0023, 0xFF3A0F45, 0xFFFFB3F0, 0xFF22E5FF, 0xFF06323A,
    0xFF0A0614, 0xFFF1E9FF, 0xFF140C26, 0xFFA796C8, 0xFF0F0820, 0xFF170D2E, 0xFF1D1138, 0xFF261747, 0xFF6A58A0, 0xFF2B1B52)

// L · Rose: soft pink with berry accent
private val RoseLight = softLight(0xFFBE185D, 0xFFFFDDEA, 0xFF7A0F3A, 0xFF9A3412, 0xFFFFE4D6,
    0xFFFFF5F8, 0xFF33121F, 0xFFFCE7EF, 0xFF7C5265, 0xFFFFFFFF, 0xFFF9DCE7, 0xFFF4D0DF, 0xFFB98A9D, 0xFFF3D5E0)
private val RoseDark = softDark(0xFFFF8FBC, 0xFF4A0A25, 0xFF7A1E48, 0xFFFFDDEA, 0xFFFFB38A, 0xFF5A2A14,
    0xFF1E0F16, 0xFFFCE9F0, 0xFF2E1722, 0xFFCBA3B4, 0xFF26121B, 0xFF2E1722, 0xFF371C29, 0xFF442534, 0xFF92697B, 0xFF462633)

// M · Amoled: true black (saves battery on OLED) with amber. Dark only.
private val AmoledDark = softDark(0xFFFFB300, 0xFF2A1C00, 0xFF3A2A00, 0xFFFFE08A, 0xFFFF7043, 0xFF3A1A10,
    0xFF000000, 0xFFEDEDED, 0xFF111111, 0xFF9A9A9A, 0xFF080808, 0xFF101010, 0xFF171717, 0xFF1F1F1F, 0xFF5A5A5A, 0xFF1F1F1F)

// N · Retro: beige and grey, navy title colour, square corners. Light only.
private val RetroLight = softLight(0xFF1E3A8A, 0xFFD6DCEF, 0xFF0F1F4D, 0xFF8A3B12, 0xFFF1DCCB,
    0xFFE6E2D6, 0xFF1A1A1A, 0xFFD9D4C5, 0xFF5A564B, 0xFFF4F1E8, 0xFFCFCABA, 0xFFC4BFAE, 0xFF7B7768, 0xFF9C9786)

// O · Midnight: deep navy with gold. Dark only.
private val MidnightDark = softDark(0xFFF5C451, 0xFF2E2200, 0xFF3A3358, 0xFFFFE9B0, 0xFF8EB4FF, 0xFF1D2D5A,
    0xFF0B1226, 0xFFE9EDFA, 0xFF141C38, 0xFF9AA5C8, 0xFF0F1730, 0xFF152040, 0xFF1A2650, 0xFF22305F, 0xFF5A6896, 0xFF222E58)

// P · Mocha: coffee brown and cream
private val MochaLight = softLight(0xFF6F4E37, 0xFFEBDCCF, 0xFF3F2A1B, 0xFF9A6B1F, 0xFFF6E7C8,
    0xFFF8F2EB, 0xFF2A1E16, 0xFFEFE4D8, 0xFF76665A, 0xFFFFFCF8, 0xFFE8DACB, 0xFFE0D0BF, 0xFF9C8A7A, 0xFFE3D6C8)
private val MochaDark = softDark(0xFFD7A982, 0xFF3A2312, 0xFF5A3F2B, 0xFFF2DFCE, 0xFFE8C36A, 0xFF4A3A14,
    0xFF1A1411, 0xFFF0E6DC, 0xFF2A211B, 0xFFBBA899, 0xFF211A15, 0xFF2A211B, 0xFF322821, 0xFF3C3028, 0xFF85715F, 0xFF3E322A)

// Q · Lime: fresh yellow-green with charcoal text
private val LimeLight = softLight(0xFF4D7C0F, 0xFFE3F5B8, 0xFF2B4506, 0xFF0F766E, 0xFFD4F3EE,
    0xFFF9FCEF, 0xFF18200A, 0xFFEDF5D6, 0xFF5B6B3E, 0xFFFFFFFF, 0xFFE4EEC9, 0xFFDBE7BC, 0xFF8FA06A, 0xFFDDE8C3)
private val LimeDark = softDark(0xFFBEF264, 0xFF1C2A00, 0xFF35520F, 0xFFE3F7B0, 0xFF5EEAD4, 0xFF0F3D3A,
    0xFF12170A, 0xFFEEF5DD, 0xFF1D2512, 0xFFA7B58A, 0xFF171E0E, 0xFF1D2512, 0xFF252F18, 0xFF2F3B1F, 0xFF6F7F52, 0xFF2E3A1E)

// R · Slate: calm blue-grey, business-like
private val SlateLight = softLight(0xFF334155, 0xFFE2E8F0, 0xFF1E293B, 0xFF2563EB, 0xFFDBE7FF,
    0xFFF8FAFC, 0xFF0F172A, 0xFFF1F5F9, 0xFF64748B, 0xFFFFFFFF, 0xFFE8EDF3, 0xFFDDE4EC, 0xFF94A3B8, 0xFFE2E8F0)
private val SlateDark = softDark(0xFFCBD5E1, 0xFF0F172A, 0xFF334155, 0xFFE2E8F0, 0xFF7AA2FF, 0xFF1E2F5C,
    0xFF0F172A, 0xFFE2E8F0, 0xFF1E293B, 0xFF94A3B8, 0xFF131C2F, 0xFF1A2438, 0xFF222D43, 0xFF2B374F, 0xFF64748B, 0xFF293548)

// S · Candy: playful pink, mint and lemon
private val CandyLight = softLight(0xFFEC4899, 0xFFFFD6EB, 0xFF831843, 0xFF06B6A4, 0xFFC9F7F0,
    0xFFFFF8FC, 0xFF2B1226, 0xFFFFE9F5, 0xFF8A5A7C, 0xFFFFFFFF, 0xFFFFDFF0, 0xFFFFD2EA, 0xFFC48DB0, 0xFFFFD9EC)
private val CandyDark = softDark(0xFFFF8AC4, 0xFF4A0A2E, 0xFF7A1F52, 0xFFFFD6EB, 0xFF5EEAD4, 0xFF0F3D3A,
    0xFF1F1020, 0xFFFDE9F6, 0xFF2E1830, 0xFFD0A3C4, 0xFF281328, 0xFF2E1830, 0xFF381E3A, 0xFF462749, 0xFF956C8A, 0xFF4A2850)

// T · Volcano: black with lava red and orange. Dark only.
private val VolcanoDark = softDark(0xFFFF4B2B, 0xFF2A0600, 0xFF4A1408, 0xFFFFC9BD, 0xFFFFB020, 0xFF3A2606,
    0xFF0C0807, 0xFFF3E7E3, 0xFF1A1110, 0xFFB09A94, 0xFF120C0B, 0xFF1A1110, 0xFF221615, 0xFF2C1C1A, 0xFF6E5550, 0xFF2E1D1A)

// U · Galaxy: deep violet with lilac and star-yellow. Dark only.
private val GalaxyDark = softDark(0xFFB794FF, 0xFF1F0A4A, 0xFF3B2478, 0xFFE6DAFF, 0xFFFFD76A, 0xFF4A3A0A,
    0xFF100A24, 0xFFEEE8FF, 0xFF1C1338, 0xFFA99BCF, 0xFF150E2C, 0xFF1C1338, 0xFF251A47, 0xFF30225A, 0xFF6A5AA0, 0xFF2E2258)

// V · Cherry
private val CherryLight = softLight(0xFFA1172E, 0xFFF9D2D9, 0xFF500B17, 0xFFA05622, 0xFFF9E5D7,
    0xFFFCF3F4, 0xFF260D11, 0xFFF7E8EB, 0xFF75575C, 0xFFFFFFFF, 0xFFEEDDE0, 0xFFE8CFD3, 0xFFA58D91, 0xFFEBD6D9)
private val CherryDark = softDark(0xFFF3687F, 0xFF2F040B, 0xFF63212C, 0xFFF9D2D9, 0xFFF4A871, 0xFF452A17,
    0xFF190D0F, 0xFFF3E8EA, 0xFF281518, 0xFFB59BA0, 0xFF1E1012, 0xFF261517, 0xFF301A1E, 0xFF3C2025, 0xFF81656A, 0xFF412328)

// W · Plum
private val PlumLight = softLight(0xFF8A17A1, 0xFFF2D2F9, 0xFF450B50, 0xFFA02261, 0xFFF9D7E8,
    0xFFFAF3FC, 0xFF220D26, 0xFFF5E8F7, 0xFF705775, 0xFFFFFFFF, 0xFFEBDDEE, 0xFFE4CFE8, 0xFFA18DA5, 0xFFE8D6EB)
private val PlumDark = softDark(0xFFDC68F3, 0xFF28042F, 0xFF582163, 0xFFF2D2F9, 0xFFF471B3, 0xFF45172E,
    0xFF170D19, 0xFFF1E8F3, 0xFF251528, 0xFFB19BB5, 0xFF1C101E, 0xFF231526, 0xFF2C1A30, 0xFF37203C, 0xFF7C6581, 0xFF3C2341)

// X · Jade
private val JadeLight = softLight(0xFF17A173, 0xFFD2F9EC, 0xFF0B5039, 0xFFA08022, 0xFFF9F1D7,
    0xFFF3FCF9, 0xFF0D261E, 0xFFE8F7F2, 0xFF57756B, 0xFFFFFFFF, 0xFFDDEEE8, 0xFFCFE8DF, 0xFF8DA59D, 0xFFD6EBE4)
private val JadeDark = softDark(0xFF68F3C5, 0xFF042F21, 0xFF21634D, 0xFFD2F9EC, 0xFFF4D371, 0xFF453917,
    0xFF0D1915, 0xFFE8F3EF, 0xFF152822, 0xFF9BB5AD, 0xFF101E19, 0xFF152620, 0xFF1A3029, 0xFF203C32, 0xFF658177, 0xFF234137)

// Y · Royal
private val RoyalLight = softLight(0xFFA17A17, 0xFFF9EED2, 0xFF503D0B, 0xFF2241A0, 0xFFD7DFF9,
    0xFFFCF9F3, 0xFF261F0D, 0xFFF7F3E8, 0xFF756D57, 0xFFFFFFFF, 0xFFEEE9DD, 0xFFE8E1CF, 0xFFA59E8D, 0xFFEBE5D6)

// Z · Ice
private val IceLight = softLight(0xFF1773A1, 0xFFD2ECF9, 0xFF0B3950, 0xFF4C22A0, 0xFFE2D7F9,
    0xFFF3F9FC, 0xFF0D1E26, 0xFFE8F2F7, 0xFF576B75, 0xFFFFFFFF, 0xFFDDE8EE, 0xFFCFDFE8, 0xFF8D9DA5, 0xFFD6E4EB)

// AA · Coral
private val CoralLight = softLight(0xFFA13217, 0xFFF9DAD2, 0xFF50190B, 0xFF2295A0, 0xFFD7F6F9,
    0xFFFCF5F3, 0xFF26120D, 0xFFF7EBE8, 0xFF755D57, 0xFFFFFFFF, 0xFFEEE0DD, 0xFFE8D4CF, 0xFFA5928D, 0xFFEBDAD6)
private val CoralDark = softDark(0xFFF38468, 0xFF2F0C04, 0xFF632E21, 0xFFF9DAD2, 0xFF71E9F4, 0xFF174145,
    0xFF19100D, 0xFFF3EAE8, 0xFF281915, 0xFFB5A09B, 0xFF1E1310, 0xFF261815, 0xFF301E1A, 0xFF3C2620, 0xFF816A65, 0xFF412923)

// AB · Olive
private val OliveLight = softLight(0xFF7EA117, 0xFFEFF9D2, 0xFF3F500B, 0xFFA06122, 0xFFF9E8D7,
    0xFFFAFCF3, 0xFF20260D, 0xFFF4F7E8, 0xFF6E7557, 0xFFFFFFFF, 0xFFEAEEDD, 0xFFE2E8CF, 0xFF9FA58D, 0xFFE6EBD6)
private val OliveDark = softDark(0xFFD0F368, 0xFF242F04, 0xFF536321, 0xFFEFF9D2, 0xFFF4B271, 0xFF452E17,
    0xFF16190D, 0xFFF0F3E8, 0xFF232815, 0xFFAFB59B, 0xFF1A1E10, 0xFF222615, 0xFF2B301A, 0xFF353C20, 0xFF7A8165, 0xFF394123)

// AC · Steel
private val SteelLight = softLight(0xFF1750A1, 0xFFD2E2F9, 0xFF0B2850, 0xFFA05D22, 0xFFF9E7D7,
    0xFFF3F7FC, 0xFF0D1726, 0xFFE8EEF7, 0xFF576375, 0xFFFFFFFF, 0xFFDDE4EE, 0xFFCFD9E8, 0xFF8D97A5, 0xFFD6DFEB)
private val SteelDark = softDark(0xFF68A2F3, 0xFF04162F, 0xFF213D63, 0xFFD2E2F9, 0xFFF4AE71, 0xFF452C17,
    0xFF0D1219, 0xFFE8ECF3, 0xFF151D28, 0xFF9BA6B5, 0xFF10161E, 0xFF151C26, 0xFF1A2330, 0xFF202C3C, 0xFF657081, 0xFF232F41)

// AD · Chalk
private val ChalkDark = softDark(0xFF68F3AD, 0xFF042F1A, 0xFF216342, 0xFFD2F9E6, 0xFFF4DE71, 0xFF453D17,
    0xFF0D1913, 0xFFE8F3ED, 0xFF15281F, 0xFF9BB5A8, 0xFF101E17, 0xFF15261D, 0xFF1A3025, 0xFF203C2E, 0xFF658173, 0xFF234132)

// AE · Hacker
private val HackerDark = softDark(0xFF68F37F, 0xFF042F0B, 0xFF21632C, 0xFFD2F9D9, 0xFFF4DE71, 0xFF453D17,
    0xFF050F07, 0xFFE8F3EA, 0xFF0B210E, 0xFF9BB5A0, 0xFF071509, 0xFF0A1F0E, 0xFF0E2A13, 0xFF123719, 0xFF65816A, 0xFF143D1B)

// AF · Citrus
private val CitrusLight = softLight(0xFFA16017, 0xFFF9E7D2, 0xFF50300B, 0xFF56A022, 0xFFE5F9D7,
    0xFFFCF8F3, 0xFF261A0D, 0xFFF7F0E8, 0xFF756757, 0xFFFFFFFF, 0xFFEEE6DD, 0xFFE8DCCF, 0xFFA59A8D, 0xFFEBE1D6)
private val CitrusDark = softDark(0xFFF3B268, 0xFF2F1B04, 0xFF634521, 0xFFF9E7D2, 0xFFA8F471, 0xFF2A4517,
    0xFF19140D, 0xFFF3EEE8, 0xFF281F15, 0xFFB5A99B, 0xFF1E1710, 0xFF261E15, 0xFF30261A, 0xFF3C2F20, 0xFF817465, 0xFF413323)

// AG · Arctic
private val ArcticDark = softDark(0xFF68B9F3, 0xFF041D2F, 0xFF214863, 0xFFD2E9F9, 0xFF71F4DE, 0xFF17453D,
    0xFF0D1419, 0xFFE8EEF3, 0xFF152028, 0xFF9BAAB5, 0xFF10181E, 0xFF151F26, 0xFF1A2730, 0xFF20303C, 0xFF657581, 0xFF233441)

// AH · Denim
private val DenimLight = softLight(0xFF1745A1, 0xFFD2DFF9, 0xFF0B2250, 0xFFA06B22, 0xFFF9EBD7,
    0xFFF3F6FC, 0xFF0D1526, 0xFFE8EDF7, 0xFF576175, 0xFFFFFFFF, 0xFFDDE3EE, 0xFFCFD7E8, 0xFF8D95A5, 0xFFD6DDEB)
private val DenimDark = softDark(0xFF6896F3, 0xFF04122F, 0xFF213763, 0xFFD2DFF9, 0xFFF4BD71, 0xFF453217,
    0xFF0D1119, 0xFFE8EBF3, 0xFF151C28, 0xFF9BA4B5, 0xFF10151E, 0xFF151A26, 0xFF1A2130, 0xFF20293C, 0xFF656E81, 0xFF232D41)

// AI · Wine
private val WineDark = softDark(0xFFF36896, 0xFF2F0412, 0xFF632137, 0xFFF9D2DF, 0xFFF4C871, 0xFF453617,
    0xFF190D11, 0xFFF3E8EB, 0xFF28151C, 0xFFB59BA4, 0xFF1E1015, 0xFF26151A, 0xFF301A21, 0xFF3C2029, 0xFF81656E, 0xFF41232D)

// AJ · Mint
private val MintLight = softLight(0xFF17A15C, 0xFFD2F9E6, 0xFF0B502E, 0xFF2276A0, 0xFFD7EEF9,
    0xFFF3FCF7, 0xFF0D261A, 0xFFE8F7F0, 0xFF577566, 0xFFFFFFFF, 0xFFDDEEE6, 0xFFCFE8DB, 0xFF8DA599, 0xFFD6EBE0)
private val MintDark = softDark(0xFF68F3AD, 0xFF042F1A, 0xFF216342, 0xFFD2F9E6, 0xFF71C8F4, 0xFF173645,
    0xFF0D1913, 0xFFE8F3ED, 0xFF15281F, 0xFF9BB5A8, 0xFF101E17, 0xFF15261D, 0xFF1A3025, 0xFF203C2E, 0xFF658173, 0xFF234132)

// AK · Sand
private val SandLight = softLight(0xFFA16E17, 0xFFF9EBD2, 0xFF50370B, 0xFF2276A0, 0xFFD7EEF9,
    0xFFFCF9F3, 0xFF261D0D, 0xFFF7F2E8, 0xFF756A57, 0xFFFFFFFF, 0xFFEEE8DD, 0xFFE8DFCF, 0xFFA59C8D, 0xFFEBE3D6)
private val SandDark = softDark(0xFFF3C068, 0xFF2F1F04, 0xFF634B21, 0xFFF9EBD2, 0xFF71C8F4, 0xFF173645,
    0xFF19150D, 0xFFF3EFE8, 0xFF282115, 0xFFB5AC9B, 0xFF1E1910, 0xFF262015, 0xFF30281A, 0xFF3C3220, 0xFF817665, 0xFF413623)

// AL · Lilac
private val LilacLight = softLight(0xFF5017A1, 0xFFE2D2F9, 0xFF280B50, 0xFFA02261, 0xFFF9D7E8,
    0xFFF7F3FC, 0xFF170D26, 0xFFEEE8F7, 0xFF635775, 0xFFFFFFFF, 0xFFE4DDEE, 0xFFD9CFE8, 0xFF978DA5, 0xFFDFD6EB)
private val LilacDark = softDark(0xFFA268F3, 0xFF16042F, 0xFF3D2163, 0xFFE2D2F9, 0xFFF471B3, 0xFF45172E,
    0xFF120D19, 0xFFECE8F3, 0xFF1D1528, 0xFFA69BB5, 0xFF16101E, 0xFF1C1526, 0xFF231A30, 0xFF2C203C, 0xFF706581, 0xFF2F2341)

// AM · Lagoon
private val LagoonLight = softLight(0xFF17A1A1, 0xFFD2F9F9, 0xFF0B5050, 0xFFA04C22, 0xFFF9E2D7,
    0xFFF3FCFC, 0xFF0D2626, 0xFFE8F7F7, 0xFF577575, 0xFFFFFFFF, 0xFFDDEEEE, 0xFFCFE8E8, 0xFF8DA5A5, 0xFFD6EBEB)
private val LagoonDark = softDark(0xFF68F3F3, 0xFF042F2F, 0xFF216363, 0xFFD2F9F9, 0xFFF49D71, 0xFF452617,
    0xFF0D1919, 0xFFE8F3F3, 0xFF152828, 0xFF9BB5B5, 0xFF101E1E, 0xFF152626, 0xFF1A3030, 0xFF203C3C, 0xFF658181, 0xFF234141)

// AN · Indigo
private val IndigoLight = softLight(0xFF1717A1, 0xFFD2D2F9, 0xFF0B0B50, 0xFFA08022, 0xFFF9F1D7,
    0xFFF3F3FC, 0xFF0D0D26, 0xFFE8E8F7, 0xFF575775, 0xFFFFFFFF, 0xFFDDDDEE, 0xFFCFCFE8, 0xFF8D8DA5, 0xFFD6D6EB)
private val IndigoDark = softDark(0xFF6868F3, 0xFF04042F, 0xFF212163, 0xFFD2D2F9, 0xFFF4D371, 0xFF453917,
    0xFF0D0D19, 0xFFE8E8F3, 0xFF151528, 0xFF9B9BB5, 0xFF10101E, 0xFF151526, 0xFF1A1A30, 0xFF20203C, 0xFF656581, 0xFF232341)

// AO · Orchid
private val OrchidLight = softLight(0xFFA1177E, 0xFFF9D2EF, 0xFF500B3F, 0xFF22A061, 0xFFD7F9E8,
    0xFFFCF3FA, 0xFF260D20, 0xFFF7E8F4, 0xFF75576E, 0xFFFFFFFF, 0xFFEEDDEA, 0xFFE8CFE2, 0xFFA58D9F, 0xFFEBD6E6)
private val OrchidDark = softDark(0xFFF368D0, 0xFF2F0424, 0xFF632153, 0xFFF9D2EF, 0xFF71F4B3, 0xFF17452E,
    0xFF190D16, 0xFFF3E8F0, 0xFF281523, 0xFFB59BAF, 0xFF1E101A, 0xFF261522, 0xFF301A2B, 0xFF3C2035, 0xFF81657A, 0xFF412339)

// AP · Honey
private val HoneyLight = softLight(0xFFA18517, 0xFFF9F1D2, 0xFF50430B, 0xFFA03722, 0xFFF9DDD7,
    0xFFFCFAF3, 0xFF26210D, 0xFFF7F4E8, 0xFF756F57, 0xFFFFFFFF, 0xFFEEEBDD, 0xFFE8E3CF, 0xFFA5A08D, 0xFFEBE7D6)
private val HoneyDark = softDark(0xFFF3D768, 0xFF2F2704, 0xFF635621, 0xFFF9F1D2, 0xFFF48771, 0xFF451F17,
    0xFF19170D, 0xFFF3F0E8, 0xFF282415, 0xFFB5B09B, 0xFF1E1B10, 0xFF262315, 0xFF302C1A, 0xFF3C3620, 0xFF817B65, 0xFF413B23)

// AQ · Crimson
private val CrimsonDark = softDark(0xFFF36868, 0xFF2F0404, 0xFF632121, 0xFFF9D2D2, 0xFFF4C871, 0xFF453617,
    0xFF190D0D, 0xFFF3E8E8, 0xFF281515, 0xFFB59B9B, 0xFF1E1010, 0xFF261515, 0xFF301A1A, 0xFF3C2020, 0xFF816565, 0xFF412323)

// AR · Graphite
private val GraphiteDark = softDark(0xFF6896F3, 0xFF04122F, 0xFF3D4147, 0xFFE3E5E8, 0xFFF4A871, 0xFF452A17,
    0xFF121314, 0xFFECEDEE, 0xFF1D1E20, 0xFFA6A8AA, 0xFF161718, 0xFF1C1D1F, 0xFF232427, 0xFF2C2D30, 0xFF717275, 0xFF2F3134)

// AS · Cloud
private val CloudLight = softLight(0xFF395C7E, 0xFFE2E6E9, 0xFF272E35, 0xFF4C22A0, 0xFFE2D7F9,
    0xFFF6F7F8, 0xFF17191C, 0xFFEEF0F1, 0xFF636669, 0xFFFFFFFF, 0xFFE4E6E7, 0xFFD9DBDE, 0xFF97999B, 0xFFDEE0E3)

// AT · Moss
private val MossDark = softDark(0xFF96F368, 0xFF122F04, 0xFF376321, 0xFFDFF9D2, 0xFFF4C871, 0xFF453617,
    0xFF11190D, 0xFFEBF3E8, 0xFF1C2815, 0xFFA4B59B, 0xFF151E10, 0xFF1A2615, 0xFF21301A, 0xFF293C20, 0xFF6E8165, 0xFF2D4123)

// AU · Sakura
private val SakuraLight = softLight(0xFFA11750, 0xFFF9D2E2, 0xFF500B28, 0xFF22A061, 0xFFD7F9E8,
    0xFFFCF3F7, 0xFF260D17, 0xFFF7E8EE, 0xFF755763, 0xFFFFFFFF, 0xFFEEDDE4, 0xFFE8CFD9, 0xFFA58D97, 0xFFEBD6DF)

// AV · Cobalt
private val CobaltDark = softDark(0xFF688BF3, 0xFF040F2F, 0xFF213263, 0xFFD2DCF9, 0xFFF4D371, 0xFF453917,
    0xFF0D1019, 0xFFE8EAF3, 0xFF151A28, 0xFF9BA2B5, 0xFF10141E, 0xFF151926, 0xFF1A1F30, 0xFF20273C, 0xFF656C81, 0xFF232A41)

// AW · Dune
private val DuneLight = softLight(0xFFA15C17, 0xFFF5E6D6, 0xFF492E12, 0xFF228BA0, 0xFFD7F4F9,
    0xFFFBF7F4, 0xFF241A0F, 0xFFF6F0EA, 0xFF72665A, 0xFFFFFFFF, 0xFFEDE6DE, 0xFFE5DBD1, 0xFFA3998F, 0xFFE9E0D8)

// AX · Aurora
private val AuroraDark = softDark(0xFF68F3D0, 0xFF042F24, 0xFF216353, 0xFFD2F9EF, 0xFFC871F4, 0xFF361745,
    0xFF0D1916, 0xFFE8F3F0, 0xFF152823, 0xFF9BB5AF, 0xFF101E1A, 0xFF152622, 0xFF1A302B, 0xFF203C35, 0xFF65817A, 0xFF234139)

// AY · Obsidian: near-black with soft violet
private val ObsidianDark = softDark(0xFFB794F6, 0xFF1D0B3A, 0xFF3B2A63, 0xFFE6DAFB, 0xFFF6A8D0, 0xFF3F1730,
    0xFF08080A, 0xFFEDEBF2, 0xFF121116, 0xFFA29DB0, 0xFF0C0B0F, 0xFF121116, 0xFF18161E, 0xFF201D28, 0xFF5E5870, 0xFF1E1B26)

// AZ · Void: almost pure black with ice blue
private val VoidDark = softDark(0xFF7DD3FC, 0xFF04202E, 0xFF163447, 0xFFD3EEFC, 0xFFFDE68A, 0xFF3B3010,
    0xFF040507, 0xFFE8EEF3, 0xFF0B0E12, 0xFF93A0AC, 0xFF07090C, 0xFF0B0E12, 0xFF10141A, 0xFF161B22, 0xFF4A5560, 0xFF141920)

// BA · Ember: dark charcoal with glowing orange
private val EmberDark = softDark(0xFFFF8A4C, 0xFF3A1300, 0xFF5A2A12, 0xFFFFDCC8, 0xFFFACC15, 0xFF3A2E05,
    0xFF0B0706, 0xFFF3EAE6, 0xFF171010, 0xFFB09A92, 0xFF100A09, 0xFF171010, 0xFF1F1513, 0xFF281C19, 0xFF6E5850, 0xFF281B17)

// BB · Abyss: deep sea black with teal
private val AbyssDark = softDark(0xFF2DD4BF, 0xFF00302A, 0xFF0F4A43, 0xFFC8F5EE, 0xFF60A5FA, 0xFF11264A,
    0xFF03090C, 0xFFE4F2F0, 0xFF0A1417, 0xFF8FA9A6, 0xFF060E11, 0xFF0A1417, 0xFF0F1B1F, 0xFF152429, 0xFF48625F, 0xFF12201F)

// BC · Noir: neutral black and white
private val NoirDark = softDark(0xFFE5E5E5, 0xFF111111, 0xFF2A2A2A, 0xFFF2F2F2, 0xFFA3A3A3, 0xFF262626,
    0xFF050505, 0xFFEDEDED, 0xFF0F0F0F, 0xFF9A9A9A, 0xFF090909, 0xFF0F0F0F, 0xFF161616, 0xFF1E1E1E, 0xFF555555, 0xFF1C1C1C)

// BD · Ink: midnight ink with indigo
private val InkDark = softDark(0xFF818CF8, 0xFF0E1240, 0xFF23296A, 0xFFDDE0FD, 0xFF34D399, 0xFF0C3A2A,
    0xFF05060F, 0xFFE8E9F6, 0xFF0C0E1C, 0xFF9396B4, 0xFF080A15, 0xFF0C0E1C, 0xFF121528, 0xFF191D35, 0xFF4F5380, 0xFF171A30)

// BE · Carbon: carbon black with yellow
private val CarbonDark = softDark(0xFFFACC15, 0xFF2E2400, 0xFF54450A, 0xFFFDF1C0, 0xFF93C5FD, 0xFF14284A,
    0xFF0A0A0A, 0xFFEEEEEA, 0xFF141413, 0xFFA3A39A, 0xFF0E0E0D, 0xFF141413, 0xFF1B1B19, 0xFF232321, 0xFF5E5E55, 0xFF22221F)

// BF · Eclipse: black-purple with magenta
private val EclipseDark = softDark(0xFFF472B6, 0xFF3A0620, 0xFF5E1E42, 0xFFFCD3E7, 0xFFA78BFA, 0xFF231847,
    0xFF0A0510, 0xFFF1E8F3, 0xFF140A1C, 0xFFAE98B8, 0xFF0E0715, 0xFF140A1C, 0xFF1B1025, 0xFF24162F, 0xFF6A4F78, 0xFF231530)

private val CleanShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
)
private val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(16.dp),
)
private val BentoShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp),
)

private val PastelShapes = Shapes(
    extraSmall = RoundedCornerShape(13.dp), small = RoundedCornerShape(20.dp), medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(25.dp), extraLarge = RoundedCornerShape(32.dp),
)
private val BrutalShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp), small = RoundedCornerShape(0.dp), medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp), extraLarge = RoundedCornerShape(0.dp),
)
private val ForestShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(17.dp), medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(30.dp),
)

/** Brutal: heavy weights for titles and labels, monospace for the small print. */
private val BrutalTypography: Typography = Typography().let { b ->
    val m = FontFamily.Monospace
    b.copy(
        headlineSmall = b.headlineSmall.copy(fontWeight = FontWeight.Black), headlineMedium = b.headlineMedium.copy(fontWeight = FontWeight.Black),
        titleLarge = b.titleLarge.copy(fontWeight = FontWeight.Black), titleMedium = b.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        titleSmall = b.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
        bodySmall = b.bodySmall.copy(fontFamily = m), labelMedium = b.labelMedium.copy(fontFamily = m, fontWeight = FontWeight.Bold),
        labelSmall = b.labelSmall.copy(fontFamily = m, fontWeight = FontWeight.Bold),
    )
}

/** Pastel and Forest: slightly bolder titles, small labels stay Material defaults. */
private val SoftTypography: Typography = Typography().let { b ->
    b.copy(
        titleLarge = b.titleLarge.copy(fontWeight = FontWeight.Bold), titleMedium = b.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = b.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val OceanShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(30.dp),
)
private val SunsetShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(34.dp),
)
private val MonoShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(4.dp), medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp), extraLarge = RoundedCornerShape(10.dp),
)
private val NeonShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp), extraLarge = RoundedCornerShape(14.dp),
)
private val RoseShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(18.dp), medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(36.dp),
)
private val AmoledShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(20.dp),
)
private val RetroShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp), small = RoundedCornerShape(2.dp), medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(4.dp), extraLarge = RoundedCornerShape(4.dp),
)

/** Rose: serif titles like Paper, but lighter weight. */
private val RoseTypography: Typography = Typography().let { b ->
    val f = FontFamily.Serif
    b.copy(
        headlineSmall = b.headlineSmall.copy(fontFamily = f), headlineMedium = b.headlineMedium.copy(fontFamily = f),
        titleLarge = b.titleLarge.copy(fontFamily = f, fontWeight = FontWeight.SemiBold), titleMedium = b.titleMedium.copy(fontFamily = f),
    )
}

/** Retro, Neon and Mono lean on monospace for titles and small print. */
private fun monoTypography(withBody: Boolean): Typography = Typography().let { b ->
    val m = FontFamily.Monospace
    val t = b.copy(
        headlineSmall = b.headlineSmall.copy(fontFamily = m), headlineMedium = b.headlineMedium.copy(fontFamily = m),
        titleLarge = b.titleLarge.copy(fontFamily = m), titleMedium = b.titleMedium.copy(fontFamily = m),
        titleSmall = b.titleSmall.copy(fontFamily = m), labelMedium = b.labelMedium.copy(fontFamily = m), labelSmall = b.labelSmall.copy(fontFamily = m),
    )
    if (withBody) t.copy(bodyMedium = b.bodyMedium.copy(fontFamily = m), bodySmall = b.bodySmall.copy(fontFamily = m)) else t
}

/** Monospace for titles and small labels: the "terminal" look. */
private val TerminalTypography: Typography = Typography().let { b ->
    val m = FontFamily.Monospace
    b.copy(
        headlineSmall = b.headlineSmall.copy(fontFamily = m), headlineMedium = b.headlineMedium.copy(fontFamily = m),
        titleLarge = b.titleLarge.copy(fontFamily = m), titleMedium = b.titleMedium.copy(fontFamily = m),
        titleSmall = b.titleSmall.copy(fontFamily = m), bodySmall = b.bodySmall.copy(fontFamily = m),
        labelMedium = b.labelMedium.copy(fontFamily = m), labelSmall = b.labelSmall.copy(fontFamily = m),
    )
}

fun styleTheme(style: ZileStyle, dark: Boolean): StyleTheme = when (style) {
    ZileStyle.CLEAN -> StyleTheme(if (dark) CleanDark else CleanLight, CleanShapes, Typography())
    ZileStyle.TERMINAL -> StyleTheme(TerminalDark, TerminalShapes, TerminalTypography)
    ZileStyle.PAPER -> StyleTheme(if (dark) PaperDark else PaperLight, PaperShapes, PaperTypography)
    ZileStyle.BENTO -> StyleTheme(BentoDark, BentoShapes, Typography())
    ZileStyle.PASTEL -> StyleTheme(if (dark) PastelDark else PastelLight, PastelShapes, SoftTypography)
    ZileStyle.BRUTAL -> StyleTheme(BrutalLight, BrutalShapes, BrutalTypography)
    ZileStyle.FOREST -> StyleTheme(ForestDark, ForestShapes, SoftTypography)
    ZileStyle.OCEAN -> StyleTheme(if (dark) OceanDark else OceanLight, OceanShapes, SoftTypography)
    ZileStyle.SUNSET -> StyleTheme(if (dark) SunsetDark else SunsetLight, SunsetShapes, SoftTypography)
    ZileStyle.MONO -> StyleTheme(if (dark) MonoDark else MonoLight, MonoShapes, monoTypography(false))
    ZileStyle.NEON -> StyleTheme(NeonDark, NeonShapes, monoTypography(true))
    ZileStyle.ROSE -> StyleTheme(if (dark) RoseDark else RoseLight, RoseShapes, RoseTypography)
    ZileStyle.AMOLED -> StyleTheme(AmoledDark, AmoledShapes, SoftTypography)
    ZileStyle.RETRO -> StyleTheme(RetroLight, RetroShapes, monoTypography(false))
    ZileStyle.MIDNIGHT -> StyleTheme(MidnightDark, OceanShapes, SoftTypography)
    ZileStyle.MOCHA -> StyleTheme(if (dark) MochaDark else MochaLight, SunsetShapes, RoseTypography)
    ZileStyle.LIME -> StyleTheme(if (dark) LimeDark else LimeLight, AmoledShapes, SoftTypography)
    ZileStyle.SLATE -> StyleTheme(if (dark) SlateDark else SlateLight, MonoShapes, SoftTypography)
    ZileStyle.CANDY -> StyleTheme(if (dark) CandyDark else CandyLight, RoseShapes, SoftTypography)
    ZileStyle.VOLCANO -> StyleTheme(VolcanoDark, NeonShapes, monoTypography(false))
    ZileStyle.GALAXY -> StyleTheme(GalaxyDark, ForestShapes, SoftTypography)
    ZileStyle.CHERRY -> StyleTheme(if (dark) CherryDark else CherryLight, RoseShapes, SoftTypography)
    ZileStyle.PLUM -> StyleTheme(if (dark) PlumDark else PlumLight, SunsetShapes, SoftTypography)
    ZileStyle.JADE -> StyleTheme(if (dark) JadeDark else JadeLight, OceanShapes, SoftTypography)
    ZileStyle.ROYAL -> StyleTheme(RoyalLight, MonoShapes, RoseTypography)
    ZileStyle.ICE -> StyleTheme(IceLight, OceanShapes, SoftTypography)
    ZileStyle.CORAL -> StyleTheme(if (dark) CoralDark else CoralLight, RoseShapes, SoftTypography)
    ZileStyle.OLIVE -> StyleTheme(if (dark) OliveDark else OliveLight, AmoledShapes, SoftTypography)
    ZileStyle.STEEL -> StyleTheme(if (dark) SteelDark else SteelLight, MonoShapes, SoftTypography)
    ZileStyle.CHALK -> StyleTheme(ChalkDark, SunsetShapes, RoseTypography)
    ZileStyle.HACKER -> StyleTheme(HackerDark, NeonShapes, monoTypography(true))
    ZileStyle.CITRUS -> StyleTheme(if (dark) CitrusDark else CitrusLight, SunsetShapes, SoftTypography)
    ZileStyle.ARCTIC -> StyleTheme(ArcticDark, OceanShapes, SoftTypography)
    ZileStyle.DENIM -> StyleTheme(if (dark) DenimDark else DenimLight, AmoledShapes, SoftTypography)
    ZileStyle.WINE -> StyleTheme(WineDark, ForestShapes, RoseTypography)
    ZileStyle.MINT -> StyleTheme(if (dark) MintDark else MintLight, RoseShapes, SoftTypography)
    ZileStyle.SAND -> StyleTheme(if (dark) SandDark else SandLight, SunsetShapes, RoseTypography)
    ZileStyle.LILAC -> StyleTheme(if (dark) LilacDark else LilacLight, RoseShapes, SoftTypography)
    ZileStyle.LAGOON -> StyleTheme(if (dark) LagoonDark else LagoonLight, OceanShapes, SoftTypography)
    ZileStyle.INDIGO -> StyleTheme(if (dark) IndigoDark else IndigoLight, AmoledShapes, SoftTypography)
    ZileStyle.ORCHID -> StyleTheme(if (dark) OrchidDark else OrchidLight, RoseShapes, SoftTypography)
    ZileStyle.HONEY -> StyleTheme(if (dark) HoneyDark else HoneyLight, SunsetShapes, SoftTypography)
    ZileStyle.CRIMSON -> StyleTheme(CrimsonDark, NeonShapes, SoftTypography)
    ZileStyle.GRAPHITE -> StyleTheme(GraphiteDark, MonoShapes, SoftTypography)
    ZileStyle.CLOUD -> StyleTheme(CloudLight, OceanShapes, SoftTypography)
    ZileStyle.MOSS -> StyleTheme(MossDark, ForestShapes, RoseTypography)
    ZileStyle.SAKURA -> StyleTheme(SakuraLight, RoseShapes, RoseTypography)
    ZileStyle.COBALT -> StyleTheme(CobaltDark, AmoledShapes, SoftTypography)
    ZileStyle.DUNE -> StyleTheme(DuneLight, RetroShapes, SoftTypography)
    ZileStyle.AURORA -> StyleTheme(AuroraDark, ForestShapes, SoftTypography)
    ZileStyle.OBSIDIAN -> StyleTheme(ObsidianDark, ForestShapes, SoftTypography)
    ZileStyle.VOID -> StyleTheme(VoidDark, NeonShapes, SoftTypography)
    ZileStyle.EMBER -> StyleTheme(EmberDark, NeonShapes, SoftTypography)
    ZileStyle.ABYSS -> StyleTheme(AbyssDark, OceanShapes, SoftTypography)
    ZileStyle.NOIR -> StyleTheme(NoirDark, MonoShapes, SoftTypography)
    ZileStyle.INK -> StyleTheme(InkDark, ForestShapes, SoftTypography)
    ZileStyle.CARBON -> StyleTheme(CarbonDark, AmoledShapes, SoftTypography)
    ZileStyle.ECLIPSE -> StyleTheme(EclipseDark, ForestShapes, RoseTypography)
}
