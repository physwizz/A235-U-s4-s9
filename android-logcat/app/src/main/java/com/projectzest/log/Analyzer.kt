package com.projectzest.log

object Analyzer {
    private class Rule(
        pattern: String,
        private val whyAr: String,
        private val fixAr: String,
        private val titleAr: String = "",
        private val kindAr: String = "",
        private val whyEn: String = "",
        private val fixEn: String = "",
        private val titleEn: String = "",
        private val kindEn: String = "",
    ) {
        val re = Regex(pattern, RegexOption.IGNORE_CASE)
        val why: String get() = if (Lang.ar || whyEn.isBlank()) whyAr else whyEn
        val fix: String get() = if (Lang.ar || fixEn.isBlank()) fixAr else fixEn
        val title: String get() = if (Lang.ar || titleEn.isBlank()) titleAr else titleEn
        val kind: String get() = if (Lang.ar || kindEn.isBlank()) kindAr else kindEn
    }

    private class Sec(val cls: String, var msg: String, val caused: Boolean) {
        val fr = mutableListOf<Pair<String, String>>()
    }

    /** سطر لوج بعد التطبيع (أي صيغة logcat بتتحول لنفس الشكل). */
    private class L(
        val tag: String,
        val msg: String,
        val pid: Int = -1,
        val tid: Int = -1,
        val time: String = "",
        val raw: String = msg,
    )

    /** القواعد الجاهزة بنص اللغة الحالية (بتتبني مرة لكل لغة). */
    private val rulesCache = HashMap<Boolean, List<Rule>>()
    private val rules: List<Rule> get() = synchronized(rulesCache) { rulesCache.getOrPut(Lang.ar) { buildRules() } }

    private fun buildRules(): List<Rule> = listOf(
        Rule("NullPointerException|on a null object|lateinit property",
            tr("قيمة فاضية (null) اتستخدمت: غالباً View أو Fragment اتدمّر، أو بيانات API ناقصة، أو lateinit متهيّاش.", "A null value was used: usually a View or Fragment was destroyed, API data is missing, or a lateinit was never initialized."),
            tr("شوف السطر المظلل. استخدم ?. و?: وتأكد إن الشاشة لسه موجودة قبل لمس الـ UI.", "Look at the highlighted line. Use ?. and ?: and make sure the screen still exists before touching the UI.")),
        Rule("IndexOutOfBounds",
            tr("طلبت عنصر رقمه خارج حدود القائمة، وغالباً القائمة اتعدلت أو كانت فاضية.", "You asked for an item with an index outside the list bounds, usually because the list changed or was empty."),
            tr("اتأكد من size قبل الوصول أو استخدم getOrNull.", "Check size before accessing, or use getOrNull.")),
        Rule("ClassCastException",
            tr("تحويل نوع غلط (cast) لـ object مش من النوع ده.", "Wrong type cast to an object that is not of this type."),
            tr("استخدم is أو as? وراجع الـ layout وشكل الاستجابة.", "Use is or as?, and review the layout and the response shape.")),
        Rule("NetworkOnMainThread",
            tr("شغل شبكة على الـ Main thread وأندرويد بيمنعه.", "Network work ran on the Main thread, which Android forbids."),
            tr("انقل الطلب لـ coroutine على Dispatchers.IO.", "Move the request to a coroutine on Dispatchers.IO.")),
        Rule("CalledFromWrongThread",
            tr("لمس الواجهة من thread غير الرئيسي.", "The UI was touched from a thread other than the main one."),
            tr("استخدم withContext(Dispatchers.Main) أو runOnUiThread.", "Use withContext(Dispatchers.Main) or runOnUiThread.")),
        Rule("OutOfMemoryError",
            tr("نفدت الذاكرة: صور كبيرة أو تسريب Context/Activity أو قائمة ضخمة.", "Out of memory: large images, a leaked Context/Activity, or a huge list."),
            tr("صغّر الصور، وافحص بـ LeakCanary وMemory Profiler.", "Downscale images, and check with LeakCanary and the Memory Profiler.")),
        Rule("StackOverflowError",
            tr("دالة بتنادي نفسها بلا شرط توقف.", "A function calls itself with no stopping condition."),
            tr("دوّر على الدالة المتكررة في الـ trace وأضف شرط إيقاف.", "Find the repeating function in the trace and add a stop condition.")),
        Rule("SecurityException|Permission Denial|requires android.permission",
            tr("صلاحية ناقصة أو مطلوبة وقت التشغيل.", "A permission is missing or must be requested at runtime."),
            tr("أضفها في الـ Manifest واطلبها من المستخدم، وراجع قيود الإصدار الأحدث.", "Add it to the Manifest and request it from the user, and review restrictions in newer Android versions.")),
        Rule("ForegroundServiceStartNotAllowed|MissingForegroundServiceType|did not then call",
            tr("مشكلة Foreground Service: ممنوعة من الخلفية أو النوع ناقص.", "Foreground Service problem: not allowed from the background, or the type is missing."),
            tr("حدد foregroundServiceType وانادي startForeground بسرعة أو استخدم WorkManager.", "Set foregroundServiceType and call startForeground quickly, or use WorkManager.")),
        Rule("ActivityNotFoundException",
            tr("مفيش Activity تفتح الـ Intent ده (أو package visibility بيمنعها).", "No Activity can open this Intent (or package visibility is blocking it)."),
            tr("حط try/catch واستخدم <queries> في الـ Manifest.", "Add try/catch and use <queries> in the Manifest.")),
        Rule("ClassNotFoundException|NoSuchMethodError|NoClassDefFoundError",
            tr("كلاس أو دالة ناقصة وقت التشغيل: غالباً R8 شالها أو تعارض إصدارات مكتبات.", "A class or method is missing at runtime: usually R8 removed it, or library versions conflict."),
            tr("أضف -keep للكلاس وراجع dependencies.", "Add -keep for the class and review your dependencies.")),
        Rule("UnsatisfiedLinkError",
            tr("مكتبة native (.so) مش موجودة للمعمارية دي.", "A native library (.so) is missing for this architecture."),
            tr("تأكد من وجودها لـ arm64-v8a ومن اسم System.loadLibrary.", "Make sure it exists for arm64-v8a and that the System.loadLibrary name is right.")),
        Rule("InflateException|Binary XML file line|Resources.NotFound",
            tr("مشكلة في ملف الـ layout أو الموارد أو الـ Theme.", "Problem in a layout file, resources, or the Theme."),
            tr("اقرأ رقم السطر في الرسالة وراجع الـ XML والـ Theme.", "Read the line number in the message and review the XML and the Theme.")),
        Rule("Can not perform this action after onSaveInstanceState|FragmentManager (?:is|has)|Fragment \\S+ not attached|not attached to (?:an activity|a context)",
            tr("عملية Fragment بعد ما الحالة اتحفظت أو الـ Fragment مش متربط بـ Activity.", "A Fragment operation ran after the state was saved, or the Fragment is not attached to an Activity."),
            tr("استخدم repeatOnLifecycle وما تنفذش transactions من callback متأخر.", "Use repeatOnLifecycle and don't run transactions from a late callback.")),
        Rule("SQLiteException|no such table|no such column|androidx\\.room\\.",
            tr("مشكلة قاعدة بيانات: schema اتغير بدون migration أو استعلام على Main thread.", "Database problem: the schema changed without a migration, or a query ran on the Main thread."),
            tr("اعمل Migration وارفع رقم الإصدار ونفّذ الاستعلامات على IO.", "Write a Migration, bump the version number, and run queries on IO.")),
        Rule("BadTokenException",
            tr("Dialog اتعرض والـ Activity منتهية.", "A Dialog was shown while the Activity was finishing."),
            tr("اتأكد من !isFinishing قبل العرض.", "Check !isFinishing before showing it.")),
        Rule("TransactionTooLarge",
            tr("بيانات أكبر من حد Binder (حوالي 1MB) في Intent أو Bundle.", "Data larger than the Binder limit (about 1MB) in an Intent or Bundle."),
            tr("خزّنها في ViewModel أو ملف ومرر معرّف بس.", "Keep it in a ViewModel or a file and pass only an identifier.")),
        Rule("UnknownHost|SocketTimeout|ConnectException|SSLHandshake",
            tr("مشكلة اتصال بالشبكة أو شهادة SSL.", "Network connection problem or SSL certificate issue."),
            tr("عالج أخطاء الشبكة وأظهر رسالة للمستخدم.", "Handle network errors and show the user a message.")),
        Rule("ConcurrentModification",
            tr("تعديل قائمة أثناء المرور عليها.", "A list was modified while being iterated."),
            tr("لف على نسخة toList() أو استخدم CopyOnWriteArrayList.", "Iterate over a toList() copy or use CopyOnWriteArrayList.")),
        Rule("JSONException|JsonSyntax|JsonParse|NumberFormatException|SerializationException",
            tr("بيانات بشكل غير متوقع (حقل ناقص أو نوع غلط).", "Data in an unexpected shape (a missing field or wrong type)."),
            tr("اطبع الاستجابة الخام واجعل الحقول nullable بقيم افتراضية.", "Print the raw response and make the fields nullable with default values.")),
    )

