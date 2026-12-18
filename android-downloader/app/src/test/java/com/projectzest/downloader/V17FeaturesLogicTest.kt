package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Test

class V17FeaturesLogicTest {
    private fun item(id: String, at: Long, fav: Boolean = false, sub: String? = "s") = DownloadItem(
        id = id, url = "u$id", title = id, thumbnail = null, uploader = null, durationSec = 0,
        kind = Kind.AUDIO, quality = "mp3", status = Status.DONE, createdAt = at, favorite = fav, subId = sub,
    )

    @Test fun rename() {
        assertEquals("new.mp3", RenameLogic.newName("old.mp3", "new"))
        assertEquals("new.mp3", RenameLogic.newName("old.mp3", "new.MP3"))
        assertEquals("a_b.mp4", RenameLogic.newName("old.mp4", "a/b"))
        assertEquals(null, RenameLogic.newName("old.mp3", "  "))
    }

    @Test fun webList() {
        var l = WebListLogic.add(emptyList(), "u1", "a", 2)
        l = WebListLogic.add(l, "u2", "b\tc", 2)
        l = WebListLogic.add(l, "u3", "d", 2)
        assertEquals(listOf("u3", "u2"), l.map { it.url })
        assertEquals("b c", WebListLogic.decode(WebListLogic.encode(l))[1].title)
        assertEquals(emptyList<WebEntry>(), WebListLogic.decode(""))
    }

    @Test fun keepLastSparesFavoritesAndOthers() {
        val items = listOf(item("1", 1), item("2", 2, fav = true), item("3", 3), item("4", 4), item("5", 0, sub = null))
        assertEquals(listOf("1"), KeepLastLogic.toRemove(items, "s", 2).map { it.id })
        assertEquals(emptyList<String>(), KeepLastLogic.toRemove(items, "s", 0).map { it.id })
    }
}
