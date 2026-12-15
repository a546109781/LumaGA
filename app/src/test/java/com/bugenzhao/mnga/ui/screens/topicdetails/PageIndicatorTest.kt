package com.bugenzhao.mnga.ui.screens.topicdetails

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Local JVM tests for the page-indicator pure helpers.
 */
class PageIndicatorTest {

    @Test
    fun `progress fraction spans 0 to 1 across pages`() {
        assertEquals(0f, pageProgressFraction(1, 10), 0.0001f)
        assertEquals(1f, pageProgressFraction(10, 10), 0.0001f)
        assertEquals(4f / 9f, pageProgressFraction(5, 10), 0.0001f)
    }

    @Test
    fun `progress fraction is 0 for single page`() {
        assertEquals(0f, pageProgressFraction(1, 1), 0.0001f)
    }

    @Test
    fun `indicator width is 80 percent of the screen width`() {
        assertEquals(288, pageIndicatorWidthDp(360))
        assertEquals(320, pageIndicatorWidthDp(400))
        assertEquals(343, pageIndicatorWidthDp(429))
    }
}
