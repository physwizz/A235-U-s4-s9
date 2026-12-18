package com.projectzest.downloader

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class BackupLogicTest {
    private val prefs: Map<String, Any?> = mapOf(
        "wifi" to true, "parallel" to 3, "updatedAt" to 123456789012L, "ratio" to 1.5f,
        "rootFolder" to "My Music", "pinHash" to "secret", "pinSalt" to "salt", "lockEnabled" to true,
        "biometric" to true, "lockFails" to 2, "lockUntil" to 5L, "clip" to "https://x", "weird" to setOf("a"),
    )

    @Test fun roundTripKeepsTypes() {
        val items = JSONArray().put(JSONObject().put("id", "a1").put("url", "https://youtu.be/a1"))
        val subs = JSONArray().put(JSONObject().put("id", "s1").put("url", "https://www.youtube.com/@s1"))
        // مفاتيح حقيقية من قايمة السماح (مفيش إعداد Float في التطبيق، فمش بنختبره هنا)
        val text = BackupLogic.encode(mapOf("wifi" to true, "parallel" to 3, "usageWifi" to 9_000_000_000L, "rootFolder" to "x"), items, subs, 1L)
        val d = BackupLogic.decode(text)!!
        assertEquals(true, d.prefs["wifi"])
        assertEquals(3, d.prefs["parallel"])
        assertEquals(9_000_000_000L, d.prefs["usageWifi"])
        assertEquals("x", d.prefs["rootFolder"])
        assertEquals(1, d.items.length())
        assertEquals("s1", d.subs.getJSONObject(0).getString("id"))
    }

    @Test fun lockSecretsAndTimersNeverLeaveTheDevice() {
        val text = BackupLogic.encode(prefs, JSONArray(), JSONArray(), 1L)
        for (k in BackupLogic.SKIP) assertFalse("$k leaked", text.contains("\"$k\""))
        assertFalse(text.contains("secret"))
        assertTrue(text.contains("\"wifi\""))
        assertFalse(text.contains("weird"))
    }

    @Test fun decodeIgnoresSkippedKeysEvenIfFileHasThem() {
        val tampered = JSONObject()
            .put("app", "zest-downloader").put("version", 1)
            .put("prefs", JSONObject().put("pinHash", JSONObject().put("t", "s").put("v", "x")).put("wifi", JSONObject().put("t", "b").put("v", true)))
            .toString()
        val d = BackupLogic.decode(tampered)!!
        assertNull(d.prefs["pinHash"])
        assertEquals(true, d.prefs["wifi"])
    }

    @Test fun rejectsForeignOrBrokenFiles() {
        assertNull(BackupLogic.decode(null))
        assertNull(BackupLogic.decode(""))
        assertNull(BackupLogic.decode("not json"))
        assertNull(BackupLogic.decode("""{"app":"other","version":1}"""))
        assertNull(BackupLogic.decode("""{"app":"zest-downloader","version":99}"""))
        assertNotNull(BackupLogic.decode("""{"app":"zest-downloader","version":1}"""))
    }

    @Test fun missingSectionsDefaultToEmpty() {
        val d = BackupLogic.decode("""{"app":"zest-downloader","version":1}""")!!
        assertTrue(d.prefs.isEmpty())
        assertEquals(0, d.items.length())
        assertEquals(0, d.subs.length())
    }

    @Test fun proxyCredentialsNeverLeaveTheDevice() {
        val text = BackupLogic.encode(mapOf("proxy" to "socks5://user:hunter2@10.0.0.1:1080", "wifi" to true), JSONArray(), JSONArray(), 1L)
        assertFalse(text.contains("hunter2"))
        assertFalse(text.contains("\"proxy\""))
        val tampered = JSONObject().put("app", "zest-downloader").put("version", 1)
            .put("prefs", JSONObject().put("proxy", JSONObject().put("t", "s").put("v", "socks5://evil:1")))
            .toString()
        assertNull(BackupLogic.decode(tampered)!!.prefs["proxy"])
    }

    @Test fun restoreDropsNonHttpItemsAndLocalPaths() {
        fun item(id: String, url: String) = JSONObject().put("id", id).put("url", url).put("title", "t")
        val items = JSONArray()
            .put(item("ok", "https://youtu.be/abc"))
            .put(item("file", "file:///data/data/com.projectzest.downloader/files/cookies.txt"))
            .put(item("js", "javascript:alert(1)"))
            .put(item("content", "content://x/y"))
            .put(item("upper", "HTTP://example.com/a").put("savedUri", "content://com.other.app/secret").put("cover", "/sdcard/x.jpg"))
            .put(item("media", "https://example.com/b").put("savedUri", "content://media/external/audio/media/5"))
        val text = BackupLogic.encode(emptyMap<String, Any>(), items, JSONArray(), 1L)
        val d = BackupLogic.decode(text)!!
        val ids = (0 until d.items.length()).map { d.items.getJSONObject(it).getString("id") }
        assertEquals(listOf("ok", "upper", "media"), ids)
        val upper = d.items.getJSONObject(1)
        assertTrue(upper.isNull("savedUri"))
        assertTrue(upper.isNull("cover"))
        assertEquals("content://media/external/audio/media/5", d.items.getJSONObject(2).getString("savedUri"))
    }

    @Test fun restoreDropsNonHttpSubscriptions() {
        val subs = JSONArray()
            .put(JSONObject().put("id", "a").put("url", "https://www.youtube.com/@x"))
            .put(JSONObject().put("id", "b").put("url", "file:///etc/hosts"))
        val d = BackupLogic.decode(BackupLogic.encode(emptyMap<String, Any>(), JSONArray(), subs, 1L))!!
        assertEquals(1, d.subs.length())
        assertEquals("a", d.subs.getJSONObject(0).getString("id"))
    }

    // ---------- قايمة السماح ----------

    @Test fun allowAndSkipNeverOverlap() {
        assertTrue((BackupLogic.ALLOW intersect BackupLogic.SKIP).isEmpty())
    }

    @Test fun unknownKeysAreNeverExported() {
        val text = BackupLogic.encode(mapOf("wifi" to true, "someFutureToken" to "abc123"), JSONArray(), JSONArray(), 1L)
        assertTrue(text.contains("\"wifi\""))
        assertFalse(text.contains("someFutureToken"))
        assertFalse(text.contains("abc123"))
    }

    @Test fun restoreIgnoresUnknownKeysEvenIfTheFileHasThem() {
        val tampered = JSONObject().put("app", "zest-downloader").put("version", 1)
            .put("prefs", JSONObject()
                .put("evilFlag", JSONObject().put("t", "b").put("v", true))
                .put("wifi", JSONObject().put("t", "b").put("v", true)))
            .toString()
        val d = BackupLogic.decode(tampered)!!
        assertNull(d.prefs["evilFlag"])
        assertEquals(true, d.prefs["wifi"])
    }

    @Test fun siteDefaultsRoundTripButMalformedOnesAreDropped() {
        val ok = "My|VIDEO|720|0|mp3"
        val text = BackupLogic.encode(
            mapOf("site:youtube.com" to ok, "site:bad.com" to "only|two", "site:" to ok, "siteevil" to ok),
            JSONArray(), JSONArray(), 1L,
        )
        val d = BackupLogic.decode(text)!!
        assertEquals(ok, d.prefs["site:youtube.com"])
        assertNull(d.prefs["site:bad.com"])
        assertNull(d.prefs["site:"])
        assertNull(d.prefs["siteevil"])
        // نفس الفحص على الاستعادة لو الملف اتعدّل يدويًا
        val tampered = JSONObject().put("app", "zest-downloader").put("version", 1)
            .put("prefs", JSONObject().put("site:x.com", JSONObject().put("t", "s").put("v", "a|b|c")))
            .toString()
        assertNull(BackupLogic.decode(tampered)!!.prefs["site:x.com"])
    }

    @Test fun homePageMustBeHttpOrBlank() {
        fun home(v: String) = JSONObject().put("app", "zest-downloader").put("version", 1)
            .put("prefs", JSONObject().put("homePage", JSONObject().put("t", "s").put("v", v))).toString()
        assertEquals("https://example.com", BackupLogic.decode(home("https://example.com"))!!.prefs["homePage"])
        assertEquals("", BackupLogic.decode(home(""))!!.prefs["homePage"])
        assertNull(BackupLogic.decode(home("javascript:alert(1)"))!!.prefs["homePage"])
        assertNull(BackupLogic.decode(home("file:///data/data/com.projectzest.downloader/files/cookies.txt"))!!.prefs["homePage"])
    }

    @Test fun oversizedStringsAreDropped() {
        val big = "x".repeat(200_001)
        val tampered = JSONObject().put("app", "zest-downloader").put("version", 1)
            .put("prefs", JSONObject().put("recent", JSONObject().put("t", "s").put("v", big))).toString()
        assertNull(BackupLogic.decode(tampered)!!.prefs["recent"])
    }

    // ---------- حراسة: القايمة تفضل متزامنة مع الكود (بتتخطّى لو الاختبار اتشغّل من مكان تاني) ----------

    private fun mainSources(): String? {
        val dir = File("src/main/java/com/projectzest/downloader")
        if (!dir.isDirectory) return null
        return dir.listFiles { f -> f.extension == "kt" }!!.joinToString("\n") { it.readText() }
    }

    @Test fun everyAllowedKeyIsReallyUsedInTheCode() {
        val src = mainSources(); assumeTrue(src != null)
        val missing = BackupLogic.ALLOW.filter { !src!!.contains("\"$it\"") }
        assertTrue("مفاتيح في ALLOW مش موجودة في الكود (غلط إملائي؟): $missing", missing.isEmpty())
    }

    @Test fun everyPrefsReadInTheCodeIsClassified() {
        val src = mainSources(); assumeTrue(src != null)
        val re = Regex("""\bprefs\.get(?:String|Int|Boolean|Long|Float)\("([A-Za-z0-9_]+)"""")
        val used = re.findAll(src!!).map { it.groupValues[1] }.toSet()
        val unclassified = used.filter { it !in BackupLogic.ALLOW && it !in BackupLogic.SKIP }
        assertTrue("إعداد جديد لازم يتضاف لـ BackupLogic.ALLOW (أو SKIP لو حسّاس/خاص بالجهاز): $unclassified", unclassified.isEmpty())
    }
}