    @Volatile private var extraExc: List<Rule> = emptyList()
    @Volatile private var extraLine: List<Rule> = emptyList()

    /** يحمّل قواعد إضافية (الغلط في الـ regex بيتجاهل القاعدة). بيرجّع عدد القواعد اللي اتفعلت. */
    fun setExtraRules(defs: List<RuleDef>): Int {
        val exc = ArrayList<Rule>()
        val line = ArrayList<Rule>()
        for (d in defs) {
            val r = try { Rule(d.pattern, d.why, d.fix, d.title, d.kind, d.whyEn, d.fixEn, d.titleEn, d.kindEn) } catch (e: Exception) { continue }
            if (d.scope.equals("line", true)) line += r else exc += r
        }
        extraExc = exc
        extraLine = line
        return exc.size + line.size
    }

    private val sys = Regex("^(android\\.|java\\.|javax\\.|kotlin\\.|kotlinx\\.|androidx\\.|com\\.android\\.|dalvik\\.|libcore\\.|sun\\.|com\\.google\\.android\\.)")

    // ---- صيغ logcat ----
    private val ttRe = Regex("""^(?:\d{4}-)?(\d\d-\d\d\s+[\d:.]+)\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+(.*?)\s*:\s?(.*)$""")
    private val timeRe = Regex("""^(?:\d{4}-)?(\d\d-\d\d\s+[\d:.]+)\s+([VDIWEF])/(.*?)\(\s*(\d+)\):\s?(.*)$""")
    private val briefRe = Regex("""^([VDIWEF])/(.*?)\(\s*(\d+)\):\s?(.*)$""")
    private val longRe = Regex("""^\[\s*(?:\d{4}-)?(\d\d-\d\d\s+[\d:.]+)\s+(\d+):\s*(\d+)\s+([VDIWEF])/(.*?)\s*]$""")

    // ---- Java ----
    private val headRe = Regex("""^(Caused by:\s*)?([A-Za-z_][\w$]*(?:\.[A-Za-z_$][\w$]*)+)(?::\s?(.*))?$""")
    private val frameRe = Regex("""^\s*at\s+(.+?)\((.*?)\)\s*$""")
    private val procRe = Regex("""^Process:\s*([\w.]+)""")
    private val excWordRe = Regex("Exception|Error")

    // ---- Native / tombstone ----
    private val sigRe = Regex("""Fatal signal (\d+) \((SIG\w+)""")
    private val tombRe = Regex("""^\s*signal (\d+) \((SIG\w+)""")
    private val codeRe = Regex("""code (-?\d+)(?: \((\w+)\))?""")
    private val faultRe = Regex("""fault addr (0x[0-9a-fA-F]+|-+)""")
    private val tombHeadRe = Regex(""">>> (.*?) <<<""")
    private val tombNameRe = Regex("""name: (.*?)\s+>>>""")
    private val causeRe = Regex("""^\s*Cause:\s*(.*)$""")
    private val abortRe = Regex("""Abort message:\s*'?(.*?)'?\s*$""")
    private val pidPkgRe = Regex("""pid (\d+) \(([^)]*)\)\s*$""")
    private val btStartRe = Regex("""^#\d+\s+pc""")
    private val btRe = Regex("""^#\d+\s+pc\s+([0-9a-fA-F]+)\s+(\S+)(?:\s+\((.*?)\))?""")
    private val sysPathRe = Regex("""\s/(?:system|apex|vendor|product|system_ext|odm)/""")

    // ---- ANR ----
    private val anrRe = Regex("""ANR in ([\w.:]+)""")
    private val anrPidRe = Regex("""^PID:\s*(\d+)""")
    private val reasonRe = Regex("""Reason:\s*(.*)""")
    private val cpuTotalRe = Regex("""([\d.]+)% TOTAL:\s*([\d.]+)% user \+ ([\d.]+)% kernel(?: \+ ([\d.]+)% iowait)?""")
    private val cpuProcRe = Regex("""^\s*([\d.]+)%\s+(\d+)/([\w.:\-]+):\s*([\d.]+)% user \+ ([\d.]+)% kernel""")

    // ---- thread dumps ----
    private val thrRe = Regex("""^"(.+)"\s+(?:daemon\s+)?prio=\d+\s+tid=(\d+)\s+(\w+)""")
    private val dumpHdrRe = Regex("""^----- pid (\d+) at """)
    private val cmdRe = Regex("""^Cmd line:\s*(\S+)""")
    private val waitLockRe = Regex("""^-\s+waiting to lock <(0x[0-9a-fA-F]+)>.*?held by thread (\d+)""")

    // ---- kernel ----
    private val kernelQuick = Regex("""panic|Unable to handle kernel|Out of memory|lockup|watchdog|thermal|overheat|Temperature too high|battery|vbat|charger""", RegexOption.IGNORE_CASE)
    private val pcRe = Regex("""(?:PC is at|pc\s*:)\s*(\S.*)""")
    private val panicRe = Regex("""Kernel panic - not syncing:?\s*(.*)""")
    private val oopsRe = Regex("""Unable to handle kernel (.+?) at virtual address ([0-9a-f]+)""")
    private val oomRe = Regex("""Out of memory: Kill(?:ed)? process (\d+) \((.*?)\)""")
    private val wdRe = Regex("""(BUG: soft lockup - CPU#\d+ stuck for \d+s|hard LOCKUP|NMI watchdog: .*|watchdog\W.*(?:bark|bite|reset).*)""", RegexOption.IGNORE_CASE)
    private val thermRe = Regex("""(thermal[\w_:\- ]*(?:shutdown|critical|emergency)|Temperature too high|overheat\w*)""", RegexOption.IGNORE_CASE)
    private val battRe = Regex("""(?:battery|vbat|charger)\W.*(?:shutdown|critical low|under.?voltage)""", RegexOption.IGNORE_CASE)
    private val initRe = Regex("""init: Service '([^']+)' \(pid \d+\) (?:exited with status (\d+)|killed by signal (\d+))""")
    private val bootReasonRe = Regex("""(?:androidboot\.bootreason|bootreason|reboot reason)[=: ]+([\w.\-]+)""", RegexOption.IGNORE_CASE)
    private val bootSuspiciousRe = Regex("panic|watchdog|wdog|crash|reset|thermal", RegexOption.IGNORE_CASE)

