package com.archieapps.relay.security

import kotlin.random.Random

const val PIN_LENGTH = 4

object PinPad {
    fun shuffledPairs(random: Random = Random.Default): List<String> =
        ('0'..'9').shuffled(random).chunked(2).map { it.joinToString("") }

    fun label(pair: String): String = pair.toCharArray().joinToString(" ou ")

    fun candidates(choices: List<String>): List<String> =
        choices.fold(listOf("")) { prefixes, pair ->
            prefixes.flatMap { prefix -> pair.map { digit -> prefix + digit } }
        }
}
