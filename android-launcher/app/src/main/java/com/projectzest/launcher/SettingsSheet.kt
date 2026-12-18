package com.projectzest.launcher

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.remember

import androidx.compose.runtime.setValue

import androidx.compose.runtime.getValue

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** إعدادات اللانشر (ضغطة طويلة على فراغ في الرئيسية): اللون، الثيم، عدد الأعمدة، الأسماء، المخفي، واللانشر الافتراضي. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val unlock = rememberUnlockHidden(vm)
    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> vm.chooseShowContacts(ok) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(vm.exportSettings().toByteArray()) } }.isSuccess
            Toast.makeText(ctx, if (ok) tr("اتحفظت", "Saved") else tr("الحفظ فشل", "Save failed"), Toast.LENGTH_SHORT).show()
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }.getOrNull()
            val ok = text != null && vm.importSettings(text)
            Toast.makeText(ctx, if (ok) tr("اترجعت", "Restored") else tr("ملف غير صالح", "Invalid file"), Toast.LENGTH_SHORT).show()
        }
    }
    ModalBottomSheet(
        onDismissRequest = { vm.settingsOpen = false; vm.hiddenUnlocked = false },
        containerColor = if (look.p.light) Color.White else lerp(look.p.bg, Color.White, 0.08f),
        contentColor = look.p.onBg,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(tr("إعدادات اللانشر", "Launcher settings"), fontSize = 20.sp, fontWeight = FontWeight.Medium)
            var page by remember { mutableIntStateOf(0) }
            var reorder by remember { mutableIntStateOf(0) } // 0 = مقفول، 1 = المفضلة، 2 = الدوك
            if (reorder != 0) ReorderDialog(vm, forDock = reorder == 2) { reorder = 0 }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(tr("المظهر", "Look"), tr("الرئيسية", "Home"), tr("التركيز", "Focus"), tr("عام", "General")).forEachIndexed { i, label ->
                    FilterChip(selected = page == i, onClick = { page = i }, label = { Text(label) })
                }
            }

            if (page == 0) {
                Group(tr("ثيمات جاهزة", "Presets")) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        availablePresets().forEach { pr ->
                            FilterChip(selected = vm.presetActive(pr), onClick = { vm.applyPreset(pr) }, label = { Text(tr(pr.ar, pr.en)) })
                        }
                    }
                }
                if (DESIGNS.isNotEmpty()) {
                    Group(tr("التصاميم (${DESIGNS.size})", "Designs (${DESIGNS.size})")) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DESIGNS.forEach { d ->
                                FilterChip(
                                    selected = vm.design == d.id, onClick = { vm.applyDesign(d) }, label = { Text(tr(d.ar, d.en)) },
                                    // معاينة مصغرة: خلفية التصميم ولون التمييز ولون النص
                                    leadingIcon = {
                                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(d.bg)).border(1.dp, Color(d.onBg).copy(alpha = 0.35f), CircleShape), contentAlignment = Alignment.Center) {
                                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(d.accent)))
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Group(tr("الألوان والخلفية", "Colors and background")) {
                    Section(tr("لون التمييز", "Accent color")) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ACCENTS.forEach { (name, c) -> Dot(c, vm.accent == name, accentLabel(name)) { vm.updateAccent(name) } }
                            if (Build.VERSION.SDK_INT >= 31) {
                                Dot(dynamicDarkColorScheme(ctx).primary, vm.accent == ACCENT_SYSTEM, "Material You") { vm.updateAccent(ACCENT_SYSTEM) }
                            }
                        }
                    }
                    Section(tr("الثيم", "Theme")) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            PALETTES.forEachIndexed { i, p -> Dot(p.bg, vm.theme == i, tr(p.ar, p.en)) { vm.updateTheme(i) } }
                        }
                    }
                    ToggleRow(tr("خلفية الجهاز تحت الزجاج", "Use device wallpaper"), vm.wallpaper) { vm.updateWallpaper(it) }
                    if (vm.wallpaper) {
                        Choices(tr("تعتيم خلفية الجهاز", "Wallpaper dim"), listOf(15 to tr("خفيف", "Light"), 30 to tr("وسط", "Medium"), 55 to tr("غامق", "Dark")), vm.dim) { vm.chooseDim(it) }
                    }
                }
                Group(tr("الأيقونات", "Icons")) {
                    Choices(tr("الحجم", "Size"), listOf(48 to tr("صغير", "Small"), 56 to tr("وسط", "Medium"), 62 to tr("كبير", "Large")), vm.iconSize) { vm.chooseIconSize(it) }
                    Choices(tr("الشكل", "Shape"), listOf(0 to tr("دايرة", "Circle"), 1 to tr("مدوّر", "Rounded"), 2 to tr("مربع", "Square")), vm.iconShape) { vm.updateIconShape(it) }
                    Choices(tr("عدد الأعمدة", "Columns"), listOf(4 to "4", 5 to "5"), vm.columns) { vm.updateColumns(it) }
                    ToggleRow(tr("إظهار أسماء التطبيقات", "Show app names"), vm.showLabels) { vm.updateShowLabels(it) }
                    IconPackPicker(vm)
                    if (Build.VERSION.SDK_INT >= 33) {
                        ToggleRow(tr("أيقونات بلون التمييز (Themed)", "Themed icons"), vm.themedIcons) { vm.chooseThemedIcons(it) }
                    }
                    if (Build.VERSION.SDK_INT >= 31) {
                        ToggleRow(tr("ألوان Material You للأيقونات والفولدرات", "Material You icons and folders"), vm.youIcons) { vm.chooseYouIcons(it) }
                    }
                }
                Group(tr("الساعة", "Clock")) {
                    ToggleRow(tr("إظهار الساعة", "Show clock"), vm.showClock) { vm.chooseShowClock(it) }
                    ToggleRow(tr("تحية حسب الوقت", "Greeting"), vm.showGreeting) { vm.chooseShowGreeting(it) }
                }
            }
            if (page == 1) {
                Group(tr("محتوى الرئيسية", "Home content")) {
                    ToggleRow(tr("مربع البحث", "Search bar"), vm.showSearch) { vm.chooseShowSearch(it) }
                    ToggleRow(tr("كارت Zest", "Zest card"), vm.zestCard) { vm.showZestCard(it) }
                    ToggleRow(tr("وقت الشاشة في كارت Zest", "Screen time in Zest card"), vm.showUsage) { vm.chooseShowUsage(it) }
                    ToggleRow(tr("الدوك", "Dock"), vm.showDock) { vm.chooseShowDock(it) }
                    Choices(tr("صفوف المفضلة", "Favorite rows"), listOf(2 to "2", 3 to "3", 4 to "4"), vm.favRows) { vm.chooseFavRows(it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { reorder = 1 }) { Text(tr("ترتيب المفضلة بالسحب", "Reorder favorites")) }
                        TextButton(onClick = { reorder = 2 }) { Text(tr("ترتيب الدوك بالسحب", "Reorder dock")) }
                    }
                    ToggleRow(tr("قفل ترتيب التطبيقات", "Lock layout"), vm.locked) { vm.chooseLocked(it) }
                }
                Group(tr("الإيماءات", "Gestures")) {
                    Choices(tr("السحب لتحت", "Swipe down"), listOf(0 to tr("الإشعارات", "Notifications"), 1 to tr("البحث", "Search")), vm.swipeDown) { vm.chooseSwipeDown(it) }
                    Choices(tr("ضغطتين على فراغ", "Double tap"), listOf(0 to tr("لا شيء", "Nothing"), 1 to tr("بحث", "Search"), 2 to tr("الإشعارات", "Notifications")) + (if (Build.VERSION.SDK_INT >= 28) listOf(3 to tr("قفل الشاشة", "Lock screen")) else emptyList()), vm.doubleTap) {
                        vm.chooseDoubleTap(it)
                        if (it == 3 && LockService.instance == null) lockScreenOrSetup(ctx)
                    }
                    Choices(tr("سحب بصباعين لفوق", "Two-finger swipe up"), gestureChoices(), vm.twoSwipeUp) { vm.chooseTwoSwipeUp(it); if (it == G_LOCK && LockService.instance == null) lockScreenOrSetup(ctx) }
                    Choices(tr("سحب بصباعين لتحت", "Two-finger swipe down"), gestureChoices(), vm.twoSwipeDown) { vm.chooseTwoSwipeDown(it); if (it == G_LOCK && LockService.instance == null) lockScreenOrSetup(ctx) }
                    ToggleRow(tr("سحب لفوق على أيقونة = قايمتها", "Swipe up on an icon = its menu"), vm.iconSwipe) { vm.chooseIconSwipe(it) }
                    if (vm.iconSwipe) Text(
                        tr("لما الإيماءة دي شغالة، السحب لفوق اللي بيبدأ من أيقونة بيفتح قايمتها؛ ابدأ السحب من فراغ لفتح كل التطبيقات.", "While on, a swipe starting on an icon opens its menu; start from empty space to open all apps."),
                        color = look.p.onVariant, fontSize = 13.sp,
                    )
                }
                Group(tr("قايمة التطبيقات والبحث", "App drawer and search")) {
                    ToggleRow(tr("الكيبورد يفتح مع القايمة", "Open keyboard with drawer"), vm.autoKeyboard) { vm.chooseAutoKeyboard(it) }
                    ToggleRow(tr("افتح النتيجة الوحيدة تلقائياً", "Auto-open single result"), vm.autoLaunch) { vm.chooseAutoLaunch(it) }
                    ToggleRow(tr("حفظ عمليات البحث", "Save search history"), vm.saveHistory) { vm.chooseSaveHistory(it) }
                    if (WebSuggest.available(ctx)) {
                        ToggleRow(tr("اقتراحات الويب أثناء الكتابة", "Web suggestions while typing"), vm.webSuggest) { vm.chooseWebSuggest(it) }
                        if (vm.webSuggest) Text(
                            tr("بتبعت اللي بتكتبه لجوجل، وبس لما مفيش تطبيق مطابق (ومش أرقام طويلة ولا إيميلات ولا روابط).", "Sends what you type to Google, only when no app matches (never long numbers, emails or links)."),
                            color = look.p.onVariant, fontSize = 13.sp,
                        )
                    }
                    ToggleRow(tr("بحث جهات الاتصال", "Search contacts"), vm.showContacts) { on ->
                        if (on && !hasContactsAccess(ctx)) askContacts.launch(Manifest.permission.READ_CONTACTS) else vm.chooseShowContacts(on)
                    }
                    ToggleRow(tr("الأكثر استخداماً أولاً", "Most used first"), vm.sortByUse) { vm.chooseSortByUse(it) }
                    ToggleRow(tr("التطبيقات الأخيرة", "Recent apps"), vm.showRecents) { vm.chooseShowRecents(it) }
                }
                Group(tr("التطبيقات المخفية", "Hidden apps")) {
                    // الإيقاف نفسه محتاج تأكيد، وإلا أي حد يفتح الإعدادات ويقفل الحماية
                    ToggleRow(tr("قفل المخفية بقفل الشاشة", "Lock hidden apps"), vm.lockHidden) { on ->
                        if (!on && !vm.hiddenUnlocked) unlock() else vm.chooseLockHidden(on)
                    }
                    if (Build.VERSION.SDK_INT >= 30 && vm.lockHidden) {
                        ToggleRow(tr("فتح المخفية بالبصمة", "Unlock hidden apps with fingerprint"), vm.biometric) { vm.chooseBiometric(it) }
                    }
                    val hiddenApps = vm.hidden.mapNotNull { vm.byKey(it) }
                    if (hiddenApps.isNotEmpty()) {
                        if (vm.lockHidden && !vm.hiddenUnlocked) TextButton(onClick = unlock) { IconText(Icons.Outlined.Lock, tr("اعرض (يحتاج قفل الشاشة)", "Show (needs screen lock)"), look.accent, 14.sp) }
                        else hiddenApps.forEach { a ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AppIcon(a.key, 28.dp)
                                    Text(a.label, fontSize = 15.sp)
                                }
                                TextButton(onClick = { vm.toggleHidden(a.key) }) { Text(tr("إظهار", "Show")) }
                            }
                        }
                    }
                }
            }
            if (page == 2) {
                Group(tr("التركيز", "Focus")) {
                    ToggleRow(tr("وضع التركيز", "Focus mode") + " (${vm.focus.size})", vm.focusOn) { vm.setFocusMode(it) }
                    ToggleRow(tr("تركيز بمواعيد", "Scheduled focus"), vm.focusSchedule) { vm.setSchedule(it) }
                    if (vm.focusSchedule) {
                        HourPicker(tr("من", "From"), vm.focusFrom) { vm.setSchedule(true, from = it) }
                        HourPicker(tr("إلى", "To"), vm.focusTo) { vm.setSchedule(true, to = it) }
                    }
                    Text(
                        tr("لإضافة تطبيق: اضغط عليه مطوّلاً واختار \"علّمه كمشتت\"", "To add an app: long-press it and choose \"Mark as distracting\""),
                        color = look.p.onVariant, fontSize = 13.sp,
                    )
                }
            }
            if (page == 3) {
                Button(onClick = { openHomeSettings(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("اجعله اللانشر الافتراضي", "Set as default launcher"))
                }
                TextButton(onClick = { vm.showWelcome() }) { Text(tr("اعرض شرح الإيماءات", "Show gesture guide")) }
                Group(tr("الإشعارات", "Notifications")) {
                    TextButton(onClick = {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    }) { Text(tr("تفعيل/إيقاف نقط الإشعارات", "Notification dots access")) }
                }
                Group(tr("النسخ الاحتياطي", "Backup")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { save.launch("zest-launcher.json") }) { Text(tr("حفظ نسخة", "Back up")) }
                        TextButton(onClick = { open.launch(arrayOf("application/json", "application/octet-stream")) }) { Text(tr("استرجاع", "Restore")) }
                    }
                    val snapAt = remember { Snapshots.latest(ctx)?.lastModified() }
                    if (snapAt != null) {
                        var confirmSnap by remember { mutableStateOf(false) }
                        val whenText = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(snapAt))
                        TextButton(onClick = {
                            if (!confirmSnap) confirmSnap = true
                            else {
                                val ok = vm.restoreSnapshot()
                                Toast.makeText(ctx, if (ok) tr("اترجعت", "Restored") else tr("فشل الاسترجاع", "Restore failed"), Toast.LENGTH_SHORT).show()
                                confirmSnap = false
                            }
                        }) {
                            Text(
                                if (confirmSnap) tr("اضغط تاني للتأكيد", "Tap again to confirm")
                                else tr("استرجاع آخر نسخة تلقائية ($whenText)", "Restore last auto-backup ($whenText)"),
                            )
                        }
                    }
                }
                Group(tr("منطقة الخطر", "Danger zone")) {
                    var confirm by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = { if (confirm) { vm.resetAll(); vm.settingsOpen = false } else confirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(if (confirm) tr("اضغط تاني للتأكيد: هيتمسح كل شيء", "Tap again: erases everything") else tr("إعادة ضبط اللانشر", "Reset launcher"))
                    }
                }
            }
        }
    }
}

