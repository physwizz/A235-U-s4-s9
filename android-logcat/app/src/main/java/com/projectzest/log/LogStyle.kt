package com.projectzest.log

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * حجم خط عرض اللوج (monospace)، مشترك بين اللوج الحي والـ trace والسياق، ومحفوظ في الإعدادات.
 * حالة Compose عامة عشان أي شاشة تغيّره التانية تتحدّث فوراً.
 */
object LogFont {
    const val MIN = 8
    const val MAX = 20
    const val DEFAULT = 11
    private const val KEY = "log_font_sp"

    var sp by mutableIntStateOf(DEFAULT); private set

    /** كود صافي وبيتختبر: الخطوة الجاية في حدود [MIN]..[MAX]. */
    fun step(cur: Int, delta: Int): Int = (cur + delta).coerceIn(MIN, MAX)

    fun load(ctx: Context) {
        sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt(KEY, DEFAULT).coerceIn(MIN, MAX)
    }

    fun change(ctx: Context, delta: Int) {
        val n = step(sp, delta)
        if (n == sp) return
        sp = n
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putInt(KEY, n).apply()
    }
}

/** ألوان المستويات (مصدر واحد للـ trace واللوج الحي): E أحمر، F أحمر غامق/بنفسجي، W أصفر، I أخضر، D رمادي. V بيفضل بلون النص العادي. درجات مختلفة للفاتح والغامق عشان التباين (٤.٥:١ في الفاتح). */
internal class LogColors(val e: Color, val w: Color, val i: Color, val d: Color, val f: Color = e, val v: Color = d) {
    fun of(level: Char?): Color? = when (level) {
        'E' -> e; 'F' -> f; 'W' -> w; 'I' -> i; 'D' -> d; else -> null
    }

    /** لون شارة المستوى في اللوج الحي: نفس ألوان النص، والمستوى المجهول/V بياخد [v]. */
    fun badge(level: Char?): Color = of(level) ?: v
}

@Composable
internal fun rememberLogColors(): LogColors {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return remember(dark) {
        if (dark) LogColors(e = Color(0xFFFF6B6B), w = Color(0xFFFFD54F), i = Color(0xFF81C784), d = Color(0xFF9E9E9E), f = Color(0xFFFF8A80), v = Color(0xFFBDBDBD))
        else LogColors(e = Color(0xFFC62828), w = Color(0xFF8A6500), i = Color(0xFF2E7D32), d = Color(0xFF616161), f = Color(0xFF8E0000), v = Color(0xFF757575))
    }
}

/** بيلوّن كل سطر حسب مستواه. E/F كمان بخط أعرض عشان العين تلقطها بسرعة. */
internal fun colorizeLog(lines: List<String>, c: LogColors): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { idx, l ->
        if (idx > 0) append('\n')
        val lv = LogFilter.levelOf(l)
        val col = c.of(lv)
        if (col == null) append(l)
        else withStyle(SpanStyle(color = col, fontWeight = if (lv == 'E' || lv == 'F') FontWeight.SemiBold else null)) { append(l) }
    }
}

/** أزرار A- / A+ لتصغير وتكبير خط اللوج. */
@Composable
internal fun LogFontButtons(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TextButton({ LogFont.change(ctx, -1) }, enabled = LogFont.sp > LogFont.MIN) { Text("A−", fontSize = 13.sp) }
        Text("${LogFont.sp}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ LogFont.change(ctx, +1) }, enabled = LogFont.sp < LogFont.MAX) { Text("A+", fontSize = 17.sp) }
    }
}
