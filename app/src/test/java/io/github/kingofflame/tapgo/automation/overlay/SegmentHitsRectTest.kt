package io.github.kingofflame.tapgo.automation.overlay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentHitsRectTest {
    @Test
    fun tapInsideMarkerHits() {
        assertTrue(segmentHitsRect(100f, 100f, 100f, 100f, 72f, 72f, 128f, 128f))
    }

    @Test
    fun tapFarAwayMisses() {
        assertFalse(segmentHitsRect(400f, 400f, 400f, 400f, 72f, 72f, 128f, 128f))
    }

    @Test
    fun scrollPassingThroughPanelHits() {
        // Vertical scroll from y=1600 to y=400 crosses a panel at y 700..900.
        assertTrue(segmentHitsRect(500f, 1600f, 500f, 400f, 450f, 700f, 560f, 900f))
    }

    @Test
    fun scrollBesidePanelMisses() {
        assertFalse(segmentHitsRect(200f, 1600f, 200f, 400f, 450f, 700f, 560f, 900f))
    }
}
