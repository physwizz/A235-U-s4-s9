@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.log

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.NavigationBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * مكوّنات الواجهة بنفس شكل تطبيق الموقع (android-site/Ui.kt + MainActivity.kt): "Aurora Glass".
 * زجاج شفاف + إطار رفيع، شريط علوي بلوجو وزرار قايمة، قايمة بتنزل من فوق، وزرار دايري عايم.
 */

// ---------------------------------------------------------------- Aurora Glass helpers

/** عرض مضغوط: حشو أقل في الكروت. */
val LocalCompact = compositionLocalOf { false }

/** الوضع الفاتح؟ (من لمعان الخلفية). */
@Composable
fun isLightUi() = MaterialTheme.colorScheme.background.luminance() >= 0.5f

/** في الغامق زجاج شفاف، وفي الفاتح سطح أبيض شبه معتم (7% شفافية على أبيض كانت بتختفي). */
@Composable
fun glassColor() = if (isLightUi()) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)

/** إطار بتدرّج: أفتح من فوق وأخف من تحت، زي لمعة على حرف الزجاج. */
@Composable
fun glassBorder(): BorderStroke {
    val c = MaterialTheme.colorScheme.onSurface
    // في الفاتح الإطار أوضح (0.20→0.12) عشان الكارت يبان فوق الخلفية
    return if (isLightUi()) BorderStroke(1.dp, Brush.verticalGradient(listOf(c.copy(alpha = 0.20f), c.copy(alpha = 0.12f))))
    else BorderStroke(1.dp, Brush.verticalGradient(listOf(c.copy(alpha = 0.24f), c.copy(alpha = 0.07f))))
}

/** عمق الكارت: كارت جوه كارت بيبقى أفتح بدرجة (خلفية ← كارت ← كارت داخلي). */
val LocalCardDepth = compositionLocalOf { 0 }

/** توهج أزرق/بنفسجي ناعم ورا الصفحة. */
@Composable
fun AuroraBackground(content: @Composable BoxScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val glowA = primary.copy(alpha = if (dark) 0.34f else 0.20f)
    val glowB = LocalGlow.current.copy(alpha = if (dark) 0.22f else 0.12f)
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).drawBehind {
            drawRect(Brush.radialGradient(listOf(glowA, Color.Transparent), center = Offset(size.width * 0.9f, 0f), radius = size.width * 1.0f))
            drawRect(Brush.radialGradient(listOf(glowB, Color.Transparent), center = Offset(0f, size.height * 0.28f), radius = size.width * 0.95f))
        },
        content = content,
    )
}

