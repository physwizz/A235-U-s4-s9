package com.projectzest.launcher

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** ارتفاع صف الأيقونات في صفحة One UI (أيقونة + اسم + مسافات). */
private val ONEUI_ROW_H = 104.dp
private val ONEUI_DOTS_H = 28.dp

/** عدد الصفوف اللي بتساع في [heightDp] (بعد خصم مؤشر الصفحات)، أقل حاجة صف واحد. */
fun oneUiRows(heightDp: Float): Int = ((heightDp - ONEUI_DOTS_H.value) / ONEUI_ROW_H.value).toInt().coerceAtLeast(1)

/** عدد الصفحات المطلوبة لـ [count] تطبيق، أقل حاجة صفحة واحدة. */
fun oneUiPageCount(count: Int, perPage: Int): Int = ((count + perPage - 1) / perPage.coerceAtLeast(1)).coerceAtLeast(1)

/** One UI: التطبيقات في صفحات بتتقلّب يمين وشمال، ومؤشر نقط تحتها. السحب لتحت = يقفل. */
@Composable
fun OneUiPages(vm: LauncherViewModel, apps: List<AppEntry>, cols: Int, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val rows = oneUiRows(maxHeight.value)
        val perPage = cols * rows
        val pageCount = oneUiPageCount(apps.size, perPage)
        val pager = rememberPagerState { pageCount }
        Column(
            Modifier.fillMaxSize().pointerInput(Unit) {
                val need = 120.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total > need) onClose(); total = 0f },
                    onDragCancel = { total = 0f },
                ) { _, dy -> total += dy }
            },
        ) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                Column(Modifier.fillMaxSize()) {
                    apps.drop(page * perPage).take(perPage).chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(ONEUI_ROW_H)) {
                            row.forEach { AppCell(it, vm, Modifier.weight(1f), onLaunched = { vm.closeAll() }) }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(ONEUI_DOTS_H), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(pageCount) { i ->
                    Spacer(Modifier.padding(horizontal = 5.dp).size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.45f)))
                }
            }
        }
    }
}

/** بحث بالصوت (زرار المايك): بيفتح بحث جوجل الصوتي لو متاح، وإلا مفيش حاجة بتحصل. */
fun startVoiceSearch(ctx: Context) {
    try { ctx.startActivity(Intent(RecognizerIntent.ACTION_WEB_SEARCH).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
}
