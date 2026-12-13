package com.witherboymcw.superbattery

import com.witherboymcw.superbattery.screens.dashboard.MetricHistoryManager
import com.witherboymcw.superbattery.screens.dashboard.selectGraphPoints
import org.junit.Test
import org.junit.Assert.*

class MetricHistoryTest {
    @Test
    fun testMetricHistoryManagerPruningAndPoolReuse() {
        val manager = MetricHistoryManager(historyWindowMs = 60_000L)
        val startTime = 100_000L

        // Add 5 samples
        for (i in 0 until 5) {
            manager.addVoltageSample(3800f + i, startTime + i * 1_000L)
        }

        assertEquals(5, manager.voltageHistory.size)
        assertEquals(0, manager.samplePool.size)

        manager.addVoltageSample(4000f, startTime + 5_000L)
        assertEquals(6, manager.voltageHistory.size)

        // Add sample with time jump > 60s to prune old samples
        manager.addVoltageSample(4100f, startTime + 70_000L)
        assertEquals(1, manager.voltageHistory.size)
        assertEquals(4100f, manager.voltageHistory.first().value, 0.001f)
        assertEquals(5, manager.samplePool.size)
    }

    @Test
    fun retainsSeventySecondsAtHighFrequencyAndOnlyExpiresOlderReadings() {
        val manager = MetricHistoryManager()
        for (index in 0..17501) {
            val time = index * 4L
            manager.addRamSample(index.toFloat(), time)
            manager.addVoltageSample(index.toFloat(), time)
            manager.addTemperatureSample(index.toFloat(), time)
        }
        for (history in listOf(manager.ramHistory, manager.voltageHistory, manager.temperatureHistory)) {
            assertEquals(17501, history.size)
            history.forEachIndexed { index, sample ->
                assertEquals((index + 1) * 4L, sample.timestampMs)
                assertEquals((index + 1).toFloat(), sample.value, 0f)
            }
        }
    }

    @Test
    fun drawingKeepsSpikesAndEndpointsWithoutChangingHistory() {
        val manager = MetricHistoryManager()
        listOf(1f, 9f, 4f, 0f, 2f, 3f).forEachIndexed { i, value ->
            manager.addRamSample(value, i.toLong())
        }
        val points = manager.ramHistory.toMutableList()
        selectGraphPoints(manager.ramHistory, points, 60_000L, 1)
        assertEquals(listOf(1f, 9f, 0f, 3f), points.map { it.value })
        assertEquals(6, manager.ramHistory.size)
    }

    @Test
    fun drawingKeepsOnlyTheNearestOffscreenPointUntilTheLineCrossesTheEdge() {
        val manager = MetricHistoryManager()
        for (time in listOf(0L, 8_000L, 9_999L, 10_001L, 70_000L)) {
            manager.addRamSample(time.toFloat(), time)
        }
        val points = manager.ramHistory.toMutableList()
        for (width in listOf(1, 1000)) {
            selectGraphPoints(manager.ramHistory, points, 70_000L, width)
            assertEquals(listOf(9_999L, 10_001L, 70_000L), points.map { it.timestampMs })
        }
        assertEquals(5, manager.ramHistory.size)
        manager.addRamSample(1f, 70_001L)
        assertEquals(8_000L, manager.ramHistory.first().timestampMs)
        selectGraphPoints(manager.ramHistory, points, 70_001L, 1000)
        assertEquals(10_001L, points.first().timestampMs)
        selectGraphPoints(manager.ramHistory, points, 130_002L, 1000)
        assertTrue(points.isEmpty())
    }

    @Test
    fun ageLimitRetainsEveryReadingAtOrAfterCutoff() {
        val manager = MetricHistoryManager(historyWindowMs = 500L)
        for (time in listOf(0L, 7L, 8L, 9L, 10L, 508L)) {
            manager.addRamSample(time.toFloat(), time)
        }
        assertEquals(listOf(8L, 9L, 10L, 508L), manager.ramHistory.map { it.timestampMs })
    }
}