/**
 * كارت زجاجي 24dp (ZCard / GlassCard في تطبيق الموقع). [highlight] = تلوين بلون التمييز.
 * [accent] = شريط لون رفيع على جنب الكارت (من ناحية البداية، يعني اليمين في الواجهة العربية).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val depth = LocalCardDepth.current
    val light = isLightUi()
    val tier = if (light) (if (depth == 0) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f))
        else MaterialTheme.colorScheme.onSurface.copy(alpha = (0.07f + 0.035f * depth.coerceAtMost(2)))
    Surface(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        shadowElevation = if (light && depth == 0) 2.dp else 0.dp,
        color = if (highlight) primary.copy(alpha = 0.10f) else tier,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (highlight) BorderStroke(1.dp, primary.copy(alpha = 0.45f)) else glassBorder(),
    ) {
        // الـ Surface بيقص على شكل الكارت، فالشريط بياخد الحواف المدوّرة لوحده
        val stripe = if (accent == null) Modifier else Modifier.drawBehind {
            val w = 5.dp.toPx()
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
            drawRect(accent, topLeft = Offset(x, 0f), size = Size(w, size.height))
        }
        val compact = LocalCompact.current
        CompositionLocalProvider(LocalCardDepth provides depth + 1) {
            Column(stripe.padding(if (compact) 12.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp), content = content)
        }
    }
}

/** شريحة فلتر: كبسولة، وبتتلون بلون التمييز لما تتختار. */
@Composable
fun ZChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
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
    // العربي بيتوصّل حروفه: uppercase مالوش لازمة، والمسافة بين الحروف بتفصلها وتبوّظ الكلمة. للإنجليزي بس.
    val ar = Lang.ar
    Text(if (ar) text else text.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = ZSize.Body, fontWeight = FontWeight.Bold, letterSpacing = if (ar) 0.sp else 1.4.sp)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, icon: ImageVector? = null) {
    Surface(modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        if (icon == null) {
            Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = color, fontSize = ZSize.Body, fontWeight = FontWeight.SemiBold)
        } else {
            // الأيقونة للتمييز مع اللون (مفيدة لعمى الألوان)، والنص جنبها هو اللي بيقرا الـ TalkBack
            Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, null, Modifier.size(16.dp), tint = color)
                Text(text, color = color, fontSize = ZSize.Body, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------------------------------------------------------- buttons (16dp، زي أزرار الموقع)

private val BtnShape = RoundedCornerShape(16.dp)

/** ضغطة الزرار بتصغّره ٣٪ بحركة ناعمة. */
@Composable
private fun Modifier.pressScale(src: MutableInteractionSource): Modifier {
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "pressScale")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun ZButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    val glow = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
    // الزرار الرئيسي بس هو اللي ليه ظل ملوّن خفيف بلون التمييز
    val lit = if (enabled) Modifier.shadow(10.dp, BtnShape, ambientColor = glow, spotColor = glow) else Modifier
    Button(onClick, modifier.pressScale(src).then(lit).heightIn(min = 48.dp), enabled = enabled, shape = BtnShape, interactionSource = src, content = content)
}

@Composable
fun ZTonal(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    FilledTonalButton(onClick, modifier.pressScale(src).heightIn(min = 48.dp), enabled = enabled, shape = BtnShape, interactionSource = src, content = content)
}

@Composable
fun ZOutlined(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    OutlinedButton(onClick, modifier.pressScale(src).heightIn(min = 48.dp), enabled = enabled, shape = BtnShape, border = glassBorder(), interactionSource = src, content = content)
}

// ---------------------------------------------------------------- الشريط العلوي + القايمة

/** صفحات القايمة اللي بتنزل من فوق. */
class MenuEntry(val icon: ImageVector, val label: String, val selected: Boolean = false, val onClick: () -> Unit)

/** شريط علوي زجاجي: لوجو + العنوان + (ROOT) + زرار قايمة مربع 46dp. */
@Composable
fun ZestTopBar(title: String, rootMode: Boolean, onMenu: (() -> Unit)? = null, compact: Boolean = false) {
    Surface(
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // [compact] للشاشات اللي المساحة فيها أهم (اللوج الحي): لوجو وخط أصغر
            Image(painterResource(R.drawable.ic_zest_launcher), null, Modifier.size(if (compact) 28.dp else 40.dp).clip(RoundedCornerShape(if (compact) 9.dp else 12.dp)))
            Spacer(Modifier.width(10.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = if (compact) ZSize.Lead else ZSize.Title, maxLines = 1)
            if (rootMode) {
                Spacer(Modifier.width(8.dp))
                // أصفر/كهرماني مش أحمر: الأحمر محجوز للمسح والخطر
                Pill("ROOT", color = rememberLogColors().w)
            }
            Spacer(Modifier.weight(1f))
            if (onMenu != null) Surface(
                onClick = onMenu, modifier = Modifier.size(48.dp), shape = RoundedCornerShape(14.dp),
                color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
            ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Menu, tr("القايمة", "Menu")) } }
        }
    }
}

/** ستارة معتمة ورا القايمة. */
@Composable
fun MenuScrim(onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
    )
}

/** القايمة اللي بتنزل من فوق (TopMenu في تطبيق الموقع). [footer] = كبسولة الإجراء الرئيسي تحت. */
@Composable
fun ZestTopMenu(
    entries: List<MenuEntry>, themeChips: @Composable () -> Unit, onClose: () -> Unit,
    footerIcon: ImageVector, footerLabel: String, onFooter: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f),
        shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
        color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground, border = glassBorder(),
    ) {
        Column(
            Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onClose, modifier = Modifier.size(48.dp), shape = RoundedCornerShape(14.dp),
                    color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, tr("إغلاق", "Close")) } }
                Spacer(Modifier.weight(1f))
                Text("Zest Log", fontWeight = FontWeight.Bold, fontSize = ZSize.Title)
                Image(painterResource(R.drawable.ic_zest_launcher), null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { themeChips() }
            Spacer(Modifier.height(8.dp))
            entries.forEach { e ->
                NavigationDrawerItem(
                    label = { Text(e.label, fontSize = ZSize.Lead, maxLines = 1) },
                    icon = { Icon(e.icon, null) },
                    selected = e.selected,
                    onClick = e.onClick,
                    shape = RoundedCornerShape(50),
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = primary.copy(alpha = 0.85f),
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary, selectedTextColor = MaterialTheme.colorScheme.onPrimary,
                        unselectedContainerColor = Color.Transparent,
                        unselectedIconColor = MaterialTheme.colorScheme.onBackground, unselectedTextColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = onFooter, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50),
                color = primary.copy(alpha = 0.14f), contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(primary), contentAlignment = Alignment.Center) {
                        Icon(footerIcon, null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(footerLabel, fontWeight = FontWeight.Bold, fontSize = ZSize.Lead)
                }
            }
        }
    }
}

