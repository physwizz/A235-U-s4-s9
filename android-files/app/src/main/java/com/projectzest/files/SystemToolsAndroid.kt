package com.projectzest.files

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.StatFs
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.concurrent.thread

// ============================================================================ data usage (NetworkStatsManager)
object NetStats {
    data class Traffic(val wifi: Long, val mobile: Long) {
        val total: Long get() = wifi + mobile
    }

    /** "Usage access" (PACKAGE_USAGE_STATS) is an app-op: pm grant alone is not enough on every ROM, so ask the app-op. */
    fun hasAccess(ctx: Context): Boolean = try {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    /** Bytes per uid between [from] and [to]. Mobile data is read with a null subscriber id (all SIMs), which works on Android 10+; older versions may return 0. */
    fun query(ctx: Context, from: Long, to: Long): Map<Int, Traffic> {
        val mgr = ctx.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager ?: return emptyMap()
        val wifi = HashMap<Int, Long>()
        val mobile = HashMap<Int, Long>()
        fun collect(type: Int, into: MutableMap<Int, Long>) {
            val st = try { mgr.querySummary(type, null, from, to) } catch (e: Exception) { return }
            try {
                val b = NetworkStats.Bucket()
                while (st.hasNextBucket()) {
                    st.getNextBucket(b)
                    into[b.uid] = (into[b.uid] ?: 0L) + b.rxBytes + b.txBytes
                }
            } finally { st.close() }
        }
        @Suppress("DEPRECATION") collect(ConnectivityManager.TYPE_WIFI, wifi)
        @Suppress("DEPRECATION") collect(ConnectivityManager.TYPE_MOBILE, mobile)
        return (wifi.keys + mobile.keys).associateWith { Traffic(wifi[it] ?: 0L, mobile[it] ?: 0L) }
    }

    /** uid -> package name (first package of a shared uid). */
    fun uidNames(ctx: Context): Map<Int, String> {
        val m = HashMap<Int, String>()
        @Suppress("DEPRECATION")
        for (a in ctx.packageManager.getInstalledApplications(0)) m.putIfAbsent(a.uid, a.packageName)
        return m
    }
}

// ============================================================================ private DNS
object PrivateDnsIo {
    fun supported() = Build.VERSION.SDK_INT >= 28

    fun read(ctx: Context): PrivateDns.State {
        val cr = ctx.contentResolver
        return PrivateDns.normalize(Settings.Global.getString(cr, PrivateDns.MODE_KEY), Settings.Global.getString(cr, PrivateDns.HOST_KEY))
    }

    /** null = done. Uses WRITE_SECURE_SETTINGS (granted by the Companion module); falls back to root when the grant is missing. */
    fun write(ctx: Context, s: PrivateDns.State): String? {
        if (!supported()) return tr("Private DNS needs Android 9 or newer", "الـ Private DNS محتاج أندرويد 9 أو أحدث")
        if (s.mode == PrivateDns.HOSTNAME && s.host == null) return tr("Invalid host name", "اسم المضيف غير صالح")
        return try {
            val cr = ctx.contentResolver
            var ok = true
            if (s.mode == PrivateDns.HOSTNAME) ok = Settings.Global.putString(cr, PrivateDns.HOST_KEY, s.host)
            ok = ok && Settings.Global.putString(cr, PrivateDns.MODE_KEY, if (s.mode == PrivateDns.HOSTNAME) PrivateDns.HOSTNAME else s.mode)
            if (ok) null else tr("The system refused the change", "النظام رفض التغيير")
        } catch (e: SecurityException) {
            val r = Shell.run(PrivateDns.commands(s), true)
            if (r.ok) null else tr("No permission: grant WRITE_SECURE_SETTINGS (Zile Companion) or turn on root", "مفيش صلاحية: اديه WRITE_SECURE_SETTINGS (من Zile Companion) أو شغّل الروت")
        }
    }
}

/** Quick Settings tile: one tap moves to the next DNS in the list (Off, Cloudflare, Google, AdGuard). The full list is in the app. */
class PrivateDnsTile : TileService() {
    private fun refresh() {
        val t = qsTile ?: return
        val s = if (PrivateDnsIo.supported()) PrivateDnsIo.read(this) else PrivateDns.State(PrivateDns.OFF, null)
        t.label = "DNS: " + PrivateDns.label(s)
        t.state = if (s.mode == PrivateDns.HOSTNAME) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.updateTile()
    }

    override fun onStartListening() = refresh()

    override fun onClick() {
        val ctx = applicationContext
        val next = PrivateDns.next(PrivateDnsIo.read(ctx))
        thread {
            val e = PrivateDnsIo.write(ctx, next)
            Handler(Looper.getMainLooper()).post {
                if (e != null) Toast.makeText(ctx, e, Toast.LENGTH_LONG).show()
                refresh()
            }
        }
    }
}

// ============================================================================ background checks: low space + data limits
object Watch {
    const val JOB_ID = 1101
    const val CHANNEL = "zile_alerts"
    private const val PREFS = "state"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun needed(ctx: Context): Boolean {
        val p = prefs(ctx)
        return p.getBoolean(LowSpace.K_ON, false) || NetUsage.parseLimits(p.getString(NetUsage.K_LIMITS, null)).isNotEmpty()
    }

