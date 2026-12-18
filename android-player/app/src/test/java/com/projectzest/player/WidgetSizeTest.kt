package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizeTest {
    @Test fun picksLayoutByAvailableSpace() {
        assertEquals(WidgetSize.SMALL, widgetSizeFor(150, 200))
        assertEquals(WidgetSize.SLIM, widgetSizeFor(300, 60))
        assertEquals(WidgetSize.MEDIUM, widgetSizeFor(300, 180))
        assertEquals(WidgetSize.LARGE, widgetSizeFor(320, 320))
        assertEquals(WidgetSize.SLIM, widgetSizeFor(100, 30))
    }
}