/** الزرار الدايري العايم (زي زرار الشات في تطبيق الموقع). */
@Composable
fun ZestFab(icon: ImageVector, desc: String, modifier: Modifier = Modifier, label: String? = null, onClick: () -> Unit) {
    // مع [label] بيبقى كبسولة بنص (أوضح من أيقونة لوحدها)، من غيره دايرة زي الأول
    Surface(
        onClick = onClick, modifier = if (label == null) modifier.size(60.dp) else modifier.height(60.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shadowElevation = 8.dp,
    ) {
        if (label == null) Box(contentAlignment = Alignment.Center) { Icon(icon, desc, Modifier.size(28.dp)) }
        else Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(26.dp))
            Text(label, fontWeight = FontWeight.Bold, fontSize = ZSize.Lead, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------- عناصر مشتركة جديدة

/** سهم الطي/الفتح: بيلف ١٨٠° بأنيميشن بدل ▲▼ النصية. */
@Composable
fun ExpandArrow(expanded: Boolean, modifier: Modifier = Modifier) {
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "expandArrow")
    Icon(Icons.Filled.KeyboardArrowDown, if (expanded) tr("مفتوح", "Expanded") else tr("مطوي", "Collapsed"), modifier.rotate(angle), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** شريط التبويبات السفلي بنفس زجاج الشريط العلوي (حواف علوية مدورة). */
@Composable
fun GlassBottomBar(content: @Composable RowScope.() -> Unit) {
    Surface(
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) { NavigationBar(containerColor = Color.Transparent, content = content) }
}

/** كبسولة تنقل عائمة: أيقونات بس، مش لازقة في حافة الشاشة (بديل GlassBottomBar). */
@Composable
fun FloatingPillBar(content: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp), contentAlignment = Alignment.Center) {
        Surface(
            // كبسولة صلبة (مش شفافة) بحدود، من غير ظل حواليها
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = glassBorder(), shape = CircleShape, shadowElevation = 0.dp,
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

/** عنصر في الكبسولة: دايرة ملوّنة للمختار، والاسم للـ TalkBack بدل النص. */
@Composable
fun PillItem(selected: Boolean, label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // التبويب المختار بيتمدد ويظهر اسمه؛ الباقي أيقونات (الاسم للـ TalkBack في كل الحالات)
    Row(
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape)
            .background(if (selected) cs.primary else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = if (selected) 14.dp else 0.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides (if (selected) cs.onPrimary else cs.onSurfaceVariant),
        ) {
            icon()
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Text(label, color = cs.onPrimary, fontWeight = FontWeight.Bold, fontSize = ZSize.Caption, maxLines = 1)
            }
        }
    }
}

/** رسالة الحالة: كارت ملوّن بأيقونة (أحمر للأخطاء، لون التمييز للباقي) بدل سطر رمادي بيتفوّت. */
@Composable
fun NoteBanner(text: String, modifier: Modifier = Modifier, isError: Boolean? = null) {
    // [isError] صريح أحسن. لو مش متحدد بنخمّن من كلمات محددة (من غير "no " و"not " اللي كانت بتلقط أي نص فيه الكلمتين دول)
    val err = isError ?: listOf("مقدرتش", "مفيش", "فشل", "خطأ", "ماقدرتش", "محتاج root", "couldn't", "can't", "failed", "error", "needs root", "isn't", "denied").any { text.contains(it, ignoreCase = true) } // NOI18N
    val c = if (err) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.copy(alpha = 0.12f),
        contentColor = MaterialTheme.colorScheme.onSurface, border = BorderStroke(1.dp, c.copy(alpha = 0.40f)),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (err) Icons.Outlined.ErrorOutline else Icons.Outlined.Info, null, tint = c)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** صف مصدر لوج: أيقونة + عنوان + وصف قصير. [locked] = محتاج root (قفل وشفافية أقل). */
@Composable
fun SourceRow(
    icon: ImageVector, title: String, desc: String, modifier: Modifier = Modifier,
    locked: Boolean = false, enabled: Boolean = true, onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
    ) {
        Row(
            Modifier.padding(12.dp).alpha(if (locked || !enabled) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(desc, fontSize = ZSize.Body, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            if (locked) Icon(Icons.Outlined.Lock, tr("محتاج root", "Needs root"), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- الدفعة التانية

/** زرار أيقونة زجاجي 48dp (مساحة لمس مريحة). */
@Composable
fun GlassIconButton(icon: ImageVector, desc: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.size(48.dp), shape = RoundedCornerShape(14.dp),
        color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, desc, Modifier.size(22.dp)) } }
}

/** ورقة زجاجية بتطلع من تحت: توهج لون التمييز من فوق + ستارة معتمة. بتتستخدم في الحوارات والفلتر. */
@Composable
fun GlassSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground,
        scrimColor = Color.Black.copy(alpha = 0.55f),
    ) {
        Column(
            Modifier
                .drawBehind { drawRect(Brush.verticalGradient(listOf(primary.copy(alpha = 0.16f), Color.Transparent), endY = size.height * 0.5f)) }
                .verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

/**
 * بديل AlertDialog بنفس أسماء البارامترز: ورقة زجاجية بتطلع من تحت بدل نافذة Material العادية.
 * ملاحظة: الورقة نفسها بتتسكرول، فمتحطش verticalScroll جوه [text] (هيكراش).
 */
@Composable
fun ZDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) {
    GlassSheet(onDismissRequest) {
        if (title != null) ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) { title() }
        if (text != null) text()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (dismissButton != null) dismissButton()
            confirmButton()
        }
    }
}

/** حالة فاضية: أيقونة كبيرة + عنوان + شرح + (اختياري) زرار إجراء. */
@Composable
fun EmptyState(
    icon: ImageVector, title: String, desc: String, modifier: Modifier = Modifier,
    actionLabel: String? = null, art: Boolean = false, onAction: () -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    GlassCard(modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (art) LogIllustration(Modifier.padding(vertical = 4.dp))
            else Box(Modifier.size(64.dp).clip(CircleShape).background(primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(32.dp), tint = primary)
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = ZSize.Title, textAlign = TextAlign.Center)
            Text(desc, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (actionLabel != null) ZButton(onAction, Modifier.fillMaxWidth()) { Text(actionLabel, maxLines = 1) }
        }
    }
}

/** عنوان قسم بأيقونة (الإعدادات). */
@Composable
fun KickerIcon(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Kicker(text)
    }
}

/** كارت تقدّم الـ bugreport: نسبة + وقت باقي تقريبي + إلغاء. */
@Composable
fun BugProgressCard(pct: Int, elapsedSec: Long, onCancel: () -> Unit) {
    GlassCard(highlight = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("بيجهّز bugreport", "Preparing bugreport"), fontWeight = FontWeight.Bold)
                val eta = if (pct in 5..99) elapsedSec * (100 - pct) / pct else null
                Muted(if (eta != null) tr("عدّى $elapsedSec ثانية، وباقي تقريباً $eta ثانية", "$elapsedSec seconds elapsed, about $eta seconds left") else tr("ده بياخد من دقيقة لـ 3، سيب التطبيق مفتوح", "This takes 1 to 3 minutes, keep the app open"))
            }
            Text("$pct%", fontWeight = FontWeight.ExtraBold, fontSize = ZSize.Headline)
        }
        val shown by animateFloatAsState(pct / 100f, label = "bugPct")
        LinearProgressIndicator({ shown }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
        ZOutlined(onCancel, Modifier.fillMaxWidth()) { Text(tr("إلغاء", "Cancel")) }
    }
}

