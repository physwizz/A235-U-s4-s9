package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * RootSession is the long-lived `su` shell. Here it is started as plain `sh`, which speaks the same protocol,
 * so the answer framing (output, error text, exit code) is covered on a normal JVM.
 */
class ShellSessionTest {
    private fun <T> withSession(block: (RootSession) -> T): T {
        assumeTrue(File("/bin/sh").exists())
        val s = RootSession.start(listOf("sh"))
        try {
            return block(s)
        } finally {
            s.kill()
        }
    }

    @Test fun output_and_exit_code() = withSession { s ->
        val r = s.exec("echo hi; exit 3")
        assertEquals(3, r.code)
        assertEquals("hi\n", r.out)
        assertEquals("", r.err)
    }

    @Test fun output_without_a_trailing_newline_is_kept_exactly() = withSession { s ->
        assertEquals("abc", s.exec("printf abc").out)
    }

    @Test fun empty_output() = withSession { s ->
        val r = s.exec("true")
        assertEquals(0, r.code)
        assertEquals("", r.out)
        assertEquals("", r.err)
    }

    @Test fun error_text_is_kept_apart_from_the_output() = withSession { s ->
        val r = s.exec("echo out; echo err >&2; exit 1")
        assertEquals(1, r.code)
        assertEquals("out\n", r.out)
        assertEquals("err\n", r.err)
    }

    @Test fun one_session_answers_many_commands_in_a_row() = withSession { s ->
        for (i in 1..50) assertEquals("n$i\n", s.exec("echo n$i").out)
    }

    @Test fun a_command_that_reads_stdin_does_not_eat_the_next_command() = withSession { s ->
        assertEquals("after\n", s.exec("cat; echo after").out)
        assertEquals("next\n", s.exec("echo next").out)
    }

    @Test fun exit_inside_a_command_does_not_end_the_session() = withSession { s ->
        assertEquals(7, s.exec("cd /; exit 7").code)
        assertEquals("alive\n", s.exec("echo alive").out)
    }

    @Test fun a_syntax_error_fails_that_command_only() = withSession { s ->
        assertTrue(s.exec("if then fi (").code != 0)
        assertEquals("ok\n", s.exec("echo ok").out)
    }

    @Test fun big_output_arrives_complete() = withSession { s ->
        val r = s.exec("i=0; while [ \$i -lt 20000 ]; do echo line\$i; i=\$((i+1)); done")
        assertEquals(0, r.code)
        assertEquals(20000, r.out.lineSequence().count { it.isNotEmpty() })
        assertTrue(r.out.endsWith("line19999\n"))
    }

    @Test fun text_that_looks_like_a_marker_is_just_text() = withSession { s ->
        assertEquals("__ZILE_END_x__0\n", s.exec("echo __ZILE_END_x__0").out)
    }

    @Test fun odd_names_survive_the_session_round_trip() = withSession { s ->
        for (n in listOf("two words", "it's", "a\"b", "\$HOME", "`id`", "a;b", "line1\nline2", "عربي ملف.txt")) {
            assertEquals("<$n>", n, s.exec("printf %s ${Shell.q(n)}").out)
        }
    }

    @Test fun a_killed_session_gives_an_error_instead_of_hanging() = withSession { s ->
        s.kill()
        val r = s.exec("echo x")
        assertEquals(-1, r.code)
        assertTrue(s.dead)
    }

    @Test fun runAll_keeps_the_order_of_the_jobs() {
        assumeTrue(File("/bin/sh").exists())
        val r = Shell.runAll("sleep 0.2; echo a" to false, "echo b" to false, "echo c" to false)
        assertEquals(listOf("a\n", "b\n", "c\n"), r.map { it.out })
    }

    @Test fun both_returns_both_results() {
        val (a, b) = Shell.both({ 1 + 1 }, { "x" })
        assertEquals(2, a)
        assertEquals("x", b)
    }

    @Test(expected = IllegalStateException::class)
    fun both_passes_on_an_error_from_the_background_part() {
        Shell.both<Int, Int>({ throw IllegalStateException("boom") }, { 1 })
    }

    @Test fun streaming_hands_over_complete_lines_while_the_command_runs() = withSession { s ->
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        val r = s.execStream("echo a; echo b; sleep 0.4; echo c", onLines = { seen.add(it) })
        assertEquals(0, r.code)
        assertEquals("a\nb\nc\n", r.out) // the full answer is unchanged
        assertTrue(seen.isNotEmpty())
        assertTrue(seen.all { it.endsWith("\n") }) // only whole lines are handed over
        assertTrue(seen.joinToString("").startsWith("a\nb\n"))
        assertEquals("next\n", s.exec("echo next").out) // the session is still usable
    }

    @Test fun a_command_over_its_time_limit_is_stopped_and_reported() = withSession { s ->
        val t0 = System.nanoTime()
        val r = s.exec("sleep 5", 300)
        assertEquals(Shell.TIMED_OUT, r.code)
        assertTrue(r.err.contains("timed out"))
        assertTrue((System.nanoTime() - t0) < 3_000_000_000L)
        assertTrue(s.dead) // the stuck shell is gone; the pool starts a new one for the next command
    }

    @Test fun a_fast_command_is_not_affected_by_a_time_limit() = withSession { s ->
        val r = s.exec("echo ok", 5_000)
        assertEquals(0, r.code)
        assertEquals("ok\n", r.out)
    }
}
