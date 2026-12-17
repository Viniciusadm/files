package com.archieapps.relay.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

object PairingCodeTransformation : VisualTransformation {
    private const val GROUP = 5

    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length <= GROUP) return TransformedText(text, OffsetMapping.Identity)
        val formatted = AnnotatedString("${text.text.take(GROUP)}-${text.text.drop(GROUP)}")
        return TransformedText(formatted, object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = if (offset <= GROUP) offset else offset + 1
            override fun transformedToOriginal(offset: Int): Int = if (offset <= GROUP) offset else offset - 1
        })
    }
}