/** مجموعة إعدادات بعنوان جوه سطح هادي. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() })
        Column(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), 0.06f, 0f).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** الصف كله بيشغّل المفتاح، مش المفتاح بس. */
@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Choices(title: String, options: List<Pair<Int, String>>, selected: Int, onPick: (Int) -> Unit) {
    Section(title) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { (value, label) ->
                FilterChip(selected = selected == value, onClick = { onPick(value) }, label = { Text(label) })
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val look = LocalLook.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = look.p.onVariant, fontSize = 13.sp)
        content()
    }
}

@Composable
private fun Dot(color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(color)
            .border(if (selected) 2.dp else 1.dp, (if (LocalLook.current.p.light) LocalLook.current.p.onBg else Color.White).copy(alpha = if (selected) 0.95f else 0.25f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label; this.selected = selected },
    )
}

/** اسم اللون لقارئ الشاشة بلغة الجهاز. */
private fun accentLabel(name: String): String = when (name) {
    "blue" -> tr("أزرق", "Blue")
    "purple" -> tr("بنفسجي", "Purple")
    "teal" -> tr("تركواز", "Teal")
    "green" -> tr("أخضر", "Green")
    "orange" -> tr("برتقالي", "Orange")
    "red" -> tr("أحمر", "Red")
    "gray" -> tr("رمادي", "Gray")
    "sky" -> tr("سماوي", "Sky")
    else -> name
}

@Composable
private fun HourPicker(label: String, hour: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onChange(hour - 1) }, modifier = Modifier.semantics { contentDescription = tr("ساعة أقل", "One hour earlier") }) { Text("−") }
            Text("\u200E" + hour.toString().padStart(2, '0') + ":00")
            TextButton(onClick = { onChange(hour + 1) }, modifier = Modifier.semantics { contentDescription = tr("ساعة أكتر", "One hour later") }) { Text("+") }
        }
    }
}

/** اختيارات إيماءة (٠ لا شيء، ١ بحث، ٢ الإشعارات، ٣ قفل الشاشة لو متاح، ٤ الإعدادات). */
private fun gestureChoices(): List<Pair<Int, String>> =
    listOf(G_NONE to tr("لا شيء", "Nothing"), G_SEARCH to tr("بحث", "Search"), G_SHADE to tr("الإشعارات", "Notifications")) +
        (if (Build.VERSION.SDK_INT >= 28) listOf(G_LOCK to tr("قفل الشاشة", "Lock screen")) else emptyList()) +
        listOf(G_SETTINGS to tr("الإعدادات", "Settings"))
