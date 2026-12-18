package com.projectzest.launcher

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import org.xmlpull.v1.XmlPullParser
import kotlin.math.abs

/** عنصر XML مبسّط (اسم + خصائص)، عشان منطق قراءة appfilter يتجرّب من غير parser أندرويد. */
class Tag(val name: String, val attrs: Map<String, String>)

/** نتيجة قراءة appfilter.xml: خريطة (مفتاح تطبيق → اسم drawable) + خلفيات وإطار للأيقونات اللي مفيش لها أيقونة في الحزمة. */
class AppFilter(val map: Map<String, String>, val backs: List<String>, val upon: String?, val scale: Float) {
    /** خلفية ثابتة لكل تطبيق (من hash المفتاح) عشان شكل الأيقونة ما يتغيرش كل مرة. */
    fun backFor(key: String): String? = if (backs.isEmpty()) null else backs[abs(key.hashCode() % backs.size)]

    companion object {
        /** "ComponentInfo{pkg/cls}" ← "pkg/cls" بنفس شكل مفاتيح اللانشر؛ والاسم النسبي (.Main) بيتكمّل بالـ package. */
        fun componentKey(attr: String?): String? {
            val s = attr?.trim().orEmpty()
            val inner = if (s.startsWith("ComponentInfo{") && s.endsWith("}")) s.substring(14, s.length - 1) else s
            val i = inner.indexOf('/')
            if (i <= 0 || i == inner.lastIndex) return null
            val pkg = inner.substring(0, i)
            var cls = inner.substring(i + 1)
            if (cls.startsWith(".")) cls = pkg + cls
            return "$pkg/$cls"
        }

        /** أول عنصر لنفس المكوّن هو اللي بيكسب (زي باقي اللانشرات). */
        fun parse(tags: Sequence<Tag>): AppFilter {
            val map = LinkedHashMap<String, String>()
            val backs = ArrayList<String>()
            var upon: String? = null
            var scale = 1f
            for (t in tags) when (t.name) {
                "item" -> {
                    val c = componentKey(t.attrs["component"])
                    val d = t.attrs["drawable"]
                    if (c != null && !d.isNullOrBlank() && c !in map) map[c] = d
                }
                "iconback" -> t.attrs.entries.filter { it.key.startsWith("img") }.sortedBy { it.key }.forEach { if (it.value.isNotBlank()) backs += it.value }
                "iconupon" -> upon = t.attrs["img1"]?.takeIf { it.isNotBlank() }
                "scale" -> scale = (t.attrs["factor"]?.toFloatOrNull() ?: 1f).coerceIn(0.3f, 1f)
            }
            return AppFilter(map, backs, upon, scale)
        }
    }
}

class IconPack(val pkg: String, val label: String, val filter: AppFilter, private val res: Resources) {
    fun drawable(name: String): Drawable? = runCatching {
        var id = res.getIdentifier(name, "drawable", pkg)
        if (id == 0) id = res.getIdentifier(name, "mipmap", pkg)
        if (id == 0) null else ResourcesCompat.getDrawable(res, id, null)
    }.getOrNull()
}

class PackInfo(val pkg: String, val label: String)

/** حزم الأيقونات بصيغة ADW/Nova/Apex/Go: بنقرا appfilter.xml (من res/xml أو assets) ونطبّقها على أيقونات التطبيقات. */
object IconPacks {
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.fede.launcher.THEME_ICONPACK",
        "com.anddoes.launcher.THEME", "com.gau.go.launcherex.theme",
    )

    /** الحزمة المطبّقة حالياً (null = أيقونات التطبيقات الأصلية). بتتقري من خيوط الرسم في الخلفية. */
    @Volatile var current: IconPack? = null

    fun installed(ctx: Context): List<PackInfo> {
        val pm = ctx.packageManager
        return ACTIONS.flatMap { a -> runCatching { pm.queryIntentActivities(Intent(a), 0) }.getOrDefault(emptyList()) }
            .mapNotNull { ri -> ri.activityInfo?.packageName?.let { PackInfo(it, ri.loadLabel(pm).toString()) } }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun tagsOf(p: XmlPullParser): Sequence<Tag> = sequence {
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                yield(Tag(p.name, (0 until p.attributeCount).associate { p.getAttributeName(it) to p.getAttributeValue(it) }))
            }
            ev = p.next()
        }
    }

    /** بيرجّع null لو الحزمة اتشالت أو ملفها مش مقروء. ينفع يتنده من خيط خلفية. */
    fun load(ctx: Context, pkg: String): IconPack? = runCatching {
        val pm = ctx.packageManager
        val res = pm.getResourcesForApplication(pkg)
        val label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        val id = res.getIdentifier("appfilter", "xml", pkg)
        val tags: List<Tag> = if (id != 0) {
            val p = res.getXml(id)
            try { tagsOf(p).toList() } finally { p.close() }
        } else {
            res.assets.open("appfilter.xml").use { s ->
                val p = Xml.newPullParser()
                p.setInput(s, null)
                tagsOf(p).toList()
            }
        }
        IconPack(pkg, label, AppFilter.parse(tags.asSequence()), res)
    }.getOrNull()

    /** أيقونة التطبيق من الحزمة، أو null لو مفيش ليه مدخل. */
    fun drawableFor(pack: IconPack, key: String): Drawable? = pack.filter.map[key]?.let { pack.drawable(it) }

    /** تطبيق مفيش ليه أيقونة في الحزمة: لو الحزمة فيها خلفية (iconback) بنركّب الأيقونة الأصلية عليها. */
    fun fallback(pack: IconPack, key: String, orig: Bitmap): Bitmap? {
        val f = pack.filter
        val back = f.backFor(key)?.let { pack.drawable(it) }
        val upon = f.upon?.let { pack.drawable(it) }
        if (back == null && upon == null) return null
        val px = orig.width
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        back?.let { it.setBounds(0, 0, px, px); it.draw(c) }
        val s = (px * f.scale).toInt().coerceAtLeast(1)
        val o = (px - s) / 2
        c.drawBitmap(orig, null, Rect(o, o, o + s, o + s), Paint(Paint.FILTER_BITMAP_FLAG))
        upon?.let { it.setBounds(0, 0, px, px); it.draw(c) }
        return out
    }
}
