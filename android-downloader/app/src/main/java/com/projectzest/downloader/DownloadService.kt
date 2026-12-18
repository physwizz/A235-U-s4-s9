package com.projectzest.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Foreground Service: وظيفته الوحيدة إن النظام ميقتلش التطبيق والتحميل شغّال. الشغل الفعلي في Downloads. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeRenewer: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // زرار "إلغاء الكل" في الإشعار. بعد الإلغاء القايمة مبقاش فيها شغّال فالـ watcher تحت بيقفل الخدمة.
        if (intent?.action == ACTION_CANCEL_ALL) Downloads.cancelAll()
        goForeground(Notifier.progress(this, 1, 0, true))
        if (wakeLock == null) {
            // قفل بمهلة قصيرة بيتجدّد طول ما الخدمة شغّالة، بدل قفل ثابت 3 ساعات بيخلص في نص تحميل طويل
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zest:download")
                .apply { setReferenceCounted(false); acquire(WAKE_TIMEOUT_MS) }
            wakeRenewer = scope.launch {
                while (true) {
                    delay(WAKE_RENEW_MS)
                    wakeLock?.acquire(WAKE_TIMEOUT_MS) // مش reference-counted: بيمدّ المهلة بس
                }
            }
        }
        if (watcher == null) {
            watcher = scope.launch {
                Downloads.items.collect { list ->
                    val active = list.filter { it.status.active }
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        val avg = active.map { it.progress }.average().toInt()
                        val indeterminate = active.all { it.status != Status.DOWNLOADING }
                        goForeground(Notifier.progress(this@DownloadService, active.size, avg, indeterminate))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    // استدعاء startForeground تاني بيحدّث الإشعار، فبنستخدمه للبداية والتحديث
    private fun goForeground(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, Notifier.ID_PROGRESS, n, type)
    }

    /**
     * أندرويد 15+: خدمة dataSync ليها حد زمني (حوالي 6 ساعات في اليوم). لازم نوقف الخدمة هنا وإلا التطبيق بيكراش.
     * التحميلات بتتوقف مؤقتًا (الملفات الجزئية بتفضل) والمستخدم بيقدر يكمّلها من الإشعار أو التطبيق.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        handleTimeout()
    }

    override fun onTimeout(startId: Int) {
        handleTimeout()
    }

    private fun handleTimeout() {
        Downloads.pauseAll()
        Notifier.timedOut(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        wakeRenewer?.cancel()
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_CANCEL_ALL = "com.projectzest.downloader.CANCEL_ALL"
        private const val WAKE_TIMEOUT_MS = 15 * 60 * 1000L
        private const val WAKE_RENEW_MS = 10 * 60 * 1000L

        fun start(ctx: Context) {
            // من الخلفية (فحص الاشتراكات) أندرويد 12+ ممكن يرفض؛ التحميل بيكمّل في العملية الحالية على أي حال
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) } catch (_: Exception) {}
        }
    }
}

object Notifier {
    const val ID_PROGRESS = 4101
    private const val ID_SUMMARY = 4102
    private const val ID_TIMEOUT = 4103
    private const val CH_PROGRESS = "zest_dl_progress"
    private const val CH_DONE = "zest_dl_done"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PROGRESS, ctx.getString(R.string.notif_channel_progress), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_DONE, ctx.getString(R.string.notif_channel_done), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progress(ctx: Context, count: Int, pct: Int, indeterminate: Boolean): Notification =
        NotificationCompat.Builder(ctx, CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(ctx.getString(R.string.notif_downloading, count))
            .setProgress(100, pct.coerceIn(0, 100), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(ctx))
            .addAction(
                R.drawable.ic_stat_download, ctx.getString(R.string.notif_cancel_all),
                PendingIntent.getService(
                    ctx, 1, Intent(ctx, DownloadService::class.java).setAction(DownloadService.ACTION_CANCEL_ALL),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** اشتراك "إشعار بس": الضغطة بتبعت أحدث لينك للتطبيق كأنه اتشارك. */
    fun newVideos(ctx: Context, s: Subscription, latest: String, url: String, count: Int) {
        ensureChannels(ctx)
        val id = s.id.hashCode()
        val tap = PendingIntent.getActivity(
            ctx, id,
            Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, url).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(ctx.getString(R.string.notif_new_videos, s.title, count))
            .setContentText(latest)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    /** حد أندرويد الزمني للتحميل في الخلفية: التحميلات اتوقفت مؤقتًا ومحتاجة استكمال يدوي. */
    fun timedOut(ctx: Context) {
        ensureChannels(ctx)
        // زرار "استكمال الكل": بيفتح التطبيق في المقدمة (على حد علمي ده بيصفّر عدّاد الـ 6 ساعات، وبيسمح بتشغيل الخدمة تاني)
        // وبعدين MainActivity بتكمّل المتوقّف. لو التطبيق مقفول بـ PIN بيفتح بس.
        val resume = PendingIntent.getActivity(
            ctx, 2,
            Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_RESUME_ALL)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(ctx.getString(R.string.notif_timeout_title))
            .setContentText(ctx.getString(R.string.notif_timeout_text))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(R.drawable.ic_stat_download, ctx.getString(R.string.resume_all), resume)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_TIMEOUT, n) }
    }

    /** ضغطة على إشعار "خلص" بتفتح الملف نفسه (لو عندنا content://)، وإلا بتفتح التطبيق. */
    fun summary(ctx: Context, done: Int, failed: Int) {
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(ctx.getString(R.string.notif_summary_title))
            .setContentText(ctx.getString(R.string.notif_summary, done, failed))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_SUMMARY, n) }
    }

    fun done(ctx: Context, title: String, id: Int, savedUri: String? = null, kind: Kind = Kind.AUDIO) {
        val uri = savedUri?.let { Uri.parse(it) }?.takeIf { it.scheme == "content" }
        val tap = if (uri == null) openApp(ctx) else PendingIntent.getActivity(
            ctx, id,
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (kind == Kind.AUDIO) "audio/*" else "video/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(ctx.getString(R.string.notif_done))
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                if (uri != null) {
                    val send = Intent(Intent.ACTION_SEND).setType(if (kind == Kind.AUDIO) "audio/*" else "video/*")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    send.clipData = android.content.ClipData.newRawUri(title, uri)
                    val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addAction(
                        R.drawable.ic_stat_download, ctx.getString(R.string.share),
                        PendingIntent.getActivity(ctx, id, chooser, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                    )
                }
            }
            .build()
        // لو المستخدم رفض صلاحية الإشعارات، notify بيتجاهل أو بيرمي SecurityException
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}
