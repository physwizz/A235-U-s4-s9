package com.projectzest.launcher

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Process

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast

private fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun launchApp(ctx: Context, key: String) {
    val cn = ComponentName.unflattenFromString(key) ?: return
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    try { ctx.startActivity(i) } catch (e: Exception) { ctx.toast(tr("مش قادر أفتح التطبيق", "Can't open this app")) }
}

fun openAppInfo(ctx: Context, pkg: String) {
    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (e: Exception) { ctx.toast(tr("مش قادر أفتح معلومات التطبيق", "Can't open app info")) }
}

fun uninstallApp(ctx: Context, pkg: String) {
    val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (e: Exception) { ctx.toast(tr("مش قادر أشيل التطبيق ده", "Can't uninstall this app")) }
}

fun webSearch(ctx: Context, q: String) {
    val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(i)
    } catch (e: Exception) {
        val url = Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { }
    }
}

/** سحب شريط الإشعارات (بيحتاج EXPAND_STATUS_BAR، وبيتجاهل الفشل لو النظام مانع). */
@Suppress("WrongConstant")
fun expandShade(ctx: Context) {
    try {
        val sb = ctx.getSystemService("statusbar") ?: return
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
    } catch (e: Throwable) { }
}

fun openHomeSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { }
    }
}

fun toastDockFull(ctx: Context) = ctx.toast(tr("الدوك مليان (٤ تطبيقات)", "Dock is full (4 apps)"))

fun toastHomeFull(ctx: Context) = ctx.toast(tr("الرئيسية مليانة، زوّد الصفوف من الإعدادات", "Home is full, add rows in settings"))

fun openSetting(ctx: Context, action: String) {
    try { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (e: Exception) { openHomeSettings(ctx) }
}

fun copyText(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("result", text))
}

/** اختصارات التطبيق. النظام بيسمح بيها بس لما Zest يكون اللانشر الافتراضي. */
fun shortcutsFor(ctx: Context, pkg: String): List<ShortcutInfo> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return emptyList()
    return runCatching {
        val q = LauncherApps.ShortcutQuery().setPackage(pkg)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        ctx.getSystemService(LauncherApps::class.java).getShortcuts(q, Process.myUserHandle())
            .orEmpty().filter { it.isEnabled }.sortedBy { it.rank }.take(4)
    }.getOrDefault(emptyList())
}

fun startShortcut(ctx: Context, s: ShortcutInfo) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
    runCatching { ctx.getSystemService(LauncherApps::class.java).startShortcut(s, null, null) }
        .onFailure { ctx.toast(tr("مش قادر أفتح الاختصار", "Can't open shortcut")) }
}

fun playSearch(ctx: Context, q: String) {
    fun view(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val e = Uri.encode(q)
    try { ctx.startActivity(view("market://search?q=$e")) }
    catch (x: Exception) { runCatching { ctx.startActivity(view("https://play.google.com/store/search?q=$e")) } }
}

private fun Context.tryStart(i: Intent) {
    try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (e: Exception) { toast(tr("مفيش تطبيق يفتح ده", "No app can open this")) }
}

fun openAlarms(ctx: Context) = ctx.tryStart(Intent("android.intent.action.SHOW_ALARMS"))

fun openCalendar(ctx: Context) = ctx.tryStart(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

fun openUrl(ctx: Context, prefix: String, q: String) =
    ctx.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(prefix + Uri.encode(q))))

fun shareApp(ctx: Context, app: AppEntry) {
    val text = "${app.label}\nhttps://play.google.com/store/apps/details?id=${app.pkg}"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.tryStart(Intent.createChooser(send, null))
}

fun openAddress(ctx: Context, address: String) {
    val url = if (address.startsWith("http://") || address.startsWith("https://")) address else "https://$address"
    ctx.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

/** شاشة تأكيد قفل الجهاز (PIN/نمط/بصمة). null لو الجهاز من غير قفل شاشة. */
@Suppress("DEPRECATION")
fun credentialIntent(ctx: Context): Intent? =
    ctx.getSystemService(KeyguardManager::class.java)?.takeIf { it.isDeviceSecure }
        ?.createConfirmDeviceCredentialIntent(tr("التطبيقات المخفية", "Hidden apps"), tr("أكّد هويتك عشان تشوف التطبيقات المخفية", "Confirm it's you to see hidden apps"))

/** البصمة متاحة ومسجّلة؟ (أندرويد ١١+ عشان نسمح ببديل قفل الشاشة في نفس النافذة). */
fun biometricAvailable(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 30) return false
    val bm = ctx.getSystemService(android.hardware.biometrics.BiometricManager::class.java) ?: return false
    return bm.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
        android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
}

/** نافذة البصمة الرسمية من النظام (من غير مكتبات)، مع PIN/نمط كبديل. [onOk] بتتنده بس عند النجاح. */
@androidx.annotation.RequiresApi(30)
fun promptBiometric(ctx: Context, onOk: () -> Unit) {
    val auth = android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
        android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val prompt = android.hardware.biometrics.BiometricPrompt.Builder(ctx)
        .setTitle(tr("التطبيقات المخفية", "Hidden apps"))
        .setSubtitle(tr("أكّد هويتك عشان تشوف التطبيقات المخفية", "Confirm it's you to see hidden apps"))
        .setAllowedAuthenticators(auth)
        .build()
    prompt.authenticate(
        android.os.CancellationSignal(), ctx.mainExecutor,
        object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) = onOk()
        },
    )
}

fun startTimer(ctx: Context, seconds: Int) = ctx.tryStart(
    Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
)

/** الكشاف: مش محتاج إذن كاميرا. الحالة بتتتبع بـ TorchCallback (لو اتغيّرت من برّه، أول ضغطة ممكن تتعاكس). */
object Torch {
    private var on = false
    private var registered = false

    fun toggle(ctx: Context) {
        runCatching {
            val cm = ctx.applicationContext.getSystemService(CameraManager::class.java) ?: error("no camera service")
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                ?: error("no flash")
            if (!registered) {
                registered = true
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) on = enabled }
                }, null)
            }
            cm.setTorchMode(id, !on)
            on = !on
        }.onFailure { ctx.toast(tr("الكشاف مش متاح", "Flashlight unavailable")) }
    }
}

fun openContact(ctx: Context, uri: Uri) = ctx.tryStart(Intent(Intent.ACTION_VIEW, uri))

/** بيفتح اختصار مثبّت (بنجيبه بالـ id). النظام بيسمح بيه بس لما Zest يكون اللانشر الافتراضي. */
fun launchPin(ctx: Context, pin: Pin) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
    runCatching {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val q = LauncherApps.ShortcutQuery().setPackage(pin.pkg).setShortcutIds(listOf(pin.id))
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        val s = la.getShortcuts(q, Process.myUserHandle()).orEmpty().firstOrNull { it.isEnabled } ?: error("gone")
        la.startShortcut(s, null, null)
    }.onFailure { ctx.toast(tr("الاختصار مش متاح (Zest لازم يكون اللانشر الافتراضي)", "Shortcut unavailable (Zest must be the default launcher)")) }
}
