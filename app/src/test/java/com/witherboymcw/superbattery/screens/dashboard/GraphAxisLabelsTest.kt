package com.witherboymcw.superbattery.screens.dashboard

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphAxisLabelsTest {
    @Test
    fun labelsAreReusedUntilAnAxisInputChanges() {
        val axis = GraphAxisLabels()
        assertTrue(axis.update(3.3f, 4.3f, " V", 2, Locale.US))
        val middle = axis.labels[2]
        assertEquals("3.80 V", middle)
        assertFalse(axis.update(3.3f, 4.3f, " V", 2, Locale.US))
        assertSame(middle, axis.labels[2])
        assertTrue(axis.update(3.3f, 4.3f, " V", 2, Locale.GERMANY))
        assertEquals("3,80 V", axis.labels[2])
        assertTrue(axis.update(3.3f, 4.3f, " V", 1, Locale.GERMANY))
        assertTrue(axis.update(3.3f, 4.3f, "V", 1, Locale.GERMANY))
        assertTrue(axis.update(0f, 0f, "V", 1, Locale.GERMANY))
        assertEquals("1,0V", axis.labels.first())
        assertEquals("0,0V", axis.labels.last())
    }

    @Test
    fun narrowGraphsOmitOversizeLabelsAndClampBothEdges() {
        assertEquals(-1f, timeLabelOffset(3f, 6f, 8f), 0f)
        assertEquals(0f, timeLabelOffset(3f, 6f, 6f), 0f)
        assertEquals(0f, timeLabelOffset(0f, 30f, 10f), 0f)
        assertEquals(20f, timeLabelOffset(30f, 30f, 10f), 0f)
        assertEquals(10f, timeLabelOffset(15f, 30f, 10f), 0f)
    }
}
