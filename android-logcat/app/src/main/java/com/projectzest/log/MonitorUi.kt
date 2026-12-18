package com.projectzest.log

import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * أول كارت في تبويب المراقبة: الحالة كلها في مكان واحد (مراقبة / تسجيل / لوج حي / آخر كراش) وتحتها الأزرار.
 * [recording] = التسجيل شغال فعلاً (الخدمة شغالة والتسجيل مفعّل). [lastCrashAt] = وقت آخر كراش بالمللي ثانية (0 = مفيش).
 */
@Composable
fun MonitorStatusCard(
    watching: Boolean, recording: Boolean, live: Boolean, lastCrashAt: Long, busy: Boolean, dev: Boolean,
    onToggleWatch: () -> Unit, onToggleRecord: () -> Unit, onToggleLive: () -> Unit,
    onAnalyze: () -> Unit, onClearRecording: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val lines = MonitorStatus.lines(watching, recording, live, lastCrashAt, now)
    val sentence = MonitorStatus.sentence(watching, recording, live, lastCrashAt, now)
    val on = Color(0xFF22C55E)
    val off = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
    GlassCard(highlight = watching) {
        Kicker(tr("حالة المراقبة", "Monitoring status"))
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = sentence },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (l in lines) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).background(if (l.on) on else off, CircleShape))
                    Text(l.text, fontWeight = FontWeight.SemiBold, fontSize = ZSize.Lead)
                }
            }
        }
        if (!watching) Muted(tr("شغّل المراقبة عشان يجيلك إشعار لما يحصل كراش أو ANR جديد.", "Turn on monitoring to get a notification when a new crash or ANR happens."))
        Row(Modifier.fillMaxWidth().toggleable(watching, role = Role.Switch) { onToggleWatch() }, verticalAlignment = Alignment.CenterVertically) {
            Text(tr("المراقبة", "Monitoring"), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Switch(watching, null)
        }
        if (dev || recording || live) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (recording) ZTonal(onToggleRecord, Modifier.weight(1f)) { Text(tr("وقّف التسجيل", "Stop recording")) }
            else ZOutlined(onToggleRecord, Modifier.weight(1f)) { Text(tr("ابدأ التسجيل", "Start recording")) }
            ZOutlined(onToggleLive, Modifier.weight(1f)) { Text(if (live) tr("وقّف اللوج الحي", "Stop live log") else tr("شغّل اللوج الحي", "Start live log")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZOutlined(onAnalyze, Modifier.weight(1f), enabled = !busy) { Text(tr("حلّل التسجيل", "Analyze recording")) }
            ZOutlined(onClearRecording, Modifier.weight(1f)) { Text(tr("امسح التسجيل", "Clear recording"), color = MaterialTheme.colorScheme.error) }
        }
        Muted(tr("التسجيل بيتحفظ خام من غير Redact جوه مساحة التطبيق بس، وبيتمسح تلقائياً بعد ٧ أيام. \"شارك التسجيل\" بيعدّيه على Redact الأول.", "The recording is saved raw (no Redact) inside the app's private storage only, and is deleted automatically after 7 days. \"Share recording\" runs it through Redact first."))
        TermRow(tr("التسجيل", "Recording") to "record", tr("اللوج الحي", "Live log") to "live")
        }
    }
}

