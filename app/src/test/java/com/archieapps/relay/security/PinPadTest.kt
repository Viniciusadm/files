package com.archieapps.relay.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinPadTest {
    @Test
    fun pairsCoverEveryDigitOnce() {
        val pairs = PinPad.shuffledPairs()
        assertEquals(5, pairs.size)
        assertTrue(pairs.all { it.length == 2 })
        assertEquals("0123456789", pairs.joinToString("").toCharArray().sorted().joinToString(""))
    }

    @Test
    fun candidatesContainEveryPossiblePin() {
        val candidates = PinPad.candidates(listOf("24", "06", "24", "19"))
        assertEquals(16, candidates.toSet().size)
        assertTrue("2041" in candidates)
        assertTrue("4629" in candidates)
        assertTrue(candidates.all { it.length == PIN_LENGTH })
    }

    @Test
    fun labelShowsBothDigits() {
        assertEquals("2 ou 4", PinPad.label("24"))
    }
}
