package com.archieapps.relay.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.Tone
import com.archieapps.relay.ui.theme.withAlpha

@Composable
fun LeadingIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: Tone = FlesTheme.colors.tones.blue,
    size: Dp = FlesTheme.icon.leading,
    iconSize: Dp = size * 0.5f,
    circle: Boolean = false,
    contentDescription: String? = null
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(if (circle) CircleShape else RoundedCornerShape(FlesTheme.radius.small))
            .background(tone.background),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, modifier = Modifier.size(iconSize), tint = tone.foreground)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.semantics { heading() },
        color = FlesTheme.colors.mutedForeground,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppGridCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    aspectRatio: Float = 4f / 3f,
    mediaBackground: Color = FlesTheme.colors.muted,
    media: @Composable BoxScope.() -> Unit
) {
    val colors = FlesTheme.colors
    val shape = RoundedCornerShape(FlesTheme.radius.medium)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.card)
            .border(1.5.dp, if (selected) colors.primary else Color.Transparent, shape)
            .selectableItem(selectionMode, selected)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(aspectRatio).background(mediaBackground)) {
            media()
            SelectionCheck(selected, modifier = Modifier.align(Alignment.TopStart).padding(FlesTheme.space.sm), size = 28.dp)
        }
        if (title != null) {
            Text(
                title,
                modifier = Modifier.padding(FlesTheme.space.md),
                color = colors.foreground,
                style = MaterialTheme.typography.labelMedium,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MediaBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.withAlpha(0.65f))
            .padding(horizontal = FlesTheme.space.sm, vertical = 2.dp),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1
    )
}

@Composable
fun PlayBadge(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    icon: ImageVector = Icons.Filled.PlayArrow,
    loading: Boolean = false,
    contentDescription: String? = null
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(Color.Black.withAlpha(0.6f)),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(modifier = Modifier.size(size * 0.5f), color = Color.White, strokeWidth = 2.dp)
        else Icon(icon, contentDescription, modifier = Modifier.size(size * 0.58f), tint = Color.White)
    }
}