    // ---- أداء ----
    private val skippedRe = Regex("""^Skipped (\d+) frames""")
    private val gcRe = Regex("""^(.*?) GC freed .*? total ([\d.]+)(ms|s)\b""")
    private val monitorRe = Regex("""Long monitor contention with owner (.*?) \((\d+)\) at (.*?) waiters=(\d+).*? for ([\d.]+)(ms|s)""")
    private val slowRe = Regex("""Slow (?:dispatch|delivery) took (\d+)ms""")
    private val strictRe = Regex("""StrictMode policy violation(?:; ~duration=(\d+) ms)?:?\s*(.*)$""")

    private fun ms(v: String, unit: String): Long =
        ((v.toDoubleOrNull() ?: 0.0) * (if (unit == "s") 1000 else 1)).toLong()

    // ------------------------------------------------------------------
    // التطبيع: أي صيغة logcat -> L
    // ------------------------------------------------------------------
    private fun normalize(text: String): List<L> {
        val out = ArrayList<L>()
        var lTag = ""; var lPid = -1; var lTid = -1; var lTime = ""
        var inLong = false
        for (line in text.lineSequence()) {
            if (line.isEmpty()) {
                if (inLong) { inLong = false } else out += L("", "", raw = "")
                continue
            }
            val c0 = line[0]
            if (c0 == '[') {
                val m = longRe.find(line)
                if (m != null) {
                    inLong = true
                    lTime = m.groupValues[1]; lPid = m.groupValues[2].toInt(); lTid = m.groupValues[3].toInt()
                    lTag = m.groupValues[5]
                    continue
                }
            }
            if (inLong) { out += L(lTag, line, lPid, lTid, lTime, line); continue }
            if (c0.isDigit() && line.length > 20) {
                val m = ttRe.find(line)
                if (m != null) {
                    out += L(m.groupValues[5], m.groupValues[6], m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.groupValues[1], line)
                    continue
                }
                val t = timeRe.find(line)
                if (t != null) {
                    out += L(t.groupValues[3], t.groupValues[5], t.groupValues[4].toInt(), -1, t.groupValues[1], line)
                    continue
                }
            } else if (line.length > 3 && line[1] == '/' && c0 in "VDIWEF") {
                val b = briefRe.find(line)
                if (b != null) {
                    out += L(b.groupValues[2], b.groupValues[4], b.groupValues[3].toInt(), -1, "", line)
                    continue
                }
            }
            out += L("", line, raw = line)
        }
        return out
    }

    private fun applyFilter(ls: List<L>, q: String): List<L> {
        val k = q.trim()
        if (k.isEmpty()) return ls
        val numeric = k.all { it.isDigit() }
        val pids: Set<Int> = if (numeric && k.toIntOrNull() != null) setOf(k.toInt())
        else ls.filter { it.pid >= 0 && it.raw.contains(k, true) }.map { it.pid }.toSet()
        if (pids.isEmpty()) return ls.filter { it.raw.contains(k, true) }
        return ls.filter { it.pid in pids }
    }

    /** فلتر نصي (pid أو tag أو نص). متوافق مع كل صيغ logcat. */
    fun filter(raw: String, q: String): String =
        if (q.isBlank()) raw else applyFilter(normalize(raw), q).joinToString("\n") { it.raw }

    fun isCrashTrigger(line: String): Boolean =
        line.contains("FATAL EXCEPTION") || line.contains("ANR in ") ||
            line.contains("Fatal signal") || line.contains("Kernel panic")

    fun isSystemFrame(line: String): Boolean {
        val t = line.trim()
        return sys.containsMatchIn(if (t.startsWith("at ")) t.substring(3) else t)
    }

    /** اسم الحزمة الأكثر تكراراً في النتائج (للأرشيف). */
    fun mainPackage(fs: List<Finding>): String =
        fs.map { it.pkg }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""

    // ------------------------------------------------------------------
    // التحليل
    // ------------------------------------------------------------------
    fun analyze(
        raw: String,
        retrace: Retrace? = null,
        symbols: Symbolizer? = null,
        filter: String = "",
    ): List<Finding> {
        val text = retrace?.apply(raw) ?: raw
        val ls = applyFilter(normalize(text), filter)
        val dumps = if (ls.any { it.msg.contains("prio=") && it.msg.contains("tid=") }) parseDumps(ls) else emptyList()
        val usedDumps = HashSet<Dump>()
        val used = BooleanArray(ls.size)
        val out = ArrayList<Finding>()
        val initCounts = LinkedHashMap<String, Int>()
        var bootReason: String? = null
        val perf = PerfAgg()
        val strictFs = ArrayList<Finding>()
        val lineHits = HashMap<Rule, ArrayList<Int>>()
        val lineRules = extraLine

        var i = 0
        while (i < ls.size) {
            if (used[i]) { i++; continue }
            val x = ls[i]
            val m = x.msg
            if (m.isEmpty()) { i++; continue }

            if (m.contains("FATAL EXCEPTION")) {
                javaCrash(ls, i, used)?.let { out += it }
                i++
                continue
            }
            if (isNativeTrigger(m)) {
                out += nativeAt(ls, i, used, symbols)
                i++
                continue
            }
            if (m.contains("ANR in ")) {
                val a = anrRe.find(m)
                if (a != null) {
                    out += anrAt(ls, i, a.groupValues[1], dumps, usedDumps)
                    i++
                    continue
                }
            }
            if (m.contains("init: Service")) {
                initRe.find(m)?.let { initCounts.merge(it.groupValues[1], 1, Int::plus) }
            }
            if (bootReason == null && m.contains("reason", true)) {
                bootReason = bootReasonRe.find(m)?.groupValues?.get(1)
            }
            if (kernelQuick.containsMatchIn(m)) {
                kernel(ls, i)?.let { out += it }
            }
            perf.feed(x, i)
            if (m.contains("StrictMode policy violation")) strict(ls, i)?.let { strictFs.add(it) }
            for (r in lineRules) if (r.re.containsMatchIn(m)) lineHits.getOrPut(r) { ArrayList() }.add(i)
            i++
        }

        if (out.isEmpty()) fallbackTrace(ls)?.let { out += it }

        val coreOut = finish(out, initCounts, bootReason)

        val result = ArrayList<Finding>(coreOut)
        // thread dumps غير مرتبطة بـ ANR
        for (d in dumps) {
            if (d in usedDumps) continue
            val info = explainDump(d) ?: continue
            if (!info.interesting) continue
            result += Finding(
                "ANR (thread dump)", d.cmd.ifBlank { if (d.pid > 0) "pid ${d.pid}" else "thread dump" }, "",
                info.why, info.fix, info.frame, info.trace,
                severity = SEV_HANG, pkg = d.cmd, index = d.start,
            )
        }
        result += perf.findings()
        result += strictFs
        for ((r, idxs) in lineHits) {
            val first = ls[idxs.first()]
            result += Finding(
                r.kind.ifBlank { tr("قاعدة مخصصة", "Custom rule") },
                r.title.ifBlank { r.re.pattern.take(60) },
                first.msg.take(200), r.why, r.fix, null,
                idxs.take(5).joinToString("\n") { ls[it].raw },
                count = idxs.size, severity = SEV_SYSTEM, index = idxs.first(), time = first.time,
            )
        }
        // SELinux denials → قواعد allow جاهزة (زي audit2allow)
        if (text.contains("avc:")) Sepolicy.finding(text)?.let { result += it }
        return group(result)
    }

    private fun group(found: List<Finding>): List<Finding> {
        val grouped = LinkedHashMap<String, Finding>()
        for (f in found) {
            val o = grouped[f.sig]
            grouped[f.sig] = if (o == null) f else o.copy(count = o.count + f.count)
        }
        return grouped.values.toList()
    }

