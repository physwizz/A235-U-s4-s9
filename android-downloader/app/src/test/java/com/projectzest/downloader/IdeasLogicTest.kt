package com.projectzest.downloader

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRulesLogicTest {
    private val R = AutoRulesLogic

    @Test fun channelBeatsSiteAndFieldsMerge() {
        val rules = listOf(
            R.make(AutoRulesLogic.Kind.SITE, "youtube.com", null, 720, "YT")!!,
            R.make(AutoRulesLogic.Kind.CHANNEL, "قَناة الأخبار", true, null, null)!!,
        )
        val r = R.resolve(rules, "قناة الاخبار".replace("الاخبار", "الأخبار"), "https://www.youtube.com/watch?v=1")
        assertEquals(true, r.audio); assertEquals(720, r.quality); assertEquals("YT", r.folder)
    }

    @Test fun siteMatchesSubdomainButNotLookalike() {
        val rules = listOf(R.make(AutoRulesLogic.Kind.SITE, "https://www.example.com/x", false, 480, null)!!)
        assertEquals(480, R.resolve(rules, null, "https://m.example.com/a").quality)
        assertTrue(R.resolve(rules, null, "https://notexample.com/a").isEmpty)
        assertTrue(R.resolve(rules, null, "https://example.com.evil.io/a").isEmpty)
    }

    @Test fun emptyOrUnsafeRulesRejected() {
        assertNull(R.make(AutoRulesLogic.Kind.SITE, "a.com", null, null, null))
        assertNull(R.make(AutoRulesLogic.Kind.SITE, "  ", true, null, null))
        assertEquals(null, R.make(AutoRulesLogic.Kind.SITE, "a.com", true, 999, null)!!.quality)
        assertTrue(IdeaText.safeFolder("../..\\x")!!.none { it == '/' || it == '\\' })
        assertNull(IdeaText.safeFolder(".."))
        assertEquals("a_b", IdeaText.safeFolder("a/b"))
    }

    @Test fun serializeRoundTripAndUpsert() {
        var rules = listOf<AutoRulesLogic.Rule>()
        rules = R.upsert(rules, R.make(AutoRulesLogic.Kind.CHANNEL, "Foo", true, null, "Mix")!!)
        rules = R.upsert(rules, R.make(AutoRulesLogic.Kind.CHANNEL, "foo", false, 360, null)!!)
        assertEquals(1, rules.size)
        assertEquals(rules, R.parse(R.serialize(rules)))
        assertTrue(R.parse("garbage\nCHANNEL\tx").isEmpty())
    }
}

class FeedLogicTest {
    private val rss = """<?xml version="1.0"?><rss version="2.0"><channel><title>P</title>
        <item><title>Ep2</title><guid>g2</guid><enclosure url="https://x.com/2.mp3" type="audio/mpeg"/></item>
        <item><title>Ep1</title><guid>g1</guid><link>https://x.com/page1</link></item>
        <item><title>Bad</title><guid>g0</guid><enclosure url="file:///etc/passwd"/></item></channel></rss>"""

    @Test fun parsesRssAndDropsNonHttp() {
        val eps = FeedLogic.parse(rss)!!
        assertEquals(listOf("g2", "g1"), eps.map { it.id })
        assertEquals("https://x.com/2.mp3", eps[0].url)
        assertEquals("https://x.com/page1", eps[1].url)
    }

    @Test fun parsesAtom() {
        val atom = """<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>a1</id><title>T</title>
            <link rel="alternate" href="https://y.com/v1"/></entry></feed>"""
        assertEquals("https://y.com/v1", FeedLogic.parse(atom)!![0].url)
    }

    @Test fun rejectsXxeAndGarbage() {
        assertNull(FeedLogic.parse("""<!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><rss><channel/></rss>"""))
        assertNull(FeedLogic.parse("not xml"))
        assertNull(FeedLogic.parse("<html/>"))
    }

