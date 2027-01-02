package com.archieapps.relay.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.theme.FlesTheme

@Composable
fun AppMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, FlesTheme.space.xs),
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        offset = offset,
        shape = RoundedCornerShape(FlesTheme.radius.medium),
        containerColor = FlesTheme.colors.popover,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        content = content
    )
}

@Composable
fun AppMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    busy: Boolean = false,
    enabled: Boolean = true
) {
    val colors = FlesTheme.colors
    val color = if (destructive) colors.destructive else colors.popoverForeground
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1) },
        leadingIcon = {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(FlesTheme.icon.regular), strokeWidth = 2.dp, color = color)
            else Icon(icon, null, modifier = Modifier.size(FlesTheme.icon.action))
        },
        onClick = onClick,
        modifier = modifier,
        enabled = enabled && !busy,
        colors = MenuDefaults.itemColors(
            textColor = color,
            leadingIconColor = color,
            disabledTextColor = if (busy) color else colors.mutedForeground,
            disabledLeadingIconColor = if (busy) color else colors.mutedForeground
        )
    )
}
