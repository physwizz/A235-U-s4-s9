package com.projectzest.downloader

import androidx.compose.material3.MaterialTheme
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.io.File

/** سجل الأخطاء: ملف نصي صغير في مساحة التطبيق (مبيتبعتش لحد غير لما المستخدم يشاركه). */
object ErrorLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "errors.log")

    @Synchronized
    fun add(ctx: Context, where: String, message: String) {
        runCatching {
            val f = file(ctx)
            val old = if (f.isFile) f.readText() else ""
            f.writeText(ErrorLogLogic.append(old, System.currentTimeMillis(), where, message))
        }
    }

    fun read(ctx: Context): String = runCatching { file(ctx).readText() }.getOrDefault("")

    fun clear(ctx: Context) { runCatching { file(ctx).delete() } }

    /** بيسجّل الانهيار وبعدين يسيب النظام يتصرّف عادي. */
    fun installCrashHandler(ctx: Context) {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            add(ctx, "crash", e.stackTraceToString().take(4000))
            next?.uncaughtException(t, e)
        }
    }
}

internal fun appVersion(ctx: Context): String =
    runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"

/** نص التقرير: نسخة التطبيق والجهاز والمحرّك + سجل الأخطاء. */
private fun report(ctx: Context): String =
    "Zest Downloader ${appVersion(ctx)}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
        "Engine ${Engine.version.value ?: "?"}\n\n" + ErrorLog.read(ctx).takeLast(12_000)

@Composable
private fun selfCheck(ctx: Context): String {
    val yes = stringResource(R.string.check_ok)
    val no = stringResource(R.string.check_bad)
    fun line(label: String, ok: Boolean) = "${if (ok) "✓" else "✗"} $label: ${if (ok) yes else no}"
    val net = ctx.getSystemService(ConnectivityManager::class.java)
    val free = ctx.cacheDir.usableSpace
    return listOf(
        line(stringResource(R.string.check_engine), Engine.state.value == Engine.State.READY),
        line(stringResource(R.string.check_network), net.activeNetwork != null),
        line(stringResource(R.string.check_space) + " (" + FormatLogic.formatSize(free) + ")", !FormatLogic.lowSpace(free)),
        line(stringResource(R.string.check_notifications), NotificationManagerCompat.from(ctx).areNotificationsEnabled()),
    ).joinToString("\n")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceSection() {
    val ctx = LocalContext.current
    var log by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ZestChip(false, { checking = true }, { Text(stringResource(R.string.self_check)) })
        ZestChip(false, { log = ErrorLog.read(ctx) }, { Text(stringResource(R.string.error_log)) })
        ZestChip(false, {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Zest Downloader report")
                .putExtra(Intent.EXTRA_TEXT, report(ctx))
            ctx.startActivity(Intent.createChooser(send, null))
        }, { Text(stringResource(R.string.report_problem)) })
    }
    if (checking) AlertDialog(
        onDismissRequest = { checking = false },
        title = { Text(stringResource(R.string.self_check)) },
        text = { Text(selfCheck(ctx)) },
        confirmButton = { TextButton({ checking = false }) { Text(stringResource(R.string.close)) } },
    )
    log?.let { text ->
        AlertDialog(
            onDismissRequest = { log = null },
            title = { Text(stringResource(R.string.error_log)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text.ifEmpty { stringResource(R.string.list_empty) }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton({ log = null }) { Text(stringResource(R.string.close)) } },
            dismissButton = {
                if (text.isNotEmpty()) Row {
                    TextButton({
                        ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("log", text))
                        Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.copy)) }
                    TextButton({ ErrorLog.clear(ctx); log = "" }) { Text(stringResource(R.string.log_clear)) }
                }
            },
        )
    }
}

/** شاشة تعريف بتظهر مرة واحدة. */
@Composable
fun Onboarding() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("app", 0) }
    var show by remember { mutableStateOf(!prefs.getBoolean("onboarded", false)) }
    if (!show) return
    fun done() { prefs.edit().putBoolean("onboarded", true).apply(); show = false }
    AlertDialog(
        onDismissRequest = { done() },
        title = { Text(stringResource(R.string.intro_title)) },
        text = { Text(stringResource(R.string.intro_body)) },
        confirmButton = { TextButton({ done() }) { Text(stringResource(R.string.intro_start)) } },
    )
}
