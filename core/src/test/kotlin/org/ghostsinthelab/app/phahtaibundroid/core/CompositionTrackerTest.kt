package org.ghostsinthelab.app.phahtaibundroid.core

import org.ghostsinthelab.app.phahtaibundroid.core.engine.CompositionTracker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionTrackerTest {
    private val tracker = CompositionTracker()

    /** A report with the cursor at [cursor] and the composing region [start]..[end]. */
    private fun left(cursor: Int, start: Int = -1, end: Int = -1) = tracker.onReport(true, cursor, cursor, start, end)
    private fun idle(cursor: Int, start: Int = -1, end: Int = -1) = tracker.onReport(false, cursor, cursor, start, end)

    @Test
    fun typingStaysInTheComposition() {
        tracker.onCompositionStarted()
        assertFalse(left(1, 0, 1))
        assertFalse(left(2, 0, 2))
    }

    @Test
    fun movingTheCursorLeavesTheComposition() {
        tracker.onCompositionStarted()
        assertFalse(left(7, 5, 7))
        assertTrue(left(2, 5, 7))
    }

    @Test
    fun selectingTextLeavesTheComposition() {
        tracker.onCompositionStarted()
        assertFalse(left(2, 0, 2))
        assertTrue(tracker.onReport(true, 0, 2, 0, 2))
    }

    @Test
    fun editorDroppingTheRegionLeavesTheComposition() {
        tracker.onCompositionStarted()
        assertFalse(left(2, 0, 2))
        assertTrue(left(2))
    }

    @Test
    fun lateReportOfTheCommitIsIgnored() {
        tracker.onCompositionStarted()
        assertFalse(left(4, 0, 4))
        tracker.onCompositionStarted() // committed two characters and typed on
        assertFalse(left(2))
        assertFalse(left(3, 2, 3))
        assertTrue(left(0, 2, 3))
    }

    @Test
    fun evenLaterReportsAreIgnored() {
        tracker.onCompositionStarted()
        assertFalse(left(3, 0, 3))
        tracker.onCompositionStarted()
        assertFalse(left(4, 0, 4)) // still the previous word
        assertFalse(left(2)) // its commit
        assertFalse(left(3, 2, 3))
        assertTrue(left(3))
    }

    @Test
    fun retypingAtTheSamePlaceIsNoticed() {
        tracker.onCompositionStarted()
        assertFalse(left(1, 0, 1))
        assertFalse(idle(0)) // emptied with backspace
        tracker.onCompositionStarted()
        assertFalse(left(1, 0, 1))
        assertTrue(left(1))
    }

    @Test
    fun anotherEditorStartsAfresh() {
        tracker.onCompositionStarted()
        assertFalse(left(1, 0, 1))
        tracker.reset()
        tracker.onCompositionStarted()
        assertFalse(left(1, 0, 1))
        assertTrue(left(1))
    }
}