    @Test fun freshAndFirstRun() {
        val eps = FeedLogic.parse(rss)!!
        assertEquals(listOf("g2"), FeedLogic.fresh(eps, emptySet()).map { it.id })
        assertEquals(listOf("g2"), FeedLogic.fresh(eps, setOf("g1")).map { it.id })
        assertTrue(FeedLogic.fresh(eps, setOf("g1", "g2")).isEmpty())
        assertEquals(2, FeedLogic.updateSeen(emptySet(), eps).size)
    }
}

class ReadLaterLogicTest {
    private val L = ReadLaterLogic

    @Test fun addDedupesAndRejectsNonHttp() {
        var l = L.add(emptyList(), "https://a.com/x/", 1, ReadLaterLogic.Cond.WIFI)
        l = L.add(l, "https://A.com/x#frag", 2, ReadLaterLogic.Cond.ANY)
        l = L.add(l, "javascript:alert(1)", 3, ReadLaterLogic.Cond.ANY)
        assertEquals(1, l.size)
    }

    @Test fun readyHonoursConditions() {
        var l = L.add(emptyList(), "https://a.com/1", 1, ReadLaterLogic.Cond.ANY)
        l = L.add(l, "https://a.com/2", 1, ReadLaterLogic.Cond.WIFI)
        l = L.add(l, "https://a.com/3", 1, ReadLaterLogic.Cond.WIFI_CHARGING)
        assertEquals(1, L.ready(l, onWifi = false, charging = true).size)
        assertEquals(2, L.ready(l, onWifi = true, charging = false).size)
        assertEquals(3, L.ready(l, onWifi = true, charging = true).size)
    }

    @Test fun serializeRoundTrip() {
        val l = L.add(L.add(emptyList(), "https://a.com/1", 5, ReadLaterLogic.Cond.WIFI), "https://b.com/2", 6, ReadLaterLogic.Cond.ANY)
        assertEquals(l, L.parse(L.serialize(l)))
        assertEquals(1, L.remove(l, "https://a.com/1/").size)
    }
}

class MediaIdeasLogicTest {
    @Test fun splitsArtistAndStripsNoise() {
        assertEquals(TagLogic.Tags("Adele", "Hello"), TagLogic.split("Adele - Hello (Official Video) [HD]", "AdeleVEVO"))
        assertEquals(TagLogic.Tags("Adele", "Hello (Live)"), TagLogic.split("Adele - Hello (Live)", null))
        assertEquals(TagLogic.Tags("Foo", "Some Song"), TagLogic.split("Some Song | Official Audio", "Foo - Topic"))
    }

    @Test fun musicBrainzUrlEscapes() {
        val u = TagLogic.musicBrainzUrl(TagLogic.Tags("A\"B", "C D"))!!
        assertTrue(u.startsWith("https://musicbrainz.org/ws/2/recording/?fmt=json"))
        assertFalse(u.contains("\"")); assertFalse(u.contains(" "))
        assertNull(TagLogic.musicBrainzUrl(TagLogic.Tags("x", " ")))
    }

    @Test fun replayGain() {
        val out = "Summary:\n  Integrated loudness:\n    I:         -14.2 LUFS\n    Threshold: -24.3 LUFS"
        assertEquals(-14.2, ReplayGainLogic.parseIntegrated(out)!!, 0.001)
        assertEquals(-3.8, ReplayGainLogic.gainDb(-14.2), 0.001)
        assertEquals(24.0, ReplayGainLogic.gainDb(-100.0), 0.001)
        assertEquals("-3.80 dB", ReplayGainLogic.gainTag(-3.8))
        assertNull(ReplayGainLogic.parseIntegrated("nothing"))
    }

