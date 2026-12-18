package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** إجراء واحد في الـ bottom sheet: أيقونة + نص. [selected] بيحط علامة ✓ (للترتيب/الفلاتر). */
class SheetAction(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean = false,
    val tint: Color? = null,
    val onClick: () -> Unit,
)

/**
 * قايمة موحّدة بتطلع من تحت (بدل الـ DropdownMenu): صفوف 52dp سهلة للإبهام، بنفس ألوان Aurora.
 * [header] اختياري (غلاف + عنوان الأغنية مثلًا). الضغط على إجراء بيقفل الشيت بأنيميشن وبعدين ينفّذ الإجراء.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(
    onDismiss: () -> Unit,
    actions: List<SheetAction>,
    header: (@Composable () -> Unit)? = null,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = AuroraTone.base,
        contentColor = Aurora.Text,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            header?.invoke()
            actions.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); a.onClick() }
                    }.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(a.icon, null, tint = a.tint ?: Aurora.Sub, modifier = Modifier.size(22.dp))
                    Text(
                        a.label, color = if (a.selected) Aurora.Accent else (a.tint ?: Aurora.Text),
                        fontWeight = if (a.selected) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = ZestSize.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 18.dp),
                    )
                    if (a.selected) Icon(Icons.Rounded.Check, null, tint = Aurora.Accent, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** شيت فلاتر/ترتيب: محتوى حر (أقسام + pills) من غير ما يتقفل مع كل اختيار. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = AuroraTone.base,
        contentColor = Aurora.Text,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
            content()
        }
    }
}

/** عنوان قسم جوه شيت أو قايمة (صغير ورمادي). */
@Composable
fun SheetSectionTitle(text: String) {
    Text(text, color = Aurora.Sub, fontSize = ZestSize.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

/** صف pills أفقي قابل للسكرول (اختيار واحد). */
@Composable
fun PillRow(options: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, (label, sel) ->
            val shape = RoundedCornerShape(Aurora.rMd)
            Text(
                label, color = if (sel) Aurora.Text else Aurora.Sub, fontSize = ZestSize.body,
                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
                modifier = Modifier.clip(shape)
                    .background(if (sel) Aurora.Accent.copy(alpha = .32f) else AuroraTone.fill)
                    .border(1.dp, if (sel) Aurora.Accent.copy(alpha = .45f) else AuroraTone.edge, shape)
                    .clickable { onPick(i) }.padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

/** عنوان قسم في قوايم المكتبة (Smart lists / My playlists...). */
@Composable
fun SectionLabel(text: String) {
    Text(text, color = Aurora.Sub, fontSize = ZestSize.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp))
}

/** هيدر شيت الأغنية: غلاف صغير + العنوان + الفنان. */
@Composable
fun TrackSheetHeader(t: Track) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtBox(t, 128, 24.dp, Modifier.size(56.dp).clip(RoundedCornerShape(Aurora.rSm)), fadeMs = 0)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(t.title, color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle)
            Text(t.artist, color = Aurora.Sub, fontSize = ZestSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle)
        }
    }
}
