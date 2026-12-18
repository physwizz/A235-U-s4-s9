package com.projectzest.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** منطق صافي لدليل صلاحية READ_LOGS (عشان يتختبر من غير أندرويد). */
object PermissionGuide {
    enum class State { GRANTED, ROOT, WAITING, NOT_YET }

    /** [checked] = المستخدم داس "اتأكد" مرة على الأقل، فنقدر نقوله "لسه" بدل ما نزعجه قبل ما يجرّب. */
    fun state(granted: Boolean, root: Boolean, checked: Boolean): State = when {
        granted -> State.GRANTED
        root -> State.ROOT
        checked -> State.NOT_YET
        else -> State.WAITING
    }

    fun command(pkg: String) = "adb shell pm grant $pkg android.permission.READ_LOGS"

    fun message(s: State): String = when (s) {
        State.GRANTED -> tr("✓ تمام، الصلاحية اشتغلت. لو اللوج لسه ما ظهرش، اقفل التطبيق خالص وافتحه تاني.", "✓ Done, the permission works. If the log still doesn't show, fully close the app and reopen it.")
        State.ROOT -> tr("✓ تمام، root مفعّل ومش محتاج الصلاحية.", "✓ Done, root is on so you don't need the permission.")
        State.NOT_YET -> tr("لسه ما اشتغلتش. اتأكد إنك شغّلت الأمر والموبايل موصّل، وإن التطبيق اتفتح بعد الأمر، وجرّب تاني.", "Not working yet. Make sure you ran the command with the phone connected, reopen the app, then check again.")
        State.WAITING -> tr("من غير الصلاحية دي التطبيق بيشوف مشاكله هو بس، مش مشاكل باقي التطبيقات.", "Without this permission the app only sees its own problems, not other apps'.")
    }
}

/**
 * دليل ٣ خطوات لصلاحية READ_LOGS: تفعيل خيارات المطور، تشغيل الأمر من الكمبيوتر، وزرار "اتأكد".
 * بيستخدم نفس الحالة بتاعة الإعدادات (granted / rootMode) فبيختفي لما الصلاحية تشتغل.
 */
@Composable
fun ReadLogsHelp(
    pkg: String, granted: Boolean, rootMode: Boolean, checkedOnce: Boolean,
    onOpenDev: () -> Unit, onCopyCmd: () -> Unit, onCheck: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val st = PermissionGuide.state(granted, rootMode, checkedOnce)
    val ok = st == PermissionGuide.State.GRANTED || st == PermissionGuide.State.ROOT
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ok) {
            Text(PermissionGuide.message(st), color = Color(0xFF22C55E), fontWeight = FontWeight.SemiBold)
        } else {
            Muted(PermissionGuide.message(if (st == PermissionGuide.State.NOT_YET) PermissionGuide.State.WAITING else st))
            ZOutlined({ open = !open }, Modifier.fillMaxWidth()) {
                Text(if (open) tr("اقفل الدليل", "Hide the guide") else tr("دليل خطوة بخطوة (٣ خطوات)", "Step-by-step guide (3 steps)"))
            }
            if (open) {
                StepRow(tr("أ", "A"), tr("فعّل خيارات المطور وتصحيح USB", "Turn on Developer options and USB debugging")) {
                    Muted(tr("الإعدادات ← عن الهاتف ← دوس على \"رقم البناء\" ٧ مرات. بعدها افتح خيارات المطور وفعّل \"تصحيح USB\".", "Settings → About phone → tap \"Build number\" 7 times. Then open Developer options and enable \"USB debugging\"."))
                    ZOutlined(onOpenDev, Modifier.fillMaxWidth()) { Text(tr("افتح خيارات المطور", "Open Developer options")) }
                }
                StepRow(tr("ب", "B"), tr("وصّل الموبايل بالكمبيوتر وشغّل الأمر", "Connect to a computer and run the command")) {
                    Muted(tr("افتح Terminal أو CMD على الكمبيوتر، والصق الأمر ده واضغط Enter. لو الموبايل سألك \"السماح بتصحيح USB؟\" وافق.", "Open Terminal or CMD on the computer, paste this command and press Enter. If the phone asks \"Allow USB debugging?\", accept."))
                    ZButton(onCopyCmd, Modifier.fillMaxWidth()) { Text(tr("انسخ الأمر", "Copy the command")) }
                    LtrBlock { SelectionContainer { Text(PermissionGuide.command(pkg), fontFamily = LogMono, fontSize = ZSize.Caption) } }
                }
                StepRow(tr("ج", "C"), tr("اتأكد إنها اشتغلت", "Check that it worked")) {
                    ZButton(onCheck, Modifier.fillMaxWidth()) { Text(tr("اتأكد دلوقتي", "Check now")) }
                    if (st == PermissionGuide.State.NOT_YET) Text(PermissionGuide.message(st), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
