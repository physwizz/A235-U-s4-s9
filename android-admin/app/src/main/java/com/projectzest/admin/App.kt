@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.admin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [icon] is the emoji used inside lists and buttons; [vec] is the outlined icon used in the menu (same style as the ProjectZesT app). */
class TabDef(val key: String, val icon: String, val ar: String, val en: String, val adminOnly: Boolean, val vec: ImageVector) {
    val label: String get() = tr(ar, en)
}
class Group(val ar: String, val en: String, val tabs: List<TabDef>)

val GROUPS = listOf(
    Group("المحتوى", "Content", listOf(
        TabDef("home", "🏠", "الرئيسية", "Home", false, Icons.Outlined.Home),
        TabDef("releases", "📦", "الإصدارات", "Releases", false, Icons.Outlined.Inventory2),
        TabDef("publish", "📣", "النشر والإشعارات", "Publish & push", false, Icons.Outlined.Campaign),
        TabDef("sugs", "💡", "الاقتراحات", "Suggestions", false, Icons.Outlined.Lightbulb),
        TabDef("projects", "🧩", "مشاريع المجتمع", "Community projects", true, Icons.Outlined.Extension),
    )),
    Group("الإدارة", "Management", listOf(
        // the key stays "theme" (saved navigation); the page holds the app look, motion and language
        TabDef("theme", "⚙️", "الإعدادات", "Settings", false, Icons.Outlined.Settings),
        TabDef("site", "🌐", "إعدادات الموقع", "Site settings", true, Icons.Outlined.Language),
        TabDef("team", "👥", "الفريق", "Team", true, Icons.Outlined.Groups),
        TabDef("tools", "🛠️", "النسخ والسجل", "Backup & logs", true, Icons.Outlined.Build),
        TabDef("automation", "🤖", "التشغيل الذكي", "Smart operations", true, Icons.Outlined.SmartToy),
        TabDef("gitpush", "🚀", "GitPush", "GitPush", true, Icons.Outlined.RocketLaunch),
    )),
    Group("الأمان والنظام", "Security & system", listOf(
        TabDef("security", "🛡️", "مركز الأمان", "Security center", true, Icons.Outlined.Security),
        TabDef("system", "🧠", "ذكاء النظام", "System intelligence", true, Icons.Outlined.Psychology),
        TabDef("notifications", "🔔", "التنبيهات", "Alerts", true, Icons.Outlined.Notifications),
        TabDef("permissions", "🔐", "الصلاحيات", "Permissions", true, Icons.Outlined.Lock),
    )),
    Group("التقارير والجودة", "Reports & quality", listOf(
        TabDef("analytics", "📊", "التحليلات", "Analytics", true, Icons.Outlined.BarChart),
        TabDef("performance", "⚡", "الأداء", "Performance", true, Icons.Outlined.Speed),
        TabDef("integrations", "🔌", "التكاملات", "Integrations", true, Icons.Outlined.Power),
        TabDef("accessibility", "♿", "سهولة الوصول", "Accessibility", true, Icons.Outlined.Accessibility),
        TabDef("release", "✅", "جاهزية الإصدار", "Release readiness", true, Icons.Outlined.CheckCircle),
    )),
)

val ALL_TABS: List<TabDef> = GROUPS.flatMap { it.tabs }

private const val IDLE_MS = 15 * 60 * 1000L

object Idle { @Volatile var last = System.currentTimeMillis() }

@Composable
fun AdminApp(onFullscreen: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val dir = if (Prefs.ar) LayoutDirection.Rtl else LayoutDirection.Ltr
    LaunchedEffect(Prefs.full) { onFullscreen(Prefs.full) }

    CompositionLocalProvider(LocalLayoutDirection provides dir, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        AuroraBackground {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            Idle.last = System.currentTimeMillis()
                        }
                    },
            ) {
                if (!Admin.loggedIn) LoginScreen() else Shell()
            }
        }
        DialogHost()
    }

    // idle auto logout (a timestamp, so it also covers a phone that slept)
    LaunchedEffect(Admin.loggedIn) {
        Admin.onUnauthorized = {
            Admin.token = ""; Admin.editor = false; Shared.clear()
        }
        while (Admin.loggedIn) {
            delay(30_000)
            if (System.currentTimeMillis() - Idle.last > IDLE_MS) {
                Admin.logout(); Shared.clear()
                say(tr("اتسجّل خروج تلقائي بسبب عدم النشاط", "Signed out automatically after inactivity"))
            }
        }
    }
    // alerts timer (5 min) and smart-operations timer (15 min), only while signed in
    LaunchedEffect(Admin.loggedIn, Mon.auto) {
        while (Admin.loggedIn && Mon.auto) {
            delay(5 * 60_000L)
            if (Admin.loggedIn && !Admin.editor) try { Mon.refresh(ctx) } catch (e: Exception) { }
        }
    }
    LaunchedEffect(Admin.loggedIn, Auto.auto) {
        Auto.load()
        while (Admin.loggedIn && Auto.auto) {
            delay(15 * 60_000L)
            if (Admin.loggedIn && !Admin.editor) try { Auto.execute() } catch (e: Exception) { }
        }
    }
}

