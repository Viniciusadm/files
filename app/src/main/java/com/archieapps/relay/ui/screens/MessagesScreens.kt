package com.archieapps.relay.ui.screens

import com.archieapps.relay.ui.components.HiddenFoldersRow
import com.archieapps.relay.ui.model.canToggleHidden
import com.archieapps.relay.ui.model.hiddenFolderIds
import com.archieapps.relay.ui.components.ScreenHeader
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.components.ChatHeader
import com.archieapps.relay.ui.components.Composer
import com.archieapps.relay.ui.components.ConfirmDeleteChannelDialog
import com.archieapps.relay.ui.components.CreateChannelDialog
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.components.FolderListItem
import com.archieapps.relay.ui.components.IconButtonBox
import com.archieapps.relay.ui.components.MessageList
import com.archieapps.relay.ui.components.RenameChannelDialog
import com.archieapps.relay.ui.components.SharedSearchBar
import com.archieapps.relay.ui.components.ChannelTreeNode
import com.archieapps.relay.ui.components.buildChannelTree
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.Attachment
import com.archieapps.relay.ui.model.PendingAttachment
import com.archieapps.relay.ui.state.UiState
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.data.repository.AttachmentIo
import com.archieapps.relay.ui.viewmodel.ThreadUiState
import com.archieapps.relay.ui.viewmodel.ThreadActionState
import java.io.File

@Composable
fun MessagesScreen(
    state: UiState<List<Channel>>,
    expandedMap: SnapshotStateMap<String, Boolean>,
    onOpenSettings: () -> Unit,
    onThreadClick: (String) -> Unit,
    onNavigateSearch: (String) -> Unit,
    onRenameChannel: (String, String) -> Unit = { _, _ -> },
    onDeleteChannel: (String) -> Unit = {},
    onCreateSubfolder: (String, String, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    secureEnabled: Boolean = false,
    onCreateChannel: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onToggleHidden: (Channel) -> Unit = {},
    onOpenHidden: () -> Unit = {},
    onRetry: () -> Unit = {}
) {
    val colors = FlesTheme.colors
    var query by remember { mutableStateOf("") }
    var createOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Channel?>(null) }
    var deleteTarget by remember { mutableStateOf<Channel?>(null) }
    var subfolderTarget by remember { mutableStateOf<Channel?>(null) }
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        ScreenHeader("Pastas") {
            IconButtonBox(Icons.Filled.CreateNewFolder, onClick = { createOpen = true }, iconSize = 24.dp, contentDescription = "Nova pasta")
            IconButtonBox(Icons.Filled.Settings, onClick = onOpenSettings, iconSize = 24.dp, contentDescription = "Configurações")
        }
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            SharedSearchBar(
                query = query,
                placeholder = "Buscar pastas e mensagens",
                onQueryChange = {
                    query = it
                    if (it.trim().length >= 2) onNavigateSearch(it.trim())
                }
            )
        }
        when (state) {
            UiState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
            UiState.Empty -> EmptyState(title = "Nenhuma pasta ainda", description = "Crie uma pasta para guardar notas, listas e arquivos.", icon = Icons.Filled.FolderOpen, modifier = Modifier.fillMaxSize(), actionLabel = "Nova pasta", onAction = { createOpen = true })
            is UiState.Error -> EmptyState(title = "Erro ao carregar", description = state.message, icon = Icons.Filled.ErrorOutline, modifier = Modifier.fillMaxSize(), actionLabel = "Tentar de novo", onAction = onRetry)
            is UiState.Success -> {
                val hiddenIds = remember(state.data) { hiddenFolderIds(state.data) }
                val visibleNodes = remember(state.data, hiddenIds) { buildChannelTree(state.data.filter { it.id !in hiddenIds }) }
                val hiddenCount = remember(state.data, hiddenIds) { buildChannelTree(state.data.filter { it.id in hiddenIds }).size }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp)
                ) {
                    renderChannelNodes(
                        nodes = visibleNodes,
                        depth = 0,
                        expandedMap = expandedMap,
                        onThreadClick = onThreadClick,
                        onCreateSubfolderRequest = { subfolderTarget = it },
                        onRenameRequest = { renameTarget = it },
                        onDeleteRequest = { deleteTarget = it },
                        canToggleHidden = { canToggleHidden(it, hiddenIds) },
                        onToggleHiddenRequest = onToggleHidden
                    )
                    if (hiddenCount > 0) {
                        item(key = "hidden-folders") { HiddenFoldersRow(count = hiddenCount, onClick = onOpenHidden) }
                    }
                }
            }
        }
    }
    if (createOpen) {
        CreateChannelDialog(
            secureEnabled = secureEnabled,
            onClose = { createOpen = false },
            onCreate = { name, icon, color, isSecure ->
                onCreateChannel(name, icon, color, isSecure)
                createOpen = false
            }
        )
    }
    renameTarget?.let { target ->
        RenameChannelDialog(
            currentName = target.name,
            onClose = { renameTarget = null },
            onConfirm = { newName ->
                onRenameChannel(target.id, newName)
                renameTarget = null
            }
        )
    }
    deleteTarget?.let { target ->
        ConfirmDeleteChannelDialog(
            onClose = { deleteTarget = null },
            onConfirm = {
                onDeleteChannel(target.id)
                deleteTarget = null
            }
        )
    }
    subfolderTarget?.let { target ->
        CreateChannelDialog(
            secureEnabled = false,
            title = "Nova subpasta",
            confirmLabel = "Criar subpasta",
            secureOptionVisible = false,
            initialSecure = target.isSecure,
            onClose = { subfolderTarget = null },
            onCreate = { name, icon, color, isSecure ->
                onCreateSubfolder(target.id, name, icon, color, isSecure)
                subfolderTarget = null
            }
        )
    }
}