    private fun finish(found: List<Finding>, initCounts: Map<String, Int>, reason: String?): List<Finding> {
        val out = group(found).toMutableList()
        for ((svc, n) in initCounts.filter { it.value >= 3 }) {
            out += Finding(tr("حلقة خدمة init", "init service loop"), svc, tr("وقعت $n مرة", "Happened $n times"),
                tr("خدمة نظام بتقع وتتعاد باستمرار، وده سبب شائع لـ bootloop.", "A system service keeps crashing and being restarted, a common cause of a bootloop."),
                tr("شوف لوج الخدمة ($svc) وSELinux denials وملفاتها في /system أو /vendor.", "Check the service log ($svc), SELinux denials, and its files in /system or /vendor."), null, "",
                severity = SEV_SYSTEM)
        }
        val bootish = out.filter { it.kind.startsWith("Kernel") || it.kind.startsWith("Watchdog") || it.kind == "حلقة خدمة init" || it.kind == "init service loop" } // NOI18N
        val suspicious = reason != null && bootSuspiciousRe.containsMatchIn(reason)
        if (bootish.isNotEmpty() || suspicious) {
            val top = bootish.firstOrNull()?.let { "${it.kind}: ${it.title}" } ?: tr("مفيش panic واضح في اللوج", "No clear panic in the log")
            out.add(0, Finding(tr("تشخيص الإقلاع", "Boot diagnosis"), reason ?: tr("سبب غير مسجل", "Unrecorded cause"), "",
                tr("أقوى دليل على سبب الإقلاع/الرستارت: $top", "Strongest evidence for the boot/restart cause: $top"),
                tr("عالج أول مشكلة في القايمة تحت (الأقدم زمنياً غالباً هي الأصل).", "Fix the first problem in the list below (the oldest one is usually the root cause)."), null, ""))
        }
        return out
    }

    // ------------------------------------------------------------------
    // سياق قبل الحدث (فكرة 5)
    // ------------------------------------------------------------------
    private val sysCtxTags = setOf("ActivityManager", "ActivityTaskManager", "lowmemorykiller", "lmkd", "WindowManager")

    private fun ctxBefore(ls: List<L>, i: Int, pid: Int, pkg: String): List<String> {
        val res = ArrayList<String>()
        var k = i - 1
        var scanned = 0
        while (k >= 0 && res.size < 20 && scanned < 600) {
            val x = ls[k]
            if (x.raw.isNotBlank() && "FATAL EXCEPTION" !in x.msg) {
                val sameProc = pid >= 0 && x.pid == pid
                val sysAboutApp = pkg.isNotEmpty() && x.tag in sysCtxTags && x.msg.contains(pkg)
                if (sameProc || sysAboutApp || (pid < 0 && x.pid < 0)) res.add(x.raw)
            }
            k--; scanned++
        }
        res.reverse()
        return res
    }

    // ------------------------------------------------------------------
    // كراش Java: تجميع بالـ pid:tid (فكرة 6)
    // ------------------------------------------------------------------
    private fun sameThread(h: L, x: L): Boolean =
        if (h.pid < 0) x.pid < 0
        else x.pid == h.pid && (h.tid < 0 || x.tid < 0 || x.tid == h.tid)

    private fun javaCrash(ls: List<L>, i: Int, used: BooleanArray): Finding? {
        val h = ls[i]
        val blk = ArrayList<String>()
        val idxs = ArrayList<Int>()
        val limit = if (h.pid < 0) 400 else 2500
        var j = i + 1
        var foreign = 0
        while (j < ls.size && j - i < limit) {
            val x = ls[j]
            if (sameThread(h, x)) {
                if ("FATAL EXCEPTION" in x.msg) break
                if (h.tag.isNotEmpty() && x.tag.isNotEmpty() && x.tag != h.tag) break
                blk += x.msg
                idxs += j
                foreign = 0
            } else {
                if ("FATAL EXCEPTION" in x.msg && h.pid < 0) break
                if (++foreign > 300) break
            }
            j++
        }
        for (k in idxs) used[k] = true
        val f = parseJava(blk, tr("كراش Java/Kotlin", "Java/Kotlin crash")) ?: return null
        return f.copy(index = i, time = h.time, context = ctxBefore(ls, i, h.pid, f.pkg))
    }

    private fun fallbackTrace(ls: List<L>): Finding? {
        val idx = ls.indexOfFirst { headRe.matches(it.msg.trim()) && excWordRe.containsMatchIn(it.msg) }
        if (idx < 0) return null
        var proc = ""
        for (k in maxOf(0, idx - 15) until idx) {
            procRe.find(ls[k].msg.trim())?.let { proc = it.groupValues[1] }
        }
        val blk = ArrayList<String>()
        if (proc.isNotEmpty()) blk += "Process: $proc, PID: 0"
        for (k in idx until ls.size) { if (ls[k].msg.isNotBlank()) blk += ls[k].msg }
        return parseJava(blk, "Stack trace")?.copy(index = idx)
    }

    private fun parseJava(blk: List<String>, kind: String): Finding? {
        var proc = ""
        val secs = mutableListOf<Sec>()
        for (raw in blk) {
            val t = raw.trim()
            val pm = procRe.find(t)
            if (pm != null) { proc = pm.groupValues[1]; continue }
            val h = headRe.find(t)
            val f = frameRe.find(t)
            if (h != null && (h.groupValues[1].isNotEmpty() || secs.isEmpty())) {
                secs += Sec(h.groupValues[2], h.groupValues[3], h.groupValues[1].isNotEmpty())
            } else if (f != null && secs.isNotEmpty()) {
                secs.last().fr += f.groupValues[1] to f.groupValues[2]
            } else if (secs.isNotEmpty() && secs.last().fr.isEmpty() && t.isNotEmpty() && !t.startsWith("...")) {
                secs.last().msg += " $t"
            }
        }
        if (secs.isEmpty()) return null
        val root = secs.last()
        val all = extraExc + rules
        val rule = all.firstOrNull { it.re.containsMatchIn("${root.cls} ${root.msg}") }
            ?: all.firstOrNull { it.re.containsMatchIn("${secs.first().cls} ${secs.first().msg}") }
        val frames = secs.flatMap { it.fr }
        val app = (if (proc.isNotEmpty()) frames.firstOrNull { it.first.startsWith(proc) } else null)
            ?: frames.firstOrNull { !sys.containsMatchIn(it.first) }
        val trace = secs.joinToString("\n") { s ->
            (if (s.caused) "Caused by: " else "") + s.cls +
                (if (s.msg.isBlank()) "" else ": ${s.msg}") +
                s.fr.joinToString("") { "\n    at ${it.first}(${it.second})" }
        }
        return Finding(
            kind = kind,
            title = root.cls,
            message = root.msg,
            why = rule?.why ?: tr("مفيش قاعدة جاهزة للنوع ده. ابدأ من أول سطر من كود تطبيقك واقرأ رسالة الخطأ.", "No ready-made rule for this type. Start from the first line of your own app code and read the error message."),
            fix = rule?.fix ?: tr("افتح السطر المظلل وراجع القيم المستخدمة فيه.", "Open the highlighted line and review the values used in it."),
            frame = app?.let { "${it.first}(${it.second})" },
            trace = trace,
            pkg = proc,
        )
    }

    // ------------------------------------------------------------------
    // Native + Tombstone (أفكار 2 و3)
    // ------------------------------------------------------------------
    private fun isNativeTrigger(s: String) =
        s.contains("signal ") && (sigRe.containsMatchIn(s) || tombRe.containsMatchIn(s))

