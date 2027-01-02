package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.components.AppListRow
import com.archieapps.relay.ui.components.ConfirmDeleteDialog
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.components.FileDetailsDialog
import com.archieapps.relay.ui.components.FileGridCard
import com.archieapps.relay.ui.components.FileListRow
import com.archieapps.relay.ui.components.FilesViewControls
import com.archieapps.relay.ui.components.FilesViewMode
import com.archieapps.relay.ui.components.FolderActions
import com.archieapps.relay.ui.components.FolderAvatar
import com.archieapps.relay.ui.components.FolderGridCard
import com.archieapps.relay.ui.components.IconButtonBox
import com.archieapps.relay.ui.components.MoveMessageDialog
import com.archieapps.relay.ui.components.RenameFileDialog
import com.archieapps.relay.ui.components.ScreenHeader
import com.archieapps.relay.ui.components.SelectableHeader
import com.archieapps.relay.ui.components.SelectionAction
import com.archieapps.relay.ui.components.SelectionBar
import com.archieapps.relay.ui.components.SharedSearchBar
import com.archieapps.relay.ui.components.folderIcon
import com.archieapps.relay.ui.components.hiddenWhileSelecting
import com.archieapps.relay.ui.components.rememberFileSelectionBar
import com.archieapps.relay.ui.components.rememberFolderSelectionBar
import com.archieapps.relay.ui.components.rememberSelection
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.FileItem
import com.archieapps.relay.ui.model.deleteMessage
import com.archieapps.relay.ui.model.deleteTitle
import com.archieapps.relay.ui.model.hiddenFolderIds
import com.archieapps.relay.ui.model.nestedFolderCount
import com.archieapps.relay.ui.model.parents
import com.archieapps.relay.ui.model.topmostFolders
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.viewmodel.FilesUiState
import java.io.File

