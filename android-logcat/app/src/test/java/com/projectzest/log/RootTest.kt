package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** الأجزاء الصافية من مميزات الروت (من غير su). */
class RootTest {
    @Test fun dropboxRootListing() {
        val ls = """
            data_app_crash@1700000000000.txt.gz
            system_app_anr@1700000005000.txt.gz
            data_app_native_crash@1700000001000.txt
            data_app_crash@1700000002000.dat.gz
            SYSTEM_BOOT@1700000003000.txt
            event_data@1700000004000.txt
            data_app_crash@1700000006000.lost
        """.trimIndent()
        val p = DropBox.pickFiles(ls)
        assertEquals(listOf("system_app_anr", "data_app_native_crash", "data_app_crash"), p.map { it.second })
        assertEquals(1700000005000L, p.first().third)
    }

    @Test fun quoteEscapes() {
        assertEquals("'a'\\''b'", Root.quote("a'b"))
    }

    @Test fun exitInfoDumpsys() {
        val txt = """
ACTIVITY MANAGER PROCESS EXIT INFO (dumpsys activity exit-info)
  package: com.foo.app
    Historical Process Exit for uid=10123
        ApplicationExitInfo #0:
          timestamp=2026-12-10 10:11:12.345 pid=4321 realUid=10123 packageUid=10123 definingUid=10123 user=0
          process=com.foo.app:remote reason=3 (LOW_MEMORY) subreason=0 (UNKNOWN) status=0
          importance=400 pss=120MB rss=200MB description=lmk state=empty trace=null
        ApplicationExitInfo #1:
          timestamp=2026-12-09 09:00:00.000 pid=1111 realUid=10123 packageUid=10123 definingUid=10123 user=0
          process=com.foo.app reason=10 (USER_REQUESTED) subreason=0 (UNKNOWN) status=0
          importance=100 pss=0 rss=0 description=null state=empty trace=null
  package: com.bar
    Historical Process Exit for uid=10200
        ApplicationExitInfo #0:
          timestamp=2026-12-11 08:00:00.000 pid=2222 realUid=10200 packageUid=10200 definingUid=10200 user=0
          process=com.bar reason=6 (ANR) subreason=0 (UNKNOWN) status=0
          importance=100 pss=0 rss=0 description=user request after error: Input dispatching timed out state=empty trace=null
        """.trimIndent()
        val fs = ExitInfo.parseDumpsys(txt)
        assertEquals(2, fs.size)   // USER_REQUESTED مش مشكلة فبيتشال
        assertEquals("com.bar", fs[0].pkg)   // الأحدث الأول
        assertEquals(SEV_HANG, fs[0].severity)
        assertTrue(fs[0].message.contains("Input dispatching timed out"))
        assertEquals("com.foo.app", fs[1].pkg)
        assertTrue(fs[1].message.contains("pss: 120MB"))
        assertEquals("12-10 10:11:12", fs[1].time)
    }
}
