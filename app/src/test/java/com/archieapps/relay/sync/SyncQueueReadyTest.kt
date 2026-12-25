package com.archieapps.relay.sync

import com.archieapps.relay.data.local.db.QueueStatus
import com.archieapps.relay.data.local.db.SyncQueueEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncQueueReadyTest {
    private fun op(id: Long, status: String = QueueStatus.Queued, dependsOnId: Long? = null) = SyncQueueEntity(
        id = id,
        opType = "create",
        entity = "message",
        entityLocalId = "m$id",
        parentLocalId = null,
        payload = "{}",
        dependsOnId = dependsOnId,
        status = status,
        attempts = 0,
        nextAttemptAt = 0,
        lastError = null,
        createdAt = 0
    )

    @Test
    fun runsWithoutDependencyOrWhenItIsDoneOrAlreadyCleaned() {
        assertTrue(isReadyToPush(op(2), null))
        assertTrue(isReadyToPush(op(2, dependsOnId = 1), op(1, QueueStatus.Done)))
        assertTrue(isReadyToPush(op(2, dependsOnId = 1), null))
    }

    @Test
    fun waitsWhileTheDependencyIsPending() {
        assertFalse(isReadyToPush(op(2, dependsOnId = 1), op(1)))
        assertFalse(isReadyToPush(op(2, dependsOnId = 1), op(1, QueueStatus.InFlight)))
    }
}
