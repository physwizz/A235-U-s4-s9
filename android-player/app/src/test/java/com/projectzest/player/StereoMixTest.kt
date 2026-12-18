package com.projectzest.player

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StereoMixTest {
    private fun s16(vararg v: Int): ByteBuffer {
        val b = ByteBuffer.allocate(v.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        v.forEach { b.putShort(it.toShort()) }
        b.flip()
        return b
    }

    private fun run16(src: ByteBuffer, balance: Float, mono: Boolean): List<Int> {
        val dst = ByteBuffer.allocate(src.remaining()).order(ByteOrder.LITTLE_ENDIAN)
        StereoMix.processS16(src, dst, balance, mono)
        dst.flip()
        return List(dst.remaining() / 2) { dst.getShort().toInt() }
    }

    @Test fun gainsAreUnityInTheCenterAndAttenuateTheFarChannel() {
        assertEquals(1f, leftGain(0f), 0f); assertEquals(1f, rightGain(0f), 0f)
        assertEquals(0f, leftGain(1f), 0f); assertEquals(1f, rightGain(1f), 0f)
        assertEquals(1f, leftGain(-1f), 0f); assertEquals(0f, rightGain(-1f), 0f)
        assertEquals(0.5f, leftGain(0.5f), 0f); assertEquals(0.5f, rightGain(-0.5f), 0f)
    }

    @Test fun outOfRangeAndNanBalanceAreClamped() {
        assertEquals(1f, clampBalance(5f), 0f)
        assertEquals(-1f, clampBalance(-9f), 0f)
        assertEquals(0f, clampBalance(Float.NaN), 0f)
    }

    @Test fun snapPullsTheNearCenterToExactCenter() {
        assertEquals(0f, snapBalance(0.03f), 0f)
        assertEquals(0f, snapBalance(-0.049f), 0f)
        assertEquals(0.2f, snapBalance(0.2f), 0f)
    }

    @Test fun neutralMixIsDetected() {
        assertTrue(isNeutralMix(0f, false))
        assertFalse(isNeutralMix(0.1f, false))
        assertFalse(isNeutralMix(0f, true))
    }

    @Test fun labels() {
        assertEquals("C", balanceLabel(0f))
        assertEquals("L 30%", balanceLabel(-0.3f))
        assertEquals("R 100%", balanceLabel(1f))
        assertEquals("C", balanceLabel(0.02f))
    }

    @Test fun neutralMixLeavesSamplesUntouched() {
        assertEquals(listOf(100, -200, 300, -400), run16(s16(100, -200, 300, -400), 0f, false))
    }

    @Test fun hardRightSilencesTheLeftChannel() {
        assertEquals(listOf(0, -200, 0, -400), run16(s16(100, -200, 300, -400), 1f, false))
    }

    @Test fun hardLeftSilencesTheRightChannel() {
        assertEquals(listOf(100, 0, 300, 0), run16(s16(100, -200, 300, -400), -1f, false))
    }

    @Test fun monoAveragesBothChannelsIntoBoth() {
        val out = run16(s16(100, -200, 300, -400), 0f, true)
        assertEquals(listOf(-50, -50, -50, -50), out)
    }

    @Test fun monoPlusBalanceAppliesBalanceAfterTheMix() {
        // المتوسط 200، يمين كامل => شمال 0 ويمين 200
        assertEquals(listOf(0, 200), run16(s16(100, 300), 1f, true))
    }

    @Test fun loudSamplesNeverOverflow() {
        assertEquals(listOf(32767, -32768), run16(s16(32767, -32768), 0f, false))
        // متوسط قيمتين على الحد الأقصى = الحد الأقصى بالظبط (مفيش wrap)
        assertEquals(listOf(32767, 32767), run16(s16(32767, 32767), 0f, true))
    }

    @Test fun trailingBytesArePassedThroughInsteadOfSwallowed() {
        val src = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
        src.putShort(1).putShort(2).put(7).put(8); src.flip()
        val dst = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
        StereoMix.processS16(src, dst, 0f, false)
        assertEquals(6, dst.position())
        assertFalse(src.hasRemaining())
    }

    @Test fun floatPath() {
        val src = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        src.putFloat(0.5f).putFloat(-1f); src.flip()
        val dst = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        StereoMix.processFloat(src, dst, -0.5f, false)   // يمين بيقل للنص
        dst.flip()
        assertEquals(0.5f, dst.getFloat(), 1e-6f)
        assertEquals(-0.5f, dst.getFloat(), 1e-6f)
    }
}
