package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicSearchTest {
    @Test fun alefVariantsMatchEachOther() {
        assertTrue(matches("احمد", "أحمد عدوية"))
        assertTrue(matches("أحمد", "احمد عدوية"))
        assertTrue(matches("ابراهيم", "إبراهيم"))
        assertTrue(matches("امال", "آمال"))
    }

    @Test fun tashkeelAndTatweelAreIgnored() {
        assertEquals("محمد", normalizeSearch("مُحَمَّد"))
        assertEquals("محمد", normalizeSearch("مـحـمـد"))
        assertTrue(matches("محمد", "مُحَمَّد منير"))
        assertTrue(matches("مُحَمَّد", "محمد منير"))
    }

    @Test fun yaAndTaMarbutaAreUnified() {
        assertTrue(matches("على", "علي الحجار"))
        assertTrue(matches("علي", "على الحجار"))
        assertTrue(matches("مدرسه", "المدرسة"))
        assertTrue(matches("المدرسة", "المدرسه الابتدائيه"))
    }

    @Test fun arabicAndLatinDigitsMatch() {
        assertTrue(matches("2024", "ألبوم ٢٠٢٤"))
        assertTrue(matches("٢٠٢٤", "Album 2024"))
        assertEquals("0123456789", normalizeSearch("٠١٢٣٤٥٦٧٨٩"))
        assertEquals("0123456789", normalizeSearch("۰۱۲۳۴۵۶۷۸۹"))
    }

    @Test fun differentArabicWordsStillDontMatch() {
        assertFalse(matches("زيد", "عمرو دياب"))
        assertFalse(matches("حمد", "محمود"))   // الحروف مش ورا بعض في الكلمة
    }

    @Test fun latinBehaviourIsUnchanged() {
        assertEquals("nova echo", normalizeSearch("Nova ECHO"))
        assertTrue(matches("  nova", "Midnight Drive", "Nova Echo"))
        assertFalse(matches("zzz", "Midnight Drive", "Nova Echo"))
        assertTrue(matches("", "anything"))
        assertTrue(matches("   ", "anything"))
    }

    @Test fun queryOfOnlyTashkeelMatchesEverythingLikeAnEmptyQuery() {
        assertTrue(matches("َُ", "أي حاجة"))
    }
}
