package com.archieapps.relay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha

@Composable
fun AppIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = FlesTheme.colors.foreground,
    container: Color = Color.Transparent,
    containerSize: Dp = 40.dp,
    iconSize: Dp = FlesTheme.icon.regular,
    touchSize: Dp = FlesTheme.icon.touch,
    enabled: Boolean = true,
    busy: Boolean = false,
    interactive: Boolean = true,
    disabledTint: Color = FlesTheme.colors.mutedForeground
) {
    val action = if (interactive) {
        Modifier
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(touchSize)
            .clip(CircleShape)
            .then(action),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(containerSize).clip(CircleShape).background(container),
            contentAlignment = Alignment.Center
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(iconSize), strokeWidth = 2.dp, color = tint)
            else Icon(icon, null, modifier = Modifier.size(iconSize), tint = if (enabled) tint else disabledTint)
        }
    }
}

@Composable
fun MediaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = FlesTheme.icon.action,
    active: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false
) {
    AppIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        tint = Color.White,
        container = Color.White.withAlpha(if (active) 0.28f else 0.12f),
        iconSize = iconSize,
        enabled = enabled,
        busy = busy,
        disabledTint = Color.White.withAlpha(0.75f)
    )
}

@Composable
fun AppChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
    iconOnly: Boolean = false,
    enabled: Boolean = true,
    toggle: Boolean = true,
    container: Color = FlesTheme.colors.card,
    contentColor: Color = FlesTheme.colors.mutedForeground
) {
    val colors = FlesTheme.colors
    val background by animateColorAsState(if (selected && enabled) colors.primaryFill else container, label = "chipBackground")
    val foreground = when {
        !enabled -> colors.mutedForeground
        selected -> colors.primaryForeground
        else -> contentColor
    }
    val action = if (toggle) {
        Modifier.toggleable(value = selected, enabled = enabled, role = Role.Checkbox) { onClick() }
    } else {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = FlesTheme.icon.touch, minHeight = FlesTheme.icon.touch)
            .clip(CircleShape)
            .then(action)
            .then(if (iconOnly) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minWidth = 40.dp)
                .height(40.dp)
                .clip(CircleShape)
                .background(background)
                .padding(horizontal = if (iconOnly) 10.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) Icon(icon, null, modifier = Modifier.size(FlesTheme.icon.regular), tint = foreground)
            if (!iconOnly) Text(label, color = foreground, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

data class SegmentOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null
)

@Composable
fun <T> AppSegmented(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false,
    container: Color = FlesTheme.colors.card
) {
    val colors = FlesTheme.colors
    val index = options.indexOfFirst { it.value == selected }
    BoxWithConstraints(
        modifier = modifier
            .then(if (iconOnly) Modifier.width(44.dp * options.size + 8.dp) else Modifier)
            .height(FlesTheme.icon.touch)
            .clip(CircleShape)
            .background(container)
            .padding(4.dp)
            .selectableGroup()
    ) {
        val cell = maxWidth / options.size.coerceAtLeast(1)
        val x by animateDpAsState(cell * index.coerceAtLeast(0), spring(dampingRatio = 0.8f, stiffness = 450f), label = "segment")
        if (index >= 0) {
            Box(Modifier.offset(x = x).width(cell).fillMaxHeight().clip(CircleShape).background(colors.primaryFill))
        }
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { position, option ->
                val on = position == index
                val color by animateColorAsState(if (on) colors.primaryForeground else colors.mutedForeground, label = "segmentText")
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .selectable(selected = on, role = Role.RadioButton) { onSelect(option.value) }
                        .then(if (iconOnly) Modifier.semantics { contentDescription = option.label } else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (option.icon != null) Icon(option.icon, null, modifier = Modifier.size(FlesTheme.icon.regular), tint = color)
                    if (!iconOnly) Text(option.label, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun AppCheck(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onBubble: Boolean = false,
    enabled: Boolean = true
) {
    val colors = FlesTheme.colors
    val shape = RoundedCornerShape(7.dp)
    val outline = if (onBubble) colors.bubbleOwnMuted else colors.mutedForeground
    val action = if (onCheckedChange != null) {
        Modifier
            .size(FlesTheme.icon.touch)
            .clip(CircleShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(action)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .alpha(if (enabled) 1f else 0.5f)
                .clip(shape)
                .background(if (checked) colors.primaryFill else Color.Transparent)
                .border(1.5.dp, if (checked) colors.primaryFill else outline, shape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) Icon(Icons.Filled.Check, null, modifier = Modifier.size(FlesTheme.icon.inline), tint = colors.primaryForeground)
        }
    }
}
