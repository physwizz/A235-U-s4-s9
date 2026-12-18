package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V19FeaturesLogicTest {
    private val hour = 3_600_000L

    @Test fun subscriptionDue() {
        assertEquals(12, SubDueLogic.hours(0, 12))
        assertEquals(72, SubDueLogic.hours(72, 12))
        assertTrue(SubDueLogic.due(0, hour, 24))
        assertFalse(SubDueLogic.due(hour, 6 * hour, 6))
        assertTrue(SubDueLogic.due(hour, 7 * hour - 60_000, 6))
    }

    @Test fun weeklyBackup() {
        assertFalse(AutoBackupLogic.due(1000, 1000 + hour))
        assertTrue(AutoBackupLogic.due(1000, 1000 + AutoBackupLogic.EVERY_MS))
        assertTrue(AutoBackupLogic.due(5000, 1000))
    }
}
