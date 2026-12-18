package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavTest {
    private val multistatus = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:">
 <d:response><d:href>/dav/files/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
 <d:response><d:href>/dav/files/Photos/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
 <d:response><d:href>/dav/files/my%20notes.txt</d:href><d:propstat><d:prop>
   <d:resourcetype/><d:getcontentlength>1234</d:getcontentlength><d:getlastmodified>Wed, 09 Dec 2026 10:00:00 GMT</d:getlastmodified>
 </d:prop></d:propstat></d:response>
 <d:response><d:href>https://host.example/dav/files/a.bin</d:href><d:propstat><d:prop><d:getcontentlength>7</d:getcontentlength></d:prop></d:propstat></d:response>
</d:multistatus>"""

    @Test fun lists_children_folders_first_and_skips_the_folder_itself() {
        val e = DavParse.parse(multistatus, "/dav/files/")
        assertEquals(listOf("Photos", "a.bin", "my notes.txt"), e.map { it.name })
        assertEquals(true, e[0].isDir)
        assertEquals(7L, e[1].size)
        assertEquals(1234L, e[2].size)
        assertEquals(1796810400000L, e[2].modified)
    }

    @Test fun doctype_is_refused() {
        val evil = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY a SYSTEM \"file:///etc/passwd\">]><d:multistatus xmlns:d=\"DAV:\"/>"
        assertTrue(DavParse.parse(evil, "/").isEmpty())
    }

    @Test fun garbage_gives_an_empty_list() {
        assertTrue(DavParse.parse("not xml", "/").isEmpty())
    }

    @Test fun paths_with_dotdot_are_neutralised_and_escapes_decoded() {
        assertEquals("/", DavParse.decodePath("/a/../etc"))
        assertEquals("/a b/c+d", DavParse.decodePath("/a%20b/c+d"))
        assertEquals("/x/y", DavParse.decodePath("https://h.example/x/y"))
    }
}
