package com.projectzest.log

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * رسم بسيط للحالات الفاضية: ورقة لوج بأسطر ملوّنة بألوان المستويات وعدسة مكبّرة فوقها.
 * مرسوم بـ Canvas (من غير صور) فبيتبع ألوان الثيم وحجمه صغير.
 */
@Composable
internal fun LogIllustration(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val lc = rememberLogColors()
    val paper = cs.surfaceVariant
    val edge = cs.outline.copy(alpha = 0.5f)
    val primary = cs.primary
    Canvas(modifier.size(width = 150.dp, height = 110.dp)) {
        val u = size.width / 150f
        // هالة خلفية
        drawCircle(primary.copy(alpha = 0.10f), radius = 52f * u, center = Offset(70f * u, 56f * u))
        // الورقة
        val pTop = Offset(34f * u, 12f * u)
        val pSize = Size(72f * u, 88f * u)
        drawRoundRect(paper, pTop, pSize, CornerRadius(10f * u))
        drawRoundRect(edge, pTop, pSize, CornerRadius(10f * u), style = Stroke(1.5f * u))
        // أسطر اللوج: شارة مستوى + سطر
        val rows = listOf(lc.d to 0.85f, lc.i to 0.65f, lc.w to 0.75f, lc.e to 0.55f, lc.d to 0.7f)
        rows.forEachIndexed { i, (c, w) ->
            val y = 28f * u + i * 14f * u
            drawCircle(c, radius = 3f * u, center = Offset(44f * u, y))
            drawLine(c.copy(alpha = 0.55f), Offset(52f * u, y), Offset((52f + 44f * w) * u, y), strokeWidth = 4f * u, cap = StrokeCap.Round)
        }
        // العدسة
        val lens = Offset(106f * u, 70f * u)
        drawCircle(cs.surface.copy(alpha = 0.6f), radius = 17f * u, center = lens)
        drawCircle(primary, radius = 17f * u, center = lens, style = Stroke(4f * u))
        drawLine(primary, Offset(118f * u, 82f * u), Offset(132f * u, 96f * u), strokeWidth = 6f * u, cap = StrokeCap.Round)
    }
}
