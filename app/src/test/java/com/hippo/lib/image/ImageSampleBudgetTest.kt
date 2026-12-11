package com.hippo.lib.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSampleBudgetTest {
    private fun bytes(width: Int, height: Int, sample: Int) =
        ((width + sample - 1L) / sample) * ((height + sample - 1L) / sample) * 4L

    @Test fun smallImagesKeepTheRequestedSample() {
        assertEquals(1, Image.sampleWithinBudget(1080, 1920, 1, powerOfTwo = false))
        assertEquals(3, Image.sampleWithinBudget(1080, 1920, 3, powerOfTwo = false))
        // BitmapFactory rounds other samples down, so the budget rounds them up instead.
        assertEquals(4, Image.sampleWithinBudget(1080, 1920, 3, powerOfTwo = true))
    }

    @Test fun largePhotosAreSampledWithinTheBudgetEvenFromASmallStart() {
        val budget = 64L * 1024 * 1024
        for (powerOfTwo in listOf(false, true)) {
            val sample = Image.sampleWithinBudget(8000, 6000, 1, powerOfTwo)
            assertTrue("$powerOfTwo: $sample", sample > 1)
            assertTrue(bytes(8000, 6000, sample) <= budget)
            val huge = Image.sampleWithinBudget(30000, 30000, 1, powerOfTwo)
            assertTrue(bytes(30000, 30000, huge) <= budget)
            if (powerOfTwo) assertEquals(0, huge and (huge - 1))
        }
    }

    @Test fun theBudgetNeverNarrowsPagesBelowTheReadingWidth() {
        // A long strip read at fit width keeps its full width, as before the budget.
        assertEquals(1, Image.sampleWithinBudget(1000, 30000, 1, powerOfTwo = false, minWidth = 1440))
        assertEquals(1, Image.sampleWithinBudget(1000, 30000, 1, powerOfTwo = true, minWidth = 1440))
        // A wider strip is sampled only down to the reading width.
        val wide = Image.sampleWithinBudget(3000, 60000, 1, powerOfTwo = false, minWidth = 1440)
        assertEquals(2, wide)
        // Photos far wider than the screen still fit the budget.
        val photo = Image.sampleWithinBudget(5500, 8000, 1, powerOfTwo = false, minWidth = 1440)
        assertTrue(5500 / photo >= 1440)
        assertTrue(bytes(5500, 8000, photo) <= 64L * 1024 * 1024)
    }

    @Test fun unknownBoundsKeepTheRequestedSample() {
        assertEquals(2, Image.sampleWithinBudget(-1, -1, 2, powerOfTwo = false))
    }
}
