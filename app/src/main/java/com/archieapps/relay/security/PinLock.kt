package com.archieapps.relay.security

const val MAX_PIN_ATTEMPTS = 5
const val PIN_LOCK_MILLIS = 15 * 60 * 1000L

data class PinLock(val strikes: Int = 0, val lockedUntil: Long = 0L) {
    val attemptsLeft: Int get() = (MAX_PIN_ATTEMPTS - strikes).coerceAtLeast(0)

    fun isLocked(now: Long): Boolean = lockedUntil > now

    fun beforeAttempt(now: Long): PinLock {
        val current = if (lockedUntil in 1..now) PinLock() else this
        return current.copy(strikes = current.strikes + 1)
    }

    fun afterFailure(now: Long): PinLock =
        if (strikes >= MAX_PIN_ATTEMPTS) PinLock(MAX_PIN_ATTEMPTS, now + PIN_LOCK_MILLIS) else this

    fun withServer(attemptsLeft: Int?, lockedForSeconds: Int?, now: Long): PinLock = when {
        lockedForSeconds != null && lockedForSeconds > 0 ->
            PinLock(MAX_PIN_ATTEMPTS, maxOf(lockedUntil, now + lockedForSeconds * 1000L))
        attemptsLeft != null && !isLocked(now) -> copy(strikes = maxOf(strikes, MAX_PIN_ATTEMPTS - attemptsLeft))
        else -> this
    }
}
