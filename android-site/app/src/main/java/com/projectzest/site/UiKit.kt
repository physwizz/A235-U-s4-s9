package com.projectzest.site

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared sizes, so screens stop repeating magic numbers. */
object ZDim {
    val Pad: Dp = 16.dp
    val Gap: Dp = 14.dp
    val Radius: Dp = 24.dp
    val Touch: Dp = 48.dp
    /** On tablets and foldables the page stays this wide and centred instead of stretching edge to edge. */
    val PageMax: Dp = 720.dp
}

/** Spoken label + button role for a tappable shape that has no text of its own (colour swatches and similar). */
fun Modifier.a11yButton(label: String): Modifier = semantics {
    contentDescription = label
    role = Role.Button
}

/** One empty state for every list: a sentence, an optional hint and an optional button. */
@Composable
fun ZEmpty(
    title: String,
    hint: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = ZDim.Pad),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (hint != null) Muted(hint)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, shape = RoundedCornerShape(16.dp)) { Text(actionLabel) }
        }
    }
}

/** A failed load: what happened and a "try again" button. */
@Composable
fun ZErrorRetry(message: String, retryLabel: String, onRetry: () -> Unit) {
    ZEmpty(title = message, actionLabel = retryLabel, onAction = onRetry)
}

/** Grey pulsing cards shown while a list loads (instead of a lone spinner). Hidden from screen readers. */
@Composable
fun SkeletonCards(count: Int = 3) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val a by transition.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeletonAlpha",
    )
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(ZDim.Gap)) {
        repeat(count) {
            Box(
                Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(ZDim.Radius))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f * a)),
            )
        }
    }
}

/** "Load more (10/45)" under a long list; nothing once everything is shown. */
@Composable
fun LoadMore(shown: Int, total: Int, label: String, onClick: () -> Unit) {
    if (shown < total) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            OutlinedButton(onClick = onClick, border = glassBorder(), shape = RoundedCornerShape(16.dp)) { Text("$label ($shown/$total)") }
        }
    }
}