/** خطوة مرقّمة في بطاقة البداية: رقم (أو ✓ أخضر لما تخلص) + أيقونة + عنوان. المحتوى بيتطوي لما الخطوة تخلص. */
@Composable
fun StepRow(n: String, title: String, icon: ImageVector? = null, done: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val green = Color(0xFF22C55E)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (done) green else primary)
                .semantics { contentDescription = if (done) tr("خطوة $n تمت", "Step $n done") else tr("خطوة $n", "Step $n") },
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = Color.White)
            else Text(n, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = if (done) green else primary)
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            }
            AnimatedVisibility(!done) { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
        }
    }
}

/** دونات صغيرة: كل جزء (لون، عدد). [center] = النص في النص (عادة الإجمالي). */
@Composable
fun DonutChart(parts: List<Pair<Color, Int>>, center: String, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    Box(modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 12.dp.toPx()
            val box = Size(size.width - sw, size.height - sw)
            val tl = Offset(sw / 2, sw / 2)
            drawArc(color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false, topLeft = tl, size = box, style = Stroke(sw))
            val gap = if (parts.size > 1) 3f else 0f
            var start = -90f
            for ((c, n) in parts) {
                val sweep = 360f * n / total
                drawArc(color = c, startAngle = start + gap / 2, sweepAngle = (sweep - gap).coerceAtLeast(1f), useCenter = false,
                    topLeft = tl, size = box, style = Stroke(sw, cap = StrokeCap.Butt))
                start += sweep
            }
        }
        Text(center, fontWeight = FontWeight.ExtraBold, fontSize = ZSize.Title)
    }
}

/** حالة فاضية: أيقونة كبيرة + جملة قصيرة في النص. */
@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** رأس خطوة مرقّمة (دايرة برقم + نص). */
@Composable
fun StepHeader(n: String, text: String, bold: Boolean = true) {
    val primary = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(primary), contentAlignment = Alignment.Center) {
            Text(n, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = ZSize.Body)
        }
        Text(text, Modifier.weight(1f), fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}
