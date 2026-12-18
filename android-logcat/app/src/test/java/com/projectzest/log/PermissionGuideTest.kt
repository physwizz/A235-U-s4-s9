package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** حالة دليل READ_LOGS ورسايله. */
class PermissionGuideTest {
    @Test fun stateFollowsPermissionRootAndCheck() {
        assertEquals(PermissionGuide.State.GRANTED, PermissionGuide.state(granted = true, root = false, checked = false))
        assertEquals(PermissionGuide.State.GRANTED, PermissionGuide.state(granted = true, root = true, checked = true))
        assertEquals(PermissionGuide.State.ROOT, PermissionGuide.state(granted = false, root = true, checked = false))
        assertEquals(PermissionGuide.State.WAITING, PermissionGuide.state(granted = false, root = false, checked = false))
        assertEquals(PermissionGuide.State.NOT_YET, PermissionGuide.state(granted = false, root = false, checked = true))
    }

    @Test fun commandHasPackageAndPermission() {
        assertEquals("adb shell pm grant com.projectzest.log android.permission.READ_LOGS", PermissionGuide.command("com.projectzest.log"))
    }

    @Test fun everyStateHasAMessage() {
        for (s in PermissionGuide.State.values()) assertTrue(PermissionGuide.message(s).length > 10)
    }
}
