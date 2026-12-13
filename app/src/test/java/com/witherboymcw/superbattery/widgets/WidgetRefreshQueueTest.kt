package com.witherboymcw.superbattery.widgets

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class WidgetRefreshQueueTest {
    @Test
    fun burstsShareOneFollowUpWithoutLosingBroadcastCompletions() = runBlocking {
        withTimeout(5_000L.milliseconds) {
            val queue = WidgetRefreshQueue(this)
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            var runs = 0
            var completed = 0
            val first = queue.request {
                runs++
                started.complete(Unit)
                finish.await()
            }
            started.await()
            val next = queue.request { runs++ }
            repeat(50) {
                val job = queue.request { runs++ }
                assertSame(next, job)
                job.invokeOnCompletion { completed++ }
            }
            assertEquals(1, runs)
            finish.complete(Unit)
            first.join()
            next.join()
            assertEquals(2, runs)
            assertEquals(50, completed)
        }
    }

    @Test
    fun providerFailureDoesNotStopSubsequentUpdates() = runBlocking {
        val queue = WidgetRefreshQueue(this)
        queue.request { throw SecurityException("provider unavailable") }.join()
        var runs = 0
        queue.request { runs++ }.join()
        assertEquals(1, runs)
    }
}