    @Test fun dupSongsGroupByTitleAndDuration() {
        val s = listOf(
            DupSongLogic.Song("1", "Hello (Official Video)", 215, 5_000_000),
            DupSongLogic.Song("2", "hello", 216, 3_000_000),
            DupSongLogic.Song("3", "Hello", 300, 4_000_000), // نفس العنوان بمدة مختلفة بكتير
            DupSongLogic.Song("4", "World", 100, 1),
        )
        val g = DupSongLogic.groups(s)
        assertEquals(1, g.size)
        assertEquals(setOf("1", "2"), g[0].map { it.id }.toSet())
        assertEquals(listOf("2"), DupSongLogic.removable(g[0]).map { it.id })
    }

    @Test fun compress() {
        assertFalse(CompressLogic.worthCompressing("hevc")); assertFalse(CompressLogic.worthCompressing("av01.0.08M.08"))
        assertTrue(CompressLogic.worthCompressing("avc1.64001F"))
        assertEquals(0, CompressLogic.estimateSaved(1000, "hevc"))
        assertEquals(450, CompressLogic.estimateSaved(1000, "avc1"))
        assertTrue(CompressLogic.accept(100, 90)); assertFalse(CompressLogic.accept(100, 99))
        assertEquals("a b [hevc].mp4", CompressLogic.outputName("a b.mkv"))
        assertTrue(CompressLogic.args("i", "o", 99).containsAll(listOf("-crf", "28", "libx265")))
    }

    @Test fun clips() {
        assertEquals(65.0, ClipExportLogic.parseTime("1:05")!!, 0.001)
        assertEquals(3723.0, ClipExportLogic.parseTime("1:02:03")!!, 0.001)
        assertNull(ClipExportLogic.parseTime("1:xx")); assertNull(ClipExportLogic.parseTime("")); assertNull(ClipExportLogic.parseTime("1:2:3:4"))
        assertNotNull(ClipExportLogic.gifArgs("i", "o.gif", 5.0, 15.0))
        assertNull(ClipExportLogic.gifArgs("i", "o.gif", 5.0, 40.0)) // أطول من 20 ثانية
        assertNull(ClipExportLogic.reelArgs("i", "o", 10.0, 10.0))
        assertNotNull(ClipExportLogic.reelArgs("i", "o.mp4", 0.0, 60.0))
    }

    @Test fun subtitleTranslationPick() {
        assertEquals("ar", SubTranslateLogic.pick("ar", setOf("ar"), emptySet(), "en"))
        assertEquals("ar", SubTranslateLogic.pick("ar", emptySet(), setOf("ar"), "en"))
        assertEquals("ar-en", SubTranslateLogic.pick("ar", emptySet(), setOf("en"), "en-US"))
        assertNull(SubTranslateLogic.pick("ar", emptySet(), setOf("fr"), "en"))
        assertNull(SubTranslateLogic.pick("ar", emptySet(), emptySet(), null))
    }
}

class StorageIdeasLogicTest {
    @Test fun cleanerPicksAndSorts() {
        val items = listOf(
            CleanerLogic.Cand("a", 10L shl 20, 100, false), CleanerLogic.Cand("b", 600L shl 20, 5, true), CleanerLogic.Cand("c", 700L shl 20, 200, true),
        )
        assertEquals(listOf("c", "a"), CleanerLogic.pick(items, CleanerLogic.Mode.OLD, 90).map { it.id })
        assertEquals(listOf("c", "b"), CleanerLogic.pick(items, CleanerLogic.Mode.BIG, 500).map { it.id })
        assertEquals(listOf("c", "b"), CleanerLogic.pick(items, CleanerLogic.Mode.PLAYED).map { it.id })
        assertEquals(1300L shl 20, CleanerLogic.freed(CleanerLogic.pick(items, CleanerLogic.Mode.PLAYED)))
        assertEquals(0, CleanerLogic.ageDays(0, 1000))
        assertEquals(2, CleanerLogic.ageDays(1, 1 + 2 * CleanerLogic.DAY))
    }

