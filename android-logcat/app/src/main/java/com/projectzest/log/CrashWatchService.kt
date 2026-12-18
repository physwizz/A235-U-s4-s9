package com.projectzest.log

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * خدمة أمامية (Foreground) بتسمع اللوج الحي (LiveLog) وتعمل إشعار لكل كراش/ANR جديد حتى لو التطبيق مقفول.
 * محتاجة READ_LOGS (نفس الأمر adb) أو وضع الروت، وإذن الإشعارات على أندرويد 13+.
 */
class CrashWatchService : Service() {
    companion object {
        const val EXTRA_SHOW_LIVE = "show_live"
        private const val ACTION_STOP = "com.projectzest.log.STOP_WATCH"
        private const val ACTION_MUTE = "com.projectzest.log.MUTE"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_ID = "id"
        private const val CH_WATCH = "watch"
        private const val CH_CRASH = "crash"
        private const val ID_FG = 1

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, CrashWatchService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, CrashWatchService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        RulesStore.ensureLoaded(this)   // الخدمة ممكن تشتغل والتطبيق مقفول، فنحمّل القواعد هنا كمان
        Root.init(this)                 // وضع الروت: اللوج الحي بيشتغل بـ su فيشوف كل التطبيقات
        CrashBoard.attach(this)
        // التسجيل خام (من غير Redact): بنمسح اللي أقدم من ٧ أيام كل ما الخدمة تشتغل
        runCatching { CrashBoard.recording(this).purgeOlderThan(RECORDING_MAX_AGE_MS) }
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_MUTE) {
            CrashBoard.mute(this, intent.getStringExtra(EXTRA_PKG).orEmpty())
            NotificationManagerCompat.from(this).cancel(intent.getIntExtra(EXTRA_ID, 0))
            if (!started) stopSelf()
            return if (started) START_STICKY else START_NOT_STICKY
        }
        // بنتنده تاني لما التسجيل يتفعّل/يتقفل: نطبّق الإعداد ونحدّث نص الإشعار
        val record = CrashBoard.recordEnabled(this)
        LiveLog.sink?.flush()
        LiveLog.sink = if (record) CrashBoard.recording(this) else null
        val n = foregroundNotification(record)
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID_FG, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID_FG, n)
        if (!started) {
            started = true
            _running.value = true
            LiveLog.start("service")
            scope.launch { LiveLog.events.collect { onEvent(it) } }
            CrashWidget.refresh(this)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        LiveLog.sink = null
        LiveLog.stop("service")
        CrashBoard.recording(this).close()
        CrashWidget.refresh(this)
        _running.value = false
        started = false
        super.onDestroy()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_WATCH, tr("المراقبة", "Monitoring"), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_CRASH, tr("تنبيهات الكراش", "Crash alerts"), NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openApp(): PendingIntent {
        val i = Intent(this, MainActivity::class.java)
            .putExtra(EXTRA_SHOW_LIVE, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun foregroundNotification(record: Boolean): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CrashWatchService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH_WATCH)
            .setSmallIcon(R.drawable.ic_tile)
            .setColor(accentArgb(this))
            .setContentTitle(tr("Zest Log بيراقب اللوج", "Zest Log is watching the log"))
            .setContentText(if (record) tr("بيسجّل في ملفات وهيبعتلك إشعار عند الكراش", "Recording to files and will notify you on a crash") else tr("هيبعتلك إشعار لما يحصل كراش أو ANR", "Will notify you when a new crash or ANR happens"))
            .setOngoing(true)
            .setContentIntent(openApp())
            .addAction(0, tr("وقّف", "Stop"), stop)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun onEvent(ev: LiveLog.Event) {
        val nm = NotificationManagerCompat.from(this)
        if (!nm.areNotificationsEnabled()) return
        val filter = CrashBoard.filter(this)
        for (f in ev.fresh.filter { filter.allows(it.pkg) }.take(3)) {
            val who = f.pkg.ifBlank { tr("تطبيق", "App") }
            val id = "${f.sig}@${f.time}".hashCode()
            val b = NotificationCompat.Builder(this, CH_CRASH)
                .setSmallIcon(R.drawable.ic_tile)
                .setColor(0xFFEF4444.toInt())
                .setContentTitle("⚠ ${f.kind}")
                .setContentText("$who: ${f.title}")
                .setStyle(NotificationCompat.BigTextStyle().bigText("$who\n${f.title}\n${f.why}"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openApp())
            if (f.time.isNotBlank()) {
                val i = Intent(this, MainActivity::class.java).putExtra(EXTRA_BEFORE, f.time)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                b.addAction(0, tr("اللي حصل قبله", "What happened before"), PendingIntent.getActivity(
                    this, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            if (f.pkg.isNotBlank()) {
                val i = Intent(this, CrashWatchService::class.java).setAction(ACTION_MUTE)
                    .putExtra(EXTRA_PKG, f.pkg).putExtra(EXTRA_ID, id)
                b.addAction(0, tr("اكتم التطبيق", "Mute this app"), PendingIntent.getService(
                    this, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            nm.notify(id, b.build())
        }
    }
}
