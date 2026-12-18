package com.projectzest.files

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Runs the Auto-organize rules and the Deep cleaner on a schedule (every day or every week) through WorkManager,
 * so they do not have to be opened by hand. Same code as the buttons: [Organize.run] and [DeepClean.clean], so the same safety
 * rules apply (only the paths DeepClean.isSafe allows, the keep list, name clashes become "name (1).ext").
 *
 * The deep clean needs root and runs only while root mode is on (it was on when the app was closed) and is not protected by
 * "protect root" (that setting asks for the screen lock, which a background job cannot). Every run is written to the audit log.
 */
object ScheduledClean {
    const val WORK = "zile-scheduled-clean"
    const val K_ON = "sched_on"
    const val K_DAYS = "sched_days"
    const val K_ORG = "sched_org"
    const val K_DEEP = "sched_deep"
    const val K_LAST = "sched_last"

    data class Cfg(val on: Boolean, val days: Int, val organize: Boolean, val deep: Boolean)

    /** Only a day or a week; anything else in the saved file becomes a week. */
    fun clampDays(d: Int): Int = if (d == 1) 1 else 7

    fun cfg(p: SharedPreferences) = Cfg(
        on = p.getBoolean(K_ON, false), days = clampDays(p.getInt(K_DAYS, 7)),
        organize = p.getBoolean(K_ORG, true), deep = p.getBoolean(K_DEEP, false),
    )

    /** What one run does. Deep clean is left out unless root mode is on and not protected; organize is left out without rules. */
    fun steps(c: Cfg, ruleCount: Int, rootAllowed: Boolean): List<String> = buildList {
        if (!c.on) return@buildList
        if (c.organize && ruleCount > 0) add("organize")
        if (c.deep && rootAllowed) add("deep-clean")
    }

    fun save(ctx: Context, c: Cfg) {
        ctx.getSharedPreferences("state", Context.MODE_PRIVATE).edit()
            .putBoolean(K_ON, c.on).putInt(K_DAYS, clampDays(c.days)).putBoolean(K_ORG, c.organize).putBoolean(K_DEEP, c.deep).apply()
        apply(ctx, c)
    }

    /** Arms or cancels the periodic work. UPDATE keeps the old timing when only the options changed. */
    fun apply(ctx: Context, c: Cfg) {
        val wm = WorkManager.getInstance(ctx.applicationContext)
        if (!c.on || (!c.organize && !c.deep)) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<ScheduledCleanWorker>(clampDays(c.days).toLong(), TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun summary(moved: Int, freedKb: Long): String = when {
        moved > 0 && freedKb > 0 -> "$moved files organized, ${freedKb / 1024} MB of cache cleaned"
        moved > 0 -> "$moved files organized"
        freedKb > 0 -> "${freedKb / 1024} MB of cache cleaned"
        else -> ""
    }
}

class ScheduledCleanWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        val p = ctx.getSharedPreferences("state", Context.MODE_PRIVATE)
        val c = ScheduledClean.cfg(p)
        if (!c.on) return Result.success()
        val rules = (p.getString("organize", "") ?: "").split("\n").mapNotNull { Organize.parse(it) }
        val rootAllowed = p.getBoolean("rootOn", false) && !p.getBoolean("rootProtect", false)
        val steps = ScheduledClean.steps(c, rules.size, rootAllowed)
        var moved = 0
        var freedKb = 0L
        try {
            if ("organize" in steps) {
                for (r in rules) {
                    val (n, errs) = Organize.run(r, false)
                    moved += n
                    Audit.add(ctx, false, "scheduled-organize", "${r.src} -> ${r.dest}: $n moved", errs.firstOrNull())
                }
            }
            if ("deep-clean" in steps) {
                val keep = (p.getString("cleanKeep", "") ?: "").split("\n").filter { it.isNotBlank() }
                val items = DeepClean.scan(true).filter { !DeepClean.excluded(it.path, keep) }
                if (items.isNotEmpty()) {
                    val err = DeepClean.clean(items, trim = false)
                    if (err == null) freedKb = DeepClean.total(items)
                    Audit.add(ctx, true, "scheduled-clean", "${items.size} items, ${DeepClean.total(items) / 1024} MB", err)
                }
            }
        } catch (e: Exception) {
            Audit.add(ctx, false, "scheduled-clean", "failed", e.message ?: e.javaClass.simpleName)
            return Result.retry()
        }
        p.edit().putLong(ScheduledClean.K_LAST, System.currentTimeMillis()).apply()
        val text = ScheduledClean.summary(moved, freedKb)
        if (text.isNotEmpty()) Watch.notify(ctx, 7200, tr("Scheduled clean-up done", "التنضيف المجدول خلص"), text, if (freedKb > 0) Sub.CLEAN else Sub.ORGANIZE, null)
        return Result.success()
    }
}

/** The switch and options, shown on top of the Auto-organize and Deep cleaner screens. */
@Composable
internal fun ScheduleCard(vm: FilesViewModel) {
    val ctx = LocalContext.current
    val p = remember { ctx.getSharedPreferences("state", Context.MODE_PRIVATE) }
    var c by remember { mutableStateOf(ScheduledClean.cfg(p)) }
    fun update(n: ScheduledClean.Cfg) { c = n; ScheduledClean.save(ctx, n) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Run on a schedule", "شغّلها بجدول"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = c.on, onCheckedChange = { update(c.copy(on = it)) })
            }
            if (c.on) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = c.days == 1, onClick = { update(c.copy(days = 1)) }, label = { Text(tr("Every day", "كل يوم")) })
                    FilterChip(selected = c.days == 7, onClick = { update(c.copy(days = 7)) }, label = { Text(tr("Every week", "كل أسبوع")) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = c.organize, onClick = { update(c.copy(organize = !c.organize)) }, label = { Text(tr("Organize rules", "قواعد التنظيم")) })
                    FilterChip(selected = c.deep && vm.rootMode, enabled = vm.rootMode, onClick = { update(c.copy(deep = !c.deep)) }, label = { Text(tr("Deep clean (root)", "تنضيف عميق (روت)")) })
                }
                Text(
                    tr("Runs in the background when the battery is not low. The deep clean only runs while root mode is on and \"protect root\" is off. Every run is added to the audit log.",
                        "بيشتغل في الخلفية لما البطارية مش واطية. التنضيف العميق بيشتغل بس لما وضع الروت شغّال و\"حماية الروت\" مقفولة. كل تشغيل بيتسجل في سجل العمليات."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
