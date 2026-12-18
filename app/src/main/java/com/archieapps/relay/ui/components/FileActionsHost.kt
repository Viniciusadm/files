package com.archieapps.relay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.FileItem

class FileMenuActions(
    val onRename: (FileItem) -> Unit,
    val onMove: (FileItem) -> Unit,
    val onDelete: (FileItem) -> Unit,
    val onToggleFavorite: (FileItem) -> Unit
)

val LocalFileActions = staticCompositionLocalOf<FileMenuActions?> { null }

@Composable
fun FileActionsHost(
    channels: List<Channel>,
    currentFolderId: String?,
    onDelete: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRename: (String, String) -> Unit,
    content: @Composable () -> Unit
) {
    var moveTarget by remember { mutableStateOf<FileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<FileItem?>(null) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    val favorite by rememberUpdatedState(onToggleFavorite)
    val actions = remember {
        FileMenuActions(
            onRename = { renameTarget = it },
            onMove = { moveTarget = it },
            onDelete = { deleteTarget = it },
            onToggleFavorite = { favorite(it.id) }
        )
    }

    CompositionLocalProvider(LocalFileActions provides actions) {
        content()
    }

    moveTarget?.let { file ->
        val from = file.folderId.ifBlank { currentFolderId.orEmpty() }
        val options = remember(channels, from) { channels.filter { !it.isSecure && it.id != from } }
        MoveMessageDialog(
            channels = options,
            onClose = { moveTarget = null },
            onMove = { folderId ->
                moveTarget = null
                onMove(file.id, folderId)
            }
        )
    }

    deleteTarget?.let { file ->
        ConfirmDeleteDialog(
            title = "Excluir arquivo?",
            message = "\"${file.name}\" será excluído. Esta ação não pode ser desfeita.",
            onClose = { deleteTarget = null },
            onConfirm = { onDelete(file.id) }
        )
    }

    renameTarget?.let { file ->
        RenameFileDialog(
            initialName = file.name,
            onClose = { renameTarget = null },
            onConfirm = { newName -> onRename(file.id, newName) }
        )
    }
}

@Composable
fun FileMoreButton(
    file: FileItem,
    modifier: Modifier = Modifier,
    tint: Color,
    background: Color = Color.Transparent,
    size: Dp = 40.dp
) {
    val actions = LocalFileActions.current
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(background)
                .clickable(onClickLabel = "Opções do arquivo", role = Role.Button) { open = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.MoreVert, "Opções do arquivo", tint = tint, modifier = Modifier.size(22.dp))
        }
        FileActionsMenu(
            expanded = open,
            onDismiss = { open = false },
            isFavorite = file.isFavorite,
            onDelete = actions?.let { { it.onDelete(file) } },
            onMove = actions?.let { { it.onMove(file) } },
            onToggleFavorite = actions?.let { { it.onToggleFavorite(file) } },
            onRename = actions?.let { { it.onRename(file) } },
            export = LocalDownloadCenter.current?.let { center -> file.toExport { center.ensure(it) } }
        )
    }
}
