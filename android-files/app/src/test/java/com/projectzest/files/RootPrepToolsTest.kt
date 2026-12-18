package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Root prep: device check and the Magisk APK plan. Plain JVM. */
class RootPrepToolsTest {
    private val facts = "model=SM-A235F\nbrand=samsung\nrelease=13\nsdk=33\npatch=2024-05-01\nfirst_api=31\nabi=arm64-v8a,armeabi-v7a\nab=false\nslot=\nlocked=0\nvbstate=orange\nwarranty=1\nkernel=4.19.191-27412845\n"

    @Test fun kernel_gki_detection() {
        assertTrue(RootPrep.kernel("5.10.168-android13-4-gabc")!!.gki)
        assertFalse(RootPrep.kernel("4.19.191-27412845")!!.gki)
        assertFalse(RootPrep.kernel("5.4.147-android12-9")!!.gki)
        assertNull(RootPrep.kernel("weird"))
    }

    @Test fun facts_and_partitions_parse() {
        val f = RootPrep.parseFacts(facts + "ab=true\nslot=_a\n", "dir=/dev/block/by-name\npart=boot_a|67108864\npart=boot_b|67108864\npart=bad name|1\n")
        assertTrue(f.samsung)
        assertTrue(f.ab)
        assertEquals(2, f.parts.size)
        assertEquals("/dev/block/by-name/boot_a", RootPrep.devicePath(f, "boot"))
        assertNull(RootPrep.devicePath(f, "init_boot"))
        assertEquals("boot", RootPrep.target(f).name)
    }

    @Test fun init_boot_is_found_or_guessed() {
        val f = RootPrep.parseFacts(facts, "part=init_boot|8388608\npart=boot|67108864\n")
        assertEquals("init_boot", RootPrep.target(f).name)
        assertTrue(RootPrep.target(f).sure)
        val g = RootPrep.parseFacts(facts.replace("first_api=31", "first_api=33"), "")
        assertEquals("init_boot", RootPrep.target(g).name)
        assertFalse(RootPrep.target(g).sure)
    }

    @Test fun locked_bootloader_is_high() {
        val f = RootPrep.parseFacts(facts.replace("locked=0", "locked=1").replace("vbstate=orange", "vbstate=green"), "")
        assertTrue(RootPrep.advise(f).any { it.level == RootEnv.Level.HIGH })
    }

    @Test fun flash_steps_differ_for_samsung() {
        val s = RootPrep.parseFacts(facts, "")
        assertTrue(RootPrep.flashSteps(s, "boot", "a.img", "a.tar").any { it.contains("Odin") || it.contains("a.tar") })
        val p = RootPrep.parseFacts(facts.replace("samsung", "google").replace("ab=false", "ab=true") + "slot=_b\n", "")
        assertTrue(RootPrep.flashSteps(p, "init_boot", "a.img", null).contains("fastboot flash init_boot_b a.img"))
    }

    @Test fun plan_takes_libs_and_scripts() {
        val e = listOf("lib/arm64-v8a/libmagiskboot.so", "lib/arm64-v8a/libmagiskinit.so", "lib/arm64-v8a/libmagisk.so", "lib/armeabi-v7a/libmagisk32.so",
            "lib/armeabi-v7a/libmagiskboot.so", "assets/boot_patch.sh", "assets/util_functions.sh", "assets/stub.apk", "assets/big.bin", "assets/dir/x.sh", "res/a.png")
        val p = MagiskPatch.plan(e, listOf("arm64-v8a", "armeabi-v7a"))!!
        assertEquals("arm64-v8a", p.abi)
        assertEquals("magiskboot", p.files["lib/arm64-v8a/libmagiskboot.so"])
        assertEquals("magisk32", p.files["lib/armeabi-v7a/libmagisk32.so"])
        assertFalse(p.files.containsKey("assets/big.bin"))
        assertFalse(p.files.containsKey("assets/dir/x.sh"))
        assertTrue(MagiskPatch.missing(p).isEmpty())
    }

    @Test fun plan_reports_missing_and_wrong_cpu() {
        assertNull(MagiskPatch.plan(listOf("lib/x86/libmagiskboot.so"), listOf("arm64-v8a")))
        val p = MagiskPatch.plan(listOf("lib/arm64-v8a/libmagiskboot.so"), listOf("arm64-v8a"))!!
        assertTrue(MagiskPatch.missing(p).containsAll(listOf("magiskinit", "boot_patch.sh", "magisk")))
    }

    @Test fun tar_header_is_ustar() {
        val h = RootPrep.tarHeader("boot.img", 5000, 1700000000)
        assertEquals(512, h.size)
        assertEquals("ustar", String(h, 257, 5))
        assertEquals("00000011610", String(h, 124, 11))
        var sum = 0
        for (i in 0 until 512) sum += (if (i in 148 until 156) ' '.code else h[i].toInt() and 0xFF)
        assertEquals(sum, String(h, 148, 6).toInt(8))
    }

    @Test fun script_uses_the_given_options() {
        val s = MagiskPatch.patchScript(java.io.File("/c/src"), java.io.File("/c/out.img"), MagiskPatch.Options(true, false, false, true))
        assertTrue(s.contains("KEEPVERITY=true KEEPFORCEENCRYPT=false PATCHVBMETAFLAG=false RECOVERYMODE=true"))
        assertTrue(s.contains("rc=\$?"))
        assertNotNull(Regex("ZILE_OK").find(s))
    }
}
