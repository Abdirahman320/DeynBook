package com.deynbook.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoWindowTest {

    @Test
    fun `a fresh mistake can be deleted outright`() {
        assertTrue(UndoWindow.canDelete(createdAt = 0, now = 0))
        assertTrue(UndoWindow.canDelete(createdAt = 0, now = 59_999))
    }

    @Test
    fun `after a minute the line is permanent and can only be voided`() {
        assertFalse(UndoWindow.canDelete(createdAt = 0, now = UndoWindow.MILLIS))
        assertFalse(UndoWindow.canDelete(createdAt = 0, now = 60_001))
    }

    @Test
    fun `a clock that has gone backwards does not reopen the window`() {
        assertFalse(UndoWindow.canDelete(createdAt = 10_000, now = 9_000))
    }
}
