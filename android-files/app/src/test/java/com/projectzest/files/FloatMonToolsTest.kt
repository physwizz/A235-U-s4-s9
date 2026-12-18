package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Display saturation and the floating monitor's parsers. Plain JVM. */
class FloatMonToolsTest {
    // ---------------------------------------------------------------- 75: saturation
    @Test fun saturation_command_uses_a_dot_and_is_clamped() {
        assertEquals("service call SurfaceFlinger 1022 f 1.50", Saturation.command(1.5f))
        assertEquals("service call SurfaceFlinger 1022 f 2.00", Saturation.command(9f))
        assertEquals("service call SurfaceFlinger 1022 f 0.00", Saturation.command(-3f))
        assertEquals("service call SurfaceFlinger 1022 f 1.00", Saturation.command(Float.NaN))
    }

    @Test fun saturation_success_needs_a_parcel() {
        assertTrue(Saturation.succeeded(ShellResult(0, "Result: Parcel(00000000    '....')", "")))
        assertFalse(Saturation.succeeded(ShellResult(0, "Result: Parcel(Exception)", "")))
        assertFalse(Saturation.succeeded(ShellResult(1, "", "service: not found")))
        assertFalse(Saturation.succeeded(ShellResult(0, "", "")))
    }

    @Test fun saturation_boot_script_round_trips() {
        val s = Saturation.bootScript(1.25f)
        assertTrue(s.startsWith("#!/system/bin/sh"))
        assertTrue(s.contains("getprop sys.boot_completed"))
        assertTrue(s.contains("service call SurfaceFlinger 1022 f 1.25"))
        assertFalse(s.contains('§'))
        assertEquals(1.25f, Saturation.parseBootValue(s)!!, 0.001f)
        assertNull(Saturation.parseBootValue("garbage"))
    }

    // ---------------------------------------------------------------- 55: floating monitor
    @Test fun cpu_percent_from_two_readings() {
        val a = FloatMon.parseCpu("cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 1 1 1 1")!!
        val b = FloatMon.parseCpu("cpu  200 0 200 900 0 0 0 0 0 0")!!
        assertEquals(1000L, a.total)
        assertEquals(66, FloatMon.cpuPercent(a, b))          // 200 busy of 300 ticks
    }

    @Test fun cpu_percent_edge_cases() {
        assertNull(FloatMon.parseCpu("nothing"))
        assertNull(FloatMon.parseCpu("cpu 1 2"))
        val a = FloatMon.CpuTimes(1000, 800)
        assertNull(FloatMon.cpuPercent(a, a))
        assertNull(FloatMon.cpuPercent(null, a))
        assertEquals(100, FloatMon.cpuPercent(a, FloatMon.CpuTimes(1100, 800)))
        assertEquals(0, FloatMon.cpuPercent(a, FloatMon.CpuTimes(1100, 900)))
    }

    @Test fun focus_package_from_dumpsys() {
        assertEquals("com.foo.bar", FloatMon.focusPackage("  mCurrentFocus=Window{1a2b3c u0 com.foo.bar/com.foo.bar.Main}"))
        assertEquals("com.x", FloatMon.focusPackage("  mFocusedApp=ActivityRecord{abc u0 com.x/.Main t12}"))
        assertNull(FloatMon.focusPackage("mCurrentFocus=null"))
    }

    @Test fun layer_prefers_the_surface_view() {
        val list = "StatusBar#0\ncom.game/com.game.Main#0\nSurfaceView - com.game/com.game.Main#0\nBackground for SurfaceView - com.game/com.game.Main#0\n"
        assertEquals("SurfaceView - com.game/com.game.Main#0", FloatMon.pickLayer(list, "com.game"))
        assertEquals("com.a/com.a.Main#0", FloatMon.pickLayer("x#0\ncom.a/com.a.Main#0", "com.a"))
        assertNull(FloatMon.pickLayer(list, "com.other"))
    }

    @Test fun layer_name_is_checked_before_it_reaches_a_shell() {
        assertTrue(FloatMon.layerOk("SurfaceView - com.game/com.game.Main#0"))
        assertFalse(FloatMon.layerOk("a'; reboot; '"))
        assertFalse(FloatMon.layerOk("a`b`"))
        assertFalse(FloatMon.layerOk(""))
    }

    @Test fun fps_counts_frames_in_the_last_second() {
        val sb = StringBuilder("16666667\n")
        var t = 10_000_000_000L
        repeat(60) { sb.append("0 $t 0\n"); t += 16_666_667L }       // 60 fps
        sb.append("0 0 0\n").append("0 9223372036854775807 0\n")
        assertEquals(60, FloatMon.parseFps(sb.toString()))
        assertNull(FloatMon.parseFps("16666667\n"))
        val slow = "16666667\n0 1000000000 0\n0 1500000000 0\n0 2000000000 0\n"   // 2 fps
        assertEquals(2, FloatMon.parseFps(slow))
    }

    @Test fun cpu_temperature_from_thermal_zones() {
        val t = "battery|31000\ncpu-0-0|52000\ncpu-1-0|61000\nxo-therm|90000\nbroken|\n|5\n"
        assertEquals(61.0, FloatMon.parseCpuTemp(t)!!, 0.01)
        assertEquals(45.0, FloatMon.parseCpuTemp("soc|45")!!, 0.01)
        assertNull(FloatMon.parseCpuTemp("battery|30000"))
        assertEquals(31.5, FloatMon.batteryTemp(315)!!, 0.01)
        assertNull(FloatMon.batteryTemp(0))
    }

    @Test fun sections_split_on_markers() {
        val m = FloatMon.sections("@@CPU\ncpu 1 2 3 4\n@@THERM\na|1\nb|2\n")
        assertEquals(setOf("CPU", "THERM"), m.keys)
        assertTrue(m["THERM"]!!.contains("b|2"))
    }

    @Test fun script_only_asks_for_what_is_enabled() {
        assertEquals("", FloatMon.script(FloatMon.Opts(true, true, true, true, false), "x#0"))
        val s = FloatMon.script(FloatMon.Opts(true, false, false, true, true), "SurfaceView - a/b#0")
        assertTrue(s.contains("@@CPU") && s.contains("@@FPS") && !s.contains("@@THERM"))
        assertTrue(s.contains("'SurfaceView - a/b#0'"))
        assertFalse(FloatMon.script(FloatMon.Opts(false, false, false, true, true), null).contains("@@FPS"))
        assertFalse(FloatMon.script(FloatMon.Opts(false, false, false, true, true), "a'; reboot").contains("reboot"))
    }

    @Test fun text_line_follows_the_options() {
        val o = FloatMon.Opts(true, true, true, true, true)
        assertEquals("FPS 60\nCPU 12%\nRAM 2.0/4.0 GB\n38°C", FloatMon.line(o, FloatMon.Snap(12, 2048, 4096, 38.2, 60)))
        assertEquals("RAM -", FloatMon.line(FloatMon.Opts(false, true, false, false, false), FloatMon.Snap(null, null, null, null, null)))
    }
}
