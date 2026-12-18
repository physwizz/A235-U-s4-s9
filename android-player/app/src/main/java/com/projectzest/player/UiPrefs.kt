package com.projectzest.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** خيارات واجهة بسيطة (state) بتتقرا من أي شاشة وتتحدّث فورًا لما المستخدم يغيّرها من الإعدادات. */
object UiPrefs {
    /** pill "روح للأغنية الشغالة" في القوايم. */
    var locatePill by mutableStateOf(true)

    /** إجراء "مسح الأغنية" في قايمة الأغنية. */
    var deleteAction by mutableStateOf(true)
}
