package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Eleventh batch: rename guard, file commands, log tail, privacy, game mode, limits, DNS, firewall, settings, pack, USB / SD, columns. Plain JVM. */
class SystemToolsTest {
    @Test fun rename_extension_guard() {
        assertEquals("txt", RenameGuard.ext("a.TXT"))
        assertEquals("", RenameGuard.ext(".bashrc"))
        assertEquals("", RenameGuard.ext("name."))
        assertTrue(RenameGuard.changed("a.txt", "a.png", false))
        assertFalse(RenameGuard.changed("a.txt", "b.txt", false))
        assertFalse(RenameGuard.changed("dir.d", "dir.e", true))
    }

    @Test fun file_commands() {
        assertEquals("a\\ b\\(1\\).txt", FileCmds.backslash("a b(1).txt"))
        val c = FileCmds.commands("/sdcard/x y.txt", false)
        assertTrue(c.any { it.text == "adb pull '/sdcard/x y.txt' ." })
        assertTrue(c.any { it.text.startsWith("cat ") })
        assertFalse(FileCmds.commands("/sdcard/d", true).any { it.text.startsWith("cat ") })
    }

    @Test fun log_levels_filter_and_merge() {
        assertEquals(LogTail.Level.ERROR, LogTail.levelOf("12-01 10:00:00.123  100  200 E Tag: boom"))
        assertEquals(LogTail.Level.WARN, LogTail.levelOf("something deprecated here"))
        assertEquals(LogTail.Level.OTHER, LogTail.levelOf("all fine"))
        assertEquals(listOf("an error"), LogTail.filter(listOf("an error", "ok"), LogTail.Level.ERROR, ""))
        val (l, p) = LogTail.merge(listOf("a"), "b", "c\nd\ne", 10)
        assertEquals(listOf("a", "bc", "d"), l)
        assertEquals("e", p)
        assertEquals(2, LogTail.merge(listOf("1", "2"), "", "3\n4\n", 2).first.size)
    }

    @Test fun tail_offsets() {
        assertEquals(0L to false, LogTail.startOffset(100, -1))
        assertEquals(84L to false, LogTail.startOffset(16 * 1024L + 84, -1))
        assertEquals(0L to true, LogTail.startOffset(10, 50))
        assertEquals(50L to false, LogTail.startOffset(100, 50))
        assertTrue(LogTail.looksText("hello"))
        assertFalse(LogTail.looksText("a\u0000b"))
    }

    @Test fun privacy_page() {
        assertNotNull(PrivacyInfo.reason("android.permission.READ_LOGS"))
        assertNull(PrivacyInfo.reason("android.permission.SOMETHING_ELSE"))
        assertTrue(PrivacyInfo.sendsNothing(listOf("android.permission.READ_LOGS")))
        assertFalse(PrivacyInfo.sendsNothing(listOf(PrivacyInfo.INTERNET)))
    }

    @Test fun game_mode_json_and_commands() {
        val c = GameMode.Cfg("g", null, true, false)
        assertEquals(c, GameMode.cfgFromJson(GameMode.cfgToJson(c)))
        val s = GameMode.Saved(listOf("com.a.b"), null, "1.0", "0", 5L)
        assertEquals(s, GameMode.savedFromJson(GameMode.savedToJson(s)))
        assertNull(GameMode.animCommand("1; reboot"))
        assertNotNull(GameMode.animCommand("0.5"))
        assertNull(GameMode.zenCommand("9"))
        assertEquals(setOf("com.x.y"), GameMode.parseDisabled("package:com.x.y\njunk"))
        assertNull(GameMode.cleanGet("null\n"))
    }

    @Test fun data_limits() {
        val m = NetUsage.parseLimits("com.a.b|100|0\nbad\ncom.c.d|0|0\ncom.e.f|x|1")
        assertEquals(1, m.size)
        assertEquals(m, NetUsage.parseLimits(NetUsage.serializeLimits(m)))
        val l = NetUsage.Limit("com.a.b", 100, 200)
        assertEquals(listOf("day"), NetUsage.exceeded(l, 100 * NetUsage.MB, 0))
        assertEquals(listOf("day", "month"), NetUsage.exceeded(l, 100 * NetUsage.MB, 200 * NetUsage.MB))
        assertEquals("1.5 KB", NetUsage.fmt(1536))
    }

    @Test fun wake_locks() {
        assertEquals(10123, WakeLocks.uidOf("u0a123"))
        assertEquals(1000, WakeLocks.uidOf("1000"))
        assertEquals(3_723_000L, WakeLocks.parseDuration("1h 2m 3s"))
        val held = WakeLocks.parseHeld("PARTIAL_WAKE_LOCK 'tag' ACQ=-1s (uid=10123 pid=5)")
        assertEquals(1, held.size)
        assertEquals(10123, held[0].uid)
        assertEquals(mapOf(10123 to "com.x.y"), WakeLocks.parseUidMap("package:com.x.y uid:10123"))
    }

    @Test fun private_dns() {
        assertTrue(PrivateDns.validHost("dns.google"))
        assertFalse(PrivateDns.validHost("bad host"))
        assertFalse(PrivateDns.validHost("nodots"))
        val a = PrivateDns.next(PrivateDns.State(PrivateDns.OFF, null))
        assertEquals("one.one.one.one", a.host)
        assertEquals(PrivateDns.OFF, PrivateDns.next(PrivateDns.State(PrivateDns.HOSTNAME, "dns.quad9.net")).mode)
    }

