package com.archieapps.relay.ui.components

import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.theme.FlesTheme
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
                fontSize = if (size <= 32.dp) 12.sp else 14.sp,
                fontWeight = FontWeight.ExtraBold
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
    val colors = FlesTheme.colors
    Column(
        modifier = modifier
            .shadow(1.dp, RoundedCornerShape(FlesTheme.radius.x2l))
            .clip(RoundedCornerShape(FlesTheme.radius.x2l))
            .background(colors.card)
            .border(1.dp, if (selected) colors.primary else colors.border, RoundedCornerShape(FlesTheme.radius.x2l))
            .selectableItem(selectionMode, selected)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .background(channel.color.copy(alpha = 0.12f)),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            FolderAvatar(channel.name, channel.color, size = 64.dp, icon = folderIcon(channel.icon))
            SelectionCheck(selected, modifier = Modifier.align(Alignment.TopStart).padding(8.dp), size = 28.dp)
        }
        Text(
            channel.name,
            modifier = androidx.compose.ui.Modifier.padding(10.dp),
            color = colors.foreground,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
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
    subtitle: String? = null
) {
    val colors = FlesTheme.colors
    val chevronRotation by animateFloatAsState(targetValue = if (expanded) 90f else 0f, label = "chevron")
    Row(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(FlesTheme.radius.lg))
            .background(if (active) colors.muted else selectionTint(selected))
            .selectableItem(selectionMode, selected)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .fillMaxWidth()
            .height(64.dp)
            .padding(start = (depth * 16).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (depth > 0) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(40.dp)
                    .background(colors.border)
            )
            Spacer(Modifier.width(8.dp))
        }
        Spacer(Modifier.width(12.dp))
        Box(contentAlignment = Alignment.Center) {
            FolderAvatar(channel.name, channel.color, size = 44.dp, icon = folderIcon(channel.icon))
            SelectionCheck(selected)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    channel.name,
                    color = colors.foreground,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Text(
                subtitle ?: channel.lastMessage.ifBlank { "Vazia" },
                color = if (selected) colors.foreground else colors.mutedForeground,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (hasChildren && onToggleExpand != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(FlesTheme.radius.full))
                    .clickable(onClick = onToggleExpand)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$childCount", color = if (selected) colors.foreground else colors.mutedForeground, fontSize = 13.sp)
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = if (expanded) "Recolher subpastas" else "Mostrar subpastas",
                    tint = if (selected) colors.foreground else colors.mutedForeground,
                    modifier = Modifier.size(20.dp).rotate(chevronRotation)
                )
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
fun ToggleHiddenMenuItem(hidden: Boolean, onClick: () -> Unit) {
    val colors = FlesTheme.colors
    DropdownMenuItem(
        text = { Text(if (hidden) "Mostrar de novo" else "Ocultar", color = colors.foreground) },
        leadingIcon = { Icon(if (hidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, null, tint = colors.foreground) },
        onClick = onClick
    )
}

@Composable
fun HiddenFoldersRow(count: Int, onClick: () -> Unit) {
    val colors = FlesTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlesTheme.radius.lg))
            .clickable(onClick = onClick)
            .height(52.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.VisibilityOff, null, tint = colors.mutedForeground, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("Ocultas", modifier = Modifier.weight(1f), color = colors.mutedForeground, fontSize = 14.sp, maxLines = 1)
        Text("$count", color = colors.mutedForeground, fontSize = 13.sp)
        Icon(Icons.Filled.ChevronRight, null, tint = colors.mutedForeground, modifier = Modifier.size(20.dp))
    }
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