    @Test fun usageMonthly() {
        val dec = 1_766_000_000_000L // 2025-12
        val recs = listOf(MonthlyUsageLogic.Rec(dec, 100, true), MonthlyUsageLogic.Rec(dec + 1000, 50, false), MonthlyUsageLogic.Rec(dec - 40 * CleanerLogic.DAY, 7, false), MonthlyUsageLogic.Rec(0, 5, true))
        val m = MonthlyUsageLogic.monthly(recs)
        assertEquals(2, m.size)
        assertEquals(100, m[0].meteredBytes); assertEquals(50, m[0].wifiBytes); assertEquals(150, m[0].total)
        assertEquals(recs.dropLast(1), MonthlyUsageLogic.parse(MonthlyUsageLogic.serialize(recs.dropLast(1))))
        assertEquals(2, MonthlyUsageLogic.prune(recs.dropLast(1), dec + 1000, 10).size)
    }

    @Test fun vault() {
        var h = VaultLogic.toggle(emptySet(), "x"); h = VaultLogic.toggle(h, "y")
        assertEquals(setOf("x", "y"), h)
        assertEquals(setOf("y"), VaultLogic.toggle(h, "x"))
        assertEquals(listOf("z"), VaultLogic.visible(listOf("x", "z"), { it }, h, unlocked = false))
        assertEquals(2, VaultLogic.visible(listOf("x", "z"), { it }, h, unlocked = true).size)
        assertEquals(h, VaultLogic.parse(VaultLogic.serialize(h)))
    }

    @Test fun saf() {
        val sd = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AMusic%2FZest"
        assertTrue(SafLogic.isTreeUri(sd)); assertTrue(SafLogic.isRemovable(sd)); assertEquals("Music/Zest", SafLogic.label(sd))
        val prim = "content://com.android.externalstorage.documents/tree/primary%3AMovies"
        assertFalse(SafLogic.isRemovable(prim)); assertEquals("Movies", SafLogic.label(prim))
        assertFalse(SafLogic.isTreeUri("file:///sdcard")); assertFalse(SafLogic.isTreeUri(null)); assertFalse(SafLogic.isTreeUri("content://x/tree/../y"))
    }
}

class BackupCryptoTest {
    private val fast = 10_000
    private val data = """{"app":{"theme":"dark"}}""".toByteArray()

    @Test fun roundTrip() {
        val blob = BackupCrypto.encrypt(data, "pass".toCharArray(), fast)
        assertTrue(BackupCrypto.isEncrypted(blob))
        assertArrayEquals(data, BackupCrypto.decrypt(blob, "pass".toCharArray()))
    }

    @Test fun wrongPasswordTamperAndPlainAreNull() {
        val blob = BackupCrypto.encrypt(data, "pass".toCharArray(), fast)
        assertNull(BackupCrypto.decrypt(blob, "nope".toCharArray()))
        assertNull(BackupCrypto.decrypt(blob, CharArray(0)))
        val t1 = blob.clone().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertNull(BackupCrypto.decrypt(t1, "pass".toCharArray()))
        val t2 = blob.clone().also { it[10] = (it[10].toInt() xor 1).toByte() } // salt (جزء من الهيدر)
        assertNull(BackupCrypto.decrypt(t2, "pass".toCharArray()))
        assertFalse(BackupCrypto.isEncrypted(data)); assertNull(BackupCrypto.decrypt(data, "pass".toCharArray()))
    }

    @Test fun hostileIterationCountRejected() {
        val blob = BackupCrypto.encrypt(data, "pass".toCharArray(), fast)
        val bad = blob.clone().also { it[3] = 0x7F } // iterations ضخمة
        assertNull(BackupCrypto.decrypt(bad, "pass".toCharArray()))
    }

    @Test fun saltIsRandom() {
        val a = BackupCrypto.encrypt(data, "p".toCharArray(), fast); val b = BackupCrypto.encrypt(data, "p".toCharArray(), fast)
        assertFalse(a.contentEquals(b))
    }
}
