package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertEquals as eq
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hash-chained audit log. Plain JVM (SHA-256 stands in for the Keystore HMAC). */
class AuditChainTest {
    private val mac = AuditChain.sha256

    private fun build(vararg raw: String): List<String> {
        var prev = AuditChain.GENESIS
        return raw.map { l -> AuditChain.seal(mac, prev, l).also { prev = AuditChain.split(it)!!.second } }
    }

    @Test fun intact_chain_verifies_and_end_matches_head() {
        val log = build("a", "b", "c")
        assertEquals(AuditChain.Verdict.Ok(3, 0), AuditChain.verify(log, AuditChain.lastTag(log), mac))
    }

    @Test fun edited_line_is_found() {
        val log = build("a", "b", "c").toMutableList()
        log[1] = log[1].replaceFirst("b", "B")
        assertEquals(AuditChain.Verdict.Broken(2), AuditChain.verify(log, null, mac))
    }

    @Test fun deleted_middle_line_is_found_at_the_line_after_it() {
        val log = build("a", "b", "c")
        assertEquals(AuditChain.Verdict.Broken(2), AuditChain.verify(listOf(log[0], log[2]), null, mac))
    }

    @Test fun inserted_untagged_line_is_found() {
        val log = build("a", "b")
        assertEquals(AuditChain.Verdict.Broken(2), AuditChain.verify(listOf(log[0], "forged line", log[1]), null, mac))
    }

    @Test fun cut_off_end_needs_the_head() {
        val log = build("a", "b", "c")
        val head = AuditChain.lastTag(log)
        val cut = log.take(2)
        assertEquals(AuditChain.Verdict.TailCut, AuditChain.verify(cut, head, mac))
        // without a head the shorter log is a valid chain
        assertEquals(AuditChain.Verdict.Ok(2, 0), AuditChain.verify(cut, null, mac))
    }

    @Test fun lines_from_before_the_chain_are_legacy() {
        val tagged = build("new")
        val log = listOf("old 1", "old 2") + tagged
        assertEquals(AuditChain.Verdict.Ok(1, 2), AuditChain.verify(log, null, mac))
    }

    @Test fun empty_log() {
        assertEquals(AuditChain.Verdict.Empty, AuditChain.verify(emptyList(), null, mac))
    }

    @Test fun trimmed_log_keeps_verifying_through_the_anchor() {
        val log = build(*(1..10).map { "line $it" }.toTypedArray())
        val trimmed = AuditChain.trim(log, 4)
        assertTrue(AuditChain.isAnchor(trimmed.first()))
        assertEquals(5, trimmed.size)
        assertEquals(AuditChain.Verdict.Ok(4, 0), AuditChain.verify(trimmed, AuditChain.lastTag(log), mac))
        // a second trim of an already trimmed log still works and does not stack anchors
        val again = AuditChain.trim(trimmed, 2)
        assertEquals(1, again.count { AuditChain.isAnchor(it) })
        assertEquals(AuditChain.Verdict.Ok(2, 0), AuditChain.verify(again, null, mac))
    }

    @Test fun trim_does_nothing_for_a_short_log() {
        val log = build("a", "b")
        assertEquals(log, AuditChain.trim(log, 5))
    }

    @Test fun display_hides_tags_and_anchors() {
        val log = build("2026-01-01 | USER | copy | x | OK")
        assertEquals("2026-01-01 | USER | copy | x | OK", AuditChain.display(log[0]))
        assertNull(AuditChain.display(AuditChain.anchorLine("0123456789abcdef")))
        assertEquals("plain old line", AuditChain.display("plain old line"))
    }

    @Test fun a_detail_that_looks_like_a_tag_does_not_confuse_split() {
        val l = "x | y ~0123456789abcdef"   // an untagged line that happens to end like a tag
        val sealed = AuditChain.seal(mac, AuditChain.GENESIS, l)
        assertEquals(l, AuditChain.split(sealed)!!.first)
        assertEquals(AuditChain.Verdict.Ok(1, 0), AuditChain.verify(listOf(sealed), null, mac))
    }

    @Test fun last_tag_of_nothing_is_genesis() {
        eq(AuditChain.GENESIS, AuditChain.lastTag(emptyList()))
        eq(AuditChain.GENESIS, AuditChain.lastTag(listOf("legacy only")))
    }
}
