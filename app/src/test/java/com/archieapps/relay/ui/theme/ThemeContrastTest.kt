package com.archieapps.relay.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private val themes = mapOf("claro" to LightFlesColors, "escuro" to DarkFlesColors)

    private fun check(name: String, foreground: Color, background: Color) {
        val ratio = contrastRatio(foreground, background)
        assertTrue("$name: $ratio", ratio >= MIN_CONTRAST)
    }

    @Test
    fun textAndIconsAreReadableOnEverySurface() = themes.forEach { (name, c) ->
        val surfaces = mapOf("fundo" to c.background, "cartão" to c.card, "menu" to c.popover, "muted" to c.muted)
        surfaces.forEach { (surface, background) ->
            check("$name foreground/$surface", c.foreground, background)
            check("$name secundário/$surface", c.mutedForeground, background)
            check("$name primary/$surface", c.primary, background)
            check("$name destructive/$surface", c.destructive, background)
        }
        listOf(c.background, c.card, c.popover).forEach {
            check("$name favorite", c.favorite, it)
            check("$name success", c.success, it)
        }
    }

    @Test
    fun whiteIsReadableOnFills() = themes.forEach { (name, c) ->
        check("$name primaryFill", c.primaryForeground, c.primaryFill)
        check("$name destructiveFill", c.destructiveForeground, c.destructiveFill)
    }

    @Test
    fun selectedRowsStayReadable() = themes.forEach { (name, c) ->
        listOf(c.background, c.card).forEach { surface ->
            val tint = c.primary.withAlpha(0.12f).compositeOver(surface)
            check("$name foreground/seleção", c.foreground, tint)
            check("$name secundário/seleção", c.mutedForeground, tint)
            check("$name primary/seleção", c.primary, tint)
        }
    }

    @Test
    fun bubbleColorsAreReadable() = themes.forEach { (name, c) ->
        check("$name texto do balão", c.bubbleOwnForeground, c.bubbleOwn)
        check("$name apoio do balão", c.bubbleOwnMuted, c.bubbleOwn)
        check("$name erro do balão", c.bubbleError, c.bubbleOwn)
    }

    @Test
    fun tonesAreReadable() = themes.forEach { (name, c) ->
        with(c.tones) { listOf(blue, sky, indigo, violet, pink, red, orange, amber, green, slate) }
            .forEachIndexed { index, tone -> check("$name tom $index", tone.foreground, tone.background) }
    }

    @Test
    fun folderColorsAreDarkenedOnlyWhenNeeded() {
        listOf(0xFF3390EC, 0xFF22C55E, 0xFFEAB308, 0xFFEF4444, 0xFF8B5CF6, 0xFF06B6D4, 0xFFFFFFFF)
            .forEach { check("pasta", Color.White, Color(it).underWhite()) }
        val dark = Color(0xFF1E3A8A)
        assertEquals(dark, dark.underWhite())
    }
}
