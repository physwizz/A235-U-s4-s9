package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Test

class ZileStyleLookupTest {
    @Test fun everyKeyFindsTheFirstDesignWithThatKey() {
        for (e in ZileStyle.entries) {
            assertEquals(ZileStyle.entries.first { it.key == e.key }, ZileStyle.of(e.key))
        }
    }

    @Test fun unknownOrEmptyKeyFallsBackToPaper() {
        assertEquals(ZileStyle.PAPER, ZileStyle.of(""))
        assertEquals(ZileStyle.PAPER, ZileStyle.of("no-such-design"))
    }
}
