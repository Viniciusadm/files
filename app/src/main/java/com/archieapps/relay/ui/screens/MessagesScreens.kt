package com.archieapps.relay.ui.screens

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
    onRetry: () -> Unit = {}
) {
    val colors = FlesTheme.colors
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Channel?>(null) }
    var deleteTarget by remember { mutableStateOf<Channel?>(null) }
    var subfolderTarget by remember { mutableStateOf<Channel?>(null) }
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(BorderStroke(0.5.dp, colors.border))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Message, null, tint = colors.mutedForeground)
                Spacer(Modifier.width(6.dp))
                Text("Conversas", color = colors.mutedForeground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            IconButtonBox(Icons.Filled.Settings, onClick = onOpenSettings, contentDescription = "Configurações")
        }
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            SharedSearchBar(
                query = query,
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
            UiState.Empty -> EmptyState(title = "Sem conversas", description = null, icon = Icons.Filled.Message, modifier = Modifier.fillMaxSize())
            is UiState.Error -> EmptyState(title = "Erro ao carregar", description = state.message, icon = Icons.Filled.ErrorOutline, modifier = Modifier.fillMaxSize(), actionLabel = "Tentar de novo", onAction = onRetry)
            is UiState.Success -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 96.dp)
            ) {
                renderChannelNodes(
                    nodes = buildChannelTree(state.data),
                    depth = 0,
                    expandedMap = expandedMap,
                    onThreadClick = onThreadClick,
                    onCreateSubfolderRequest = { subfolderTarget = it },
                    onRenameRequest = { renameTarget = it },
                    onDeleteRequest = { deleteTarget = it }
                )
            }
        }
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
    onRetry: () -> Unit = {}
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
                        onMenuClick = onOpenSettings,
                        onBack = onBack,
                        onCreateSubfolderClick = { createSubfolderOpen = true },
                        onRenameClick = { renameOpen = true },
                        onDeleteClick = onDeleteThread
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

private fun LazyListScope.renderChannelNodes(
    nodes: List<ChannelTreeNode>,
    depth: Int,
    expandedMap: SnapshotStateMap<String, Boolean>,
    onThreadClick: (String) -> Unit,
    onCreateSubfolderRequest: (Channel) -> Unit,
    onRenameRequest: (Channel) -> Unit,
    onDeleteRequest: (Channel) -> Unit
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
                onCreateSubfolder = { onCreateSubfolderRequest(node.channel) },
                onRename = { onRenameRequest(node.channel) },
                onDelete = { onDeleteRequest(node.channel) }
            )
        }
        if (hasChildren && isExpanded) {
            renderChannelNodes(node.children, depth + 1, expandedMap, onThreadClick, onCreateSubfolderRequest, onRenameRequest, onDeleteRequest)
        }
    }
}

@Composable
fun EmptyThreadScreen() {
    EmptyState(
        title = "Selecione uma conversa",
        description = "Escolha uma pasta para abrir.",
        icon = Icons.Filled.Message,
        modifier = Modifier.fillMaxSize()
    )
}
