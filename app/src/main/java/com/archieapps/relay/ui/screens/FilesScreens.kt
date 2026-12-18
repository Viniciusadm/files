package com.archieapps.relay.ui.screens

import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.components.ConfirmDeleteDialog
import com.archieapps.relay.ui.components.MoveMessageDialog
import com.archieapps.relay.ui.components.LocalFileActions
import com.archieapps.relay.ui.components.ScreenHeader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.components.FileDetailsDialog
import com.archieapps.relay.ui.components.FileGridCard
import com.archieapps.relay.ui.components.FileListRow
import com.archieapps.relay.ui.components.FilesToolbar
import com.archieapps.relay.ui.components.FilesViewMode
import com.archieapps.relay.ui.components.GalleryFolderCard
import com.archieapps.relay.ui.components.GalleryFolderGroup
import com.archieapps.relay.ui.components.IconButtonBox
import com.archieapps.relay.ui.components.MediaPagerOverlay
import com.archieapps.relay.ui.model.FileItem
import com.archieapps.relay.ui.model.FileKind
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.viewmodel.FilesUiState
import com.archieapps.relay.ui.viewmodel.GalleryGroupMode
import java.io.File

@Composable
fun GalleryScreen(
    state: FilesUiState,
    allChannels: List<Channel>,
    onToggleSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBulkDelete: () -> Unit,
    onBulkMove: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onQueryChange: (String) -> Unit,
    onModeChange: (FilesViewMode) -> Unit,
    onFavoritesToggle: () -> Unit,
    onKindChange: (com.archieapps.relay.ui.model.FileKind?) -> Unit,
    onGroupModeChange: (GalleryGroupMode) -> Unit,
    onSelectGalleryFolder: (String?) -> Unit,
    onEnsureLocalFile: suspend (FileItem) -> File,
    onOpenFile: suspend (FileItem, File) -> Unit,
    onRetry: () -> Unit = {}
) {
    val colors = FlesTheme.colors
    var selectedFile by remember { mutableStateOf<FileItem?>(null) }
    var bulkMoveOpen by remember { mutableStateOf(false) }
    var bulkDeleteConfirm by remember { mutableStateOf(false) }
    val fileActions = LocalFileActions.current
    val selectionMode = state.selectionMode
    val selectedIds = state.selectedIds
    BackHandler(enabled = selectionMode) { onClearSelection() }

    val folderGroups = remember(state.files) {
        state.files
            .filter { it.kind == FileKind.Image || it.kind == FileKind.Video }
            .groupBy { it.folderId }
            .map { (folderId, items) ->
                GalleryFolderGroup(
                    folderId = folderId,
                    folderName = items.firstOrNull()?.folderName?.takeIf { it.isNotBlank() } ?: "Sem pasta",
                    count = items.size,
                    cover = items.first()
                )
            }
            .sortedByDescending { it.cover.createdAt }
    }

    val selectedFolderId = state.selectedGalleryFolderId
    val selectedFolderName = remember(selectedFolderId, folderGroups) {
        folderGroups.firstOrNull { it.folderId == selectedFolderId }?.folderName
    }
    val drillInFiles = remember(state.files, selectedFolderId) {
        val media = state.files.filter { it.kind == FileKind.Image || it.kind == FileKind.Video }
        if (selectedFolderId == null) media
        else media.filter { it.folderId == selectedFolderId }
    }

    BackHandler(enabled = selectedFolderId != null) { onSelectGalleryFolder(null) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        if (selectionMode) {
            SelectionActionBar(
                count = selectedIds.size,
                onClose = onClearSelection,
                onDelete = { bulkDeleteConfirm = true },
                onMove = { bulkMoveOpen = true }
            )
        } else {
        GalleryHeader(
            title = selectedFolderName ?: "Galeria",
            showBack = selectedFolderId != null,
            onBack = { onSelectGalleryFolder(null) },
            onOpenSettings = onOpenSettings
        )
        FilesToolbar(
            query = state.query,
            onQueryChange = onQueryChange,
            mode = state.mode,
            onModeChange = onModeChange,
            favoritesOnly = state.favoritesOnly,
            onFavoritesToggle = onFavoritesToggle,
            activeKind = state.activeKind,
            onKindChange = onKindChange,
            galleryGroupMode = state.galleryGroupMode,
            onGroupModeChange = onGroupModeChange,
            showGroupToggle = selectedFolderId == null,
        )
        }

        val showingFolders = selectedFolderId == null && state.galleryGroupMode == GalleryGroupMode.Folders

        if (state.loading) {
            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        } else if (state.error != null) {
            EmptyState(title = "Erro ao carregar", description = state.error, icon = Icons.Filled.ErrorOutline, modifier = Modifier.fillMaxSize(), actionLabel = "Tentar de novo", onAction = onRetry)
        } else if (showingFolders) {
            if (folderGroups.isEmpty()) {
                EmptyState(title = "Nenhuma foto ou vídeo", description = "Imagens e vídeos enviados às suas pastas aparecem aqui.", icon = Icons.Filled.PhotoLibrary, modifier = Modifier.fillMaxSize())
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(folderGroups, key = { it.folderId }) { group ->
                        GalleryFolderCard(
                            group = group,
                            onEnsureLocalFile = onEnsureLocalFile,
                            onClick = { onSelectGalleryFolder(group.folderId) }
                        )
                    }
                }
            }
        } else if (drillInFiles.isEmpty()) {
            EmptyState(title = "Nenhuma foto ou vídeo", description = "Imagens e vídeos enviados às suas pastas aparecem aqui.", icon = Icons.Filled.PhotoLibrary, modifier = Modifier.fillMaxSize())
        } else if (state.mode == FilesViewMode.Grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(drillInFiles, key = { it.id }) { file ->
                    FileGridCard(
                        file = file,
                        onEnsureLocalFile = onEnsureLocalFile,
                        onClick = { if (selectionMode) onToggleSelection(file.id) else selectedFile = file },
                        onLongClick = { onToggleSelection(file.id) },
                        selected = selectedIds.contains(file.id),
                        selectionMode = selectionMode,
                        onDelete = fileActions?.let { { it.onDelete(file) } },
                        onMove = fileActions?.let { { it.onMove(file) } },
                        onToggleFavorite = fileActions?.let { { it.onToggleFavorite(file) } },
                        onRename = fileActions?.let { { it.onRename(file) } }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(drillInFiles, key = { it.id }) { file ->
                    FileListRow(
                        file = file,
                        onClick = { if (selectionMode) onToggleSelection(file.id) else selectedFile = file },
                        onLongClick = { onToggleSelection(file.id) },
                        selected = selectedIds.contains(file.id),
                        selectionMode = selectionMode,
                        onDelete = fileActions?.let { { it.onDelete(file) } },
                        onMove = fileActions?.let { { it.onMove(file) } },
                        onToggleFavorite = fileActions?.let { { it.onToggleFavorite(file) } },
                        onRename = fileActions?.let { { it.onRename(file) } }
                    )
                }
            }
        }
    }
    if (bulkMoveOpen) {
        val moveChannels = remember(allChannels) { allChannels.filter { !it.isSecure } }
        MoveMessageDialog(
            channels = moveChannels,
            onClose = { bulkMoveOpen = false },
            onMove = { folderId ->
                bulkMoveOpen = false
                onBulkMove(folderId)
            }
        )
    }

    if (bulkDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "Excluir arquivos?",
            message = (if (selectedIds.size == 1) "1 arquivo será excluído." else "${selectedIds.size} arquivos serão excluídos.") + " Esta ação não pode ser desfeita.",
            onClose = { bulkDeleteConfirm = false },
            onConfirm = onBulkDelete
        )
    }

    selectedFile?.let { file ->
        if (file.kind == FileKind.Image || file.kind == FileKind.Video) {
            val mediaList = remember(drillInFiles) {
                drillInFiles.filter { it.kind == FileKind.Image || it.kind == FileKind.Video }
            }
            val startIndex = remember(file.id, mediaList) {
                mediaList.indexOfFirst { it.id == file.id }.coerceAtLeast(0)
            }
            MediaPagerOverlay(
                files = mediaList,
                initialIndex = startIndex,
                onEnsureLocalFile = onEnsureLocalFile,
                onClose = { selectedFile = null }
            )
        } else {
            FileDetailsDialog(
                file = file,
                onClose = { selectedFile = null },
                onEnsureLocalFile = onEnsureLocalFile,
                onOpenFile = onOpenFile
            )
        }
    }
}

@Composable
private fun GalleryHeader(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ScreenHeader(title, onBack = if (showBack) onBack else null) {
        IconButtonBox(Icons.Filled.Settings, onClick = onOpenSettings, iconSize = 24.dp, contentDescription = "Configurações")
    }
}
