package com.circadiano.app.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class AppViewModelConcurrencyTest {
    @Test
    fun `older recompute cannot overwrite a newer request`() = runBlocking {
        val gate = SerializedRecompute()
        val oldStarted = CompletableDeferred<Unit>()
        val releaseOld = CompletableDeferred<Unit>()
        var visible = "initial"

        val old = launch {
            gate.run {
                oldStarted.complete(Unit)
                releaseOld.await()
                visible = "old"
            }
        }
        oldStarted.await()
        val newer = launch { gate.run { visible = "new" } }
        yield()
        releaseOld.complete(Unit)
        joinAll(old, newer)

        assertEquals("new", visible)
    }

    @Test
    fun `identical approximate fix retains provider reconciled zone`() {
        val previous = LocationSnapshot(
            35.0, 139.0, "Asia/Tokyo", LocationSource.DEVICE_APPROXIMATE,
            displayName = "Approximate location", capturedAt = Instant.EPOCH,
        )
        val repeated = previous.copy(timeZoneId = "UTC", capturedAt = Instant.now())

        assertEquals(previous, reconcileApproximateLocation(previous, repeated))
        assertEquals(
            "UTC",
            reconcileApproximateLocation(previous, repeated.copy(latitude = 35.01)).timeZoneId,
        )
    }
}
