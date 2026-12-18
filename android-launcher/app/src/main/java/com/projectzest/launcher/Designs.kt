package com.projectzest.launcher

import androidx.compose.ui.graphics.Color

/**
 * تصميم Zest. كل تصميم = خلفية + توهج + لون تمييز + ألوان نص + شكل الأيقونة + قوة الزجاج.
 * اختيار تصميم بيضبط المظهر كله بنقرة (من الإعدادات ← المظهر ← التصاميم، بتظهر لما القايمة تبقى فيها تصاميم). اختيار أي ثيم أو لون تمييز يدوي بيلغي التصميم.
 */
class ZestDesign(
    val id: String, val ar: String, val en: String,
    val bg: Long, val glow: Long, val accent: Long, val onBg: Long, val onVariant: Long,
    val light: Boolean = false, val iconShape: Int = 1, val level: Int = 60,
    /** true = بيستعمل ألوان Sky الثابتة للكروت (التصميم الفاتح الأصلي بس). */
    val sky: Boolean = false,
    /** تخطيط الرئيسية: [LAYOUT_GRID] / [LAYOUT_TEXT] / [LAYOUT_ORBIT]. */
    val layout: Int = LAYOUT_GRID,
    /** خلفية المشهد: [SCENE_NONE] / [SCENE_SUNSET] / … (في Scenes.kt). */
    val scene: Int = SCENE_NONE,
    /** تأثير الضبابية/الحركة ([FX_NONE] / [FX_DEPTH] / … في Effects.kt). */
    val fx: Int = FX_NONE,
    /** شكل الزجاج: كلاسيك للكل، و Liquid لتصميم Liquid بس. */
    val glass: Int = GLASS_CLASSIC,
    /** true = خلفية الجهاز الحقيقية بدل الخلفية المرسومة. */
    val wallpaper: Boolean = false,
    /** تعتيم خلفية الجهاز (٠–١٠٠). -1 = سيب الإعداد زي ما هو. */
    val dim: Int = -1,
    /** عدد أعمدة الرئيسية. ٠ = سيب الإعداد زي ما هو. */
    val columns: Int = 0,
) {
    val palette: Palette get() = Palette(ar, en, Color(bg), Color(glow), Color(onBg), Color(onVariant), light, sky)
    val accentColor: Color get() = Color(accent)
}

internal fun d(
    id: String, ar: String, en: String, bg: Long, glow: Long, accent: Long, onBg: Long, onVariant: Long,
    light: Boolean = false, shape: Int = 1, level: Int = 60, sky: Boolean = false, layout: Int = LAYOUT_GRID, scene: Int = SCENE_NONE, fx: Int = FX_NONE, glass: Int = GLASS_CLASSIC,
    wallpaper: Boolean = false, dim: Int = -1, columns: Int = 0,
) = ZestDesign(id, ar, en, bg, glow, accent, onBg, onVariant, light, shape, level, sky, layout, scene, fx, glass, wallpaper, dim, columns)

/**
 * اتشالت الـ ٤٢ تصميم القديمة وبنبني تصاميم جديدة من الصفر، واحد واحد.
 * كل الإمكانيات (التخطيطات LAYOUT_*، المشاهد SCENE_*، التأثيرات FX_*، زجاج Liquid، الزجاج المثلّج) لسه شغالة في الكود،
 * وأي تصميم جديد بيتضاف هنا بـ [d] وبيستعملها.
 */
val DESIGNS: List<ZestDesign> = listOf(
    // One UI كلاسيك: خلفية الجهاز من غير تعتيم، شبكة ٤ أعمدة بأسماء بيضا، دوك من غير خلفية، من غير ساعة/بحث/كروت.
    d("oneui", "One UI كلاسيك", "One UI Classic", 0xFF1B1B1F, 0xFF3E91FF, 0xFF3E91FF, 0xFFFFFFFF, 0xFFE3E3EA,
        shape = 1, level = 40, layout = LAYOUT_ONEUI, wallpaper = true, dim = 0, columns = 4),
)

fun designById(id: String?): ZestDesign? = DESIGNS.firstOrNull { it.id == id }
