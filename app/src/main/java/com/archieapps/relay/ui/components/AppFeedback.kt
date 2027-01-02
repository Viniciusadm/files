package com.archieapps.relay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.theme.FlesTheme

@Composable
fun LoadingState(
    modifier: Modifier = Modifier.fillMaxSize(),
    label: String? = null,
    progress: Float? = null,
    color: Color = FlesTheme.colors.primary,
    textColor: Color = FlesTheme.colors.mutedForeground
) {
    Box(modifier = modifier.semantics { contentDescription = label ?: "Carregando" }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FlesTheme.space.md)) {
            if (progress != null) CircularProgressIndicator(progress = { progress }, color = color, trackColor = color.copy(alpha = 0.2f))
            else CircularProgressIndicator(color = color)
            if (label != null) Text(label, color = textColor, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun AppProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    color: Color = FlesTheme.colors.primary,
    trackColor: Color = FlesTheme.colors.muted
) {
    val bar = modifier.height(4.dp).clip(CircleShape)
    if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = bar, color = color, trackColor = trackColor, drawStopIndicator = {})
    else LinearProgressIndicator(modifier = bar, color = color, trackColor = trackColor)
}

enum class NoticeTone { Error, Success, Warning, Info }

@Composable
fun InlineNotice(
    text: String,
    modifier: Modifier = Modifier,
    tone: NoticeTone = NoticeTone.Error,
    title: String? = null,
    icon: ImageVector? = when (tone) {
        NoticeTone.Error -> Icons.Filled.ErrorOutline
        NoticeTone.Success -> Icons.Filled.CheckCircle
        NoticeTone.Warning -> Icons.Filled.WarningAmber
        NoticeTone.Info -> Icons.Filled.Info
    },
    filled: Boolean = true,
    onBubble: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    val palette = when (tone) {
        NoticeTone.Error -> colors.tones.red
        NoticeTone.Success -> colors.tones.green
        NoticeTone.Warning -> colors.tones.amber
        NoticeTone.Info -> colors.tones.blue
    }
    val accent = when {
        filled -> palette.foreground
        onBubble && tone == NoticeTone.Error -> colors.bubbleError
        onBubble -> colors.bubbleOwnForeground
        tone == NoticeTone.Error -> colors.destructive
        tone == NoticeTone.Success -> colors.success
        tone == NoticeTone.Warning -> colors.favorite
        else -> colors.primary
    }
    val box = if (filled) {
        Modifier
            .clip(RoundedCornerShape(FlesTheme.radius.small))
            .background(palette.background)
            .padding(FlesTheme.space.md)
    } else {
        Modifier
    }
    Row(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }.then(box),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)
    ) {
        if (icon != null) Icon(icon, null, modifier = Modifier.size(FlesTheme.icon.regular), tint = accent)
        Column(modifier = Modifier.weight(1f, fill = filled)) {
            if (title != null) Text(title, color = accent, style = MaterialTheme.typography.titleSmall)
            Text(
                text,
                color = if (title != null && filled) colors.foreground else accent,
                style = MaterialTheme.typography.bodySmall,
                maxLines = maxLines
            )
        }
        if (actionLabel != null && onAction != null) AppButton(actionLabel, onClick = onAction, compact = true)
    }
}