    /** Arms (or cancels) the 15-minute job. Safe to call often. */
    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (!needed(ctx)) { js.cancel(JOB_ID); return }
        if (js.allPendingJobs.any { it.id == JOB_ID }) return
        val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, ZileWatchJob::class.java))
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        try { js.schedule(info) } catch (e: Exception) {
            // persisted jobs need RECEIVE_BOOT_COMPLETED; without it, try again without surviving a reboot
            runCatching { js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, ZileWatchJob::class.java)).setPeriodic(15 * 60 * 1000L).build()) }
        }
    }

    private fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal fun notify(ctx: Context, id: Int, title: String, text: String, tool: Sub, actionLabel: String?) {
        if (!canNotify(ctx)) return
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Zile alerts", "تنبيهات Zile"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(WidgetKit.EXTRA_TOOL, tool.name)
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(true)
        if (actionLabel != null) b.addAction(0, actionLabel, pi)
        try { NotificationManagerCompat.from(ctx).notify(id, b.build()) } catch (_: SecurityException) { }
    }

    fun run(ctx: Context) {
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        if (p.getBoolean(LowSpace.K_ON, false)) {
            val free = try { StatFs(Environment.getExternalStorageDirectory().path).availableBytes } catch (e: Exception) { -1L }
            val mb = p.getLong(LowSpace.K_MB, LowSpace.DEFAULT_MB)
            if (free >= 0 && LowSpace.shouldNotify(free, mb, p.getLong(LowSpace.K_LAST, 0L), now)) {
                p.edit().putLong(LowSpace.K_LAST, now).apply()
                notify(
                    ctx, 7001, tr("Storage is almost full", "المساحة قربت تخلص"),
                    tr("${NetUsage.fmt(free)} free. Tap to clean up.", "فاضل ${NetUsage.fmt(free)}. اضغط عشان تنظّف."),
                    Sub.CLEAN, tr("Clean now", "نظّف الآن"),
                )
            }
        }
        val limits = NetUsage.parseLimits(p.getString(NetUsage.K_LIMITS, null))
        if (limits.isNotEmpty() && NetStats.hasAccess(ctx)) checkLimits(ctx, limits, now)
    }

    private fun checkLimits(ctx: Context, limits: Map<String, NetUsage.Limit>, now: Long) {
        val p = prefs(ctx)
        val dayFrom = NetUsage.dayStart(now)
        val monFrom = NetUsage.monthStart(now)
        val day = NetStats.query(ctx, dayFrom, now)
        val month = NetStats.query(ctx, monFrom, now)
        val alerted = HashSet(p.getStringSet(NetUsage.K_ALERTED, emptySet()) ?: emptySet())
        // forget alerts of earlier days and months
        alerted.removeAll { !((it.contains(":day:") && it.endsWith(":$dayFrom")) || (it.contains(":month:") && it.endsWith(":$monFrom"))) }
        var n = 0
        for (l in limits.values) {
            val uid = try { @Suppress("DEPRECATION") ctx.packageManager.getApplicationInfo(l.pkg, 0).uid } catch (e: Exception) { continue }
            val over = NetUsage.exceeded(l, day[uid]?.mobile ?: 0L, month[uid]?.mobile ?: 0L)
            for (period in over) {
                val key = NetUsage.alertKey(l.pkg, period, now)
                if (!alerted.add(key)) continue
                val label = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(l.pkg, 0)).toString() }.getOrDefault(l.pkg)
                val used = NetUsage.fmt((if (period == "day") day[uid]?.mobile else month[uid]?.mobile) ?: 0L)
                notify(
                    ctx, 7100 + (n++ % 50),
                    tr("Data limit reached: $label", "وصل حد الإنترنت: $label"),
                    if (period == "day") tr("$used of mobile data today.", "استهلك $used من بيانات الموبايل النهارده.")
                    else tr("$used of mobile data this month.", "استهلك $used من بيانات الموبايل الشهر ده."),
                    Sub.NETUSAGE, null,
                )
            }
        }
        p.edit().putStringSet(NetUsage.K_ALERTED, alerted).apply()
    }
}

class ZileWatchJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        val ctx = applicationContext
        thread {
            try { Watch.run(ctx) } catch (_: Exception) { } finally { jobFinished(params, false) }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}

// ============================================================================ QR code (zxing core, no camera code: scan with any scanner, paste the text)
object QrCode {
    fun bitmap(text: String, size: Int): Bitmap? = try {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "ISO-8859-1",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to 2,
        )
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val px = IntArray(m.width * m.height)
        for (y in 0 until m.height) for (x in 0 until m.width) px[y * m.width + x] = if (m.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
    } catch (e: Exception) { null }
}