    @Test fun firewall_rules_and_script() {
        assertTrue(Firewall.isCritical("com.x.y", 1000))
        assertTrue(Firewall.isCritical("com.google.android.gms", 10050))
        val r = Firewall.Rule("com.some.app", 10200, wifi = true, data = false)
        assertEquals(listOf(r), Firewall.parse(Firewall.serialize(listOf(r))))
        val sc = Firewall.script(listOf(r, Firewall.Rule("com.android.vending", 10001, true, true)))
        assertTrue(sc.contains("--uid-owner 10200"))
        assertFalse(sc.contains("--uid-owner 10001"))
        assertEquals(2, Firewall.countRejects("-A zile_fw -j REJECT\n-A zile_fw -j REJECT\n-N x"))
        assertEquals(1, Firewall.upsert(listOf(r), r.copy(data = true)).size)
        assertTrue(Firewall.upsert(listOf(r), r.copy(wifi = false)).isEmpty())
    }

    @Test fun hidden_settings() {
        assertTrue(HiddenSettings.validKey("window_animation_scale"))
        assertFalse(HiddenSettings.validKey("a b"))
        assertTrue(HiddenSettings.isRisky("adb_enabled"))
        assertNull(HiddenSettings.putCommand(HiddenSettings.Ns.GLOBAL, "bad key", "1"))
        assertEquals("settings put global 'k' 'v'", HiddenSettings.putCommand(HiddenSettings.Ns.GLOBAL, "k", "v"))
        val l = HiddenSettings.parseList("b=2\na=1\nmulti=x\ncontinued")
        assertEquals("a", l[0].first)
        assertEquals("x\ncontinued", l.first { it.first == "multi" }.second)
        var j = HiddenSettings.rememberOriginal(null, HiddenSettings.Ns.GLOBAL, "k", "old")
        j = HiddenSettings.rememberOriginal(j, HiddenSettings.Ns.GLOBAL, "k", "newer")
        assertEquals(true to "old", HiddenSettings.original(j, HiddenSettings.Ns.GLOBAL, "k"))
        assertNull(HiddenSettings.original(HiddenSettings.forget(j, HiddenSettings.Ns.GLOBAL, "k"), HiddenSettings.Ns.GLOBAL, "k"))
    }

    @Test fun low_space() {
        val gb = 1024L * 1024 * 1024
        assertTrue(LowSpace.shouldNotify(gb / 2, 1024, 0, 1000))
        assertFalse(LowSpace.shouldNotify(2 * gb, 1024, 0, 1000))
        assertFalse(LowSpace.shouldNotify(gb / 2, 1024, 1000, 2000))
        assertTrue(LowSpace.shouldNotify(gb / 2, 1024, 1000, 1000 + LowSpace.COOLDOWN_MS))
    }

    @Test fun migration_pack_round_trip() {
        val cfg = ConfigShare.build(listOf("ll=ls -l"), listOf("n\tcmd"), mapOf("g" to listOf("com.a.b")))
        val json = MigrationPack.build(cfg, mapOf("netlimits" to "com.a.b|100|0", "privdns" to "hostname|dns.google"))
        val p = MigrationPack.parse(json)!!
        assertEquals(listOf("ll=ls -l"), p.config.aliases)
        assertEquals(2, p.extras.size)
        val code = MigrationPack.encode(json)
        assertTrue(code.startsWith(MigrationPack.PREFIX))
        assertEquals(json, MigrationPack.decode(code))
        assertNotNull(MigrationPack.parse(code))
        assertNull(MigrationPack.parse("not json"))
        assertNull(MigrationPack.parse(MigrationPack.PREFIX + "!!!"))
    }

    @Test fun migration_extras_are_cleaned() {
        val e = MigrationPack.cleanExtras(mapOf("netlimits" to "bad", "privdns" to "hostname|bad host", "gamemode" to "nope", "firewall" to "x|1|1|1"))
        assertTrue(e.isEmpty())
        val ok = MigrationPack.cleanExtras(mapOf("privdns" to "hostname|dns.google"))
        assertEquals("hostname|dns.google", ok["privdns"])
    }

    @Test fun base64_round_trip() {
        for (n in 0..5) {
            val d = ByteArray(n) { (it * 37 + 200).toByte() }
            assertEquals(d.toList(), MigrationPack.unb64(MigrationPack.b64(d))!!.toList())
        }
        assertNull(MigrationPack.unb64("a+b"))
    }

    @Test fun usb_and_sd() {
        assertTrue(ExtStorage.validId("public:179,65"))
        assertFalse(ExtStorage.validId("public:1;rm"))
        assertNull(ExtStorage.ejectCommand("emulated:0"))
        assertEquals("sync; sm unmount 'public:179,65'", ExtStorage.ejectCommand("public:179,65"))
        assertEquals("sm mount 'public:179,65'", ExtStorage.mountCommand("public:179,65"))
        val probe = "@@VOL\nemulated:0 mounted null\npublic:179,65 mounted 1234-ABCD\n@@DF\nFilesystem 1K-blocks Used Available Use% Mounted on\n/dev/x 1000 400 600 40% /storage/1234-ABCD\n@@MNT\n/dev/x /storage/1234-ABCD exfat rw 0 0\n"
        val v = ExtStorage.build(probe)
        assertEquals(1, v.size)
        assertEquals("/storage/1234-ABCD", v[0].mount)
        assertEquals("exfat", v[0].fs)
        assertEquals(1000L, v[0].totalKb)
    }

    @Test fun adaptive_columns() {
        assertEquals(Adaptive.Width.COMPACT, Adaptive.widthClass(411))
        assertEquals(Adaptive.Width.MEDIUM, Adaptive.widthClass(800))
        assertEquals(Adaptive.Width.EXPANDED, Adaptive.widthClass(1000))
        assertEquals(4, Adaptive.hubColumns(411, 4))
        assertEquals(5, Adaptive.hubColumns(800, 2))
        assertEquals(1, Adaptive.columns(100, 150))
    }
}
