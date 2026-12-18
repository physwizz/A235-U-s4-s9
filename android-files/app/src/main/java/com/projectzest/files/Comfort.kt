package com.projectzest.files

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import java.util.Calendar
import kotlinx.coroutines.delay

/** Timed night mode, tighter density and result haptics. */
object Comfort {
    var night by mutableStateOf(false); private set
    var from by mutableIntStateOf(19); private set
    var to by mutableIntStateOf(6); private set
    var dense by mutableStateOf(false); private set
    var haptics by mutableStateOf(true); private set

    private fun prefs(c: Context) = c.getSharedPreferences("comfort", Context.MODE_PRIVATE)

    fun init(c: Context) {
        val p = prefs(c)
        night = p.getBoolean("night", false); from = p.getInt("from", 19); to = p.getInt("to", 6)
        dense = p.getBoolean("dense", false); haptics = p.getBoolean("haptics", true)
    }

    fun set(c: Context, night: Boolean = this.night, from: Int = this.from, to: Int = this.to, dense: Boolean = this.dense, haptics: Boolean = this.haptics) {
        this.night = night; this.from = from; this.to = to; this.dense = dense; this.haptics = haptics
        prefs(c).edit().putBoolean("night", night).putInt("from", from).putInt("to", to)
            .putBoolean("dense", dense).putBoolean("haptics", haptics).apply()
    }

    /** Handles ranges that cross midnight. */
    fun isNight(hour: Int, from: Int, to: Int) = if (from <= to) hour >= from && hour < to else hour >= from || hour < to
}

/** Null when the schedule is off, so the normal theme choice applies. */
@Composable
fun scheduledDark(): Boolean? {
    if (!Comfort.night) return null
    val hour by produceState(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        while (true) { value = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); delay(30_000) }
    }
    return Comfort.isNight(hour, Comfort.from, Comfort.to)
}

@Composable
fun ResultHaptics() {
    val view = LocalView.current
    val running = Transfers.jobs.filter { it.active }.map { it.id }.toSet()
    var before by remember { mutableStateOf(running) }
    LaunchedEffect(running) {
        val ended = Transfers.jobs.filter { it.id in before && it.id !in running }
        before = running
        if (!Comfort.haptics || Build.VERSION.SDK_INT < 30) return@LaunchedEffect
        if (ended.any { it.state == Transfers.State.FAILED }) view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        else if (ended.any { it.state == Transfers.State.DONE }) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, change)
    }
}

@Composable
fun ComfortSettings(vm: FilesViewModel) {
    val c = LocalContext.current
    SwitchRow(tr("Focus mode (hide root and developer tools)", "وضع التركيز (إخفاء أدوات الروت والمطورين)"), !vm.expert) { vm.expert = !it; vm.saveSettings() }
    SwitchRow(tr("Compact spacing", "عرض مضغوط"), Comfort.dense) { Comfort.set(c, dense = it) }
    SwitchRow(tr("Vibrate when a transfer ends", "اهتزاز عند انتهاء النقل"), Comfort.haptics) { Comfort.set(c, haptics = it) }
    SwitchRow(tr("Dark at set hours", "الوضع الداكن في ساعات محددة"), Comfort.night) { Comfort.set(c, night = it) }
    if (Comfort.night) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Comfort.set(c, from = (Comfort.from + 1) % 24) }) { Text(tr("From ", "من ") + "${Comfort.from}:00") }
            OutlinedButton(onClick = { Comfort.set(c, to = (Comfort.to + 1) % 24) }) { Text(tr("To ", "إلى ") + "${Comfort.to}:00") }
        }
    }
}
