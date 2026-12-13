package com.witherboymcw.superbattery.awareness

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshRateAwarenessTest {

    @Test
    fun normalizeRefreshRate_roundsCommonRatesToExpectedIntegers() {
        assertEquals(60, RefreshRateAwareness.normalizeRefreshRate(59.94f))
        assertEquals(60, RefreshRateAwareness.normalizeRefreshRate(60.000004f))
        assertEquals(90, RefreshRateAwareness.normalizeRefreshRate(89.99f))
        assertEquals(120, RefreshRateAwareness.normalizeRefreshRate(120.0f))
        assertEquals(144, RefreshRateAwareness.normalizeRefreshRate(144.0f))
        assertEquals(165, RefreshRateAwareness.normalizeRefreshRate(165.0f))
    }

    @Test
    fun normalizeRefreshRate_fallsBackToDefaultForInvalidValues() {
        assertEquals(RefreshRateAwareness.DEFAULT_REFRESH_RATE_HZ, RefreshRateAwareness.normalizeRefreshRate(0f))
        assertEquals(RefreshRateAwareness.DEFAULT_REFRESH_RATE_HZ, RefreshRateAwareness.normalizeRefreshRate(-120f))
        assertEquals(RefreshRateAwareness.DEFAULT_REFRESH_RATE_HZ, RefreshRateAwareness.normalizeRefreshRate(Float.NaN))
        assertEquals(RefreshRateAwareness.DEFAULT_REFRESH_RATE_HZ, RefreshRateAwareness.normalizeRefreshRate(Float.POSITIVE_INFINITY))
    }

    @Test
    fun resolveRefreshRateHz_ignoresLtpoIdleRateWithinActiveMode() {
        // A 144 Hz panel in 120 Hz mode may idle at 1 Hz.
        assertEquals(120f, RefreshRateAwareness.resolveRefreshRateHz(1f, 120f)!!, 0.001f)
        assertEquals(120f, RefreshRateAwareness.resolveRefreshRateHz(60f, 120f)!!, 0.001f)
    }

    @Test
    fun resolveRefreshRateHz_respectsLowerActiveMode() {
        assertEquals(60f, RefreshRateAwareness.resolveRefreshRateHz(120f, 60f)!!, 0.001f)
    }

    @Test
    fun resolveRefreshRateHz_fallsBackWhenModeIsUnavailable() {
        assertEquals(165f, RefreshRateAwareness.resolveRefreshRateHz(165f, 0f)!!, 0.001f)
        assertEquals(90f, RefreshRateAwareness.resolveRefreshRateHz(90f, null)!!, 0.001f)
        assertNull(RefreshRateAwareness.resolveRefreshRateHz(null, null))
        assertNull(RefreshRateAwareness.resolveRefreshRateHz(Float.NaN, -1f))
    }

    @Test
    fun nullDisplay_returnsDefaultRefreshRateAndEmptySupportedRates() {
        val display: Display? = null
        assertEquals(60f, RefreshRateAwareness.getCurrentRefreshRateHz(display), 0.001f)
        assertEquals(60, RefreshRateAwareness.getCurrentRefreshRate(display))
        assertTrue(RefreshRateAwareness.getSupportedRefreshRates(display).isEmpty())
    }
}
