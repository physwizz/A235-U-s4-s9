@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.log

import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * واجهة النتايج: شريط الملخص، زرار الفلتر + ورقته، عناوين التطبيقات القابلة للطي.
 * المنطق (الأعداد، التجميع) في Arrange عشان يتختبر من غير أندرويد.
 */

/** لون كل نوع مشكلة (أحمر للكراش، برتقالي للـ ANR…). بيستخدم في شريط الملخص وشريط الكارت. */
@Composable
fun bucketColor(b: Bucket): Color = when (b) {
    Bucket.CRASH -> MaterialTheme.colorScheme.error
    Bucket.ANR -> Color(0xFFFF9800)
    Bucket.KERNEL -> Color(0xFF8B5CF6)
    Bucket.SYSTEM -> Color(0xFF0EA5E9)
    Bucket.PERF -> Color(0xFF14B8A6)
}

/** أيقونة لكل نوع مشكلة، عشان التمييز ما يعتمدش على اللون لوحده. */
fun bucketIcon(b: Bucket): ImageVector = when (b) {
    Bucket.CRASH -> Icons.Filled.BugReport
    Bucket.ANR -> Icons.Outlined.HourglassEmpty
    Bucket.KERNEL -> Icons.Outlined.Memory
    Bucket.SYSTEM -> Icons.Outlined.Settings
    Bucket.PERF -> Icons.Outlined.Speed
}

// ---------------------------------------------------------------- ١) شريط الملخص

