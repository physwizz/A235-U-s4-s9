package com.projectzest.player

/** أقسام الشريط السفلي. Library = تابات Songs / Artists / Albums / Folders، و Search بيفتح البحث فوقها. */
enum class LibNav { HOME, LIBRARY, PLAYLISTS, SEARCH }

/** التابات اللي بتظهر كأزرار (pills) جوه قسم Library. */
val LIBRARY_TABS: List<LibTab> = listOf(LibTab.SONGS, LibTab.ARTISTS, LibTab.ALBUMS, LibTab.FOLDERS)

/** نتيجة الضغط على عنصر في الشريط السفلي. */
data class NavTarget(val tab: LibTab, val searchOpen: Boolean, val clearQuery: Boolean)

/** أي عنصر في الشريط السفلي يبان مختار لتاب معيّن وحالة البحث. */
fun navOf(tab: LibTab, searchOpen: Boolean): LibNav = when {
    tab == LibTab.HOME -> LibNav.HOME
    tab == LibTab.PLAYLISTS -> LibNav.PLAYLISTS
    searchOpen -> LibNav.SEARCH
    else -> LibNav.LIBRARY
}

/**
 * الضغط على [nav]: بيروح لأي تاب وهل البحث يتفتح. Library و Search بيرجعوا لآخر تاب مكتبة كنت فيه
 * ([lastLibraryTab])، وباقي الأقسام بتقفل البحث وتمسح النص.
 */
fun navTarget(nav: LibNav, lastLibraryTab: LibTab): NavTarget {
    val libTab = if (lastLibraryTab in LIBRARY_TABS) lastLibraryTab else LibTab.SONGS
    return when (nav) {
        LibNav.HOME -> NavTarget(LibTab.HOME, searchOpen = false, clearQuery = true)
        LibNav.PLAYLISTS -> NavTarget(LibTab.PLAYLISTS, searchOpen = false, clearQuery = true)
        LibNav.LIBRARY -> NavTarget(libTab, searchOpen = false, clearQuery = true)
        LibNav.SEARCH -> NavTarget(libTab, searchOpen = true, clearQuery = false)
    }
}

/** اتجاه السحب الأفقي بين تابات المكتبة: التاب الجاي أو null لو مفيش (أو لو إحنا برّه المكتبة). */
fun swipeTarget(current: LibTab, forward: Boolean): LibTab? {
    val i = LIBRARY_TABS.indexOf(current)
    if (i < 0) return null
    return LIBRARY_TABS.getOrNull(if (forward) i + 1 else i - 1)
}