@Composable
fun LangButton() {
    ZChip(selected = false, onClick = { Prefs.setLang(!Prefs.ar) }, label = { Text(if (Prefs.ar) "EN" else "ع", fontWeight = FontWeight.Bold) })
}

@Composable
fun AppLogo(size: Int) {
    Image(painterResource(R.drawable.ic_zest_launcher), null, Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.3f).dp)))
}

/** The unlock prompt opens by itself once per app start; after that (sign out, idle timeout) the button is used. */
private object AutoUnlock { var done = false }

@Composable
fun LoginScreen() {
    val ctx = LocalContext.current
    val act = rememberRunner()
    var pw by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var needOtp by remember { mutableStateOf(false) }
    val canSave = remember { SavedLogin.available(ctx) }
    var saved by remember { mutableStateOf(canSave && SavedLogin.has()) }
    var keep by remember { mutableStateOf(true) }

    fun signIn(secret: String, fromSaved: Boolean) {
        act {
            val r = try { Admin.login(secret, otp) } catch (e: ApiError) {
                // the saved password is no longer accepted (it was changed): forget it
                if (fromSaved && e.code == "bad_pw") { SavedLogin.clear(); saved = false }
                throw e
            }
            when (r) {
                is Admin.Login.NeedOtp -> { needOtp = true; otp = ""; throw ApiError(if (r.bad) "bad_otp" else "otp_needed") }
                is Admin.Login.Ok -> {
                    if (canSave) {
                        if (keep) SavedLogin.save(secret.trim()) else SavedLogin.clear()
                        saved = SavedLogin.has()
                    }
                    pw = ""; otp = ""; needOtp = false; Idle.last = System.currentTimeMillis()
                    Admin.detectRole()
                    say("")
                    try { Shared.reload() } catch (e: Exception) { if (!Admin.editor) sayErr(e) }
                }
            }
        }
    }

    fun unlock() {
        val a = SavedLogin.activity(ctx) ?: return
        SavedLogin.unlock(a, { s -> pw = s; signIn(s, true) }, { m -> say(m, true) })
    }

    LaunchedEffect(Unit) {
        if (saved && !AutoUnlock.done) { AutoUnlock.done = true; unlock() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.End) { LangButton() }
        MessageBar()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            AppLogo(96)
            Text("Zest Admin", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            Muted(tr("لوحة إدارة ProjectZesT", "ProjectZesT admin panel"))
            Spacer(Modifier.height(4.dp))
            Card2 {
                if (saved) {
                    Btn("🔓 " + tr("فتح بالبصمة أو كلمة سر التليفون", "Unlock with fingerprint or phone lock"), { unlock() }, BK.Primary, enabled = !act.busy, modifier = Modifier.fillMaxWidth())
                    Muted(tr("أو اكتب كلمة المرور يدوي:", "Or type the password:"))
                }
                Field(tr("كلمة المرور أو كود الفريق", "Password or team code"), pw, { pw = it }, password = true)
                if (needOtp) Field(tr("رمز التحقق (2FA)", "Verification code (2FA)"), otp, { otp = it.filter { c -> c.isLetterOrDigit() || c == '-' } }, ltr = true, maxLen = 12)
                if (canSave) CheckRow(tr("تذكّر كلمة المرور على التليفون ده (محمية بالبصمة أو قفل الشاشة)", "Remember the password on this phone (protected by fingerprint or screen lock)"), keep, { keep = it })
                Btn(tr("دخول", "Sign in"), { signIn(pw, false) }, if (saved) BK.Tonal else BK.Primary, enabled = !act.busy && pw.isNotBlank(), modifier = Modifier.fillMaxWidth())
                if (saved) Btn(tr("انسَ كلمة المرور المحفوظة", "Forget the saved password"), { SavedLogin.clear(); saved = false }, BK.Outline, modifier = Modifier.fillMaxWidth())
                if (act.busy) Loading()
            }
        }
    }
}

@Composable
fun Shell() {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf("home") }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val def = ALL_TABS.firstOrNull { it.key == tab } ?: ALL_TABS[0]
    // an editor cannot open owner-only pages
    val current = if (Admin.editor && def.adminOnly) ALL_TABS[0] else def
    fun go(k: String) { tab = k; menuOpen = false }

    BackHandler(enabled = menuOpen) { menuOpen = false }
    BackHandler(enabled = !menuOpen && current.key != "home") { tab = "home" }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                // Glass header: logo + title on one side, menu button on the other (same as the ProjectZesT app)
                Surface(
                    color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                    shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppLogo(40)
                        Spacer(Modifier.width(10.dp))
                        Text(if (current.key == "home") "Zest Admin" else current.label, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
                        Surface(
                            onClick = { menuOpen = true }, modifier = Modifier.size(46.dp), shape = RoundedCornerShape(14.dp),
                            color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Menu, tr("القائمة", "Menu")) } }
                    }
                }
            },
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad)) {
                MessageBar()
                Box(Modifier.weight(1f)) {
                    if (Prefs.trans) Crossfade(targetState = current.key, label = "tab") { k -> TabBody(k, ::go) }
                    else TabBody(current.key, ::go)
                }
            }
        }
        AnimatedVisibility(visible = menuOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menuOpen = false },
            )
        }
        AnimatedVisibility(
            visible = menuOpen, modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
        ) {
            TopMenu(current, onPick = { go(it) }, onClose = { menuOpen = false })
        }
    }
}

