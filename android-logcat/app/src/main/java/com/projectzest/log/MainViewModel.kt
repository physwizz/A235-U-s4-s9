package com.projectzest.log

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** كل حالة الشاشة هنا عشان النتائج ما تضيعش عند تدوير الشاشة أو تغيير الثيم. */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    class AiDraft(val finding: Finding, val text: String, val mode: String = "ai")

    private val ctx: Context = app.applicationContext
    val history = History(ctx)
    private val prefs = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    /** المفاتيح الحساسة (AI، GitHub token، webhook) مشفّرة بـ Keystore؛ القيم القديمة بتتنقل أول مرة. */
    private val secrets = SecretStore(PrefsKeyValue(prefs), KeystoreCrypto()).also { it.migrate("ai_key", "gh_token", "webhook") }

    var results by mutableStateOf<List<Finding>?>(null); private set
    var isNew by mutableStateOf<Set<String>>(emptySet()); private set
    var fixed by mutableStateOf<List<String>>(emptyList()); private set
    var note by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set

    var filterQ by mutableStateOf("")
    var label by mutableStateOf("")
    var sort by mutableStateOf(SortMode.SEVERITY)
    var group by mutableStateOf<String?>(null)

    var retrace by mutableStateOf<Retrace?>(null); private set
    private val symbolizer = Symbolizer()
    var symLibs by mutableIntStateOf(0); private set
    var rulesActive by mutableIntStateOf(0); private set
    var rulesUser by mutableIntStateOf(0); private set
    var liveScreen by mutableStateOf(false); private set
    /**
     * التبويب الحالي: 0 تحليل، 1 مراقبة، 2 الأرشيف، 3 الإعدادات.
     * بيبدأ بآخر تبويب اختاره المستخدم من شريط التنقل ([selectTab])؛ الانتقالات التلقائية (إشعار، نتيجة…) مش بتتحفظ.
     */
    var tab by mutableIntStateOf(prefs.getInt("last_tab2", 0).coerceIn(0, 4))
    fun selectTab(i: Int) { tab = i; prefs.edit().putInt("last_tab2", i).apply() }

    /** عناوين التطبيقات المطوية في قايمة النتايج (التجميع حسب الـ package). */
    val collapsedPkgs = mutableStateListOf<String>()
    fun togglePkg(p: String) { if (!collapsedPkgs.remove(p)) collapsedPkgs.add(p) }
    /** أول تشغيل: بعد "تخطّي" كارت الخطوتين مبيرجعش. */
    var onboardDone by mutableStateOf(prefs.getBoolean("onboard_done", false)); private set
    fun skipOnboarding() { onboardDone = true; prefs.edit().putBoolean("onboard_done", true).apply() }

    var search by mutableStateOf("")
    var pkgFilter by mutableStateOf<String?>(null)
    // الافتراضي داكن (2) زي تطبيق الموقع؛ 0 نظام، 1 فاتح، 3 أسود كامل
    var langMode by mutableIntStateOf(prefs.getInt("lang", Lang.AUTO)); private set
    fun setLang(m: Int) {
        langMode = m; prefs.edit().putInt("lang", m).apply()
        Lang.apply(m, java.util.Locale.getDefault().language)
        group = null
        CrashWidget.refresh(ctx)
    }

    var themeMode by mutableIntStateOf(prefs.getInt("theme", 2)); private set
    fun setTheme(m: Int) { themeMode = m; prefs.edit().putInt("theme", m).apply(); CrashWidget.refresh(ctx) }
    var accent by mutableStateOf(prefs.getString("accent", "blue") ?: "blue"); private set
    var dynamicColor by mutableStateOf(prefs.getBoolean("dynamic", false)); private set
    fun setDynamic(on: Boolean) { dynamicColor = on; prefs.edit().putBoolean("dynamic", on).apply() }
    fun chooseAccent(k: String) { accent = k; dynamicColor = false; prefs.edit().putString("accent", k).putBoolean("dynamic", false).apply(); CrashWidget.refresh(ctx) }
    // عرض مضغوط (كروت أصغر) والمشاكل المثبّتة (بتفضل في أول النتايج)
    var devMode by mutableStateOf(prefs.getBoolean("dev_mode", false)); private set
    fun changeDevMode(on: Boolean) { devMode = on; prefs.edit().putBoolean("dev_mode", on).apply() }
    var compact by mutableStateOf(prefs.getBoolean("compact", false)); private set
    fun changeCompact(on: Boolean) { compact = on; prefs.edit().putBoolean("compact", on).apply() }
    val pinned = mutableStateListOf<String>().also { it.addAll(prefs.getStringSet("pinned", emptySet()).orEmpty()) }
    fun togglePin(sig: String) {
        if (!pinned.remove(sig)) pinned.add(sig)
        prefs.edit().putStringSet("pinned", pinned.toSet()).apply()
    }
    /** رجوع من شاشة النتايج للرئيسية. */
    fun clearResults() { results = null; note = "" }
    /** نفس clearResults بس بترجّع دالة "تراجع" بتحط النتايج تاني. */
    fun clearResultsUndoable(): () -> Unit {
        val r = results; val n = isNew; val f = fixed; val nt = note
        clearResults()
        return { results = r; isNew = n; fixed = f; note = nt }
    }

    var webhookUrl: String
        get() = secrets.get("webhook")
        set(v) { secrets.put("webhook", v) }
    var ghRepo: String
        get() = prefs.getString("gh_repo", "").orEmpty()
        set(v) { prefs.edit().putString("gh_repo", v.trim()).apply() }
    var ghToken: String
        get() = secrets.get("gh_token")
        set(v) { if (v.isNotBlank()) secrets.put("gh_token", v) }

    /** إعدادات قابلة للنقل بين الأجهزة (من غير أي مفاتيح أو tokens). */
    fun exportSettings(): String = org.json.JSONObject()
        .put("ai_model", aiModel).put("theme", themeMode).put("accent", accent).put("webhook", webhookUrl).put("gh_repo", ghRepo).toString(2)

    fun importSettings(json: String) {
        try {
            val o = org.json.JSONObject(json.trim())
            if (o.has("ai_model")) aiModel = o.getString("ai_model")
            if (o.has("theme")) setTheme(o.getInt("theme").coerceIn(0, 7))
            if (o.has("accent")) chooseAccent(o.getString("accent"))
            if (o.has("webhook")) webhookUrl = o.getString("webhook")
            if (o.has("gh_repo")) ghRepo = o.getString("gh_repo")
            note = tr("اتستوردت الإعدادات (المفاتيح والـ tokens ما بتتنقلش).", "Settings imported (keys and tokens are not transferred).")
        } catch (e: Exception) { note = tr("النص ده مش إعدادات صالحة.", "This text isn't valid settings.") }
    }

    var aiDraft by mutableStateOf<AiDraft?>(null); private set
    val ai = mutableStateMapOf<String, String>()

    val aiKey: String get() = secrets.get("ai_key")
    var aiModel: String
        get() = prefs.getString("ai_model", Ai.DEFAULT_MODEL).orEmpty().ifBlank { Ai.DEFAULT_MODEL }
        set(v) { prefs.edit().putString("ai_model", v.trim().ifBlank { Ai.DEFAULT_MODEL }).apply() }

    // ---------------- Root ----------------
    var rootMode by mutableStateOf(false); private set
    /** بيتحدّث بعد ما ندّي الصلاحية بالروت (أو من الشاشة عند الفتح). */
    var logsGranted by mutableStateOf(hasReadLogs()); private set

    private fun hasReadLogs() =
        ctx.checkSelfPermission("android.permission.READ_LOGS") == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** المستخدم داس "اتأكد" في دليل READ_LOGS؟ (عشان رسالة "لسه" ما تظهرش قبل ما يجرّب). */
    var permChecked by mutableStateOf(false); private set

    /** إعادة قراءة حالة الصلاحية (بعد ما المستخدم يرجع من الكمبيوتر أو من الإعدادات). */
    fun refreshPermission() { logsGranted = hasReadLogs() }

    /** زرار "اتأكد" في دليل الصلاحية. */
    fun checkPermission() { logsGranted = hasReadLogs(); permChecked = true }

    fun toggleRoot() {
        if (rootMode) {
            Root.setEnabled(ctx, false)
            rootMode = false
            LiveLog.restart()
            note = tr("وضع الروت اتقفل.", "Root mode disabled.")
            return
        }
        viewModelScope.launch {
            busy = true
            note = tr("بطلب صلاحية root… وافق في نافذة Magisk/KernelSU.", "Requesting root permission… approve in the Magisk/KernelSU window.")
            val ok = withContext(Dispatchers.IO) { Root.check() }
            busy = false
            if (!ok) { note = tr("مفيش root، أو الطلب اترفض. اتأكد إن التطبيق مسموحله في Magisk/KernelSU.", "No root, or the request was denied. Make sure the app is allowed in Magisk/KernelSU."); return@launch }
            Root.setEnabled(ctx, true)
            rootMode = true
            LiveLog.restart()   // لو اللوج الحي أو المراقبة شغالين يتحولوا للروت على طول
            refreshBootLogger()
            note = tr("✓ وضع الروت مفعّل: logcat واللوج الحي والمراقبة وDropBox وأسباب الإنهاء بقوا بيشوفوا كل التطبيقات.", "✓ Root mode enabled: logcat, live log, monitoring, DropBox and exit reasons now see all apps.")
        }
    }

    /** pm grant READ_LOGS بالروت (بديل أمر adb). */
    fun grantLogsWithRoot() {
        viewModelScope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) { Root.grantReadLogs(ctx.packageName) }
            busy = false
            logsGranted = hasReadLogs()
            note = if (ok || logsGranted) tr("✓ اتدّت صلاحية READ_LOGS. اقفل التطبيق خالص وافتحه تاني عشان تتطبق على logcat.", "✓ READ_LOGS granted. Fully close the app and reopen it so it applies to logcat.")
            else tr("مقدرتش أدّي الصلاحية بالروت (الطلب اترفض أو مفيش su).", "Couldn't grant the permission with root (the request was denied or there is no su).")
        }
    }

    // ---------------- مسجّل الإقلاع (bootloop) ----------------
    /** null = لسه ما اتعرفش. */
    var bootLogger by mutableStateOf<Boolean?>(null); private set

    fun refreshBootLogger() {
        if (!rootMode) return
        viewModelScope.launch { bootLogger = withContext(Dispatchers.IO) { BootLog.installed() } }
    }

    fun toggleBootLogger() {
        if (busy) return
        viewModelScope.launch {
            busy = true
            val on = bootLogger == true
            note = withContext(Dispatchers.IO) { if (on) BootLog.uninstall() else BootLog.install(ctx) }
            bootLogger = withContext(Dispatchers.IO) { BootLog.installed() }
            busy = false
        }
    }

    /** بيحلل أحدث إقلاع فشل (من غير boot_completed)، ولو مفيش: الإقلاع اللي فات. */
    fun readBootLog() {
        viewModelScope.launch {
            busy = true
            val (bs, b, t) = withContext(Dispatchers.IO) {
                val bs = BootLog.boots()
                val b = BootLog.pick(bs)
                Triple(bs, b, b?.let { BootLog.read(it) })
            }
            busy = false
            if (b == null) {
                results = null
                note = tr("مفيش إقلاعات متسجلة لسه. ثبّت مسجّل الإقلاع واعمل ريستارت (لازم إقلاع واحد على الأقل بعد التثبيت).", "No boots recorded yet. Install the boot logger and restart (at least one boot is needed after installing).")
                return@launch
            }
            if (t.isNullOrBlank()) { results = null; note = tr("ملفات boot.${b.n} فاضية.", "boot.${b.n} files are empty."); return@launch }
            val failed = bs.count { !it.completed }
            val head = if (!b.completed) tr("⚠ إقلاع فشل (boot.${b.n}، بدأ ${b.started}). إقلاعات فشلت من آخر ${bs.size}: $failed. ", "⚠ A boot failed (boot.${b.n}, started ${b.started}). Failed boots in the last ${bs.size}: $failed. ")
            else tr("آخر ${bs.size} إقلاعات كمّلوا عادي؛ ده الإقلاع اللي فات (boot.${b.n}). ", "The last ${bs.size} boots completed normally; this is the previous boot (boot.${b.n}). ")
            doAnalyze(t, head)
        }
    }

    // ---------------- bugreport ----------------
    var bugPct by mutableStateOf<Int?>(null); private set
    var bugStartMs = 0L; private set
    private var bugCancelled = false
    fun cancelBugreport() { bugCancelled = true; Root.cancelBugreport() }

    fun captureBugreport() {
        if (busy) return
        viewModelScope.launch {
            busy = true
            note = tr("بيجهّز bugreport… ده بياخد من دقيقة لـ 3، سيب التطبيق مفتوح.", "Preparing bugreport… this takes 1 to 3 minutes, keep the app open.")
            bugCancelled = false; bugStartMs = System.currentTimeMillis(); bugPct = 0
            val r = withContext(Dispatchers.IO) {
                Root.bugreport { pct -> viewModelScope.launch { bugPct = pct; note = tr("بيجهّز bugreport… $pct%", "Preparing bugreport… $pct%") } }
            }
            val path = r.path
            bugPct = null
            if (path == null) { busy = false; results = null; note = if (bugCancelled) tr("اتلغى الـ bugreport.", "The bugreport was cancelled.") else tr("الـ bugreport فشل: ${r.error}", "The bugreport failed: ${r.error}"); return@launch }
            note = tr("بيقرا الـ bugreport…", "Reading the bugreport…")
            val t = withContext(Dispatchers.IO) { Root.readBugreport(path) }
            busy = false
            if (t.isNullOrBlank()) { results = null; note = tr("مقدرتش أقرا الـ bugreport ($path).", "Couldn't read the bugreport ($path).") }
            else doAnalyze(t, tr("(bugreport، الملف: $path) ", "(bugreport, file: $path) "))
        }
    }

    // ---------------- أكشن على التطبيق اللي وقع ----------------
    fun actionPkg(f: Finding): String? = Root.actionablePkg(f.pkg, ctx.packageName)

    /** action = stop أو cache أو clear (الأخيرة بعد تأكيد من الشاشة). */
    fun appAction(pkg: String, action: String) {
        viewModelScope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) {
                when (action) {
                    "stop" -> Root.forceStop(pkg)
                    "cache" -> Root.clearCache(pkg)
                    "clear" -> Root.clearData(pkg)
                    else -> false
                }
            }
            busy = false
            val what = when (action) { "stop" -> tr("إيقاف", "Force stop"); "cache" -> tr("مسح الكاش لـ", "Clear cache for"); else -> tr("مسح بيانات", "Clear data of") }
            note = if (ok) "✓ $what $pkg" else tr("فشل $what $pkg (اتأكد من الروت).", "Couldn't $what $pkg (make sure root is granted).")
        }
    }

    init {
        Root.init(ctx)
        rootMode = Root.enabled
        refreshBootLogger()
        LiveLog.symbols = symbolizer
        CrashBoard.attach(ctx)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { RulesStore.ensureLoaded(ctx) }
            syncRules()
        }
        // أي كراش اتلقط (من الشاشة أو من الخدمة) يظهر هنا
        viewModelScope.launch {
            LiveLog.events.collect { ev -> show(ev.findings, false, ev.lines, tr("⚠ كراش جديد اتلقط: ", "⚠ New crash captured: ")) }
        }
    }

    private fun syncRules() {
        rulesActive = RulesStore.activeCount
        rulesUser = RulesStore.userCount
    }

    fun say(msg: String) { note = msg }

    // ---------------- التحليل ----------------
    private fun show(r: List<Finding>, save: Boolean, lines: Int, prefix: String = "") {
        val pkg = Analyzer.mainPackage(r)
        val d = History.diff(history.lastFor(pkg), r)   // المقارنة مع آخر تحليل لنفس الـ package بس
        isNew = d.isNew
        fixed = d.fixed
        results = r
        group = null
        collapsedPkgs.clear()   // تحليل جديد: كل التطبيقات مفتوحة
        note = prefix + tr("$lines سطر، ${r.size} مشكلة", "$lines lines, ${r.size} issues") + (if (retrace != null) tr("، R8 مفعّل", ", R8 enabled") else "") +
            (if (symLibs > 0) tr("، رموز native مفعّلة", ", native symbols enabled") else "")
        if (save && r.isNotEmpty()) history.add(label, r, pkg)
    }

    fun analyze(raw: String, prefix: String = "") {
        viewModelScope.launch { doAnalyze(raw, prefix) }
    }

    /** لوج تجريبي للتعرّف على التطبيق من غير صلاحيات. مش بيتحفظ في الأرشيف. */
    fun analyzeSample() {
        viewModelScope.launch { doAnalyze(SampleLog.TEXT, tr("لوج تجريبي: ", "Sample log: "), save = false) }
    }

    private suspend fun doAnalyze(raw: String, prefix: String, save: Boolean = true) {
        if (raw.isBlank()) { note = tr("النص فاضي.", "The text is empty."); results = null; return }
        busy = true
        try {
            val q = filterQ
            val rt = retrace
            val sy = if (symLibs > 0) symbolizer else null
            val r = withContext(Dispatchers.Default) { Correlate.apply(Analyzer.analyze(raw, rt, sy, q)) }
            show(r, save, raw.count { it == '\n' } + 1, prefix)
        } finally { busy = false }
    }

    fun openUri(uri: Uri) {
        viewModelScope.launch {
            busy = true
            // bugreport.zip: بناخد الأقسام المهمة بس (الملف الأساسي ممكن يبقى 100MB)
            val name = Io.displayName(ctx, uri).lowercase()
            if (name.startsWith("bugreport") && name.endsWith(".zip")) {
                val br = withContext(Dispatchers.IO) {
                    try { ctx.contentResolver.openInputStream(uri)?.let { Bugreport.readZip(it) } } catch (e: Exception) { null }
                }
                if (!br.isNullOrBlank()) { busy = false; doAnalyze(br, tr("(bugreport: logcat + كيرنل + ANR + tombstones) ", "(bugreport: logcat + kernel + ANR + tombstones) ")); return@launch }
            }
            val r = withContext(Dispatchers.IO) { Io.readUri(ctx, uri) }
            busy = false
            if (r == null) { results = null; note = tr("مقدرتش أقرأ الملف ده.", "Couldn't read this file."); return@launch }
            val prefix = (if (r.gzip) tr("(gzip اتفكّ) ", "(gzip unpacked) ") else "") + (if (r.zip) tr("(zip اتفتح: كل ملفات txt/log) ", "(zip opened: all txt/log files) ") else "") +
                (if (r.truncated) tr("الملف كبير أو ناقص: اتحلل آخر جزء منه بس. ", "The file is large or incomplete: only the last part was analyzed. ") else "")
            doAnalyze(r.text, prefix)
        }
    }

    fun readLogcat(root: Boolean = rootMode) {
        viewModelScope.launch {
            busy = true
            val t = withContext(Dispatchers.IO) {
                // -b all بيجيب كمان buffer الـ crash (بيحتفظ بالكراشات أطول)؛ لو الجهاز مش بيدعمها نرجع للافتراضي
                readLogcatText(root, true).takeIf { countLogLines(it) >= 5 } ?: readLogcatText(root, false)
            }
            busy = false
            if (countLogLines(t) < 5) {
                results = null
                note = tr("اللوج فاضي أو فيه لوج التطبيق ده بس. اديه الصلاحية مرة واحدة من الكمبيوتر:\n", "The log is empty or only contains this app's log. Grant the permission once from a computer:\n") +
                    "adb shell pm grant ${ctx.packageName} android.permission.READ_LOGS" +
                    (if (root) tr("\n(الروت ما رجّعش حاجة: اتأكد إن الطلب ما اترفضش في Magisk/KernelSU.)", "\n(Root returned nothing: make sure the request wasn't denied in Magisk/KernelSU.)") else tr("\nأو فعّل وضع الروت.", "\nOr enable root mode."))
            } else doAnalyze(t, "")
        }
    }

    private val logLineRe = Regex("""^\d\d-\d\d\s.*""")
    private fun countLogLines(t: String) = t.lineSequence().count { logLineRe.matches(it) }

    fun readDropBox() {
        viewModelScope.launch {
            busy = true
            val root = rootMode
            // الأول الـ API، ولو رجّع فاضي وفيه روت نقرا الملفات من /data/system/dropbox
            val (t, fromRoot) = withContext(Dispatchers.IO) {
                val api = DropBox.read(ctx)
                if (api.isBlank() && root) DropBox.readRoot() to true else api to false
            }
            busy = false
            if (t.isBlank()) {
                results = null
                note = if (root) tr("مفيش كراشات في DropBox (ولا في /data/system/dropbox).", "No crashes in DropBox (or in /data/system/dropbox).")
                else tr("مفيش كراشات في DropBox (أو مفيش صلاحية READ_LOGS). اديه الصلاحية:\n", "No crashes in DropBox (or no READ_LOGS permission). Grant it:\n") +
                    tr("adb shell pm grant ${ctx.packageName} android.permission.READ_LOGS\nأو فعّل وضع الروت.", "adb shell pm grant ${ctx.packageName} android.permission.READ_LOGS\nOr enable root mode.")
            } else doAnalyze(t, if (fromRoot) tr("(من /data/system/dropbox بالروت) ", "(from /data/system/dropbox with root) ") else tr("(من DropBox) ", "(from DropBox) "))
        }
    }

    fun readExitInfo() {
        viewModelScope.launch {
            busy = true
            val root = rootMode && android.os.Build.VERSION.SDK_INT >= 30
            // بالروت: كل التطبيقات من dumpsys؛ لو فشل نرجع لسجل التطبيق ده بس
            val (r, all) = withContext(Dispatchers.IO) {
                val a = if (root) ExitInfo.readRoot() else emptyList()
                if (a.isNotEmpty()) a to true else ExitInfo.read(ctx) to false
            }
            busy = false
            if (r.isEmpty()) {
                results = null
                note = if (android.os.Build.VERSION.SDK_INT < 30) tr("ApplicationExitInfo محتاج أندرويد 11 أو أحدث.", "ApplicationExitInfo needs Android 11 or newer.")
                else if (root) tr("مفيش أسباب إنهاء مهمة مسجلة.", "No significant exit reasons recorded.")
                else tr("مفيش أسباب إنهاء مسجلة للتطبيق ده (الـ API بيدّي سجل التطبيق نفسه بس؛ فعّل الروت لكل التطبيقات).", "No exit reasons recorded for this app (the API only gives this app's own history; enable root for all apps).")
            } else show(r, true, r.size, if (all) tr("(ExitInfo لكل التطبيقات بالروت) ", "(ExitInfo for all apps with root) ") else "(ApplicationExitInfo) ")
        }
    }

    /** ANR traces من /data/anr (محتاج root). */
    fun readAnrRoot() {
        viewModelScope.launch {
            busy = true
            val t = withContext(Dispatchers.IO) { Root.catLatest("/data/anr/anr_* /data/anr/traces.txt", 3) }
            busy = false
            if (t.isNullOrBlank()) { results = null; note = tr("مفيش ملفات في /data/anr أو الجهاز مش روت.", "No files in /data/anr, or the device isn't rooted.") }
            else doAnalyze(t, tr("(من /data/anr) ", "(from /data/anr) "))
        }
    }

    /** Tombstones (كراشات native كاملة بالـ backtrace) من /data/tombstones (محتاج root). */
    fun readTombstonesRoot() {
        viewModelScope.launch {
            busy = true
            // tombstone_NN نص؛ الـ .pb نسخة protobuf بنتخطاها
            val t = withContext(Dispatchers.IO) { Root.catLatest("/data/tombstones/tombstone_*", 3, exclude = "\\.pb$") }
            busy = false
            if (t.isNullOrBlank()) { results = null; note = tr("مفيش tombstones في /data/tombstones أو الجهاز مش روت.", "No tombstones in /data/tombstones, or the device isn't rooted.") }
            else doAnalyze(t, tr("(من /data/tombstones) ", "(from /data/tombstones) "))
        }
    }

    /** لوج الكيرنل: dmesg الحالي + pstore/last_kmsg من الإقلاع اللي فات (محتاج root على أغلب الأجهزة). */
    fun readKernelRoot() {
        viewModelScope.launch {
            busy = true
            val sh = tr("for f in /sys/fs/pstore/* /proc/last_kmsg; do [ -r \"\$f\" ] && { echo \"=== \$f (الإقلاع اللي فات)\"; cat \"\$f\"; echo; }; done; ", "for f in /sys/fs/pstore/* /proc/last_kmsg; do [ -r \"\$f\" ] && { echo \"=== \$f (previous boot)\"; cat \"\$f\"; echo; }; done; ") +
                tr("echo '=== dmesg (دلوقتي)'; dmesg 2>/dev/null", "echo '=== dmesg (now)'; dmesg 2>/dev/null")
            val t = withContext(Dispatchers.IO) { Root.run(sh) }
            busy = false
            if (t.isNullOrBlank() || t.lines().size < 5) { results = null; note = tr("مقدرتش أقرا لوج الكيرنل (محتاج root).", "Couldn't read the kernel log (needs root).") }
            else doAnalyze(t, tr("(كيرنل: dmesg + pstore) ", "(kernel: dmesg + pstore) "))
        }
    }

    private fun readLogcatText(root: Boolean, allBuffers: Boolean): String {
        val b = if (allBuffers) " -b all" else ""
        if (root) return Root.run("logcat -d$b -v threadtime -t 20000").orEmpty()
        return try {
            val cmd = if (allBuffers) arrayOf("logcat", "-d", "-b", "all", "-v", "threadtime", "-t", "20000")
            else arrayOf("logcat", "-d", "-v", "threadtime", "-t", "20000")
            val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
            val txt = p.inputStream.bufferedReader().use { it.readText() }
            p.waitFor()
            txt
        } catch (e: Exception) { "" }
    }

    var cmpSel by mutableStateOf<List<History.Entry>>(emptyList()); private set
    fun toggleCompare(e: History.Entry) {
        cmpSel = if (cmpSel.any { it.time == e.time }) cmpSel.filter { it.time != e.time } else (cmpSel + e).takeLast(2)
    }
    fun clearCompare() { cmpSel = emptyList() }

    /** مسح تحليل واحد من الأرشيف (بالسحب). */
    fun deleteHistory(e: History.Entry) {
        history.remove(e.time, deleteFile = false)   // الملف يفضل لحد ما يخلص وقت "تراجع"
        cmpSel = cmpSel.filter { it.time != e.time }
    }
    fun restoreHistory(e: History.Entry) = history.restore(e)
    fun dropHistoryFile(e: History.Entry) = history.dropFile(e)

    /** افتح تحليل قديم من الأرشيف (لو اتخزن بالكامل). */
    fun openHistory(e: History.Entry) {
        val r = history.load(e)
        if (r == null) { note = tr("التحليل ده قديم ومش متخزن بالكامل.", "This analysis is old and wasn't fully stored."); return }
        results = r; isNew = emptySet(); fixed = emptyList(); group = null; collapsedPkgs.clear()
        note = tr("أرشيف: ${e.label.ifBlank { "بدون اسم" }} — ${r.size} مشكلة", "Archive: ${e.label.ifBlank { "unnamed" }} — ${r.size} issues")
    }

    // ---------------- الملفات المساعدة ----------------
    fun loadMapping(uri: Uri) {
        viewModelScope.launch {
            // mapping.txt بيتحلل سطر بسطر من غير ما نحمّله String واحد (توفير ذاكرة)
            val rt = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.let { s -> Io.useLines(s) { Retrace(it) } }
                } catch (e: Throwable) { null }   // Throwable عشان OutOfMemoryError
            }
            if (rt == null) { note = tr("مقدرتش أقرأ الملف.", "Couldn't read the file."); return@launch }
            retrace = if (rt.classCount > 0) rt else null
            LiveLog.retrace = retrace
            note = if (rt.classCount > 0) tr("اتحمّل mapping.txt (${rt.classCount} كلاس)", "Loaded mapping.txt (${rt.classCount} classes)")
            else tr("الملف ده مش mapping.txt صالح.", "This isn't a valid mapping.txt.")
        }
    }

    fun loadSymbols(uris: List<Uri>) {
        viewModelScope.launch {
            var ok = 0
            for (u in uris) {
                val name = Io.displayName(ctx, u)
                val bytes = withContext(Dispatchers.IO) { Io.readUriBytes(ctx, u) }
                if (bytes != null && withContext(Dispatchers.Default) { symbolizer.add(name, bytes) }) ok++
            }
            symLibs = symbolizer.libCount
            note = if (ok > 0) tr("اتحمّل رموز $ok مكتبة (الإجمالي ${symbolizer.libCount}، ${symbolizer.symbolCount} رمز). اسم الملف لازم يطابق اسم المكتبة في الـ backtrace.", "Loaded symbols for $ok libraries (total ${symbolizer.libCount}, ${symbolizer.symbolCount} symbols). The file name must match the library name in the backtrace.")
            else tr("مفيش رموز في الملفات دي (محتاج .so فيه symbols مش stripped، وأقل من 64MB).", "No symbols in these files (you need an unstripped .so with symbols, under 64MB).")
        }
    }

    fun clearSymbols() {
        symbolizer.clear()
        symLibs = 0
        note = tr("اتمسحت الرموز.", "Symbols cleared.")
    }

    fun importRules(uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { Io.readUri(ctx, uri, 2_000_000) }
            note = if (r == null) tr("مقدرتش أقرأ الملف.", "Couldn't read the file.")
            else withContext(Dispatchers.IO) { RulesStore.import(ctx, r.text) }
            syncRules()
        }
    }

    fun clearUserRules() {
        viewModelScope.launch {
            note = withContext(Dispatchers.IO) { RulesStore.clearUser(ctx) }
            syncRules()
        }
    }

    // ---------------- التسجيل في ملفات ----------------
    var recordOn by mutableStateOf(CrashBoard.recordEnabled(ctx)); private set

    fun setRecording(on: Boolean) {
        CrashBoard.setRecordEnabled(ctx, on)
        recordOn = on
        note = if (!on) tr("التسجيل وقف. الملفات لسه موجودة.", "Recording stopped. The files are still there.")
        else if (rootMode || logsGranted) tr("التسجيل شغال (لحد 10MB، والأقدم بيتمسح).", "Recording is on (up to 10MB, oldest is deleted).")
        else tr("التسجيل شغال، بس من غير READ_LOGS أو root هيتسجل لوج التطبيق ده بس.", "Recording is on, but without READ_LOGS or root only this app's log will be recorded.")
    }

    fun analyzeRecording() {
        viewModelScope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { CrashBoard.recording(ctx).openAll()?.let { Io.readText(it) } }
            busy = false
            if (r == null) { results = null; note = tr("مفيش تسجيل لسه.", "No recording yet.") }
            else doAnalyze(r.text, if (r.truncated) tr("(من التسجيل: آخر جزء بس) ", "(from the recording: last part only) ") else tr("(من التسجيل) ", "(from the recording) "))
        }
    }

    fun clearRecording() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { CrashBoard.recording(ctx).clear() }
            note = tr("اتمسح التسجيل.", "Recording deleted.")
        }
    }

    /** أسطر "اللي حصل قبله" المعروضة، null = النافذة مقفولة. */
    var beforeText by mutableStateOf<String?>(null); private set
    fun closeBefore() { beforeText = null }

    fun showBefore(time: String) {
        viewModelScope.launch {
            busy = true
            val lines = withContext(Dispatchers.IO) {
                try {
                    CrashBoard.recording(ctx).openAll()?.bufferedReader()?.useLines { Timeline.before(it, time) }
                } catch (e: Exception) { null }
            }
            busy = false
            if (lines == null) note = tr("الوقت ده مش في التسجيل. لازم التسجيل في ملفات يكون شغال وقت الكراش.", "That time isn't in the recording. Recording to files must be on at crash time.")
            else beforeText = lines.joinToString("\n")
        }
    }

    /** بيجهّز zip بعد Redact وبيديه لـ done (على الـ main thread). */
    fun exportRecording(done: (java.io.File) -> Unit) {
        viewModelScope.launch {
            busy = true
            var empty = false
            val f = withContext(Dispatchers.IO) {
                try {
                    val input = CrashBoard.recording(ctx).openAll()
                    if (input == null) { empty = true; null }
                    else {
                        val dir = java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }
                        java.io.File(dir, "logcat-record.zip").also { z -> z.outputStream().use { RecordExport.zip(input, it) } }
                    }
                } catch (e: Exception) { null }
            }
            busy = false
            if (f != null) done(f) else note = if (empty) tr("مفيش تسجيل لسه.", "No recording yet.") else tr("مقدرتش أجهّز الملف.", "Couldn't prepare the file.")
        }
    }

    var statsText by mutableStateOf<String?>(null); private set
    fun closeStats() { statsText = null }

    fun showStats() {
        viewModelScope.launch {
            statsText = withContext(Dispatchers.IO) {
                CrashStats.text(CrashStats.summary(CrashBoard.events(ctx), System.currentTimeMillis()))
                    .ifBlank { tr("مفيش كراشات متسجلة في آخر أسبوعين.", "No crashes recorded in the last two weeks.") }
            }
        }
    }

    /** من الـ Widget: اعرض آخر كراش محفوظ. */
    fun showWidgetCrash() {
        val f = CrashBoard.last(ctx)
        if (f == null) { note = tr("مفيش كراش اتلقط لسه.", "No crash captured yet."); return }
        results = listOf(f); isNew = emptySet(); fixed = emptyList(); group = null; collapsedPkgs.clear()
        search = ""; pkgFilter = null
        note = tr("⚠ آخر كراش اتلقط", "⚠ Last crash captured")
    }

    // ---------------- لوج حي ----------------
    fun toggleLive() {
        if (liveScreen) {
            LiveLog.stop(OWNER)
            liveScreen = false
            note = tr("اللوج الحي وقف.", "Live log stopped.")
        } else {
            LiveLog.start(OWNER)
            liveScreen = true
            note = if (rootMode) tr("اللوج الحي شغال بالروت…", "Live log is running with root…") else tr("اللوج الحي شغال… (محتاج صلاحية READ_LOGS أو وضع الروت)", "Live log is running… (needs READ_LOGS permission or root mode)")
        }
    }

    /** من الإشعار: اعرض آخر كراش اتلقط. */
    fun showLiveLast() {
        val ev = LiveLog.last.value
        if (ev != null) show(ev.findings, false, ev.lines, tr("⚠ آخر كراش اتلقط: ", "⚠ Last crash captured: "))
        else note = tr("مفيش كراش اتلقط في الجلسة دي.", "No crash captured in this session.")
    }

    override fun onCleared() {
        if (liveScreen) LiveLog.stop(OWNER)
        super.onCleared()
    }

    // ---------------- AI: معاينة قبل الإرسال ----------------
    fun openAiPreview(f: Finding) { aiDraft = AiDraft(f, Ai.preview(f)) }

    fun cancelAi() { aiDraft = null }

    /** mode = "hook" أو "github": معاينة (بعد Redact) قبل الإرسال. */
    fun openOutPreview(f: Finding, mode: String) {
        if (mode == "hook" && webhookUrl.isBlank()) { note = tr("حط رابط الـ webhook الأول من الإعدادات.", "Set the webhook URL first in Settings."); return }
        if (mode == "github" && (ghRepo.isBlank() || ghToken.isBlank())) { note = tr("حط الريبو والـ token الأول من الإعدادات.", "Set the repo and token first in Settings."); return }
        aiDraft = AiDraft(f, Integrations.preview(f), mode)
    }

    fun sendAi(text: String) {
        val d = aiDraft ?: return
        aiDraft = null
        if (d.mode == "hook") {
            val url = webhookUrl
            note = tr("جاري الإرسال…", "Sending…")
            viewModelScope.launch { note = withContext(Dispatchers.IO) { Integrations.webhook(url, text.take(Integrations.MAX)) } }
            return
        }
        if (d.mode == "github") {
            val repo = ghRepo; val tok = ghToken; val title = d.finding.issueTitle()
            note = tr("جاري إنشاء الـ Issue…", "Creating the Issue…")
            viewModelScope.launch { note = withContext(Dispatchers.IO) { Integrations.github(repo, tok, title, text.take(Integrations.MAX)) } }
            return
        }
        val key = aiKey
        val model = aiModel
        val sig = d.finding.sig
        ai[sig] = tr("جاري التحليل…", "Analyzing…")
        viewModelScope.launch { ai[sig] = withContext(Dispatchers.IO) { Ai.explain(key, model, text) } }
    }

    fun saveKey(key: String) { if (key.isNotBlank()) secrets.put("ai_key", key) }
    fun clearKey() { secrets.remove("ai_key") }

    // ---------------- تقرير ----------------
    fun reportHtml(visible: List<Finding>): String =
        Report.html(visible.map { f ->
            f.copy(message = Redact.apply(f.message), why = Redact.apply(f.why), fix = Redact.apply(f.fix),
                trace = Redact.apply(f.trace), context = f.context.map { Redact.apply(it) })
        }, Redact.apply(note), date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))

    private companion object { const val OWNER = "screen" }
}
