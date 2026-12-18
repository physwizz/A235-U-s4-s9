package com.projectzest.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * عرض اللوج الحي: بيقرا آخر الأسطر من نفس buffer اللي التحليل بيستخدمه (من غير عملية logcat تانية)،
 * مع بحث/regex وحد أدنى للمستوى وإيقاف مؤقت، وتلوين حسب المستوى وحجم خط قابل للتغيير (A- / A+). بيتحدّث كل ثانية، وبيعرض آخر 300 سطر مطابق.
 */
@Composable
internal fun LiveViewCard() {
    var query by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf('V') }
    var paused by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(emptyList<String>()) }

    LaunchedEffect(paused) {
        while (!paused) {
            val fresh = withContext(Dispatchers.Default) { LiveLog.tail(3000) }
            if (fresh != lines) lines = fresh   // نفس الأسطر = من غير إعادة رسم ولا فلترة
            delay(1000)
        }
    }
    val shown = remember(lines, query, useRegex, level) { LogFilter.apply(lines, query, useRegex, level).takeLast(300) }
    val colors = rememberLogColors()
    val styled = remember(shown, colors) { colorizeLog(shown, colors) }
    val fs = LogFont.sp
    val scroll = rememberScrollState()
    LaunchedEffect(shown.size, paused) { if (!paused) scroll.scrollTo(scroll.maxValue) }

    GlassCard {
        Kicker(tr("اللوج الحي", "Live log"))
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(),
            label = { Text(tr("بحث في اللوج", "Search the log")) }, singleLine = true,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZOutlined({ paused = !paused }, Modifier.weight(1f)) { Text(if (paused) tr("كمّل", "Resume") else tr("وقّف مؤقتاً", "Pause")) }
            ZOutlined({ useRegex = !useRegex }, Modifier.weight(1f)) { Text(if (useRegex) tr("regex: شغال", "regex: on") else tr("regex: مقفول", "regex: off")) }
            ZOutlined({ level = LogFilter.nextLevel(level) }, Modifier.weight(1f)) { Text(tr("المستوى: $level+", "Level: $level+")) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(tr("${ArText.digits(shown.size)} سطر ظاهر من ${ArText.digits(lines.size)}", "${ArText.digits(shown.size)} lines shown of ${ArText.digits(lines.size)}"), Modifier.weight(1f))
            LogFontButtons()
        }
        LtrBlock {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(scroll)) {
                SelectionContainer {
                    if (shown.isEmpty()) Text(tr("مفيش أسطر مطابقة لسه.", "No matching lines yet."), fontFamily = LogMono, fontSize = fs.sp)
                    else Text(styled, fontFamily = LogMono, fontSize = fs.sp, lineHeight = (fs * 1.35f).sp)
                }
            }
        }
    }
}
