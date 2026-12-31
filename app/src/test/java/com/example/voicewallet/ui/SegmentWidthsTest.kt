package com.example.voicewallet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentWidthsTest {
    @Test fun equalWhileEveryLabelFits() {
        assertEquals(listOf(100f, 100f, 100f), segmentWidths(listOf(40f, 90f, 100f), 300f))
    }

    @Test fun longLabelTakesSpaceFromShortOnes() {
        val widths = segmentWidths(listOf(40f, 120f, 50f), 300f)
        assertEquals(300f, widths.sum(), 0.01f)
        assertTrue(widths[1] >= 120f)
    }

    @Test fun keepsFullLabelsWhenRowMustScroll() {
        assertEquals(listOf(80f, 120f, 90f), segmentWidths(listOf(80f, 120f, 90f), 200f))
    }
}
