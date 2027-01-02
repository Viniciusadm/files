package com.archieapps.relay.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.deleteMessage
import com.archieapps.relay.ui.model.deleteTitle
import com.archieapps.relay.ui.model.keepVisible
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha

private const val SELECTION_FADE_MS = 120

class Selection(
    val ids: Set<String>,
    val toggle: (String) -> Unit,
    val clear: () -> Unit
) {
    val active: Boolean get() = ids.isNotEmpty()
    operator fun contains(id: String): Boolean = id in ids
}

@Composable
fun rememberSelection(visibleIds: Set<String>): Selection {
    var stored by remember { mutableStateOf(emptySet<String>()) }
    val ids = keepVisible(stored, visibleIds)
    SideEffect { stored = keepVisible(stored, visibleIds) }
    return Selection(
        ids = ids,
        toggle = { id -> stored = if (id in stored) stored - id else stored + id },
        clear = { stored = emptySet() }
    )
}

data class SelectionAction(
    val icon: ImageVector,
    val label: String,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

data class SelectionBar(
    val title: String,
    val actions: List<SelectionAction>,
    val menu: List<SelectionAction> = emptyList()
)

private class LastBar(var value: SelectionBar?)

@Composable
fun SelectableHeader(bar: SelectionBar?, onClose: () -> Unit, header: @Composable () -> Unit) {
    val active = bar != null
    val last = remember { LastBar(bar) }
    if (bar != null) last.value = bar
    BackHandler(enabled = active, onBack = onClose)
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = if (active) Modifier.clearAndSetSemantics {} else Modifier) { header() }
        AnimatedVisibility(
            visible = active,
            modifier = Modifier.matchParentSize(),
            enter = fadeIn(tween(SELECTION_FADE_MS)),
            exit = fadeOut(tween(SELECTION_FADE_MS))
        ) {
            last.value?.let { SelectionActionBar(it, enabled = active, onClose = onClose) }
        }
    }
}

@Composable
private fun SelectionActionBar(bar: SelectionBar, enabled: Boolean, onClose: () -> Unit) {
    val colors = FlesTheme.colors
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) {}
            .padding(ScreenHeaderPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalHeaderAction provides true) {
            IconButtonBox(Icons.Filled.Close, onClick = { if (enabled) onClose() }, iconSize = 22.dp, contentDescription = "Cancelar seleção")
            Spacer(Modifier.width(12.dp))
            Text(
                bar.title,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.foreground,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                bar.actions.forEach { action ->
                    IconButtonBox(action.icon, onClick = { if (enabled) action.onClick() }, iconSize = 22.dp, contentDescription = action.label)
                }
                if (bar.menu.isNotEmpty()) SelectionMenu(bar.menu, enabled)
            }
        }
    }
}

@Composable
private fun SelectionMenu(items: List<SelectionAction>, enabled: Boolean) {
    val colors = FlesTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        IconButtonBox(Icons.Filled.MoreVert, onClick = { open = enabled }, iconSize = 22.dp, contentDescription = "Mais ações")
        DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
            items.forEach { item ->
                val tint = if (item.destructive) colors.destructive else colors.foreground
                DropdownMenuItem(
                    text = { Text(item.label, color = tint) },
                    leadingIcon = { Icon(item.icon, null, tint = tint) },
                    onClick = {
                        open = false
                        item.onClick()
                    }
                )
            }
        }
    }
}

@Composable
fun SelectionCheck(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val alpha by animateFloatAsState(if (selected) 1f else 0f, tween(SELECTION_FADE_MS), label = "selectionCheck")
    if (alpha == 0f) return
    Box(
        modifier = modifier
            .alpha(alpha)
            .size(size)
            .clip(CircleShape)
            .background(FlesTheme.colors.primaryFill)
            .border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.Check, null, modifier = Modifier.size(size * 0.66f), tint = Color.White)
    }
}

@Composable
fun selectionTint(selected: Boolean): Color {
    val primary = FlesTheme.colors.primary
    val color by animateColorAsState(primary.withAlpha(if (selected) 0.12f else 0f), tween(SELECTION_FADE_MS), label = "selectionTint")
    return color
}

@Composable
fun Modifier.hiddenWhileSelecting(selectionMode: Boolean): Modifier {
    val alpha by animateFloatAsState(if (selectionMode) 0f else 1f, tween(SELECTION_FADE_MS), label = "selectionHidden")
    return alpha(alpha).then(if (selectionMode) Modifier.clearAndSetSemantics {} else Modifier)
}

fun Modifier.selectableItem(selectionMode: Boolean, selected: Boolean): Modifier =
    if (selectionMode) semantics { this.selected = selected } else this

@Composable
fun rememberFileSelectionBar(
    selection: Selection,
    moveChannels: List<Channel>,
    onDelete: (List<String>) -> Unit,
    onMove: (List<String>, String) -> Unit
): SelectionBar? {
    var moveOpen by remember(selection.active) { mutableStateOf(false) }
    var deleteOpen by remember(selection.active) { mutableStateOf(false) }
    if (!selection.active) return null
    val count = selection.ids.size
    if (moveOpen) {
        MoveMessageDialog(
            channels = moveChannels,
            onClose = { moveOpen = false },
            onMove = { folderId ->
                onMove(selection.ids.toList(), folderId)
                selection.clear()
            }
        )
    }
    if (deleteOpen) {
        ConfirmDeleteDialog(
            title = deleteTitle(folders = 0, files = count),
            message = deleteMessage(folders = 0, nested = 0, files = count),
            onClose = { deleteOpen = false },
            onConfirm = {
                onDelete(selection.ids.toList())
                selection.clear()
            }
        )
    }
    return SelectionBar(
        title = if (count == 1) "1 selecionado" else "$count selecionados",
        actions = listOf(
            SelectionAction(Icons.Filled.DriveFileMove, "Mover") { moveOpen = true },
            SelectionAction(Icons.Filled.Delete, "Excluir", destructive = true) { deleteOpen = true }
        )
    )
}
