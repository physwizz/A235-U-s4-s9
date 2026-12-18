package com.projectzest.launcher

import org.json.JSONObject

import android.content.Context

/** إعدادات اللانشر (SharedPreferences). القوائم بتتخزن سطر لكل عنصر. */
class LauncherPrefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    private val strings = listOf("accent", "favorites", "dock", "hidden", "names", "folders", "uses", "focus", "pins", "iconPack", "design")
    private val ints = listOf("theme", "columns", "iconShape", "focusFrom", "focusTo", "doubleTap", "favRows", "iconSize", "dim", "swipeDown", "glassStyle", "glassLevel", "twoSwipeUp", "twoSwipeDown")
    private val bools = listOf("labels", "wallpaper", "zestCard", "focusOn", "focusSchedule", "sortByUse", "showRecents", "locked", "showClock", "showGreeting", "autoKeyboard", "autoLaunch", "showSearch", "showDock", "lockHidden", "showUsage", "themedIcons", "showContacts", "liquidMotion", "saveHistory", "iconSwipe", "webSuggest", "biometric", "youIcons")

    fun export(): String {
        val all = sp.all
        val o = JSONObject().put("zestLauncher", 1)
        (strings + ints + bools).forEach { k -> all[k]?.let { o.put(k, it) } }
        return o.toString(2)
    }

    fun import(json: String): Boolean = runCatching {
        val o = JSONObject(json)
        require(o.getInt("zestLauncher") == 1)
        val e = sp.edit()
        strings.forEach { if (o.has(it)) e.putString(it, o.getString(it)) }
        ints.forEach { if (o.has(it)) e.putInt(it, o.getInt(it)) }
        bools.forEach { if (o.has(it)) e.putBoolean(it, o.getBoolean(it)) }
        e.putBoolean("seeded", true).apply()
    }.isSuccess

    var folders: List<Folder>
        get() = decodeFolders(sp.getString("folders", null))
        set(v) = sp.edit().putString("folders", encodeFolders(v)).apply()

    var uses: Map<String, Int>
        get() = decodeUses(sp.getString("uses", null))
        set(v) = sp.edit().putString("uses", encodeUses(v)).apply()

    var focus: List<String>
        get() = decodeList(sp.getString("focus", null))
        set(v) = sp.edit().putString("focus", encodeList(v)).apply()

    var focusOn: Boolean
        get() = sp.getBoolean("focusOn", false)
        set(v) = sp.edit().putBoolean("focusOn", v).apply()

    var focusSchedule: Boolean
        get() = sp.getBoolean("focusSchedule", false)
        set(v) = sp.edit().putBoolean("focusSchedule", v).apply()

    var focusFrom: Int
        get() = sp.getInt("focusFrom", 9).coerceIn(0, 23)
        set(v) = sp.edit().putInt("focusFrom", v).apply()

    var focusTo: Int
        get() = sp.getInt("focusTo", 17).coerceIn(0, 23)
        set(v) = sp.edit().putInt("focusTo", v).apply()

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

    /** 0 = ولا حاجة، 1 = بحث، 2 = الإشعارات */
    var doubleTap: Int
        get() = sp.getInt("doubleTap", 1).coerceIn(0, 3)
        set(v) = sp.edit().putInt("doubleTap", v).apply()

    var favRows: Int
        get() = sp.getInt("favRows", 2).coerceIn(2, 4)
        set(v) = sp.edit().putInt("favRows", v).apply()

    var sortByUse: Boolean
        get() = sp.getBoolean("sortByUse", false)
        set(v) = sp.edit().putBoolean("sortByUse", v).apply()

    var names: Map<String, String>
        get() = decodeList(sp.getString("names", null)).mapNotNull { l ->
            val p = l.split('\t', limit = 2)
            if (p.size == 2) p[0] to p[1] else null
        }.toMap()
        set(v) = sp.edit().putString("names", v.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()

    var showRecents: Boolean
        get() = sp.getBoolean("showRecents", true)
        set(v) = sp.edit().putBoolean("showRecents", v).apply()

    var locked: Boolean
        get() = sp.getBoolean("locked", false)
        set(v) = sp.edit().putBoolean("locked", v).apply()

    fun reset() = sp.edit().clear().putBoolean("onboarded", true).apply()

    var iconSize: Int
        get() = sp.getInt("iconSize", 56).coerceIn(48, 62)
        set(v) = sp.edit().putInt("iconSize", v).apply()

    var showClock: Boolean
        get() = sp.getBoolean("showClock", true)
        set(v) = sp.edit().putBoolean("showClock", v).apply()

    var showGreeting: Boolean
        get() = sp.getBoolean("showGreeting", false)
        set(v) = sp.edit().putBoolean("showGreeting", v).apply()

    var autoKeyboard: Boolean
        get() = sp.getBoolean("autoKeyboard", false)
        set(v) = sp.edit().putBoolean("autoKeyboard", v).apply()

    var autoLaunch: Boolean
        get() = sp.getBoolean("autoLaunch", false)
        set(v) = sp.edit().putBoolean("autoLaunch", v).apply()

    var showSearch: Boolean
        get() = sp.getBoolean("showSearch", true)
        set(v) = sp.edit().putBoolean("showSearch", v).apply()

    /** التطبيقات المخفية بتتفتح بقفل الشاشة (بحث + قايمة الإعدادات). */
    var lockHidden: Boolean
        get() = sp.getBoolean("lockHidden", false)
        set(v) = sp.edit().putBoolean("lockHidden", v).apply()

    /** آخر عمليات البحث (مش بتتصدّر مع النسخة الاحتياطية). */
    var searchHistory: List<String>
        get() = decodeList(sp.getString("searchHistory", null))
        set(v) = sp.edit().putString("searchHistory", encodeList(v)).apply()

    var saveHistory: Boolean
        get() = sp.getBoolean("saveHistory", true)
        set(v) = sp.edit().putBoolean("saveHistory", v).apply()

    /** 0 = كلاسيك، 1 = Liquid Glass */
    var glassStyle: Int
        get() = GLASS_CLASSIC // الليكويد جلاس اتشال — كلاسيك بس
        set(v) = sp.edit().putInt("glassStyle", v).apply()

    /** قوة الزجاج بالمية (٠–١٠٠) */
    var glassLevel: Int
        get() = sp.getInt("glassLevel", 60).coerceIn(0, 100)
        set(v) = sp.edit().putInt("glassLevel", v).apply()

    /** حركة الخلفية السايلة في Liquid */
    var liquidMotion: Boolean
        get() = sp.getBoolean("liquidMotion", true)
        set(v) = sp.edit().putBoolean("liquidMotion", v).apply()

    var themedIcons: Boolean
        get() = sp.getBoolean("themedIcons", false)
        set(v) = sp.edit().putBoolean("themedIcons", v).apply()

    var pins: List<Pin>
        get() = decodePins(sp.getString("pins", null))
        set(v) = sp.edit().putString("pins", encodePins(v)).apply()

    /** مش بيتصدّر مع النسخة الاحتياطية. */
    var lastSnapshot: Long
        get() = sp.getLong("lastSnapshot", 0L)
        set(v) = sp.edit().putLong("lastSnapshot", v).apply()

    var showContacts: Boolean
        get() = sp.getBoolean("showContacts", false)
        set(v) = sp.edit().putBoolean("showContacts", v).apply()

    var showUsage: Boolean
        get() = sp.getBoolean("showUsage", true)
        set(v) = sp.edit().putBoolean("showUsage", v).apply()

    var showDock: Boolean
        get() = sp.getBoolean("showDock", true)
        set(v) = sp.edit().putBoolean("showDock", v).apply()

    /** تعتيم خلفية الجهاز بالمية */
    var dim: Int
        get() = sp.getInt("dim", 30).coerceIn(0, 80)
        set(v) = sp.edit().putInt("dim", v).apply()

    /** 0 = الإشعارات، 1 = البحث */
    var swipeDown: Int
        get() = sp.getInt("swipeDown", 0).coerceIn(0, 1)
        set(v) = sp.edit().putInt("swipeDown", v).apply()

    /** رقم/اسم التصميم المختار من [DESIGNS] ("" = ولا واحد، الثيم واللون يدوي). */
    var design: String
        get() = sp.getString("design", "") ?: ""
        set(v) = sp.edit().putString("design", v).apply()

    var accent: String
        get() = sp.getString("accent", "sky") ?: "sky"
        set(v) = sp.edit().putString("accent", v).apply()

    /** رقم الثيم في [PALETTES] */
    var theme: Int
        get() = sp.getInt("theme", THEME_SKY)
        set(v) = sp.edit().putInt("theme", v).apply()

    var columns: Int
        get() = sp.getInt("columns", 4).coerceIn(4, 5)
        set(v) = sp.edit().putInt("columns", v).apply()

    var zestCard: Boolean
        get() = sp.getBoolean("zestCard", true)
        set(v) = sp.edit().putBoolean("zestCard", v).apply()

    var showLabels: Boolean
        get() = sp.getBoolean("labels", true)
        set(v) = sp.edit().putBoolean("labels", v).apply()

    var favorites: List<String>
        get() = decodeList(sp.getString("favorites", null))
        set(v) = sp.edit().putString("favorites", encodeList(v)).apply()

    var dock: List<String>
        get() = decodeList(sp.getString("dock", null))
        set(v) = sp.edit().putString("dock", encodeList(v)).apply()

    var hidden: List<String>
        get() = decodeList(sp.getString("hidden", null))
        set(v) = sp.edit().putString("hidden", encodeList(v)).apply()

    /** خلفية الجهاز بدل الخلفية المولّدة */
    var wallpaper: Boolean
        get() = sp.getBoolean("wallpaper", false)
        set(v) = sp.edit().putBoolean("wallpaper", v).apply()

    /** 0 = دايرة، 1 = مربع مدوّر (الافتراضي)، 2 = مربع بحواف خفيفة */
    var iconShape: Int
        get() = sp.getInt("iconShape", 1).coerceIn(0, 2)
        set(v) = sp.edit().putInt("iconShape", v).apply()

    var recents: List<String>
        get() = decodeList(sp.getString("recents", null))
        set(v) = sp.edit().putString("recents", encodeList(v)).apply()

    /** اسم package حزمة الأيقونات المطبّقة (فاضي = الأصلية). */
    var iconPack: String
        get() = sp.getString("iconPack", "") ?: ""
        set(v) = sp.edit().putString("iconPack", v).apply()

    /** إيماءة السحب بصباعين لفوق/لتحت: 0 = لا شيء، 1 = بحث، 2 = الإشعارات، 3 = قفل الشاشة، 4 = الإعدادات. */
    var twoSwipeUp: Int
        get() = sp.getInt("twoSwipeUp", G_NONE).coerceIn(G_NONE, G_SETTINGS)
        set(v) = sp.edit().putInt("twoSwipeUp", v).apply()

    var twoSwipeDown: Int
        get() = sp.getInt("twoSwipeDown", G_NONE).coerceIn(G_NONE, G_SETTINGS)
        set(v) = sp.edit().putInt("twoSwipeDown", v).apply()

    /** سحب لفوق على أيقونة في الرئيسية/الدوك = قايمة الأيقونة (نفس الضغطة الطويلة). */
    var biometric: Boolean
        get() = sp.getBoolean("biometric", true)
        set(v) = sp.edit().putBoolean("biometric", v).apply()

    var youIcons: Boolean
        get() = sp.getBoolean("youIcons", false)
        set(v) = sp.edit().putBoolean("youIcons", v).apply()

    var iconSwipe: Boolean
        get() = sp.getBoolean("iconSwipe", false)
        set(v) = sp.edit().putBoolean("iconSwipe", v).apply()

    /** اقتراحات الويب أثناء الكتابة (بتبعت اللي بتكتبه لجوجل، فمقفولة افتراضياً). */
    var webSuggest: Boolean
        get() = sp.getBoolean("webSuggest", false)
        set(v) = sp.edit().putBoolean("webSuggest", v).apply()

    /** اتعملت التطبيقات الافتراضية (الدوك + تطبيقات Zest) مرة؟ */
    var seeded: Boolean
        get() = sp.getBoolean("seeded", false)
        set(v) = sp.edit().putBoolean("seeded", v).apply()
}