    private fun nativeAt(ls: List<L>, i: Int, used: BooleanArray, symbols: Symbolizer?): Finding {
        val first = ls[i].msg
        val sig = (sigRe.find(first) ?: tombRe.find(first))!!.groupValues[2]
        var codeName = ""
        var fault = ""
        var pkg = ""
        var cause = ""
        var abort = ""
        var threadName = ""

        fun absorb(s: String) {
            if (codeName.isEmpty()) codeRe.find(s)?.let { codeName = it.groupValues[2] }
            if (fault.isEmpty()) faultRe.find(s)?.let { fault = it.groupValues[1] }
            if (pkg.isEmpty()) {
                tombHeadRe.find(s)?.let { pkg = it.groupValues[1] }
                if (pkg.isEmpty()) pidPkgRe.find(s)?.let { pkg = it.groupValues[2] }
            }
            if (threadName.isEmpty()) tombNameRe.find(s)?.let { threadName = it.groupValues[1] }
            if (cause.isEmpty()) causeRe.find(s)?.let { cause = it.groupValues[1].trim() }
            if (abort.isEmpty()) abortRe.find(s)?.let { abort = it.groupValues[1] }
        }

        for (j in maxOf(0, i - 15) until i) absorb(ls[j].msg)

        val bts = ArrayList<String>()
        var lastIdx = i
        var misses = 0
        var j = i
        while (j < ls.size && j - i < 400) {
            val s = ls[j].msg
            if (j > i) {
                if (s.contains("FATAL EXCEPTION")) break
                if (isNativeTrigger(s)) {
                    if (bts.isEmpty() && j - i <= 60) used[j] = true else break
                }
            }
            absorb(s)
            val t = s.trim()
            if (btStartRe.containsMatchIn(t)) { bts += t; lastIdx = j; misses = 0 }
            else if (bts.isNotEmpty() && ++misses > 3) break
            j++
        }
        for (k in i..lastIdx) used[k] = true

        class Bt(val raw: String, val shown: String, val lib: String, val pc: String, val sym: String, val resolved: Boolean)
        val parsed = bts.map { b ->
            val m = btRe.find(b)
            if (m == null) Bt(b, b, "", "", "", false)
            else {
                val lib = m.groupValues[2].substringAfterLast('/')
                val r = symbols?.lookup(lib, m.groupValues[1])
                Bt(b, if (r != null) "$b  => $r" else b, lib, m.groupValues[1], m.groupValues[3], r != null)
            }
        }
        val shown = parsed.map { it.shown }
        val appFirst = parsed.firstOrNull { !sysPathRe.containsMatchIn(it.raw) }
        val frame = (appFirst ?: parsed.firstOrNull())?.shown

        val (why0, fix0) = when (sig) {
            "SIGSEGV" -> tr("وصول لعنوان ذاكرة غلط: pointer فاضي أو اتحرر أو buffer overflow في كود C/C++.", "Access to an invalid memory address: a null or freed pointer, or a buffer overflow in C/C++ code.") to
                tr("حلّل الـ backtrace بـ ndk-stack أو addr2line وجرّب HWASan.", "Analyze the backtrace with ndk-stack or addr2line and try HWASan.")
            "SIGABRT" -> tr("التطبيق وقّف نفسه: assert فشل أو exception في C++ بلا معالجة.", "The app aborted itself: a failed assert or an unhandled C++ exception.") to
                tr("اقرأ Abort message وشوف أول frame في مكتبتك.", "Read the Abort message and look at the first frame in your library.")
            "SIGILL" -> tr("تعليمة معالج غير مدعومة: المكتبة اتبنت لمعمارية مختلفة.", "Unsupported CPU instruction: the library was built for a different architecture.") to
                tr("ابنِ للـ ABI الصحيح.", "Build for the correct ABI.")
            "SIGBUS" -> tr("وصول ذاكرة غير مُحاذى أو ملف mmap اتقصّ.", "Unaligned memory access, or an mmap'd file was truncated.") to
                tr("راجع الـ alignment والملفات الممابة وحلّل الـ backtrace.", "Review alignment and mapped files, and analyze the backtrace.")
            else -> tr("كراش native ($sig) في كود C/C++ أو مكتبة.", "Native crash ($sig) in C/C++ code or a library.") to tr("حلّل الـ backtrace بـ ndk-stack.", "Analyze the backtrace with ndk-stack.")
        }
        val whyExtra = buildList {
            val fv = fault.removePrefix("0x").toLongOrNull(16)
            if (fv != null && fv in 0..0xfff) add(tr("عنوان الخطأ $fault قريب من صفر: غالباً null pointer dereference.", "Fault address $fault is near zero: most likely a null pointer dereference."))
            if (cause.isNotEmpty()) add(tr("حسب النظام: $cause.", "According to the system: $cause."))
            if (abort.isNotEmpty()) add(tr("رسالة الإيقاف: $abort", "Abort message: $abort"))
        }
        val why = (listOf(why0) + whyExtra).joinToString(" ")

        val cmds = parsed
            .filter { it.lib.isNotEmpty() && !it.resolved && (it.sym.isBlank() || it.sym.startsWith("<unknown")) }
            .sortedBy { if (sysPathRe.containsMatchIn(it.raw)) 1 else 0 }
            .take(3)
            .map { "llvm-addr2line -f -C -e ${it.lib} 0x${it.pc.trimStart('0').ifEmpty { "0" }}" }
        val fix = if (cmds.isEmpty()) fix0
        else fix0 + tr("\nلفك الرموز (استخدم ملف .so اللي فيه symbols، أو حمّله من زرار \"رموز native\"):\n", "\nTo symbolize (use a .so file with symbols, or load it with the \"Native symbols\" button):\n") + cmds.joinToString("\n")

        val message = listOfNotNull(
            codeName.ifEmpty { null }, fault.ifEmpty { null }?.let { "fault addr $it" },
            threadName.ifEmpty { null }?.let { "thread $it" },
        ).joinToString(tr("، ", ", "))

        return Finding(tr("كراش Native", "Native crash"), sig, message, why, fix, frame, shown.joinToString("\n"),
            pkg = pkg, index = i, time = ls[i].time, context = ctxBefore(ls, i, ls[i].pid, pkg))
    }

    // ------------------------------------------------------------------
    // ANR + thread dumps (فكرة 1)
    // ------------------------------------------------------------------
    private class Thr(val name: String, val tid: Int, val state: String) {
        val frames = ArrayList<String>()
        var waits: String = ""
        var heldBy: Int = -1
    }

    private class Dump(val pid: Int, var cmd: String, val start: Int) {
        val threads = ArrayList<Thr>()
    }

    private class DumpInfo(
        val why: String, val fix: String, val frame: String?, val trace: String, val interesting: Boolean,
    )

