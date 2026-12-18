package com.projectzest.site

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private fun rom(name: String = "ProjectZest A235F beta", info: String = "SM-A235F", size: Long = 1_500_000_000L, file: String = "pz.zip", url: String = "https://x.dev/dl/1") =
        Rom(id = "1", name = name, info = info, changelog = "", date = 0L, dl = 0, sha256 = "", size = size, file = file, url = url)

    @Test fun normDevice_reads_a_samsung_model() {
        assertEquals("A235F", normDevice("sm-a235f"))
        assertEquals("A235F", normDevice(" SM-A235F "))
    }

    @Test fun normDevice_rejects_anything_else() {
        assertEquals("", normDevice("Pixel 7"))
        assertEquals("", normDevice(""))
    }

    @Test fun rom_finds_its_models_and_flags_beta() {
        val r = rom()
        assertEquals(listOf("A235F"), r.models)
        assertTrue(r.isBeta)
        assertTrue(r.fits("A235F"))
        assertTrue(r.fits(""))
        assertFalse(r.fits("A546B"))
    }

    @Test fun rom_without_a_model_fits_every_phone() {
        assertTrue(rom(name = "ProjectZest", info = "").fits("A546B"))
    }

    @Test fun rom_size_text() {
        assertEquals("1.50 GB", rom(size = 1_500_000_000L).sizeText)
        assertEquals("800 MB", rom(size = 800_000_000L).sizeText)
        assertEquals("", rom(size = 0L).sizeText)
    }

    @Test fun download_url_adds_the_app_marker_only_on_counted_links() {
        assertEquals("https://x.dev/dl/1?ref=app", rom().downloadUrl)
        assertEquals("https://x.dev/file.zip", rom(url = "https://x.dev/file.zip").downloadUrl)
    }

    @Test fun parseRoms_keeps_https_links_only() {
        val json = """[{"id":"1","name":"A","url":"https://x.dev/dl/1"},{"id":"2","name":"B","url":"http://x.dev/dl/2"},{"id":"3","name":"C"}]"""
        val list = Api.parseRoms(json)
        assertEquals(1, list.size)
        assertEquals("A", list[0].name)
    }

    @Test fun sha256_of_abc_matches_the_known_value() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".byteInputStream()))
    }

    @Test fun file_name_is_made_safe() {
        assertEquals("ProjectZest-A235F.zip", romFileName(rom(file = "ProjectZest-A235F.zip")))
        assertEquals("a_b_c.zip", romFileName(rom(file = "a b/c.zip".replace("/", " "))))
        assertEquals("pz.zip", romFileName(rom(file = "", url = "https://x.dev/files/pz.zip?x=1")))
    }
}
