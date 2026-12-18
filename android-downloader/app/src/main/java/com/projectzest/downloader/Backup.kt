package com.projectzest.downloader

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** منطق النسخ الاحتياطي (JSON فقط، من غير أندرويد عشان يتختبر). */
object BackupLogic {
    const val VERSION = 1
    private const val APP = "zest-downloader"

    /** إعدادات القفل ومؤقتات داخلية: ما بتتنسخش ولا بتتستعاد (عشان الـ PIN ما يتسرّبش في ملف). */
    // "proxy" ممكن يحتوي user:pass@host، والنسخة التلقائية بتتحفظ في Documents (مقروءة لتطبيقات تانية)، فبرّه النسخة.
    // "pinV2" علامة ترحيل قفل الـ Keystore (مرتبطة بالجهاز ومينفعش تتنقل).
    val SKIP = setOf("pinHash", "pinSalt", "pinV2", "lockEnabled", "biometric", "lockFails", "lockUntil", "clip", "updatedAt", "proxy")

    /**
     * قايمة السماح: الإعدادات الوحيدة اللي بتتصدّر وبتتستعاد (قايمة المنع SKIP فوق بتفضل كطبقة تانية).
     * إعداد جديد مش هنا مبيدخلش النسخة الاحتياطية لوحده، وده المقصود: النسخة التلقائية بتتحفظ في Documents،
     * فأي إعداد حسّاس يتضاف بعدين ميتسرّبش بالغلط. لما تضيف إعداد عادي في "app" ضيفه هنا.
     * خارجها بقصد: ملفات "perf" و"web" و"resume" (إحصاءات وسجل التصفح ومواضع التشغيل).
     */
    val ALLOW: Set<String> = setOf(
        "abortFragments", "adblock", "animatedBg", "aria2", "audioFormat", "audioLang", "autoBackup", "autoDownload", "autoResume",
        "autoUpdateEngine", "bitrate", "bookmarks", "browserLayout", "bufferSize", "byChannel", "byMonth", "chapters", "chargingOnly",
        "cleanNames", "dataCap", "dataSaver", "datePrefix", "dlWindow", "durationCap", "engineNightly", "extractorRetries",
        "fastAnalysis", "fastCover", "fileClean", "forceIpv4", "fps30", "fragments", "gentleRetry", "geoCountry", "historyCap",
        "historyDays", "homePage", "httpChunk", "keepFullTitle", "kind", "limit", "listFolder", "lockHistory", "lyrics",
        "maxLenMin", "maxSize", "minBattery", "minDuration", "minSpaceMb", "mobileLimit", "nameMax", "nameStyle",
        "netRetries", "netTimeout", "noHashtags", "normalize", "notifyMode", "numberList", "onboarded", "parallel", "parallelAuto",
        "prefetch", "prefetchMobile", "qualityTag", "quickShare", "quietWin", "quotaGb", "raceClients", "recent",
        "requestDelay", "retention", "retries", "rootFolder", "saverHold", "searchSource", "skipLive", "skipSponsors",
        "slowSubs", "splitChapters", "srtFile", "startGap", "startTab", "stripEmoji", "subHours", "subLangs", "subtitles",
        "theme", "throttleFix", "trashBin", "underscores", "usageMobile", "usageWifi", "userPresets", "videoCodec", "videoCover",
        "videoHeight", "warmup", "wifi", "ytClient",
    )

    /** قوالب الموقع (UserPresets) مخزّنة بمفتاح ديناميكي "site:<host>"، فبتتسمح بالبادئة مش بالاسم. */
    const val SITE_PREFIX = "site:"
    private const val MAX_STRING = 200_000
    private const val MAX_SITE_PRESET = 300

    fun allowed(key: String): Boolean =
        key !in SKIP && (key in ALLOW || (key.startsWith(SITE_PREFIX) && key.length in SITE_PREFIX.length + 1..160))

    /** فحص القيمة وقت الاستعادة: ملف النسخة ممكن حد يكون عدّله. */
    fun validValue(key: String, v: Any): Boolean = when {
        v is String && v.length > MAX_STRING -> false
        key.startsWith(SITE_PREFIX) -> v is String && v.length <= MAX_SITE_PRESET && v.split("|").size == 5
        key == "homePage" -> v is String && (v.isBlank() || safeUrl(v))
        else -> true
    }

    /** لينك مسموح بيه في الاستعادة: http/https بس (file: بيتشغّل بـ --enable-file-urls فممنوع من نسخة مش موثوقة). */
    fun safeUrl(u: String?): Boolean = u != null && (u.startsWith("http://", true) || u.startsWith("https://", true))

