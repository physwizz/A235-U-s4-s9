package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocLinksTest {
    private fun f(kind: String, title: String = "", sev: Int = SEV_CRASH, msg: String = "") =
        Finding(kind, title, msg, "", "", null, "", severity = sev)

    @Test fun anrGetsAnrDoc() = assertEquals(DocLinks.ANR, DocLinks.url(f("ANR", "Input dispatching timed out", SEV_HANG)))

    @Test fun oomGetsMemoryDoc() =
        assertEquals(DocLinks.MEMORY, DocLinks.url(f("Crash", "java.lang.OutOfMemoryError")))

    @Test fun plainCrashGetsCrashDoc() =
        assertEquals(DocLinks.CRASH, DocLinks.url(f("Crash", "java.lang.NullPointerException")))

    @Test fun nonCrashWithoutKeywordsHasNoDoc() =
        assertNull(DocLinks.url(f("Kernel", "thermal throttling", SEV_SYSTEM)))
}
