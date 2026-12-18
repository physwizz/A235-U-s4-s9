package com.projectzest.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One-tap "is my root working?" check: root access, which manager, SELinux, the Zile Companion module
 * and the permissions it grants. Pure logic ([evaluate]) is separate from the screen so it can be unit tested.
 */
object RootHealth {
    enum class Lvl { OK, WARN, BAD, INFO }
    data class Check(val lvl: Lvl, val title: String, val detail: String = "")

    const val PKG = "com.projectzest.files"
    private const val MOD = "/data/adb/modules/zile-companion"

    /** versionCode of the zile-companion.zip bundled in this app's assets (keep in sync with module.prop). */
    const val BUNDLED_MODULE_CODE = 2

    val SCRIPT: String = sh(
        """
echo "id=§(id)"
echo "boot=§(getprop sys.boot_completed)"
echo "vb=§(getprop ro.boot.verifiedbootstate)"
echo "selinux=§(getenforce 2>/dev/null)"
echo "ksud=§(ksud -V 2>/dev/null || /data/adb/ksud -V 2>/dev/null)"
echo "magisk=§(magisk -v 2>/dev/null)"
echo "apd=§(apd -V 2>/dev/null || /data/adb/apd -V 2>/dev/null)"
if [ -d $MOD ]; then
  echo "mod=1"
  [ -e $MOD/disable ] && echo "moddis=1" || echo "moddis=0"
  [ -e $MOD/remove ] && echo "modrm=1" || echo "modrm=0"
else
  echo "mod=0"
fi
echo "modcode=§(grep '^versionCode=' $MOD/module.prop 2>/dev/null | cut -d= -f2)"
echo "log=§(tail -n 1 /data/adb/zile-companion.log 2>/dev/null)"
echo "allfiles=§(cmd appops get $PKG MANAGE_EXTERNAL_STORAGE 2>/dev/null)"
echo "readlogs=§(dumpsys package $PKG 2>/dev/null | grep -c 'READ_LOGS: granted=true')"
echo "writesec=§(dumpsys package $PKG 2>/dev/null | grep -c 'WRITE_SECURE_SETTINGS: granted=true')"
echo "idle=§(dumpsys deviceidle whitelist 2>/dev/null | grep -c $PKG)"
echo "usage=§(cmd appops get $PKG GET_USAGE_STATS 2>/dev/null)"
echo "restricted=§(cmd appops get $PKG ACCESS_RESTRICTED_SETTINGS 2>/dev/null)"
echo "notif=§(dumpsys package $PKG 2>/dev/null | grep -c 'POST_NOTIFICATIONS: granted=true')"
""",
    )

