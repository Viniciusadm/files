package com.archieapps.relay.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.archieapps.relay.R

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: FontWeight) = Font(
    resId = R.font.nunito,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Nunito = FontFamily(
    nunito(FontWeight.Normal),
    nunito(FontWeight.Medium),
    nunito(FontWeight.SemiBold),
    nunito(FontWeight.Bold),
    nunito(FontWeight.ExtraBold),
    nunito(FontWeight.Black),
)

private fun style(size: Int, lineHeight: Int, weight: FontWeight, tracking: TextUnit = 0.sp) = TextStyle(
    fontFamily = Nunito,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking,
)

val Typography = Typography(
    displaySmall = style(30, 36, FontWeight.Black, (-0.4).sp),
    headlineSmall = style(24, 30, FontWeight.Black, (-0.3).sp),
    titleLarge = style(20, 26, FontWeight.ExtraBold),
    titleMedium = style(16, 22, FontWeight.ExtraBold),
    titleSmall = style(15, 20, FontWeight.Bold),
    bodyLarge = style(16, 23, FontWeight.SemiBold),
    bodyMedium = style(15, 21, FontWeight.SemiBold),
    bodySmall = style(13, 18, FontWeight.SemiBold),
    labelLarge = style(15, 20, FontWeight.Bold),
    labelMedium = style(13, 17, FontWeight.Bold),
    labelSmall = style(12, 16, FontWeight.Bold),
)

val ButtonText = style(17, 22, FontWeight.ExtraBold)
