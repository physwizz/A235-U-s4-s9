package com.projectzest.log

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

/** اختبار دخان للواجهة: التبويبات الخمسة بتظهر وبتتفتح من غير كراش. شغّله بـ `gradle :app:connectedDebugAndroidTest`. */
class TabsSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun tab(ar: String, en: String) = rule.onAllNodes(hasContentDescription(tr(ar, en)) or hasText(tr(ar, en))).onFirst() // الكبسولة بدون نص: الاسم في contentDescription

    @Test fun fiveTabsAreShown() {
        tab("تحليل", "Analyze").assertIsDisplayed()
        tab("لايف", "Live").assertIsDisplayed()
        tab("مراقبة", "Monitor").assertIsDisplayed()
        tab("الأرشيف", "Archive").assertIsDisplayed()
        tab("الإعدادات", "Settings").assertIsDisplayed()
    }

    @Test fun eachTabOpensWithoutCrashing() {
        tab("لايف", "Live").performClick()
        tab("مراقبة", "Monitor").performClick()
        tab("الأرشيف", "Archive").performClick()
        tab("الإعدادات", "Settings").performClick()
        tab("تحليل", "Analyze").performClick()
        tab("تحليل", "Analyze").assertIsDisplayed()
    }
}
