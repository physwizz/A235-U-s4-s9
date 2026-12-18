package com.projectzest.player

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GainBoostTest {
    @Test fun boostFactorOnlyLiftsPositiveGainAndCapsIt() {
        assertEquals(1f, boostFactor(null), 0f)
        assertEquals(1f, boostFactor(0.0), 0f)
        assertEquals(1f, boostFactor(-6.0), 0f)
        assertEquals(1.995f, boostFactor(6.0), 0.001f)
        assertEquals(boostFactor(MAX_BOOST_DB), boostFactor(40.0), 0f)   // مفيش رفع أكتر من الحد
    }

    @Test fun softLimitIsLinearBelowKneeAndNeverReachesOne() {
        assertEquals(0.5f, GainMix.softLimit(0.5f), 0f)
        assertEquals(-0.8f, GainMix.softLimit(-0.8f), 0f)
        for (x in listOf(0.81f, 1f, 2f, 10f, 100f)) {
            val y = GainMix.softLimit(x)
            assertTrue("x=$x y=$y", y > GainMix.KNEE && y <= 1f)
            assertEquals(-y, GainMix.softLimit(-x), 1e-6f)
        }
        // رتيبة (monotonic): كل ما الدخل يزيد الخرج يزيد
        assertTrue(GainMix.softLimit(1.2f) > GainMix.softLimit(0.9f))
    }

    @Test fun s16GainDoublesQuietSamplesAndLimitsLoudOnes() {
        val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(1000).putShort(-1000).putShort(30000).putShort(-32768)
        GainMix.applyS16(b, 0, 8, 2f)
        assertEquals(2000.0, b.getShort(0).toDouble(), 2.0)
        assertEquals(-2000.0, b.getShort(2).toDouble(), 2.0)
        assertTrue(b.getShort(4) in 26000..32767)           // اتضغط من غير ما يعدّي الحد
        assertTrue(b.getShort(6) >= -32768)
    }

    @Test fun unityGainLeavesBytesUntouched() {
        val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(12345).putShort(-321)
        GainMix.applyS16(b, 0, 4, 1f)
        assertEquals(12345, b.getShort(0).toInt())
        assertEquals(-321, b.getShort(2).toInt())
    }

    @Test fun floatGainRespectsTheRangeOnlyAppliedToRequestedBytes() {
        val b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        b.putFloat(0.25f).putFloat(0.25f).putFloat(0.25f)
        GainMix.applyFloat(b, 4, 12, 2f)      // أول float برّه المدى
        assertEquals(0.25f, b.getFloat(0), 0f)
        assertEquals(0.5f, b.getFloat(4), 1e-6f)
        assertEquals(0.5f, b.getFloat(8), 1e-6f)
    }
}
