package com.haraan.app.vision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which colour readings are wide enough to be a measurement; the colour picture is 360 across. */
class ColourStumpWidthTest {
    /** net06, net09, net10: the comb's own floor, read off stumps that were 0.0139 wide. */
    @Test
    fun aReadingAtTheCombsFloorIsNotUsed() {
        assertFalse(ColourStumpDetector.resolved(0.0111f, 360))
    }

    @Test
    fun aSetTheCombCouldFollowIsUsed() {
        assertTrue(ColourStumpDetector.resolved(0.0136f, 360))
        assertTrue("the near set colour is for", ColourStumpDetector.resolved(0.0872f, 360))
    }
}
