package com.projectzest.files

/**
 * Real layout families (not just colours): the same style key now also decides HOW the Tools hub and the
 * file rows are arranged.
 *  GRID  - adaptive cards (original look)
 *  LIST  - full-width rows with dividers, calm and dense-ish
 *  DENSE - terminal look: 3 small outlined cells, monospace, one-line file rows
 *  BENTO - 2-column coloured tiles with wide hero tiles, every file row is its own rounded card
 */
enum class ZileLayout { GRID, LIST, DENSE, BENTO }

fun layoutOf(s: ZileStyle): ZileLayout = when (s) {
    ZileStyle.TERMINAL, ZileStyle.NEON, ZileStyle.HACKER, ZileStyle.VOLCANO, ZileStyle.CRIMSON,
    ZileStyle.COBALT, ZileStyle.GRAPHITE, ZileStyle.MONO, ZileStyle.RETRO, ZileStyle.BRUTAL, ZileStyle.AMOLED,
    ZileStyle.VOID, ZileStyle.NOIR, ZileStyle.CARBON -> ZileLayout.DENSE

    ZileStyle.BENTO, ZileStyle.GALAXY, ZileStyle.AURORA, ZileStyle.MIDNIGHT, ZileStyle.FOREST, ZileStyle.MOSS,
    ZileStyle.ARCTIC, ZileStyle.WINE, ZileStyle.CHALK, ZileStyle.CANDY, ZileStyle.PASTEL, ZileStyle.ROSE,
    ZileStyle.SAKURA, ZileStyle.LILAC, ZileStyle.ORCHID, ZileStyle.CORAL, ZileStyle.MINT, ZileStyle.ICE,
    ZileStyle.OBSIDIAN, ZileStyle.INK, ZileStyle.ECLIPSE -> ZileLayout.BENTO

    ZileStyle.CLEAN, ZileStyle.SLATE, ZileStyle.STEEL, ZileStyle.DENIM, ZileStyle.INDIGO, ZileStyle.OLIVE,
    ZileStyle.JADE, ZileStyle.ROYAL, ZileStyle.DUNE, ZileStyle.CLOUD, ZileStyle.LAGOON, ZileStyle.OCEAN -> ZileLayout.LIST

    else -> ZileLayout.GRID // PAPER (default), SUNSET, MOCHA, LIME, PLUM, CHERRY, CITRUS, SAND, HONEY ...
}

/** The Tools hub layout the person picked (Tools > the layout button next to search, or Settings). AUTO = follow the design style. */
enum class ToolsLayout(val key: String, val en: String, val ar: String, val noteEn: String, val noteAr: String) {
    AUTO("auto", "Follow the design", "حسب التصميم", "Grid, list, terminal or bento, decided by the design style", "شبكة أو قايمة أو ترمنال أو بينتو حسب التصميم المختار"),
    RAIL("rail", "Side rail", "شريط فئات جانبي", "Categories on the side, tools next to them", "الفئات على جنب والأدوات جنبها"),
    COMPACT("compact", "Compact list", "قائمة مدمجة", "Category chips and one row per tool", "شرائح الفئات وصف لكل أداة"),
    ICONS("icons", "Icon grid", "شبكة أيقونات", "4 icons per row, like a launcher", "4 أيقونات في الصف زي شاشة الموبايل"),
    CARDS("cards", "Category cards", "كروت الفئات", "Big category cards, tap one to open its tools", "كروت فئات كبيرة، دوس على فئة تفتح أدواتها"),
    HOME("home", "Favorites and recent", "مفضلة ومؤخرًا", "Pinned tools, recently used, then categories (long-press a tool to pin)", "المفضلة وآخر المستخدم وبعدهم الفئات (دوس مطوّلًا على أداة تثبتها)"),
    STRIPS("strips", "Horizontal strips", "صفوف أفقية", "One swipeable row per category", "صف يتسحب لكل فئة"),
    TERM("term", "Terminal", "ترمنال", "Dark green terminal look", "شكل ترمنال أخضر على أسود"),
    SIMPLE("simple", "Simple", "بسيط", "Most used as big buttons, then categories", "الأكثر استخدامًا بأزرار كبيرة وبعدها الفئات"),
    GRID("grid", "Grid cards", "شبكة كروت", "The original card grid", "شبكة الكروت الأصلية"),
    LIST("list", "Plain list", "قائمة عادية", "The original list with dividers", "القايمة الأصلية بخطوط فاصلة"),
    DENSE("dense", "Dense cells", "خلايا صغيرة", "The original 3-column terminal cells", "الخلايا الصغيرة الأصلية 3 في الصف"),
    BENTO("bento", "Bento tiles", "بلاط بينتو", "The original coloured tiles", "البلاط الملون الأصلي");

    companion object { fun of(k: String): ToolsLayout = entries.firstOrNull { it.key == k } ?: AUTO }
}
