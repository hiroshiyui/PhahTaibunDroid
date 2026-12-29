package org.ghostsinthelab.app.phahtaibundroid.core.engine

/**
 * Decides from the editor's selection reports whether the cursor has left the text being composed.
 *
 * Reports arrive in order but late, in slow apps after the user has typed on: one about the word
 * just committed must not end the composition begun since. So until the editor has reported the
 * composing region of the current composition, reports without a region, or about the previous
 * region, are taken for old ones.
 */
class CompositionTracker {
    /** Start of the composing region last reported, or [NONE]. */
    private var regionStart = NONE

    /** The [regionStart] of the previous composition, while its end has not been reported. */
    private var previousStart = NONE

    /** The editor has reported the current composition's region. */
    private var regionSeen = false

    /** A new editor: nothing has been reported yet. */
    fun reset() {
        regionStart = NONE
        onCompositionStarted()
    }

    fun onCompositionStarted() {
        previousStart = regionStart
        regionSeen = false
    }

    /**
     * Takes a report of the selection and composing region (negative if there is none), and
     * returns whether the cursor has left the current composition, if [composing].
     */
    fun onReport(composing: Boolean, selectionStart: Int, selectionEnd: Int, regionStart: Int, regionEnd: Int): Boolean {
        if (regionStart < 0 || regionEnd < 0) {
            this.regionStart = NONE
            previousStart = NONE
            return composing && regionSeen
        }
        this.regionStart = regionStart
        if (!composing) return false
        if (regionStart != previousStart) regionSeen = true
        return selectionStart != regionEnd || selectionEnd != regionEnd
    }

    private companion object {
        const val NONE = -1
    }
}