/** دونات للأنواع + أسطر الأعداد بألوانها. [shown] = اللي ظاهر بعد الفلتر. */
@Composable
fun SummaryBar(results: List<Finding>, shown: Int, modifier: Modifier = Modifier) {
    val summary = remember(results) { Arrange.summary(results) }
    val parts = remember(results) { Arrange.buckets(results) }
    Surface(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = summary },
        shape = RoundedCornerShape(16.dp), color = glassColor(),
        contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
    ) {
        Row(
            Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DonutChart(parts.map { (b, n) -> bucketColor(b) to n }, ArText.digits(results.size))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(summary.substringBefore(":"), fontWeight = FontWeight.Bold, maxLines = 1)
                for ((b, n) in parts) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(9.dp).background(bucketColor(b), CircleShape))
                        Text("${ArText.digits(n)} ${b.label}", fontSize = ZSize.Body)
                    }
                }
                if (shown != results.size) {
                    Text(tr("المعروض ${ArText.digits(shown)}", "Showing ${ArText.digits(shown)}"), fontSize = ZSize.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- ٢) الفلتر

private fun activeFilters(vm: MainViewModel): Int =
    (if (vm.group != null) 1 else 0) + (if (vm.pkgFilter != null) 1 else 0) +
        (if (vm.search.isNotBlank()) 1 else 0) + (if (vm.sort != SortMode.SEVERITY) 1 else 0)

fun resetFilters(vm: MainViewModel) {
    vm.group = null; vm.pkgFilter = null; vm.search = ""; vm.sort = SortMode.SEVERITY
}

@Composable
private fun FilterTag(label: String, onClear: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    InputChip(
        selected = true, onClick = onClear, shape = RoundedCornerShape(50),
        label = { Text(label, fontSize = ZSize.Body, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = { Icon(Icons.Outlined.Close, tr("شيل الفلتر", "Remove filter"), Modifier.size(14.dp)) },
        colors = InputChipDefaults.inputChipColors(
            selectedContainerColor = primary.copy(alpha = 0.22f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
            selectedTrailingIconColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/** زرار "فلتر" وجنبه شريحة صغيرة لكل فلتر شغال (دوس عليها تشيله). */
@Composable
fun FilterBar(vm: MainViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val n = activeFilters(vm)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onOpen, shape = RoundedCornerShape(50), border = glassBorder(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Outlined.FilterList, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (n > 0) tr("فلتر (${ArText.digits(n)})", "Filter (${ArText.digits(n)})") else tr("فلتر", "Filter"), maxLines = 1)
        }
        if (n > 0) Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            vm.group?.let { FilterTag(it) { vm.group = null } }
            vm.pkgFilter?.let { FilterTag(it) { vm.pkgFilter = null } }
            if (vm.search.isNotBlank()) FilterTag("\"${vm.search.trim()}\"") { vm.search = "" }
            if (vm.sort != SortMode.SEVERITY) FilterTag(tr("الأقدم أولاً", "Oldest first")) { vm.sort = SortMode.SEVERITY }
        }
    }
}

@Composable
private fun SheetSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = ZSize.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** الورقة اللي بتطلع من تحت: بحث + مجموعة + تطبيق + ترتيب. [shown] = عدد النتايج بعد الفلتر دلوقتي. */
@Composable
fun FilterSheet(vm: MainViewModel, results: List<Finding>, shown: Int, onClose: () -> Unit) {
    val pkgs = remember(results) { results.map { it.pkg }.filter { it.isNotBlank() }.distinct() }
    val groups = remember(results) { Arrange.groups(results) }
    GlassSheet(onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("فلتر النتايج", "Filter results"), fontWeight = FontWeight.Bold, fontSize = ZSize.Title, modifier = Modifier.weight(1f))
            TextButton({ resetFilters(vm) }, enabled = activeFilters(vm) > 0) { Text(tr("إعادة ضبط", "Reset")) }
        }
        OutlinedTextField(
            vm.search, { vm.search = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(tr("بحث في النتايج والـ trace", "Search results and trace")) },
        )
        SheetSection(tr("المجموعة", "Group")) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZChip(vm.group == null, { vm.group = null }, label = { Text(tr("الكل (${results.size})", "All (${results.size})")) })
                for ((g, n) in groups) {
                    ZChip(vm.group == g, { vm.group = if (vm.group == g) null else g }, label = { Text("$g ($n)") })
                }
            }
        }
        if (pkgs.size > 1) SheetSection(tr("التطبيق", "App")) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZChip(vm.pkgFilter == null, { vm.pkgFilter = null }, label = { Text(tr("كل التطبيقات", "All apps")) })
                for (p in pkgs) ZChip(vm.pkgFilter == p, { vm.pkgFilter = if (vm.pkgFilter == p) null else p }, label = { Text(p) })
            }
        }
        SheetSection(tr("الترتيب", "Sort")) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZChip(vm.sort == SortMode.SEVERITY, { vm.sort = SortMode.SEVERITY }, label = { Text(tr("الأخطر أولاً", "Most severe first")) })
                ZChip(vm.sort == SortMode.OLDEST, { vm.sort = SortMode.OLDEST }, label = { Text(tr("الأقدم أولاً", "Oldest first")) })
            }
        }
        ZButton(onClose, Modifier.fillMaxWidth()) { Text(tr("اعرض ${ArText.digits(shown)} نتيجة", "Show ${ArText.digits(shown)} results")) }
    }
}

// ---------------------------------------------------------------- ٣) عنوان التطبيق القابل للطي

/** عنوان مجموعة مشاكل تطبيق واحد: الاسم + عدد المشاكل بألوان الأنواع + سهم الطي. */
@Composable
fun PackageHeader(pkg: String, items: List<Finding>, collapsed: Boolean, onToggle: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val parts = remember(items) { Arrange.buckets(items) }
    Surface(
        onClick = onToggle, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = primary.copy(alpha = 0.08f), contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, primary.copy(alpha = 0.25f)),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpandArrow(!collapsed)
            Text(
                pkg.ifBlank { tr("بدون package", "No package") }, Modifier.weight(1f), textAlign = TextAlign.Right,
                fontFamily = if (pkg.isBlank()) FontFamily.Default else LogMono,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            for ((b, n) in parts) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(8.dp).background(bucketColor(b), CircleShape))
                    Text(ArText.digits(n), fontSize = ZSize.Body, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
