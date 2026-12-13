package com.witherboymcw.superbattery.monitors

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class MonitorReadingTest {
    @Test
    fun callbackWinsOverInFlightInitialRead() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val reading = MonitorReading(0) {
            started.complete(Unit)
            release.await(5, TimeUnit.SECONDS)
            1
        }
        val session = Job()
        try {
            reading.refresh(CoroutineScope(coroutineContext + session))
            withTimeout(5_000L.milliseconds) { started.await() }
            reading.publish(2)
        } finally {
            release.countDown()
            session.complete()
            session.join()
        }
        assertEquals(2, reading.state.value)
    }

    @Test
    fun closingSessionDiscardsReadAndNextSessionCanRefresh() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val session = Job()
        val reading = MonitorReading(initial = false) {
            started.complete(Unit)
            release.await(5, TimeUnit.SECONDS)
            true
        }
        try {
            reading.refresh(CoroutineScope(coroutineContext + session))
            withTimeout(5_000L.milliseconds) { started.await() }
        } finally {
            session.cancel()
            release.countDown()
            session.join()
        }
        assertEquals(false, reading.state.value)
        reading.refresh(this)
        withTimeout(5_000L.milliseconds) { reading.state.first { it } }
        assertEquals(true, reading.state.value)
    }
}