@Composable
fun FilesExplorerScreen(
    state: FilesUiState,
    allChannels: List<Channel>,
    onOpenSettings: () -> Unit,
    onBack: (() -> Unit)?,
    onOpenFolder: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onEnsureLocalFile: suspend (FileItem) -> File,
    onOpenFile: suspend (FileItem, File) -> Unit,
    folderActions: FolderActions,
    onBulkDelete: (List<String>) -> Unit = {},
    onBulkMove: (List<String>, String) -> Unit = { _, _ -> },
    onDeleteFile: (String) -> Unit = {},
    onMoveFile: (String, String) -> Unit = { _, _ -> },
    onToggleFavorite: (String) -> Unit = {},
    onRenameFile: (String, String) -> Unit = { _, _ -> },
    onRetry: () -> Unit = {}
) {
    val colors = FlesTheme.colors
    var selectedFile by remember { mutableStateOf<FileItem?>(null) }
    var mode by remember { mutableStateOf(FilesViewMode.List) }
    var fileMoveTarget by remember { mutableStateOf<FileItem?>(null) }
    var fileDeleteTarget by remember { mutableStateOf<FileItem?>(null) }
    var fileRenameTarget by remember { mutableStateOf<FileItem?>(null) }

    val currentFolderId = state.folder?.id
    val isRoot = currentFolderId == null
    val query = state.query.trim()
    val subfolders = remember(allChannels, currentFolderId, query) {
        val hiddenIds = hiddenFolderIds(allChannels)
        val insideHidden = currentFolderId in hiddenIds
        allChannels
            .filter { it.parentId == currentFolderId }
            .filter { insideHidden || it.id !in hiddenIds }
            .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }
    val files = if (isRoot) emptyList() else state.files
    val moveChannels = remember(allChannels, currentFolderId) {
        allChannels.filter { !it.isSecure && it.id != currentFolderId }
    }

    val listShown = !state.loading && state.error == null
    val folderSelection = rememberSelection(
        remember(subfolders, listShown) { if (listShown) subfolders.map { it.id }.toSet() else emptySet() }
    )
    val fileSelection = rememberSelection(
        remember(files, listShown) { if (listShown) files.map { it.id }.toSet() else emptySet() }
    )
    val selectionMode = folderSelection.active || fileSelection.active
    val folderBar = rememberFolderSelectionBar(folderSelection, allChannels, folderActions, offerOpenFiles = false)
    val fileBar = rememberFileSelectionBar(fileSelection, moveChannels, onDelete = onBulkDelete, onMove = onBulkMove)
    val mixed = folderSelection.active && fileSelection.active
    var mixedDeleteOpen by remember(mixed) { mutableStateOf(false) }
    val selectionBar = if (mixed) {
        SelectionBar(
            title = "${folderSelection.ids.size + fileSelection.ids.size} selecionados",
            actions = listOf(SelectionAction(Icons.Filled.Delete, "Excluir", destructive = true) { mixedDeleteOpen = true })
        )
    } else {
        folderBar ?: fileBar
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        SelectableHeader(
            bar = selectionBar,
            onClose = {
                folderSelection.clear()
                fileSelection.clear()
            }
        ) {
            ExplorerHeader(
                folder = state.folder,
                onOpenSettings = onOpenSettings,
                onBack = onBack
            )
        }
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = FlesTheme.space.screen, vertical = 8.dp)) {
            SharedSearchBar(
                query = state.query,
                onQueryChange = onQueryChange,
                placeholder = if (isRoot) "Buscar pasta" else "Buscar nesta pasta"
            )
        }
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = FlesTheme.space.screen).padding(bottom = 8.dp)) {
            FilesViewControls(mode = mode, onModeChange = { mode = it })
        }
        if (state.loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        } else if (state.error != null) {
            EmptyState(title = "Erro ao carregar", description = state.error, icon = Icons.Filled.ErrorOutline, modifier = Modifier.fillMaxSize(), actionLabel = "Tentar de novo", onAction = onRetry)
        } else if (subfolders.isEmpty() && files.isEmpty()) {
            EmptyState(
                title = if (isRoot) "Sem pastas por aqui" else "Pasta vazia",
                description = null,
                icon = Icons.Filled.FolderOpen,
                modifier = Modifier.fillMaxSize()
            )
        } else if (mode == FilesViewMode.Grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = FlesTheme.space.screen, end = FlesTheme.space.screen, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                gridItems(subfolders, key = { "f-${it.id}" }, span = { GridItemSpan(1) }) { channel ->
                    FolderGridCard(
                        channel = channel,
                        onClick = { if (selectionMode) folderSelection.toggle(channel.id) else onOpenFolder(channel.id) },
                        onLongClick = { folderSelection.toggle(channel.id) },
                        selected = channel.id in folderSelection,
                        selectionMode = selectionMode
                    )
                }
                gridItems(files, key = { "file-${it.id}" }, span = { GridItemSpan(1) }) { file ->
                    FileGridCard(
                        file = file,
                        onEnsureLocalFile = onEnsureLocalFile,
                        onClick = {
                            if (selectionMode) fileSelection.toggle(file.id) else selectedFile = file
                        },
                        onLongClick = { fileSelection.toggle(file.id) },
                        selected = file.id in fileSelection,
                        selectionMode = selectionMode,
                        onDelete = { fileDeleteTarget = file },
                        onMove = { fileMoveTarget = file },
                        onToggleFavorite = { onToggleFavorite(file.id) },
                        onRename = { fileRenameTarget = file }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp)
            ) {
                items(subfolders, key = { "f-${it.id}" }) { channel ->
                    FolderRow(
                        channel = channel,
                        onClick = { if (selectionMode) folderSelection.toggle(channel.id) else onOpenFolder(channel.id) },
                        onLongClick = { folderSelection.toggle(channel.id) },
                        selected = channel.id in folderSelection,
                        selectionMode = selectionMode
                    )
                }
                items(files, key = { "file-${it.id}" }) { file ->
                    FileListRow(
                        file = file,
                        onClick = {
                            if (selectionMode) fileSelection.toggle(file.id) else selectedFile = file
                        },
                        onLongClick = { fileSelection.toggle(file.id) },
                        selected = file.id in fileSelection,
                        selectionMode = selectionMode,
                        onDelete = { fileDeleteTarget = file },
                        onMove = { fileMoveTarget = file },
                        onToggleFavorite = { onToggleFavorite(file.id) },
                        onRename = { fileRenameTarget = file }
                    )
                }
            }
        }
    }
    selectedFile?.let { file ->
        FileDetailsDialog(
            file = file,
            onClose = { selectedFile = null },
            onEnsureLocalFile = onEnsureLocalFile,
            onOpenFile = onOpenFile
        )
    }

    if (mixedDeleteOpen) {
        val folderCount = folderSelection.ids.size
        val fileCount = fileSelection.ids.size
        ConfirmDeleteDialog(
            title = deleteTitle(folders = folderCount, files = fileCount),
            message = deleteMessage(folderCount, nestedFolderCount(folderSelection.ids, allChannels), fileCount),
            onClose = { mixedDeleteOpen = false },
            onConfirm = {
                onBulkDelete(fileSelection.ids.toList())
                folderActions.onDelete(topmostFolders(folderSelection.ids, allChannels.parents()))
                fileSelection.clear()
            }
        )
    }

    fileMoveTarget?.let { file ->
        MoveMessageDialog(
            channels = moveChannels,
            onClose = { fileMoveTarget = null },
            onMove = { folderId ->
                fileMoveTarget = null
                onMoveFile(file.id, folderId)
            }
        )
    }

    fileDeleteTarget?.let { file ->
        ConfirmDeleteDialog(
            title = "Excluir arquivo?",
            message = "\"${file.name}\" será excluído. Esta ação não pode ser desfeita.",
            onClose = { fileDeleteTarget = null },
            onConfirm = { onDeleteFile(file.id) }
        )
    }

    fileRenameTarget?.let { file ->
        RenameFileDialog(
            initialName = file.name,
            onClose = { fileRenameTarget = null },
            onConfirm = { newName -> onRenameFile(file.id, newName) }
        )
    }
}

@Composable
private fun ExplorerHeader(folder: Channel?, onOpenSettings: () -> Unit, onBack: (() -> Unit)?) {
    ScreenHeader(folder?.name ?: "Arquivos", onBack = onBack) {
        IconButtonBox(Icons.Filled.Settings, onClick = onOpenSettings, iconSize = 24.dp, contentDescription = "Configurações")
    }
}

@Composable
private fun FolderRow(
    channel: Channel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selected: Boolean,
    selectionMode: Boolean
) {
    AppListRow(
        title = channel.name,
        onClick = onClick,
        subtitle = "Pasta",
        onLongClick = onLongClick,
        selected = selected,
        selectionMode = selectionMode,
        contentPadding = PaddingValues(start = FlesTheme.space.sm, top = FlesTheme.space.sm, bottom = FlesTheme.space.sm),
        leading = { FolderAvatar(channel.name, channel.color, size = FlesTheme.icon.leading, icon = folderIcon(channel.icon)) },
        trailing = {
            Box(modifier = Modifier.size(FlesTheme.icon.touch).hiddenWhileSelecting(selectionMode), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.ChevronRight, null, tint = FlesTheme.colors.mutedForeground, modifier = Modifier.size(FlesTheme.icon.regular))
            }
        }
    )
}
