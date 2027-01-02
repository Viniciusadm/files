package com.archieapps.relay.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

data class Tone(
    val background: Color,
    val foreground: Color
)

data class FlesTones(
    val blue: Tone,
    val sky: Tone,
    val indigo: Tone,
    val violet: Tone,
    val pink: Tone,
    val red: Tone,
    val orange: Tone,
    val amber: Tone,
    val green: Tone,
    val slate: Tone
)

data class FlesColors(
    val isDark: Boolean,
    val background: Color,
    val foreground: Color,
    val card: Color,
    val cardForeground: Color,
    val popover: Color,
    val popoverForeground: Color,
    val primary: Color,
    val primaryForeground: Color,
    val primaryFill: Color,
    val secondary: Color,
    val secondaryForeground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val destructive: Color,
    val destructiveForeground: Color,
    val destructiveFill: Color,
    val success: Color,
    val border: Color,
    val chatBg: Color,
    val bubbleOwn: Color,
    val bubbleOwnForeground: Color,
    val bubbleOwnMuted: Color,
    val bubbleError: Color,
    val favorite: Color,
    val tones: FlesTones
)

val LightFlesColors = FlesColors(
    isDark = false,
    background = Color(0xFFF4F6FA),
    foreground = Color(0xFF1B2233),
    card = Color(0xFFFFFFFF),
    cardForeground = Color(0xFF0F172A),
    popover = Color(0xFFFFFFFF),
    popoverForeground = Color(0xFF1B2233),
    primary = Color(0xFF1D4ED8),
    primaryForeground = Color(0xFFFFFFFF),
    primaryFill = Color(0xFF2563EB),
    secondary = Color(0xFFE6EBF2),
    secondaryForeground = Color(0xFF1E293B),
    muted = Color(0xFFE6EBF2),
    mutedForeground = Color(0xFF566579),
    destructive = Color(0xFFB91C1C),
    destructiveForeground = Color(0xFFFFFFFF),
    destructiveFill = Color(0xFFC93030),
    success = Color(0xFF15803D),
    border = Color(0xFFE2E8F0),
    chatBg = Color(0xFFF4F6FA),
    bubbleOwn = Color(0xFFBCD6F0),
    bubbleOwnForeground = Color(0xFF262C40),
    bubbleOwnMuted = Color(0xFF444E63),
    bubbleError = Color(0xFF991B1B),
    favorite = Color(0xFF9A6400),
    tones = FlesTones(
        blue = Tone(Color(0xFFDBEAFE), Color(0xFF1D4ED8)),
        sky = Tone(Color(0xFFE0F2FE), Color(0xFF0369A1)),
        indigo = Tone(Color(0xFFE0E7FF), Color(0xFF4338CA)),
        violet = Tone(Color(0xFFEDE9FE), Color(0xFF6D28D9)),
        pink = Tone(Color(0xFFFCE7F3), Color(0xFFBE185D)),
        red = Tone(Color(0xFFFEE2E2), Color(0xFFB91C1C)),
        orange = Tone(Color(0xFFFFEDD5), Color(0xFF9A3412)),
        amber = Tone(Color(0xFFFEF3C7), Color(0xFF92400E)),
        green = Tone(Color(0xFFD1FAE5), Color(0xFF047857)),
        slate = Tone(Color(0xFFF1F5F9), Color(0xFF475569))
    )
)

private val DarkCard = Color(0xFF1E293B)

private fun darkTone(foreground: Color) = Tone(foreground.copy(alpha = 0.16f).compositeOver(DarkCard), foreground)

val DarkFlesColors = FlesColors(
    isDark = true,
    background = Color(0xFF141A27),
    foreground = Color(0xFFF8FAFC),
    card = DarkCard,
    cardForeground = Color(0xFFF8FAFC),
    popover = Color(0xFF263349),
    popoverForeground = Color(0xFFF8FAFC),
    primary = Color(0xFF8AB6F5),
    primaryForeground = Color(0xFFFFFFFF),
    primaryFill = Color(0xFF2563EB),
    secondary = Color(0xFF2B3750),
    secondaryForeground = Color(0xFFF8FAFC),
    muted = Color(0xFF2B3750),
    mutedForeground = Color(0xFF9FB0C6),
    destructive = Color(0xFFF79383),
    destructiveForeground = Color(0xFFFFFFFF),
    destructiveFill = Color(0xFFC93030),
    success = Color(0xFF4ADE80),
    border = Color(0x1AFFFFFF),
    chatBg = Color(0xFF141A27),
    bubbleOwn = Color(0xFF2F4A73),
    bubbleOwnForeground = Color(0xFFFAFAFC),
    bubbleOwnMuted = Color(0xFFD1D7E1),
    bubbleError = Color(0xFFFFA595),
    favorite = Color(0xFFE2A33D),
    tones = FlesTones(
        blue = darkTone(Color(0xFF8AB6F5)),
        sky = darkTone(Color(0xFF7DD3FC)),
        indigo = darkTone(Color(0xFFA5B4FC)),
        violet = darkTone(Color(0xFFC4B5FD)),
        pink = darkTone(Color(0xFFF9A8D4)),
        red = darkTone(Color(0xFFFCA5A5)),
        orange = darkTone(Color(0xFFFDBA74)),
        amber = darkTone(Color(0xFFFCD34D)),
        green = darkTone(Color(0xFF6EE7B7)),
        slate = darkTone(Color(0xFFCBD5E1))
    )
)

fun Color.withAlpha(alpha: Float): Color = copy(alpha = alpha)

private val DefaultFolderColor = Color(0xFF3390EC)

fun folderColor(value: String?): Color {
    val hex = value?.removePrefix("#")?.takeIf { it.length == 6 || it.length == 8 } ?: return DefaultFolderColor
    val argb = if (hex.length == 6) "FF$hex" else hex
    return argb.toLongOrNull(16)?.let { Color(it) } ?: DefaultFolderColor
}

fun contrastRatio(a: Color, b: Color): Float {
    val first = a.luminance() + 0.05f
    val second = b.luminance() + 0.05f
    return maxOf(first, second) / minOf(first, second)
}

fun Color.underWhite(): Color {
    var step = 0
    var result = this
    while (contrastRatio(result, Color.White) < MIN_CONTRAST && step < DARKEN_STEPS) {
        step++
        result = lerp(this, Color.Black, step / DARKEN_STEPS.toFloat())
    }
    return result
}

const val MIN_CONTRAST = 4.5f
private const val DARKEN_STEPS = 50
