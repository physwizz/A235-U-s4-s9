package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class StyledTextTest {
    @Test fun styledLettersBecomePlain() {
        assertEquals("naomi", plainStyled("𝒏𝒂𝒐𝒎𝒊"))
        assertEquals("ABC 12", plainStyled("ＡＢＣ １２"))
    }

    @Test fun otherTextIsUntouched() {
        val s = "أغنية x² ™ ① ♫"
        assertEquals(s, plainStyled(s))
    }
}
