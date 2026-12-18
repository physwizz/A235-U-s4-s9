package com.projectzest.log

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** دايرة "؟" صغيرة جنب المصطلح. [active] = شرحها مفتوح. */
@Composable
private fun HelpDot(active: Boolean) {
    val c = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(20.dp).background(c.copy(alpha = if (active) 0.30f else 0.12f), CircleShape).border(1.dp, c.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(tr("؟", "?"), fontSize = ZSize.Body, fontWeight = FontWeight.Bold, color = c) }
}

/**
 * صف مصطلحات، كل واحد جنبه "؟". الضغط على مصطلح بيفتح سطر شرحه تحت الصف (ودوسة تانية بتقفله).
 * كل عنصر = (النص اللي يظهر، مفتاحه في [Glossary]).
 */
@Composable
fun TermRow(vararg terms: Pair<String, String>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((label, key) in terms) {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).heightIn(min = 48.dp)
                        .clickable(onClickLabel = tr("اشرح $label", "Explain $label")) { open = if (open == key) null else key }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, fontSize = ZSize.Body, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Spacer(Modifier.width(5.dp))
                    HelpDot(open == key)
                }
            }
        }
        val shown = open?.let { Glossary.explain(it) }
        if (shown != null) Text(shown, fontSize = ZSize.Body, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
