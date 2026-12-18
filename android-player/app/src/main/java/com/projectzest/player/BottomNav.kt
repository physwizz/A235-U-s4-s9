package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ارتفاع الشريط السفلي من غير الـ navigation bar بتاع النظام (الـ mini player والقوايم بيتزحزحوا بيه). */
val NavHeight = 64.dp

private fun LibNav.labelRes(): Int = when (this) {
    LibNav.HOME -> R.string.nav_home
    LibNav.LIBRARY -> R.string.nav_library
    LibNav.PLAYLISTS -> R.string.nav_playlists
    LibNav.SEARCH -> R.string.nav_search
}

private fun LibNav.icon(): ImageVector = when (this) {
    LibNav.HOME -> Icons.Rounded.Home
    LibNav.LIBRARY -> Icons.Rounded.LibraryMusic
    LibNav.PLAYLISTS -> Icons.Rounded.QueueMusic
    LibNav.SEARCH -> Icons.Rounded.Search
}

/** شريط التنقل السفلي: Home / Library / Playlists / Search بنفس ستايل Aurora. */
@Composable
fun LibraryBottomNav(selected: LibNav, onSelect: (LibNav) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth()
            .height(NavHeight)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibNav.entries.forEach { n -> NavItem(n, n == selected) { onSelect(n) } }
    }
}

@Composable
private fun RowScope.NavItem(nav: LibNav, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Aurora.Accent else Aurora.Sub
    Column(
        Modifier.weight(1f).fillMaxHeight().selectable(selected = selected, onClick = onClick, role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(Aurora.rPill))
                .background(if (selected) Aurora.Accent.copy(alpha = .22f) else Color.Transparent)
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Icon(nav.icon(), null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Text(
            stringResource(nav.labelRes()), color = tint, fontSize = ZestSize.caption, maxLines = 1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** المسافة بين الدوك (المشغّل + التنقل) وحافة الشاشة من تحت. */
val DockGap = 8.dp

/**
 * مسافة الـ Snackbar من تحت: فوق الـ mini player (لو ظاهر) وفوق الشريط السفلي (لو ظاهر) في المكتبة،
 * وفي شاشة التشغيل/الطابور مفيش حاجة تحته فمسافة عادية.
 */
fun snackBottomPad(screen: Screen, hasMini: Boolean, hasNav: Boolean): androidx.compose.ui.unit.Dp {
    if (screen != Screen.LIBRARY) return 16.dp
    val mini = if (hasMini) 84.dp else 16.dp
    val nav = if (hasNav) NavHeight + DockGap else 0.dp
    return mini + nav
}