/** أزرار ونوافذ المراقبة: التطبيقات المحددة، التشغيل التلقائي، التصدير، الإحصائيات، "اللي حصل قبله". */
@Composable
fun MonitorTools(vm: MainViewModel) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var showSetup by remember { mutableStateOf(false) }
    var confirmShare by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZOutlined({ showSetup = true }, Modifier.weight(1f)) { Text(tr("خيارات المراقبة", "Monitoring options")) }
            ZOutlined({ vm.showStats() }, Modifier.weight(1f)) { Text(tr("إحصائيات الأسبوع", "Weekly statistics")) }
        }
        ZOutlined({ confirmShare = true }, Modifier.fillMaxWidth(), enabled = !vm.busy) { Text(tr("شارك التسجيل (zip)", "Share recording (zip)")) }
    }

    if (showSetup) {
        val old = remember { CrashBoard.filter(ctx) }
        var only by remember { mutableStateOf(old.only.joinToString("\n")) }
        var muted by remember { mutableStateOf(old.muted.joinToString("\n")) }
        var auto by remember { mutableStateOf(CrashBoard.autoStart(ctx)) }
        ZDialog(
            onDismissRequest = { showSetup = false },
            title = { Text(tr("خيارات المراقبة", "Monitoring options")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("اسم الـ package، واحد في كل سطر. بيأثر على الإشعارات والـ Widget؛ التسجيل والإحصائيات بيشملوا كل حاجة.", "Package name, one per line. Affects notifications and the widget; recording and statistics cover everything."), fontSize = ZSize.Body)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(only, { only = it }, Modifier.fillMaxWidth(), label = { Text(tr("راقب دول بس (فاضي = الكل)", "Only monitor these (empty = all)")) })
                        OutlinedTextField(muted, { muted = it }, Modifier.fillMaxWidth(), label = { Text(tr("اكتم دول", "Mute these")) })
                    }
                    Row(Modifier.toggleable(auto, role = Role.Checkbox) { auto = it }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(auto, null)
                        Text(tr("شغّل المراقبة بعد ريستارت الموبايل", "Start monitoring after the phone restarts"))
                    }
                    if (auto && !vm.rootMode) Text(tr("من غير root، أندرويد 13+ ممكن يمنع قراءة لوج باقي التطبيقات لحد ما تفتح التطبيق.", "Without root, Android 13+ may block reading other apps' logs until you open the app."), fontSize = ZSize.Body)
                }
            },
            confirmButton = {
                TextButton({
                    CrashBoard.setFilter(ctx, AppFilter(AppFilter.parse(only), AppFilter.parse(muted)))
                    CrashBoard.setAutoStart(ctx, auto)
                    showSetup = false
                }) { Text(tr("حفظ", "Save")) }
            },
            dismissButton = { TextButton({ showSetup = false }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }

    if (confirmShare) ZDialog(
        onDismissRequest = { confirmShare = false },
        title = { Text(tr("مشاركة التسجيل", "Share recording")) },
        text = { Text(tr("الأسرار والإيميلات والـ IP بتتشال تلقائياً، لكن ده best-effort واللوج ممكن يكون فيه بيانات شخصية تانية. ابعته لحد تثق فيه.", "Secrets, emails and IPs are removed automatically, but this is best-effort and the log may contain other personal data. Send it only to someone you trust.")) },
        confirmButton = {
            TextButton({
                confirmShare = false
                vm.exportRecording { if (!Sharing.file(ctx, it, "application/zip")) vm.say(tr("مقدرتش أشارك الملف.", "Couldn't share the file.")) }
            }) { Text(tr("جهّز وشارك", "Prepare and share")) }
        },
        dismissButton = { TextButton({ confirmShare = false }) { Text(tr("إلغاء", "Cancel")) } },
    )

    vm.statsText?.let { t ->
        ZDialog(
            onDismissRequest = { vm.closeStats() },
            title = { Text(tr("إحصائيات الأسبوع", "Weekly statistics")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("الأرقام للكراشات اللي حصلت والمراقبة أو اللوج الحي شغالين بس.", "The numbers only count crashes that happened while monitoring or the live log was on."), fontSize = ZSize.Body)
                    Text(t)
                }
            },
            confirmButton = { TextButton({ vm.closeStats() }) { Text(tr("إغلاق", "Close")) } },
        )
    }

    vm.beforeText?.let { t ->
        ZDialog(
            onDismissRequest = { vm.closeBefore() },
            title = { Text(tr("آخر دقيقة قبل المشكلة", "The last minute before the problem")) },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState(Int.MAX_VALUE))) {
                        Text(t, fontFamily = LogMono, fontSize = ZSize.Caption)
                    }
                }
            },
            confirmButton = { TextButton({ vm.closeBefore() }) { Text(tr("إغلاق", "Close")) } },
            dismissButton = { TextButton({ clip.setText(AnnotatedString(Redact.apply(t))) }) { Text(tr("انسخ", "Copy")) } },
        )
    }
}