    fun evaluate(kv: Map<String, String>): List<Check> = buildList {
        fun v(k: String) = kv[k].orEmpty().trim()
        fun n(k: String) = v(k).toIntOrNull() ?: 0

        // 1. root
        if (v("id").contains("uid=0")) add(Check(Lvl.OK, tr("Root access works", "الروت شغال"), v("id").take(60)))
        else add(Check(Lvl.BAD, tr("No root access", "مفيش روت"),
            tr("Zile did not get uid 0. Open your root manager > Superuser and allow Zile.", "Zile مخدش uid 0. افتح مدير الروت > Superuser وخلّي Zile Allow.")))

        // 2. manager
        val ksu = v("ksud"); val mag = v("magisk"); val apd = v("apd")
        when {
            ksu.isNotEmpty() -> add(Check(Lvl.OK, "KernelSU", ksu))
            mag.isNotEmpty() -> add(Check(Lvl.OK, "Magisk", mag))
            apd.isNotEmpty() -> add(Check(Lvl.OK, "APatch", apd))
            else -> add(Check(Lvl.WARN, tr("Root manager not recognised", "مدير الروت مش متعرّف عليه"),
                tr("su answers but no ksud / magisk / apd was found.", "su بيرد بس مفيش ksud / magisk / apd.")))
        }

        // 3. boot finished
        if (v("boot") == "1") add(Check(Lvl.OK, tr("Boot finished", "الإقلاع خلص")))
        else add(Check(Lvl.WARN, tr("Boot not reported as finished", "الإقلاع لسه مخلصش حسب النظام"), "sys.boot_completed=${v("boot")}"))

        // 4. SELinux
        when (v("selinux").lowercase()) {
            "enforcing" -> add(Check(Lvl.OK, "SELinux: Enforcing"))
            "permissive" -> add(Check(Lvl.WARN, "SELinux: Permissive", tr("Less safe. Fine only if you set it on purpose.", "أقل أمانًا. مفيش مشكلة بس لو انت عاملها قصدًا.")))
            else -> add(Check(Lvl.INFO, "SELinux: ${v("selinux").ifEmpty { "?" }}"))
        }

        // 5. verified boot
        when (v("vb").lowercase()) {
            "orange" -> add(Check(Lvl.INFO, tr("Verified boot: orange", "Verified boot: برتقالي"), tr("Normal when the bootloader is unlocked.", "طبيعي لما الـ bootloader يبقى مفتوح.")))
            "green" -> add(Check(Lvl.INFO, tr("Verified boot: green", "Verified boot: أخضر"), tr("Stock-signed boot. Root usually means a patched image is not active.", "boot موقّع من المصنع. لو فيه روت غالبًا ده معناه إن الصورة المعدّلة مش هي الشغالة.")))
            else -> if (v("vb").isNotEmpty()) add(Check(Lvl.INFO, "Verified boot: ${v("vb")}"))
        }

        // 6. companion module
        val modOn = v("mod") == "1"
        if (!modOn) add(Check(Lvl.INFO, tr("Zile Companion not installed", "Zile Companion مش متثبّت"),
            tr("Optional. It gives Zile its extra permissions at every boot.", "اختياري. بيدّي Zile صلاحياته الإضافية في كل إقلاع.")))
        else if (v("moddis") == "1" || v("modrm") == "1") add(Check(Lvl.BAD, tr("Zile Companion is disabled", "Zile Companion معطّل"),
            tr("Turn it on in your root manager > Modules, then reboot.", "شغّله من مدير الروت > Modules وبعدين ريبوت.")))
        else add(Check(Lvl.OK, tr("Zile Companion is installed and on", "Zile Companion متثبّت وشغّال")))

        // 6b. companion older than the one bundled in the app
        val code = v("modcode").toIntOrNull()
        if (modOn && code != null && code < BUNDLED_MODULE_CODE) add(Check(Lvl.WARN, tr("Zile Companion is outdated", "Zile Companion قديم"),
            tr("Update it from Zile (Install / Update Zile Companion) or from your root manager, then reboot.", "حدّثه من Zile (ثبّت / حدّث موديول Zile المرافق) أو من مدير الروت، وبعدين ريبوت.")))

        // 7. companion log
        if (modOn) {
            val log = v("log")
            val failed = Regex("""(\d+) failed""").find(log)?.groupValues?.get(1)?.toIntOrNull()
            when {
                log.isEmpty() -> add(Check(Lvl.INFO, tr("Companion has no log yet", "الـ Companion لسه معملش سجل"), tr("Reboot, or press Action in your root manager.", "اعمل ريبوت، أو دوس Action في مدير الروت.")))
                failed == 0 -> add(Check(Lvl.OK, tr("Companion ran without failures", "الـ Companion اشتغل من غير أخطاء"), log))
                failed != null -> add(Check(Lvl.WARN, tr("Companion: $failed grants failed", "الـ Companion: $failed صلاحية فشلت"), log))
                else -> add(Check(Lvl.INFO, tr("Companion log", "سجل الـ Companion"), log))
            }
        }

        // 8..10. permissions
        if (v("allfiles").contains("allow")) add(Check(Lvl.OK, tr("All-files access allowed", "صلاحية كل الملفات مسموحة")))
        else add(Check(Lvl.WARN, tr("All-files access not allowed", "صلاحية كل الملفات مش مسموحة"), v("allfiles")))
        if (n("readlogs") > 0) add(Check(Lvl.OK, tr("READ_LOGS granted (Logcat works)", "READ_LOGS ممنوحة (Logcat شغال)")))
        else add(Check(Lvl.WARN, tr("READ_LOGS not granted", "READ_LOGS مش ممنوحة"), tr("Install the Companion module and reboot.", "ثبّت موديول Companion واعمل ريبوت.")))
        if (n("writesec") > 0) add(Check(Lvl.OK, tr("WRITE_SECURE_SETTINGS granted", "WRITE_SECURE_SETTINGS ممنوحة")))
        else add(Check(Lvl.WARN, tr("WRITE_SECURE_SETTINGS not granted", "WRITE_SECURE_SETTINGS مش ممنوحة")))
        // only judged when the script reported them (older callers / tests may not)
        if (v("usage").isNotEmpty()) {
            if (v("usage").contains("allow")) add(Check(Lvl.OK, tr("Usage stats access allowed", "صلاحية إحصائيات الاستخدام مسموحة")))
            else add(Check(Lvl.WARN, tr("Usage stats access not allowed", "صلاحية إحصائيات الاستخدام مش مسموحة"), tr("Install or update the Companion module and reboot.", "ثبّت أو حدّث موديول Companion واعمل ريبوت.")))
        }
        if (v("restricted").isNotEmpty() && !v("restricted").contains("No operations", true) && !v("restricted").contains("Unknown", true)) {
            if (v("restricted").contains("allow")) add(Check(Lvl.OK, tr("Restricted settings allowed", "الإعدادات المقيّدة مسموحة")))
            else add(Check(Lvl.INFO, tr("Restricted settings are still blocked", "الإعدادات المقيّدة لسه محظورة"), tr("Some toggles may be greyed out. The Companion module unlocks them at boot.", "ممكن تلاقي خيارات رمادية. الموديول بيفتحها في الإقلاع.")))
        }
        if (v("notif").isNotEmpty() && n("notif") == 0) add(Check(Lvl.INFO, tr("Notifications not granted", "الإشعارات مش ممنوحة"), tr("Needed on Android 13+ for the floating monitor and alerts.", "مطلوبة على أندرويد 13+ للمراقب العائم والتنبيهات.")))
        if (n("idle") > 0) add(Check(Lvl.OK, tr("Zile is exempt from Doze", "Zile مستثنى من وضع السكون")))
        else add(Check(Lvl.INFO, tr("Zile is not in the Doze whitelist", "Zile مش في قائمة استثناء السكون")))
    }