    /**
     * النسخة ملف ممكن حد يكون عدّله، فبنفلتر عناصره: لينك مش http(s) → العنصر يتشال،
     * و savedUri لازم يكون من MediaStore بتاعنا، و cover (مسار محلي على الجهاز الأصلي) بيتشال.
     */
    fun sanitizeItems(arr: JSONArray): JSONArray {
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!safeUrl(o.optString("url", null))) continue
            val saved = o.optString("savedUri", "")
            if (saved.isNotEmpty() && !saved.startsWith("content://media/")) o.put("savedUri", JSONObject.NULL)
            o.put("cover", JSONObject.NULL)
            out.put(o)
        }
        return out
    }

    fun sanitizeSubs(arr: JSONArray): JSONArray {
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (safeUrl(o.optString("url", null))) out.put(o)
        }
        return out
    }

    class Decoded(val prefs: Map<String, Any>, val items: JSONArray, val subs: JSONArray)

    fun encode(prefs: Map<String, *>, items: JSONArray, subs: JSONArray, now: Long): String {
        val p = JSONObject()
        for ((k, v) in prefs) {
            if (!allowed(k)) continue
            val o = JSONObject()
            when (v) {
                is Boolean -> o.put("t", "b").put("v", v)
                is Int -> o.put("t", "i").put("v", v)
                is Long -> o.put("t", "l").put("v", v)
                is Float -> o.put("t", "f").put("v", v.toDouble())
                is String -> o.put("t", "s").put("v", v)
                else -> continue
            }
            p.put(k, o)
        }
        return JSONObject().put("app", APP).put("version", VERSION).put("created", now)
            .put("prefs", p).put("items", items).put("subs", subs).toString()
    }

    fun decode(text: String?): Decoded? {
        if (text.isNullOrBlank()) return null
        return try {
            val root = JSONObject(text)
            if (root.optString("app") != APP || root.optInt("version", 0) !in 1..VERSION) return null
            val out = LinkedHashMap<String, Any>()
            val p = root.optJSONObject("prefs") ?: JSONObject()
            for (k in p.keys()) {
                if (!allowed(k)) continue
                val o = p.getJSONObject(k)
                val v: Any = when (o.getString("t")) {
                    "b" -> o.getBoolean("v")
                    "i" -> o.getInt("v")
                    "l" -> o.getLong("v")
                    "f" -> o.getDouble("v").toFloat()
                    "s" -> o.getString("v")
                    else -> continue
                }
                if (!validValue(k, v)) continue
                out[k] = v
            }
            Decoded(out, sanitizeItems(root.optJSONArray("items") ?: JSONArray()), sanitizeSubs(root.optJSONArray("subs") ?: JSONArray()))
        } catch (_: Exception) {
            null
        }
    }
}

/** نسخة احتياطية كل أسبوع (وقت فتح التطبيق) في Documents/<المجلد الأساسي>/Backups، وبنمسح اللي قبلها. */
object AutoBackup {
    @Synchronized
    fun run(ctx: Context, force: Boolean = false) {
        val prefs = ctx.getSharedPreferences("app", 0)
        if (!prefs.getBoolean("autoBackup", false)) return
        val state = ctx.getSharedPreferences("autoBackup", 0) // برّه النسخة نفسها
        val now = System.currentTimeMillis()
        if (!force && !AutoBackupLogic.due(state.getLong("last", 0L), now)) return
        val text = BackupLogic.encode(prefs.all, Downloads.exportJson(), SubscriptionStore.exportJson(), now)
        val folder = RootFolderLogic.resolve(prefs.getString("rootFolder", null)) + "/Backups"
        val day = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date(now))
        val uri = MediaSaver.saveSmall(ctx, text.toByteArray(Charsets.UTF_8), false, folder, "zest-auto-$day.json", "application/json") ?: return
        state.getString("uri", null)?.takeIf { it != uri.toString() }?.let { MediaSaver.delete(ctx, it) }
        state.edit().putLong("last", now).putString("uri", uri.toString()).apply()
    }
}

object BackupManager {
    fun export(ctx: Context, uri: Uri): Boolean = try {
        val prefs = ctx.getSharedPreferences("app", 0).all
        val text = BackupLogic.encode(prefs, Downloads.exportJson(), SubscriptionStore.exportJson(), System.currentTimeMillis())
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
    } catch (_: Exception) { false }

    /** بيرجّع عدد التحميلات المستعادة (0 أو أكتر)، أو -1 لو الملف مش نسخة صالحة. */
    fun restore(ctx: Context, uri: Uri): Int {
        val text = try {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (_: Exception) { null }
        val d = BackupLogic.decode(text) ?: return -1
        val e = ctx.getSharedPreferences("app", 0).edit()
        for ((k, v) in d.prefs) when (v) {
            is Boolean -> e.putBoolean(k, v)
            is Int -> e.putInt(k, v)
            is Long -> e.putLong(k, v)
            is Float -> e.putFloat(k, v)
            is String -> e.putString(k, v)
        }
        e.apply()
        SubscriptionStore.importJson(d.subs)
        SubscriptionScheduler.schedule(ctx)
        EngineUpdateScheduler.schedule(ctx)
        return Downloads.importJson(d.items)
    }
}
