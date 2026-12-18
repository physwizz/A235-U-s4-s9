package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V20FeaturesLogicTest {
    @Test fun audioLanguage() {
        assertEquals("bestaudio/best", AudioLangLogic.prefer("bestaudio/best", ""))
        assertEquals("bestaudio[language^=ar]/bestaudio/best", AudioLangLogic.prefer("bestaudio/best", "ar"))
        assertEquals("bv*+ba[language^=en]/bv*+ba/b", AudioLangLogic.prefer("bv*+ba/b", "en"))
    }

    @Test fun speed() {
        assertEquals(2048f, SpeedGraphLogic.bytes("2KiB/s")!!, 0.1f)
        assertEquals(500f, SpeedGraphLogic.bytes("500B/s")!!, 0.1f)
        assertEquals(null, SpeedGraphLogic.bytes("fast"))
    }

    @Test fun importChannels() {
        val id = "UC" + "a".repeat(22)
        val csv = SubImportLogic.parse("Channel Id,Channel Url,Channel Title\n$id,http://www.youtube.com/channel/$id,My, Channel")
        assertEquals(listOf("My, Channel"), csv.map { it.title })
        val opml = SubImportLogic.parse("<outline text=\"a\" title=\"A &amp; B\" xmlUrl=\"https://www.youtube.com/feeds/videos.xml?channel_id=$id\"/>")
        assertEquals("A & B", opml.single().title)
        assertTrue(SubImportLogic.parse("nothing").isEmpty())
        assertEquals("ar", SrtLogic.lang("out.ar.srt"))
    }
}
