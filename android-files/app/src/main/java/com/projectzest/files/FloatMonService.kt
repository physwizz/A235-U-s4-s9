package com.projectzest.files

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView

/**
 * Floating performance monitor (idea 55): a small draggable box over every app with FPS, CPU, RAM and temperature.
 * RAM and battery temperature work without root. CPU (/proc/stat is blocked for apps on Android 8+), CPU temperature and FPS need root.
 * Started by hand from the tool screen only; the notification has a Stop button.
 */
class FloatMonService : Service() {
    companion object {
        @Volatile var running = false
        const val ACTION_STOP = "com.projectzest.files.action.STOP_MONITOR"
        const val CHANNEL = "zest_monitor"
        private const val NOTIF_ID = 4155
    }

    private val ui = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var view: TextView? = null
    private var worker: Thread? = null
    @Volatile private var stopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        val o = FloatMon.Opts(
            cpu = intent?.getBooleanExtra(FloatMon.K_CPU, true) ?: true,
            ram = intent?.getBooleanExtra(FloatMon.K_RAM, true) ?: true,
            temp = intent?.getBooleanExtra(FloatMon.K_TEMP, true) ?: true,
            fps = intent?.getBooleanExtra(FloatMon.K_FPS, false) ?: false,
            root = intent?.getBooleanExtra("root", false) ?: false,
        )
        if (!canDraw()) { stopSelf(); return START_NOT_STICKY }
        goForeground()
        if (!addView()) { stopSelf(); return START_NOT_STICKY }
        running = true
        stopped = false
        worker = Thread { loop(o) }.also { it.isDaemon = true; it.start() }
        return START_NOT_STICKY
    }

    private fun canDraw() = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)

    private fun goForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Floating monitor", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, FloatMonService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        val n = b.setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(tr("Floating monitor is on", "المراقب العائم شغال"))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, tr("Stop", "إيقاف"), stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, 0x40000000)   // FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else startForeground(NOTIF_ID, n)
    }

    private fun addView(): Boolean {
        val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setPadding(16, 8, 16, 8)
            background = GradientDrawable().apply { setColor(0xB0000000.toInt()); cornerRadius = 16f }
            text = "..."
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 120 }
        // drag with one finger; it never takes keyboard focus, so the app underneath keeps working
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        tv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> { lp.x = sx + (e.rawX - tx).toInt(); lp.y = sy + (e.rawY - ty).toInt(); runCatching { w.updateViewLayout(tv, lp) } }
            }
            true
        }
        return try { w.addView(tv, lp); wm = w; view = tv; true } catch (e: Exception) { false }
    }

    private fun memory(): Pair<Long, Long> {
        val mi = ActivityManager.MemoryInfo()
        (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return ((mi.totalMem - mi.availMem) / 1048576) to (mi.totalMem / 1048576)
    }

    private fun batteryTemp(): Double? {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        return FloatMon.batteryTemp(i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0))
    }

    private fun loop(o: FloatMon.Opts) {
        var prev: FloatMon.CpuTimes? = null
        var layer: String? = null
        var tick = 0
        while (!stopped) {
            var cpu: Int? = null; var temp: Double? = if (o.temp) batteryTemp() else null; var fps: Int? = null
            if (o.root) {
                if (o.fps && tick % FloatMon.LAYER_REFRESH_TICKS == 0) {
                    val f = FloatMon.sections(Shell.run(FloatMon.FIND_SCRIPT, true).out)
                    val pkg = f["FOCUS"]?.let { FloatMon.focusPackage(it) }
                    layer = if (pkg != null) FloatMon.pickLayer(f["LAYERS"].orEmpty(), pkg) else null
                }
                val script = FloatMon.script(o, layer)
                if (script.isNotEmpty()) {
                    val s = FloatMon.sections(Shell.run(script, true).out)
                    s["CPU"]?.let { val now = FloatMon.parseCpu(it); cpu = FloatMon.cpuPercent(prev, now); prev = now }
                    s["THERM"]?.let { t -> FloatMon.parseCpuTemp(t)?.let { temp = it } }
                    s["FPS"]?.let { fps = FloatMon.parseFps(it) }
                }
            }
            val (used, total) = if (o.ram) memory() else (null to null)
            val text = FloatMon.line(o, FloatMon.Snap(cpu, used, total, temp, fps))
            ui.post { view?.text = text }
            tick++
            try { Thread.sleep(FloatMon.INTERVAL_MS) } catch (e: InterruptedException) { break }
        }
    }

    override fun onDestroy() {
        stopped = true
        worker?.interrupt()
        running = false
        view?.let { v -> runCatching { wm?.removeView(v) } }
        view = null
        super.onDestroy()
    }
}