@Composable
fun ThreadScreen(
    state: UiState<ThreadUiState>,
    action: ThreadActionState,
    channels: List<Channel>,
    attachmentIo: AttachmentIo,
    keyConfigured: Boolean,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onDeleteThread: () -> Unit,
    onRenameThread: (String) -> Unit,
    onCreateSubfolder: (String, String, String, Boolean) -> Unit,
    onSend: (String, List<PendingAttachment>) -> Unit,
    onCreateList: (String, List<String>) -> Unit,
    onConfigureKey: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onMoveMessage: (String, String) -> Unit,
    onToggleListItem: (String, String) -> Unit,
    onAddListItem: (String, String) -> Unit,
    onUpdateListItem: (String, String, String) -> Unit,
    onDeleteListItem: (String, String) -> Unit,
    onReorderListItems: (String, List<String>) -> Unit,
    onRetryUpload: (String) -> Unit,
    onCancelUpload: (String) -> Unit,
    onDownload: suspend (Attachment) -> File,
    onRetry: () -> Unit = {},
    hidden: Boolean = false,
    onToggleHidden: (() -> Unit)? = null
) {
    var createSubfolderOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize().background(FlesTheme.colors.chatBg)) {
        when (state) {
            UiState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = FlesTheme.colors.primary)
            }
            UiState.Empty -> EmptyThreadScreen()
            is UiState.Error -> EmptyState(title = "Erro ao carregar", description = state.message, icon = Icons.Filled.ErrorOutline, modifier = Modifier.fillMaxSize(), actionLabel = "Tentar de novo", onAction = onRetry)
            is UiState.Success -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    ChatHeader(
                        channel = state.data.channel,
                        itemCount = state.data.messages.size,
                        onBack = onBack,
                        onCreateSubfolderClick = { createSubfolderOpen = true },
                        onRenameClick = { renameOpen = true },
                        onDeleteClick = onDeleteThread,
                        hidden = hidden,
                        onToggleHidden = onToggleHidden
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        MessageList(
                            messages = state.data.messages,
                            folderId = state.data.channel.id,
                            channels = channels,
                            modifier = Modifier.fillMaxSize(),
                            bottomPadding = 16.dp,
                            onToggleFavorite = onToggleFavorite,
                            onDelete = onDeleteMessage,
                            onMove = onMoveMessage,
                            onToggleListItem = onToggleListItem,
                            onAddListItem = onAddListItem,
                            onUpdateListItem = onUpdateListItem,
                            onDeleteListItem = onDeleteListItem,
                            onReorderListItems = onReorderListItems,
                            onRetryUpload = onRetryUpload,
                            onCancelUpload = onCancelUpload,
                            onDownload = onDownload
                        )
                    }
                    Composer(
                        folderId = state.data.channel.id,
                        keyConfigured = keyConfigured,
                        attachmentIo = attachmentIo,
                        sending = action.sending,
                        onSend = onSend,
                        onCreateList = onCreateList,
                        onConfigureKey = onConfigureKey,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                    )
                }
                if (createSubfolderOpen) {
                    CreateChannelDialog(
                        secureEnabled = false,
                        title = "Nova subpasta",
                        confirmLabel = "Criar subpasta",
                        secureOptionVisible = false,
                        initialSecure = state.data.channel.isSecure,
                        onClose = { createSubfolderOpen = false },
                        onCreate = { name, icon, color, isSecure ->
                            onCreateSubfolder(name, icon, color, isSecure)
                            createSubfolderOpen = false
                        }
                    )
                }
                if (renameOpen) {
                    RenameChannelDialog(
                        currentName = state.data.channel.name,
                        onClose = { renameOpen = false },
                        onConfirm = { newName ->
                            onRenameThread(newName)
                            renameOpen = false
                        }
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.renderChannelNodes(
    nodes: List<ChannelTreeNode>,
    depth: Int,
    expandedMap: SnapshotStateMap<String, Boolean>,
    onThreadClick: (String) -> Unit,
    onCreateSubfolderRequest: ((Channel) -> Unit)? = null,
    onRenameRequest: ((Channel) -> Unit)? = null,
    onDeleteRequest: ((Channel) -> Unit)? = null,
    canToggleHidden: (Channel) -> Boolean = { false },
    onToggleHiddenRequest: (Channel) -> Unit = {},
    onOpenFilesRequest: ((Channel) -> Unit)? = null
) {
    nodes.forEach { node ->
        val id = node.channel.id
        val hasChildren = node.children.isNotEmpty()
        val isExpanded = expandedMap[id] == true
        item(key = id) {
            FolderListItem(
                channel = node.channel,
                active = false,
                depth = depth,
                hasChildren = hasChildren,
                expanded = isExpanded,
                childCount = node.children.size,
                onToggleExpand = if (hasChildren) ({
                    expandedMap[id] = !(expandedMap[id] ?: false)
                }) else null,
                onClick = { onThreadClick(id) },
                onCreateSubfolder = onCreateSubfolderRequest?.let { { it(node.channel) } },
                onRename = onRenameRequest?.let { { it(node.channel) } },
                onDelete = onDeleteRequest?.let { { it(node.channel) } },
                onOpenFiles = onOpenFilesRequest?.let { { it(node.channel) } },
                onToggleHidden = if (canToggleHidden(node.channel)) ({ onToggleHiddenRequest(node.channel) }) else null
            )
        }
        if (hasChildren && isExpanded) {
            renderChannelNodes(node.children, depth + 1, expandedMap, onThreadClick, onCreateSubfolderRequest, onRenameRequest, onDeleteRequest, canToggleHidden, onToggleHiddenRequest, onOpenFilesRequest)
        }
    }
}

@Composable
fun EmptyThreadScreen() {
    EmptyState(
        title = "Pasta não encontrada",
        description = "Ela pode ter sido excluída em outro dispositivo.",
        icon = Icons.Filled.Message,
        modifier = Modifier.fillMaxSize()
    )
}
