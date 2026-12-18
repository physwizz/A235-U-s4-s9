package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Root health check logic. Plain JVM. */
class RootHealthTest {
    private fun lvl(c: List<RootHealth.Check>, part: String) = c.first { it.title.contains(part) }.lvl

    private val good = mapOf(
        "id" to "uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0", "boot" to "1", "vb" to "orange",
        "selinux" to "Enforcing", "ksud" to "Version: 1.0.0", "mod" to "1", "moddis" to "0", "modrm" to "0",
        "log" to "2026-12-07 08:10:00 done: 13 ok, 0 failed", "allfiles" to "MANAGE_EXTERNAL_STORAGE: allow",
        "readlogs" to "1", "writesec" to "1", "idle" to "1",
    )

    @Test fun all_good_has_no_warnings() {
        val c = RootHealth.evaluate(good)
        assertTrue(c.none { it.lvl == RootHealth.Lvl.BAD || it.lvl == RootHealth.Lvl.WARN })
        assertEquals(RootHealth.Lvl.OK, lvl(c, "KernelSU"))
    }

    @Test fun no_root_is_bad() {
        val c = RootHealth.evaluate(good + ("id" to "uid=2000(shell)"))
        assertEquals(RootHealth.Lvl.BAD, c.first().lvl)
    }

    @Test fun disabled_module_is_bad() {
        val c = RootHealth.evaluate(good + ("moddis" to "1"))
        assertEquals(RootHealth.Lvl.BAD, lvl(c, "Companion"))
    }

    @Test fun failed_grants_warn() {
        val c = RootHealth.evaluate(good + ("log" to "done: 10 ok, 3 failed"))
        assertEquals(RootHealth.Lvl.WARN, lvl(c, "grants failed"))
    }

    @Test fun missing_module_is_only_info() {
        val c = RootHealth.evaluate(good + ("mod" to "0"))
        assertEquals(RootHealth.Lvl.INFO, lvl(c, "not installed"))
    }

    @Test fun magisk_detected() {
        val c = RootHealth.evaluate(good + ("ksud" to "") + ("magisk" to "27.0:MAGISK:R"))
        assertEquals(RootHealth.Lvl.OK, lvl(c, "Magisk"))
    }

    @Test fun outdated_module_warns() {
        val c = RootHealth.evaluate(good + ("modcode" to "1"))
        assertEquals(RootHealth.Lvl.WARN, lvl(c, "outdated"))
    }

    @Test fun current_module_does_not_warn() {
        val c = RootHealth.evaluate(good + ("modcode" to RootHealth.BUNDLED_MODULE_CODE.toString()))
        assertTrue(c.none { it.title.contains("outdated") })
    }

    @Test fun usage_stats_not_allowed_warns() {
        val c = RootHealth.evaluate(good + ("usage" to "GET_USAGE_STATS: ignore"))
        assertEquals(RootHealth.Lvl.WARN, lvl(c, "Usage stats"))
    }

    @Test fun new_checks_are_ok_when_everything_is_allowed() {
        val c = RootHealth.evaluate(good + mapOf("usage" to "GET_USAGE_STATS: allow", "restricted" to "ACCESS_RESTRICTED_SETTINGS: allow", "notif" to "1"))
        assertTrue(c.none { it.lvl == RootHealth.Lvl.BAD || it.lvl == RootHealth.Lvl.WARN })
    }
}
