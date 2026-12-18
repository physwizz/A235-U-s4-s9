package com.projectzest.site

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun Context.copyText(label: String, text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Opens the Android share sheet with a plain-text message. */
fun Context.shareText(text: String) {
    try {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) { /* nothing can share text */ }
}

/** Scrolling page. Pass [onRefresh] to get pull-to-refresh; the content stays centred and at most [ZDim.PageMax] wide on big screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = ZDim.PageMax).fillMaxSize().verticalScroll(scroll).padding(ZDim.Pad),
                verticalArrangement = Arrangement.spacedBy(ZDim.Gap),
                content = content,
            )
            if (scroll.value > 600) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { scroll.animateScrollTo(0) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(ZDim.Pad),
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White,
                ) { Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.back_to_top)) }
            }
        }
    }
    if (onRefresh != null) PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) { body() }
    else body()
}

@Composable
fun ZCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    // Aurora Glass card: translucent fill + hairline border (same look as the Home screen)
    val shape = RoundedCornerShape(ZDim.Radius)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/** Aurora Glass filter chip: pill shape, accent tint when selected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(50),
) {
    val primary = MaterialTheme.colorScheme.primary
    FilterChip(
        selected = selected, onClick = onClick, label = label, modifier = modifier, shape = shape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = glassColor(),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = primary.copy(alpha = 0.22f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
fun Kicker(text: String) {
    Text(text.uppercase(), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
}

@Composable
fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CenterBox(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

// ---- Aurora Glass design helpers (shared by redesigned screens) ----
@Composable
fun glassColor() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)

@Composable
fun glassBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))

/** Soft blue/purple glow behind the page content. */
@Composable
fun AuroraBackground(content: @Composable BoxScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val glowA = primary.copy(alpha = if (dark) 0.34f else 0.20f)
    val glowB = Color(0xFF8B5CF6).copy(alpha = if (dark) 0.22f else 0.12f)
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(listOf(glowA, Color.Transparent), center = Offset(size.width * 0.9f, 0f), radius = size.width * 1.0f))
            drawRect(Brush.radialGradient(listOf(glowB, Color.Transparent), center = Offset(0f, size.height * 0.28f), radius = size.width * 0.95f))
        },
        content = content,
    )
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, highlight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (highlight) primary.copy(alpha = 0.10f) else glassColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (highlight) BorderStroke(1.dp, primary.copy(alpha = 0.45f)) else glassBorder(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
