package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Shell.q is what keeps odd file names (spaces, quotes, $, ;) from breaking or hijacking a command. */
class ShellQuoteTest {

    @Test fun plain_text_is_wrapped_in_single_quotes() {
        assertEquals("'abc'", Shell.q("abc"))
    }

    @Test fun spaces_stay_inside_the_quotes() {
        assertEquals("'my file.txt'", Shell.q("my file.txt"))
    }

    @Test fun empty_string_becomes_empty_quotes() {
        assertEquals("''", Shell.q(""))
    }

    @Test fun single_quote_is_closed_escaped_and_reopened() {
        assertEquals("'it'\\''s'", Shell.q("it's"))
    }

    @Test fun lone_single_quote() {
        assertEquals("''\\'''", Shell.q("'"))
    }

    @Test fun double_quotes_and_dollar_are_left_alone_inside_single_quotes() {
        assertEquals("'a\"b\$HOME'", Shell.q("a\"b\$HOME"))
    }

    @Test fun every_odd_name_survives_a_real_shell_round_trip() {
        assumeTrue(File("/bin/sh").exists())
        val names = listOf(
            "plain", "two words", "it's", "a\"b", "\$HOME", "`id`", "\$(id)", "a;b", "a&&b", "*", "?", "-n",
            "back\\slash", "tab\there", "line1\nline2", "''", "'a'b'c'", "عربي ملف.txt",
        )
        for (n in names) {
            val r = Shell.run("printf %s ${Shell.q(n)}", false)
            assertEquals("exit code for <$n>", 0, r.code)
            assertEquals("round trip of <$n>", n, r.out)
        }
    }
}