    fun report(checks: List<Check>): String = checks.joinToString("\n") {
        val mark = when (it.lvl) { Lvl.OK -> "[OK]  "; Lvl.WARN -> "[WARN]"; Lvl.BAD -> "[FAIL]"; Lvl.INFO -> "[i]   " }
        "$mark ${it.title}" + if (it.detail.isNotBlank()) " - ${it.detail}" else ""
    }

    fun run(): List<Check> = evaluate(RootEnv.parseKv(Shell.run(SCRIPT, true).out))
}

@Composable
internal fun RootHealthScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    var tick by remember { mutableStateOf(0) }
    val clip = LocalClipboardManager.current
    val appCtx = LocalContext.current.applicationContext
    val checks by produceState<List<RootHealth.Check>?>(null, tick) {
        value = null
        value = withContext(Dispatchers.IO) { RootHealth.run().also { WidgetKit.saveRoot(appCtx, it) } }
    }
    val list = checks
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
    val bad = list.count { it.lvl == RootHealth.Lvl.BAD }
    val warn = list.count { it.lvl == RootHealth.Lvl.WARN }
    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        when {
                            bad > 0 -> tr("$bad problem(s) found", "فيه $bad مشكلة")
                            warn > 0 -> tr("Root works, $warn warning(s)", "الروت شغال، و$warn تنبيه")
                            else -> tr("Everything looks good", "كل حاجة سليمة")
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Row {
                        TextButton(onClick = { tick++ }) { Text(tr("Run again", "افحص تاني")) }
                        TextButton(onClick = { clip.setText(AnnotatedString(RootHealth.report(list))); vm.message = tr("Copied", "اتنسخ") }) { Text(tr("Copy report", "انسخ التقرير")) }
                    }
                }
            }
        }
        items(list) { c ->
            val cs = MaterialTheme.colorScheme
            val (icon, tint) = when (c.lvl) {
                RootHealth.Lvl.OK -> Icons.Rounded.CheckCircle to cs.primary
                RootHealth.Lvl.WARN -> Icons.Rounded.Warning to cs.tertiary
                RootHealth.Lvl.BAD -> Icons.Rounded.Error to cs.error
                RootHealth.Lvl.INFO -> Icons.Rounded.Info to cs.onSurfaceVariant
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.Top) {
                Icon(icon, null, tint = tint)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(c.title)
                    if (c.detail.isNotBlank()) Text(c.detail, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}
