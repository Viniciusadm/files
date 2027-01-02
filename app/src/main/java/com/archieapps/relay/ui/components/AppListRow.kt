package com.archieapps.relay.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.theme.FlesTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppListRow(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    subtitle: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    destructive: Boolean = false,
    onBubble: Boolean = false,
    container: Color = Color.Transparent,
    titleLines: Int = 1,
    subtitleLines: Int = 1,
    indent: Dp = 0.dp,
    minHeight: Dp = 64.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = FlesTheme.space.sm, vertical = FlesTheme.space.sm),
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    supporting: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    val titleColor = when {
        destructive -> colors.destructive
        onBubble -> colors.bubbleOwnForeground
        else -> colors.foreground
    }
    val subtitleColor = when {
        onBubble -> colors.bubbleOwnMuted
        selected -> colors.foreground
        else -> colors.mutedForeground
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlesTheme.radius.medium))
            .background(container)
            .background(selectionTint(selected))
            .selectableItem(selectionMode, selected)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(enabled = enabled, onClickLabel = onClickLabel, onLongClick = onLongClick, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .defaultMinSize(minHeight = minHeight)
            .padding(start = indent)
            .padding(contentPadding),
        verticalAlignment = verticalAlignment
    ) {
        if (indent > 0.dp) {
            Box(Modifier.width(1.dp).height(40.dp).background(colors.border))
            Spacer(Modifier.width(FlesTheme.space.sm))
        }
        if (leading != null) {
            Box(contentAlignment = Alignment.Center) {
                leading()
                SelectionCheck(selected)
            }
            Spacer(Modifier.width(FlesTheme.space.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = titleColor,
                style = MaterialTheme.typography.titleMedium,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = subtitleColor,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = subtitleLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            supporting?.invoke(this)
        }
        if (trailing != null) {
            Spacer(Modifier.width(FlesTheme.space.sm))
            trailing()
        }
    }
}