    private fun parseDumps(ls: List<L>): List<Dump> {
        val dumps = ArrayList<Dump>()
        var cur: Dump? = null
        var t: Thr? = null
        for (k in ls.indices) {
            val s = ls[k].msg
            if (s.isBlank()) { t = null; continue }
            if (s.startsWith("-----")) {
                val h = dumpHdrRe.find(s)
                if (h != null) { cur = Dump(h.groupValues[1].toInt(), "", k).also { dumps += it } }
                t = null
                continue
            }
            if (s.startsWith("Cmd line:")) {
                cmdRe.find(s)?.let { cur?.cmd = it.groupValues[1] }
                continue
            }
            if (s[0] == '"' && s.contains("prio=")) {
                val m = thrRe.find(s)
                if (m != null) {
                    val d = cur ?: Dump(-1, "", k).also { dumps += it; cur = it }
                    val th = Thr(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3])
                    d.threads += th
                    t = th
                    continue
                }
            }
            val th = t ?: continue
            val tr = s.trim()
            when {
                tr.startsWith("at ") -> th.frames += tr.substring(3)
                tr.startsWith("- waiting to lock") -> {
                    val w = waitLockRe.find(tr)
                    if (w != null) { th.waits = w.groupValues[1]; th.heldBy = w.groupValues[2].toInt() }
                    else th.waits = "unknown"
                }
            }
        }
        return dumps
    }

    private val mainHints = listOf(
        Regex("BinderProxy\\.transact|Binder\\.transact|nativeWaitForBinder") to
            tr("مستني رد Binder من عملية تانية (غالباً system_server أو service بطيئة): اعمل الاستدعاء من thread خلفي.", "Waiting for a Binder reply from another process (usually system_server or a slow service): make the call from a background thread."),
        Regex("SharedPreferencesImpl|QueuedWork\\.waitToFinish") to
            tr("مستني SharedPreferences (apply/commit): استخدم DataStore أو اكتب من الخلفية.", "Waiting on SharedPreferences (apply/commit): use DataStore or write from the background."),
        Regex("android\\.database\\.sqlite|androidx\\.room") to
            tr("استعلام قاعدة بيانات على الـ Main thread.", "Database query on the Main thread."),
        Regex("java\\.net\\.|okhttp3|SocketInputStream|socketRead|Linux\\.(?:read|recvfrom)") to
            tr("شبكة/Socket على الـ Main thread.", "Network/Socket on the Main thread."),
        Regex("Thread\\.sleep|Object\\.wait|LockSupport\\.park|Unsafe\\.park|CountDownLatch|Future\\.get|Thread\\.join") to
            tr("الـ main بينتظر (sleep/wait/join/future.get): ما تحجزش الـ Main thread.", "The main thread is waiting (sleep/wait/join/future.get): don't block the Main thread."),
        Regex("BitmapFactory|android\\.graphics\\.Bitmap") to
            tr("معالجة صور تقيلة على الـ Main thread.", "Heavy image processing on the Main thread."),
        Regex("java\\.io\\.File|FileInputStream|FileOutputStream|IoBridge") to
            tr("I/O ملفات على الـ Main thread.", "File I/O on the Main thread."),
    )

    private fun appFrame(frames: List<String>): String? =
        (frames.firstOrNull { !sys.containsMatchIn(it) } ?: frames.firstOrNull())

    private fun traceOf(t: Thr, max: Int): String =
        "\"${t.name}\" tid=${t.tid} ${t.state}" + t.frames.take(max).joinToString("") { "\n    at $it" }

    private fun explainDump(d: Dump): DumpInfo? {
        val main = d.threads.firstOrNull { it.name == "main" } ?: return null
        val byTid = d.threads.associateBy { it.tid }
        var cycle: List<Thr>? = null
        for (t in d.threads) {
            val seen = ArrayList<Thr>()
            var c: Thr? = t
            while (c != null && c !in seen) { seen += c; c = if (c.heldBy >= 0) byTid[c.heldBy] else null }
            if (c != null) { cycle = seen.subList(seen.indexOf(c), seen.size); break }
        }
        val idle = main.frames.firstOrNull()?.let { it.contains("MessageQueue.nativePollOnce") || it.contains("MessageQueue.next") } == true

        if (cycle != null) {
            val names = cycle.joinToString(" ⇄ ") { "«${it.name}»" }
            val trace = cycle.joinToString("\n\n") { traceOf(it, 25) }
            val frame = appFrame(cycle.flatMap { it.frames })
            return DumpInfo(tr("Deadlock: كل thread مستنية lock ماسكها اللي بعدها: $names.", "Deadlock: each thread is waiting for a lock held by the next one: $names."),
                tr("فرّق ترتيب أخذ الـ locks (lock ordering ثابت)، أو قلّل النطاق المتزامن، أو استخدم أدوات concurrent بدون locks متداخلة.", "Use a consistent lock ordering, reduce the synchronized scope, or use concurrent utilities without nested locks."),
                frame, trace, true)
        }
        if (main.heldBy >= 0) {
            var h = byTid[main.heldBy]
            var hops = 0
            while (h != null && h.heldBy >= 0 && hops++ < 5) h = byTid[h.heldBy] ?: break
            val holderTxt = if (h != null) tr("thread «${h.name}» (tid ${h.tid}، ${h.state}) وبتنفّذ: ${h.frames.firstOrNull() ?: "؟"}", "thread «${h.name}» (tid ${h.tid}, ${h.state}) which is running: ${h.frames.firstOrNull() ?: "?"}")
            else tr("thread رقم ${main.heldBy}", "thread #${main.heldBy}")
            val trace = traceOf(main, 30) + (if (h != null) "\n\n" + traceOf(h, 25) else "")
            return DumpInfo(tr("الـ main thread محبوس (${main.state}) على lock ${main.waits} ماسكها $holderTxt.", "The main thread is blocked (${main.state}) on lock ${main.waits} held by $holderTxt."),
                tr("اعرف مين ماسك الـ lock وليه بيطوّل: انقل شغله التقيل برّه الـ synchronized، أو ما تلمسش نفس الـ lock من الـ Main thread.", "Find out who holds the lock and why it takes so long: move its heavy work outside the synchronized block, or don't touch the same lock from the Main thread."),
                appFrame(main.frames), trace, true)
        }
        val head = main.frames.take(10).joinToString("\n")
        val hint = mainHints.firstOrNull { it.first.containsMatchIn(head) }?.second
        val why = when {
            idle -> tr("الـ main thread كان فاضي وقت الـ dump (الـ ANR غالباً حصل قبلها بوقت أو سببها Binder/Service).", "The main thread was idle at dump time (the ANR probably happened earlier, or was caused by Binder/Service).")
            hint != null -> tr("الـ main thread ${main.state}: $hint", "The main thread ${main.state}: $hint")
            else -> tr("الـ main thread (${main.state}) مشغول في: ${main.frames.firstOrNull() ?: "؟"}", "The main thread (${main.state}) is busy in: ${main.frames.firstOrNull() ?: "?"}")
        }
        return DumpInfo(why,
            tr("انقل الشغل ده لـ thread خلفي (coroutine على Dispatchers.IO/Default) وفعّل StrictMode في debug.", "Move this work to a background thread (a coroutine on Dispatchers.IO/Default) and enable StrictMode in debug."),
            appFrame(main.frames), traceOf(main, 40), !idle)
    }

    private fun cpuInsight(lines: List<String>, pid: Int, pkg: String): String? {
        var total: Triple<Double, Double, Double>? = null
        var app: Double? = null
        for (s in lines) {
            val t = cpuTotalRe.find(s)
            if (t != null && total == null) {
                total = Triple(
                    (t.groupValues[2].toDoubleOrNull() ?: 0.0) + (t.groupValues[3].toDoubleOrNull() ?: 0.0),
                    t.groupValues[4].toDoubleOrNull() ?: 0.0,
                    t.groupValues[1].toDoubleOrNull() ?: 0.0,
                )
                continue
            }
            val p = cpuProcRe.find(s)
            if (p != null && (p.groupValues[2] == pid.toString() || p.groupValues[3].startsWith(pkg))) {
                app = p.groupValues[1].toDoubleOrNull()
            }
        }
        val usedCpu = total?.first
        val iowait = total?.second
        return when {
            iowait != null && iowait >= 20 -> tr("الجهاز كله مشغول بالـ I/O (iowait ${iowait.toInt()}%): غالباً قراءة/كتابة تقيلة على الـ Main thread أو تخزين بطيء.", "The whole device is busy with I/O (iowait ${iowait.toInt()}%): probably heavy reads/writes on the Main thread or slow storage.")
            app != null && app >= 50 -> tr("التطبيق استهلك ${app.toInt()}% CPU: حلقة أو حساب تقيل على الـ Main thread.", "The app used ${app.toInt()}% CPU: a loop or heavy computation on the Main thread.")
            usedCpu != null && usedCpu >= 90 && (app == null || app < 20) -> tr("الجهاز كله مضغوط من عمليات تانية (CPU ${usedCpu.toInt()}%)، مش التطبيق لوحده.", "The whole device is under pressure from other processes (CPU ${usedCpu.toInt()}%), not just the app.")
            app != null && app < 10 -> tr("التطبيق مكنش بيستهلك CPU تقريباً (${app}%): يعني محبوس/منتظر (lock أو Binder أو I/O) مش بيحسب.", "The app was using almost no CPU (${app}%): so it was blocked/waiting (lock, Binder or I/O), not computing.")
            else -> null
        }
    }

    private fun anrAt(ls: List<L>, i: Int, pkg: String, dumps: List<Dump>, usedDumps: MutableSet<Dump>): Finding {
        var reason = ""
        var pid = -1
        val window = ArrayList<String>()
        for (j in i + 1 until minOf(ls.size, i + 80)) {
            val s = ls[j].msg
            if (s.contains("ANR in ")) break
            window += s
            if (j <= i + 12 && reason.isEmpty()) reasonRe.find(s)?.let { reason = it.groupValues[1] }
            if (pid < 0) anrPidRe.find(s.trim())?.let { pid = it.groupValues[1].toInt() }
        }
        var why = when {
            "Input dispatching" in reason -> tr("التطبيق ما ردش على اللمس خلال 5 ثواني: الـ Main thread مشغول.", "The app didn't respond to touch within 5 seconds: the Main thread is busy.")
            "Broadcast of" in reason -> tr("BroadcastReceiver أخد وقت طويل في onReceive.", "A BroadcastReceiver took too long in onReceive.")
            "executing service" in reason -> tr("Service أخدت وقت طويل في onCreate أو onStartCommand.", "A Service took too long in onCreate or onStartCommand.")
            else -> tr("الـ Main thread اتجمّد وقت طويل.", "The Main thread froze for a long time.")
        }
        var fix = tr("شغّل Profiler وشوف إيه اللي على الـ Main thread، وانقل الشغل التقيل للخلفية وفعّل StrictMode في debug.", "Run the Profiler to see what is on the Main thread, move the heavy work to the background, and enable StrictMode in debug.")
        var frame: String? = null
        var trace = ""

        cpuInsight(window, pid, pkg)?.let { why += "\n" + it }

        val dump = dumps.firstOrNull { it.cmd == pkg || (pid > 0 && it.pid == pid) }
            ?: if (dumps.size == 1 && dumps[0].cmd.isBlank()) dumps[0] else null
        if (dump != null) {
            explainDump(dump)?.let { info ->
                usedDumps += dump
                why += "\n" + info.why
                fix = info.fix
                frame = info.frame
                trace = info.trace
            }
        }
        return Finding(tr("ANR: التطبيق مش بيرد", "ANR: the app is not responding"), pkg, reason, why, fix, frame, trace,
            severity = SEV_HANG, pkg = pkg, index = i, time = ls[i].time,
            context = ctxBefore(ls, i, ls[i].pid, pkg))
    }

    // ------------------------------------------------------------------
    // Kernel (بدون بناء window إلا بعد مطابقة)
    // ------------------------------------------------------------------
    private fun kernel(ls: List<L>, i: Int): Finding? {
        val m = ls[i].msg
        fun win() = ls.subList(maxOf(0, i - 30), minOf(ls.size, i + 40)).joinToString("\n") { it.msg }
        fun pc(w: String) = pcRe.find(w)?.groupValues?.get(1)?.trim()

        panicRe.find(m)?.let { x ->
            val r = x.groupValues[1]
            val (why, fix) = when {
                "Attempted to kill init" in r -> tr("عملية init ماتت: غالباً ملف نظام أو SELinux اتعدل وبوّظ الإقلاع.", "The init process died: probably a system file or SELinux was modified and broke boot.") to
                    tr("راجع آخر تعديل على /system أو sepolicy وارجع للنسخة السليمة.", "Review the last change to /system or sepolicy and go back to the working version.")
                "Fatal exception in interrupt" in r -> tr("كراش جوه interrupt handler: غالباً درايفر (لمس، شحن، سنسور).", "Crash inside an interrupt handler: usually a driver (touch, charging, sensor).") to
                    tr("شوف الدالة المسؤولة وارجع آخر تعديل في الدرايفر.", "Find the responsible function and revert the last change in the driver.")
                "Unable to mount root" in r -> tr("الكيرنل مش لاقي الـ root filesystem: partition أو fstab أو boot.img غلط.", "The kernel can't find the root filesystem: wrong partition, fstab or boot.img.") to
                    tr("اعمل flash لـ boot وsystem لنفس الإصدار.", "Flash boot and system of the same version.")
                else -> tr("الكيرنل وقّف النظام عمداً بعد خطأ مش ممكن التعافي منه.", "The kernel deliberately stopped the system after an unrecoverable error.") to
                    tr("ابدأ من سطر Oops أو BUG اللي قبل الـ panic.", "Start from the Oops or BUG line before the panic.")
            }
            val w = win()
            return Finding("Kernel panic", r.ifBlank { tr("بدون سبب", "No reason") }, "", why, fix, pc(w), w, index = i, time = ls[i].time)
        }
        oopsRe.find(m)?.let { x ->
            val t = x.groupValues[1]
            val why = if ("NULL pointer" in t) tr("درايفر أو كود كيرنل بيستخدم pointer فاضي.", "A driver or kernel code is using a null pointer.")
            else if ("paging request" in t) tr("وصول لعنوان ذاكرة مش صالح: غالباً use-after-free.", "Access to an invalid memory address: probably a use-after-free.")
            else tr("خطأ في الكيرنل أثناء $t.", "Kernel error during $t.")
            val w = win()
            return Finding("Kernel Oops", t, tr("العنوان: ${x.groupValues[2]}", "Address: ${x.groupValues[2]}"), why,
                tr("حدد الدالة المسؤولة وراجع آخر تعديل في الدرايفر أو حدّث الـ firmware.", "Identify the responsible function and review the last driver change, or update the firmware."), pc(w), w,
                index = i, time = ls[i].time)
        }
        oomRe.find(m)?.let { x ->
            return Finding(tr("نفاد الذاكرة", "Out of memory"), tr("الكيرنل قتل: ${x.groupValues[2]}", "The kernel killed: ${x.groupValues[2]}"), "",
                tr("الذاكرة خلصت فالكيرنل قتل عملية. لو بيتكرر فيه تطبيق بيستهلك ذاكرة كتير.", "Memory ran out so the kernel killed a process. If it repeats, some app is using too much memory."),
                tr("راجع استهلاك الذاكرة وحجم ZRAM وأي تسريب.", "Review memory usage, ZRAM size, and any leaks."), null, win(),
                severity = SEV_SYSTEM, index = i, time = ls[i].time)
        }
        wdRe.find(m)?.let { x ->
            val w = win()
            return Finding("Watchdog / Lockup", x.groupValues[1].take(80), "",
                tr("المعالج أو النظام اتجمد ومرجعش يرد: غالباً درايفر أو حلقة لا نهائية أو جهد/تردد غير مستقر.", "The processor or system froze and never responded: usually a driver, an infinite loop, or unstable voltage/frequency."),
                tr("لو بعد overclock أو undervolt رجّع الإعدادات، وإلا شوف الدالة المسؤولة.", "If after an overclock or undervolt, revert the settings; otherwise look at the responsible function."), pc(w), w,
                severity = SEV_HANG, index = i, time = ls[i].time)
        }
        val tag = ls[i].tag
        if (tag.isEmpty() || tag == "healthd" || tag.startsWith("thermal")) {
            thermRe.find(m)?.let { x ->
                return Finding(tr("حرارة", "Thermal"), x.groupValues[1].take(80), "",
                    tr("الجهاز وصل لحد حرارة خطير والنظام قفل أو قلّل الأداء.", "The device reached a dangerous temperature and the system shut down or throttled performance."),
                    tr("افحص التبريد أو الشحن أثناء الاستخدام الثقيل وراجع thermal configs لو الروم معدل.", "Check cooling or charging during heavy use, and review the thermal configs if the ROM is modified."), null, win(),
                    severity = SEV_SYSTEM, index = i, time = ls[i].time)
            }
            battRe.find(m)?.let {
                return Finding(tr("بطارية", "Battery"), m.take(80), "",
                    tr("الجهد وصل لمستوى حرج فالنظام قفل نفسه.", "Voltage reached a critical level so the system shut itself down."),
                    tr("جرّب شاحن/كابل تاني، وافحص صحة البطارية.", "Try another charger/cable, and check the battery health."), null, win(),
                    severity = SEV_SYSTEM, index = i, time = ls[i].time)
            }
        }
        return null
    }

    // ------------------------------------------------------------------
    // أنماط الأداء (فكرة 7)
    // ------------------------------------------------------------------
    private class PerfAgg {
        var skipN = 0; var skipMax = 0; var skipIdx = -1; var skipTime = ""
        var gcN = 0; var gcAlloc = 0; var gcMaxMs = 0L; var gcIdx = -1; var gcTime = ""
        var monN = 0; var monMaxMs = 0L; var monText = ""; var monIdx = -1; var monTime = ""
        var slowN = 0; var slowMax = 0; var slowIdx = -1; var slowTime = ""

        fun feed(x: L, i: Int) {
            val m = x.msg
            when {
                m.startsWith("Skipped ") -> skippedRe.find(m)?.let {
                    val n = it.groupValues[1].toInt()
                    if (skipN++ == 0) { skipIdx = i; skipTime = x.time }
                    if (n > skipMax) skipMax = n
                }
                m.contains("GC freed") -> gcRe.find(m)?.let {
                    val t = ms(it.groupValues[2], it.groupValues[3])
                    if (gcN++ == 0) { gcIdx = i; gcTime = x.time }
                    if (it.groupValues[1].startsWith("Alloc")) gcAlloc++
                    if (t > gcMaxMs) gcMaxMs = t
                }
                m.contains("Long monitor contention") -> monitorRe.find(m)?.let {
                    val t = ms(it.groupValues[5], it.groupValues[6])
                    if (monN++ == 0) { monIdx = i; monTime = x.time }
                    if (t > monMaxMs) { monMaxMs = t; monText = "${it.groupValues[3]} (owner ${it.groupValues[1]})" }
                }
                m.startsWith("Slow ") -> slowRe.find(m)?.let {
                    val t = it.groupValues[1].toInt()
                    if (slowN++ == 0) { slowIdx = i; slowTime = x.time }
                    if (t > slowMax) slowMax = t
                }
            }
        }

        fun findings(): List<Finding> {
            val r = ArrayList<Finding>()
            if (skipN > 0) r += Finding(
                tr("أداء: Frames متخطاة", "Performance: skipped frames"), tr("Skipped $skipMax frames (أقصى)", "Skipped $skipMax frames (max)"), tr("حصل $skipN مرة", "Happened $skipN times"),
                tr("الـ Main thread اتأخر حوالي ${skipMax * 16}ms (≈$skipMax frame على 60Hz): الواجهة بتهنّج.", "The Main thread lagged about ${skipMax * 16}ms (≈$skipMax frames at 60Hz): the UI is janky."),
                tr("قِس بـ Perfetto/Profiler، وانقل الشغل التقيل من onCreate وonBind والـ adapters للخلفية، وقلّل الـ overdraw.", "Measure with Perfetto/Profiler, move heavy work out of onCreate, onBind and adapters to the background, and reduce overdraw."),
                null, "", count = skipN, severity = SEV_PERF, index = skipIdx, time = skipTime)
            if (gcAlloc >= 5 || gcMaxMs >= 50) r += Finding(
                tr("أداء: GC", "Performance: GC"), tr("$gcN عملية GC (Alloc: $gcAlloc، أطولها ${gcMaxMs}ms)", "$gcN GC runs (Alloc: $gcAlloc, longest ${gcMaxMs}ms)"), "",
                tr("الـ GC شغال كتير أو لفترة طويلة: ضغط على الذاكرة (allocations كتير أو تسريب).", "The GC is running a lot or for a long time: memory pressure (many allocations or a leak)."),
                tr("قلّل الـ allocations جوه onDraw والـ loops، استخدم pooling، وافحص Memory Profiler وLeakCanary.", "Reduce allocations inside onDraw and loops, use pooling, and check the Memory Profiler and LeakCanary."),
                null, "", count = gcN, severity = SEV_PERF, index = gcIdx, time = gcTime)
            if (monN > 0) r += Finding(
                tr("أداء: Lock contention", "Performance: lock contention"), monText.take(120), tr("أطول انتظار ${monMaxMs}ms", "Longest wait ${monMaxMs}ms"),
                tr("thread استنت lock ماسكها thread تانية فترة طويلة (monitor contention).", "A thread waited a long time for a lock held by another thread (monitor contention)."),
                tr("صغّر الـ synchronized blocks، وما تعملش I/O أو شبكة وانت ماسك lock.", "Shrink the synchronized blocks, and don't do I/O or network while holding a lock."),
                null, "", count = monN, severity = SEV_PERF, index = monIdx, time = monTime)
            if (slowN > 0) r += Finding(
                tr("أداء: رسائل بطيئة على الـ Looper", "Performance: slow Looper messages"), tr("أبطأ رسالة ${slowMax}ms", "Slowest message ${slowMax}ms"), tr("حصل $slowN مرة", "Happened $slowN times"),
                tr("رسائل بتتعالج ببطء على Looper (غالباً الـ main) وده بيأخر الواجهة.", "Messages are processed slowly on a Looper (usually the main one), which delays the UI."),
                tr("حدد الـ Handler أو الـ callback من اللوج واللي حواليه وانقل شغله للخلفية.", "Identify the Handler or callback from the log and its surroundings and move its work to the background."),
                null, "", count = slowN, severity = SEV_PERF, index = slowIdx, time = slowTime)
            return r
        }
    }

    private fun strict(ls: List<L>, i: Int): Finding? {
        val x = ls[i]
        val m = strictRe.find(x.msg) ?: return null
        val dur = m.groupValues[1]
        val title = m.groupValues[2].trim().ifEmpty { "StrictMode violation" }
        val frames = ArrayList<String>()
        for (j in i + 1 until minOf(ls.size, i + 40)) {
            val y = ls[j]
            if (y.pid != x.pid) continue
            val t = y.msg.trim()
            if (t.startsWith("at ")) frames += t.substring(3) else if (frames.isNotEmpty()) break
        }
        val app = frames.firstOrNull { !sys.containsMatchIn(it) }
        return Finding("StrictMode", title.take(120), "",
            tr("مخالفة StrictMode: عملية ممنوعة (غالباً I/O أو شبكة أو disk read) اتعملت على thread حساس.", "StrictMode violation: a forbidden operation (usually I/O, network or a disk read) ran on a sensitive thread.") +
                (if (dur.isNotEmpty()) tr(" المدة: ${dur}ms.", " Duration: ${dur}ms.") else ""),
            tr("انقل العملية للخلفية، أو عدّل السياسة لو مقصودة.", "Move the operation to the background, or adjust the policy if it's intentional."),
            app, frames.take(20).joinToString("\n") { "    at $it" },
            severity = SEV_PERF, index = i, time = x.time)
    }
}
