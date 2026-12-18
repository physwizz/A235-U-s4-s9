package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SELinux → sepolicy، وتصفية الـ bugreport، وفلترة الـ package للأكشن. */
class RescueTest {
    private val avc = """
12-11 10:00:00.000  1234  1234 W foo     : type=1400 audit(0.0:12): avc: denied { read } for comm="foo" name="node" dev="sysfs" ino=1 scontext=u:r:hal_foo:s0 tcontext=u:object_r:sysfs:s0 tclass=file permissive=0
12-11 10:00:00.100  1234  1234 W foo     : type=1400 audit(0.0:13): avc: denied { open } for comm="foo" path="/sys/x" dev="sysfs" ino=1 scontext=u:r:hal_foo:s0 tcontext=u:object_r:sysfs:s0 tclass=file permissive=0
[   12.345] audit: type=1400 audit(1.0:5): avc: denied { search } for comm="init" name="vendor" scontext=u:r:init:s0 tcontext=u:object_r:vendor_file:s0 tclass=dir permissive=1
    """.trimIndent()

    @Test fun sepolicyMergesPerms() {
        val te = Sepolicy.rules(Sepolicy.parse(avc))
        assertEquals(listOf("allow hal_foo sysfs:file { open read };", "allow init vendor_file:dir search;"), te)
        val mg = Sepolicy.rules(Sepolicy.parse(avc), magisk = true)
        assertEquals("allow hal_foo sysfs file { open read }", mg[0])
    }

    @Test fun sepolicyFindingFromAnalyzer() {
        val f = Analyzer.analyze(avc).firstOrNull { it.kind == "SELinux → sepolicy" }
        assertNotNull(f)
        assertTrue(f!!.trace.contains("sepolicy.rule"))
        assertNull(Sepolicy.finding("no denials here"))
    }

    @Test fun bugreportKeepsOnlyUsefulSections() {
        val txt = """
== dumpstate: 2026-12-11 10:00:00
------ MEMORY INFO (/proc/meminfo) ------
MemTotal: 1 kB
------ SYSTEM LOG (logcat -v threadtime -v printable -v uid -d *:v) ------
12-11 10:00:00.123  u0_a123  4567  4567 E AndroidRuntime: FATAL EXCEPTION: main
12-11 10:00:00.124  u0_a123  4567  4567 E AndroidRuntime: Process: com.foo, PID: 4567
12-11 10:00:00.125  u0_a123  4567  4567 E AndroidRuntime: java.lang.NullPointerException: boom
12-11 10:00:00.126  u0_a123  4567  4567 E AndroidRuntime: 	at com.foo.Main.run(Main.kt:10)
------ 0.5s was the duration of 'SYSTEM LOG' ------
------ CPU INFO (top) ------
junk
        """.trimIndent()
        val out = Bugreport.filter(txt.lineSequence())
        assertFalse(out.contains("MemTotal"))
        assertFalse(out.contains("junk"))
        assertTrue(out.contains("12-11 10:00:00.123 4567  4567 E AndroidRuntime: FATAL EXCEPTION"))
        val fs = Analyzer.analyze(out)
        assertTrue(fs.any { it.title.contains("NullPointerException") && it.pkg == "com.foo" })
    }

    @Test fun actionablePackage() {
        assertEquals("com.foo", Root.actionablePkg("com.foo:remote", "com.projectzest.log"))
        assertNull(Root.actionablePkg("system_server", "com.projectzest.log"))
        assertNull(Root.actionablePkg("com.projectzest.log", "com.projectzest.log"))
        assertNull(Root.actionablePkg("com.foo; reboot", "x.y"))
    }
}
