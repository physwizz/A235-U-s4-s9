package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetsTest {
    @Test fun customPresetsRoundTripAndDropGarbage() {
        val list = listOf(CustomPreset("Bass+", listOf(500, 300, 0, -100, 0)), CustomPreset("Night", listOf(0, 0, 0)))
        assertEquals(list, decodeCustomPresets(encodeCustomPresets(list)))
        assertEquals(emptyList<CustomPreset>(), decodeCustomPresets("nolevels\t\n\t1,2\nbad"))
    }

    @Test fun nameIsCleanedAndCapped() {
        assertEquals("a b", cleanPresetName(" a\tb\n"))
        assertEquals(24, cleanPresetName("x".repeat(80)).length)
    }

    @Test fun upsertReplacesSameNameIgnoringCaseAndRespectsMax() {
        val a = CustomPreset("Rock", listOf(1))
        val l1 = upsertPreset(listOf(a), CustomPreset("rock", listOf(2)))
        assertEquals(listOf(CustomPreset("rock", listOf(2))), l1)
        assertEquals(1, upsertPreset(listOf(a), CustomPreset("X", listOf(1)), max = 1).size)
        assertEquals(listOf(a), upsertPreset(listOf(a), CustomPreset("  ", listOf(1))))
    }

    @Test fun resampleKeepsShapeAcrossBandCounts() {
        assertEquals(listOf(0, 100, 200), resampleLevels(listOf(0, 100, 200), 3))
        assertEquals(listOf(0, 50, 100, 150, 200), resampleLevels(listOf(0, 100, 200), 5))
        assertEquals(listOf(0, 200), resampleLevels(listOf(0, 100, 200), 2))
        assertEquals(listOf(7, 7, 7), resampleLevels(listOf(7), 3))
        assertTrue(resampleLevels(emptyList(), 5).isEmpty())
    }

    @Test fun pickOutputUsesPriority() {
        assertEquals(OutputKind.BLUETOOTH, pickOutput(setOf(OutputKind.SPEAKER, OutputKind.BLUETOOTH, OutputKind.WIRED)))
        assertEquals(OutputKind.WIRED, pickOutput(setOf(OutputKind.SPEAKER, OutputKind.WIRED)))
        assertEquals(OutputKind.SPEAKER, pickOutput(emptySet()))
        assertEquals(OutputKind.OTHER, pickOutput(setOf(OutputKind.OTHER)))
    }

    @Test fun outputAssignRoundTrip() {
        val m = mapOf(OutputKind.BLUETOOTH to customKey("Night"), OutputKind.WIRED to builtinKey("BASS"))
        assertEquals(m, decodeOutputAssign(encodeOutputAssign(m)))
        assertEquals(emptyMap<OutputKind, String>(), decodeOutputAssign("NOPE\tb:X\nSPEAKER\tbad"))
    }
}
