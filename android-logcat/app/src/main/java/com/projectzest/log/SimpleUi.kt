package com.projectzest.log

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

/** اسم التطبيق للمستخدم، ولو مش ظاهر لينا (من غير أيقونة لانشر) بنرجّع الـ package. */
fun appName(ctx: Context, pkg: String): String = if (pkg.isBlank()) "" else runCatching {
    val pm = ctx.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

@Composable
fun AppHeadline(f: Finding) {
    val ctx = LocalContext.current
    val name = remember(f.pkg) { appName(ctx, f.pkg) }
    val icon = remember(f.pkg) {
        runCatching { ctx.packageManager.getApplicationIcon(f.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Image(icon, null, Modifier.size(32.dp))
        Text(headline(f, name), fontWeight = FontWeight.Bold, fontSize = ZSize.Lead)
    }
}

/** خلاصة أخطر مشكلة، وزرار يشارك تقرير بعد شيل الأسرار. */
@Composable
fun TopProblemCard(results: List<Finding>) {
    val top = results.minByOrNull { it.severity } ?: return
    val ctx = LocalContext.current
    GlassCard {
        Kicker(tr("أهم مشكلة", "Main problem"))
        AppHeadline(top)
        if (top.why.isNotBlank()) Text(tr("السبب المحتمل: ${top.why}", "Likely cause: ${top.why}"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(tr("جرّب كده: ${top.fix}", "Try this: ${top.fix}"))
        ZButton({
            val text = Redact.apply(top.markdown())
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
        }, Modifier.fillMaxWidth()) { Text(tr("ابعت للمطوّر", "Send to the developer")) }
    }
}
