package com.miscalebridge.app.ble

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVisibilityTest {

    private val app = AppVisibility().apply { started() }

    @Test fun leavingHidesTheApp() {
        app.stopped(recreating = false)
        assertEquals(false, app.visible.value)
    }

    @Test fun aRotationKeepsItVisible() {
        app.stopped(recreating = true)
        assertEquals(true, app.visible.value)
        app.started()
        assertEquals(true, app.visible.value)
        app.stopped(recreating = false)
        assertEquals(false, app.visible.value)
    }

    @Test fun oneActivityOverAnotherKeepsItVisible() {
        app.started()
        app.stopped(recreating = false)
        assertEquals(true, app.visible.value)
    }
}