/** The menu that drops down from the top (same look as the ProjectZesT app), holding every admin section. */
@Composable
private fun TopMenu(current: TabDef, onPick: (String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    var query by remember { mutableStateOf("") }
    val shut = remember { mutableStateOf(setOf<Int>()) }
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = primary.copy(alpha = 0.85f),
        selectedIconColor = Color.White, selectedTextColor = Color.White,
        unselectedContainerColor = Color.Transparent,
        unselectedIconColor = MaterialTheme.colorScheme.onBackground, unselectedTextColor = MaterialTheme.colorScheme.onBackground,
    )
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
                    onClick = onClose, modifier = Modifier.size(46.dp), shape = RoundedCornerShape(14.dp),
                    color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder(),
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, tr("إغلاق", "Close")) } }
                LangButton()
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("Zest Admin", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Muted(if (Admin.editor) tr("محرر", "Editor") else tr("مالك / مشرف", "Owner / admin"))
                }
                AppLogo(40)
            }
            Spacer(Modifier.height(8.dp))
            Field(tr("بحث سريع في الأقسام…", "Quick section search…"), query, { query = it })
            Spacer(Modifier.height(4.dp))
            val q = query.trim().lowercase()
            GROUPS.forEachIndexed { gi, g ->
                val tabs = g.tabs.filter { (!Admin.editor || !it.adminOnly) && (q.isEmpty() || it.ar.lowercase().contains(q) || it.en.lowercase().contains(q)) }
                if (tabs.isNotEmpty()) {
                    val open = q.isNotEmpty() || gi !in shut.value
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { shut.value = if (gi in shut.value) shut.value - gi else shut.value + gi }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr(g.ar, g.en).uppercase(), Modifier.weight(1f), color = primary, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = primary)
                    }
                    if (open) tabs.forEach { t ->
                        NavigationDrawerItem(
                            label = { Text(t.label, fontSize = 17.sp, maxLines = 1) },
                            icon = { Icon(t.vec, null) },
                            selected = t.key == current.key,
                            onClick = { onPick(t.key) },
                            shape = RoundedCornerShape(50),
                            colors = itemColors,
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            NavigationDrawerItem(
                label = { Text(tr("تسجيل الخروج", "Sign out"), fontSize = 17.sp, maxLines = 1) }, selected = false,
                icon = { Icon(Icons.Outlined.Logout, null) }, shape = RoundedCornerShape(50), colors = itemColors,
                onClick = { onClose(); scope.launch { Admin.logout(); Shared.clear() } },
            )
            NavigationDrawerItem(
                label = { Text(tr("تسجيل الخروج من كل الأجهزة", "Sign out everywhere"), fontSize = 17.sp, maxLines = 2) }, selected = false,
                icon = { Icon(Icons.Outlined.Block, null) }, shape = RoundedCornerShape(50), colors = itemColors,
                onClick = {
                    onClose()
                    scope.launch {
                        if (!askConfirm(tr("تسجيل الخروج من كل الأجهزة؟", "Sign out of every device?"))) return@launch
                        try { Admin.call("admin/session/revoke-all", "POST", reauth = askReauth()) } catch (e: Exception) { sayErr(e); return@launch }
                        Admin.logout(false); Shared.clear()
                    }
                },
            )
        }
    }
}

@Composable
fun TabBody(key: String, go: (String) -> Unit) {
    when (key) {
        "home" -> HomeScreen(go)
        "releases" -> ReleasesScreen()
        "publish" -> PublishScreen()
        "sugs" -> SuggestionsScreen()
        "projects" -> ProjectsScreen()
        "site" -> SiteScreen()
        "team" -> TeamScreen()
        "theme" -> ThemeScreen()
        "tools" -> ToolsScreen()
        "automation" -> AutomationScreen()
        "gitpush" -> GitPushScreen()
        "security" -> SecurityScreen()
        "system" -> SystemScreen()
        "notifications" -> NotificationsScreen()
        "permissions" -> PermissionsScreen()
        "analytics" -> AnalyticsScreen()
        "performance" -> PerformanceScreen()
        "integrations" -> IntegrationsScreen()
        "accessibility" -> AccessibilityScreen()
        "release" -> ReadinessScreen()
        else -> HomeScreen(go)
    }
}
