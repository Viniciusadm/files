package com.archieapps.relay.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.Tone
import com.archieapps.relay.ui.theme.underWhite

data class ChannelTreeItem(
    val channel: Channel,
    val depth: Int
)

data class ChannelTreeNode(
    val channel: Channel,
    val children: List<ChannelTreeNode>
)

fun buildChannelTree(channels: List<Channel>): List<ChannelTreeNode> {
    val childrenByParent = channels.groupBy { it.parentId }
    val seen = mutableSetOf<String>()

    fun build(parentId: String?): List<ChannelTreeNode> {
        return childrenByParent[parentId].orEmpty().mapNotNull { channel ->
            if (!seen.add(channel.id)) null
            else ChannelTreeNode(channel, build(channel.id))
        }
    }

    val roots = build(null).toMutableList()
    channels.forEach { channel ->
        if (seen.add(channel.id)) {
            roots += ChannelTreeNode(channel, build(channel.id))
        }
    }
    return roots
}

fun visibleChannelIds(nodes: List<ChannelTreeNode>, isExpanded: (String) -> Boolean): Set<String> {
    val result = mutableSetOf<String>()
    fun walk(level: List<ChannelTreeNode>) {
        level.forEach { node ->
            result += node.channel.id
            if (isExpanded(node.channel.id)) walk(node.children)
        }
    }
    walk(nodes)
    return result
}

fun flattenChannelTree(channels: List<Channel>): List<ChannelTreeItem> {
    val result = mutableListOf<ChannelTreeItem>()
    fun walk(nodes: List<ChannelTreeNode>, depth: Int) {
        nodes.forEach { node ->
            result += ChannelTreeItem(node.channel, depth)
            walk(node.children, depth + 1)
        }
    }
    walk(buildChannelTree(channels), 0)
    return result
}

fun folderIcon(name: String): ImageVector {
    return when (name) {
        "Inbox" -> Icons.Filled.Inbox
        "Briefcase" -> Icons.Filled.BusinessCenter
        "GraduationCap" -> Icons.Filled.School
        "Image" -> Icons.Filled.Image
        "Star" -> Icons.Filled.Star
        else -> Icons.Filled.Folder
    }
}

@Composable
fun FolderAvatar(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    icon: ImageVector? = null
) {
    val fill = remember(color) { color.underWhite() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(icon, null, modifier = Modifier.size(size * 0.5f), tint = Color.White)
        } else {
            Text(
                name.take(2).uppercase(),
                color = Color.White,
                style = if (size <= 32.dp) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall
            )
        }
    }
}

@Composable
fun FolderGridCard(
    channel: Channel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    selectionMode: Boolean = false
) {
    AppGridCard(
        onClick = onClick,
        modifier = modifier,
        title = channel.name,
        onLongClick = onLongClick,
        selected = selected,
        selectionMode = selectionMode,
        mediaBackground = channel.color.copy(alpha = 0.12f)
    ) {
        FolderAvatar(channel.name, channel.color, modifier = Modifier.align(Alignment.Center), size = 64.dp, icon = folderIcon(channel.icon))
    }
}

@Composable
fun FolderListItem(
    channel: Channel,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    depth: Int = 0,
    hasChildren: Boolean = false,
    expanded: Boolean = false,
    childCount: Int = 0,
    onToggleExpand: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    subtitle: String? = null,
    horizontalPadding: Dp = FlesTheme.space.md
) {
    val colors = FlesTheme.colors
    val muted = if (selected) colors.foreground else colors.mutedForeground
    val chevronRotation by animateFloatAsState(targetValue = if (expanded) 90f else 0f, label = "chevron")
    AppListRow(
        title = channel.name,
        modifier = modifier,
        onClick = onClick,
        subtitle = subtitle ?: channel.lastMessage.ifBlank { "Vazia" },
        onLongClick = onLongClick,
        selected = selected,
        selectionMode = selectionMode,
        container = if (active) colors.muted else Color.Transparent,
        indent = (depth * 16).dp,
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = FlesTheme.space.sm),
        leading = { FolderAvatar(channel.name, channel.color, size = FlesTheme.icon.leading, icon = folderIcon(channel.icon)) },
        trailing = if (hasChildren && onToggleExpand != null) {
            {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = if (expanded) "Recolher subpastas" else "Mostrar subpastas",
                            role = Role.Button,
                            onClick = onToggleExpand
                        )
                        .defaultMinSize(minWidth = FlesTheme.icon.touch, minHeight = FlesTheme.icon.touch)
                        .padding(start = FlesTheme.space.md),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$childCount", color = muted, style = MaterialTheme.typography.bodySmall)
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = if (expanded) "Recolher subpastas" else "Mostrar subpastas",
                        tint = muted,
                        modifier = Modifier.size(FlesTheme.icon.regular).rotate(chevronRotation)
                    )
                }
            }
        } else null
    )
}

@Composable
fun ToggleHiddenMenuItem(hidden: Boolean, onClick: () -> Unit) {
    AppMenuItem(
        icon = if (hidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
        label = if (hidden) "Mostrar de novo" else "Ocultar",
        onClick = onClick
    )
}

@Composable
fun HiddenFoldersRow(count: Int, onClick: () -> Unit) {
    val colors = FlesTheme.colors
    AppListRow(
        title = "Ocultas",
        onClick = onClick,
        leading = { LeadingIcon(Icons.Filled.VisibilityOff, tone = Tone(colors.card, colors.mutedForeground), circle = true) },
        trailing = {
            Text("$count", color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
            Icon(Icons.Filled.ChevronRight, null, tint = colors.mutedForeground, modifier = Modifier.size(FlesTheme.icon.regular))
        }
    )
}

@Composable
fun RenameChannelDialog(
    currentName: String,
    onClose: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    val canSave = name.trim().isNotBlank() && name.trim() != currentName
    AppDialog(
        title = "Renomear pasta",
        onDismiss = onClose,
        confirmLabel = "Salvar",
        confirmEnabled = canSave,
        onConfirm = { onConfirm(name.trim()) }
    ) {
        AppInput(
            name,
            { name = it },
            "Nome da pasta",
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSave) onConfirm(name.trim()) })
        )
    }
}
