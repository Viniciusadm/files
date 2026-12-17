package com.archieapps.relay.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinLockTest {
    private val now = 1_000_000L

    private fun fail(lock: PinLock, at: Long = now) = lock.beforeAttempt(at).afterFailure(at)

    @Test
    fun locksOnTheFifthWrongPin() {
        var lock = PinLock()
        repeat(4) { index ->
            lock = fail(lock)
            assertFalse(lock.isLocked(now))
            assertEquals(4 - index, lock.attemptsLeft)
        }
        lock = fail(lock)
        assertTrue(lock.isLocked(now))
        assertTrue(lock.isLocked(now + PIN_LOCK_MILLIS - 1))
        assertFalse(lock.isLocked(now + PIN_LOCK_MILLIS))
    }

    @Test
    fun startsOverAfterTheLockEnds() {
        val later = now + PIN_LOCK_MILLIS + 1
        val lock = fail(PinLock(MAX_PIN_ATTEMPTS, now + PIN_LOCK_MILLIS), later)
        assertFalse(lock.isLocked(later))
        assertEquals(4, lock.attemptsLeft)
    }

    @Test
    fun anInterruptedAttemptStillCounts() {
        val lock = PinLock(strikes = 4).beforeAttempt(now)
        assertTrue(fail(lock).isLocked(now))
    }

    @Test
    fun followsTheServerWhenItIsStricter() {
        assertEquals(2, PinLock(strikes = 1).withServer(2, null, now).attemptsLeft)
        assertEquals(1, PinLock(strikes = 4).withServer(3, null, now).attemptsLeft)
        assertTrue(PinLock().withServer(null, 600, now).isLocked(now + 599_000))
        assertEquals(PinLock(strikes = 2), PinLock(strikes = 2).withServer(null, null, now))
    }
}
