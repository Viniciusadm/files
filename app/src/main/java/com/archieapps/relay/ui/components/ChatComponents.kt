package com.archieapps.relay.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.archieapps.relay.data.repository.AttachmentIo
import com.archieapps.relay.ui.model.Attachment
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.FileItem
import com.archieapps.relay.ui.model.FileKind
import com.archieapps.relay.ui.model.ListItem
import com.archieapps.relay.ui.model.Message
import com.archieapps.relay.ui.model.MessageType
import com.archieapps.relay.ui.model.PendingAttachment
import com.archieapps.relay.ui.model.SyncStatus
import com.archieapps.relay.ui.model.UploadStatus
import com.archieapps.relay.ui.model.hiddenFolderIds
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

private val MEDIA_HEIGHT = 200.dp
private val CHECKLIST_MAX_WIDTH = 520.dp

@Composable
fun ChatHeader(
    channel: Channel,
    itemCount: Int,
    onBack: (() -> Unit)? = null,
    onCreateSubfolderClick: () -> Unit = {},
    onRenameClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    hidden: Boolean = false,
    onToggleHidden: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    ScreenHeader(
        title = channel.name,
        onBack = onBack,
        subtitle = "$itemCount ${if (itemCount == 1) "item" else "itens"}",
        leading = { FolderAvatar(channel.name, channel.color, size = FlesTheme.icon.leading, icon = folderIcon(channel.icon)) }
    ) {
        Box {
            IconButtonBox(Icons.Filled.MoreVert, onClick = { menuOpen = true }, iconSize = 22.dp, contentDescription = "Mais ações")
            AppMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                AppMenuItem(Icons.Filled.CreateNewFolder, "Nova subpasta", onClick = {
                    menuOpen = false
                    onCreateSubfolderClick()
                })
                AppMenuItem(Icons.Filled.Edit, "Renomear", onClick = {
                    menuOpen = false
                    onRenameClick()
                })
                if (onToggleHidden != null) {
                    ToggleHiddenMenuItem(hidden) {
                        menuOpen = false
                        onToggleHidden()
                    }
                }
                AppMenuItem(Icons.Filled.Delete, "Excluir", destructive = true, onClick = {
                    menuOpen = false
                    confirmDelete = true
                })
            }
        }
    }
    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Excluir pasta?",
            message = "A pasta e tudo o que está nela serão removidos. Esta ação não pode ser desfeita.",
            onClose = { confirmDelete = false },
            onConfirm = onDeleteClick
        )
    }
}

@Composable
fun MessageList(
    messages: List<Message>,
    folderId: String,
    channels: List<Channel>,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 16.dp,
    onToggleFavorite: (String) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onToggleListItem: (String, String) -> Unit,
    onAddListItem: (String, String) -> Unit,
    onUpdateListItem: (String, String, String) -> Unit,
    onDeleteListItem: (String, String) -> Unit,
    onReorderListItems: (String, List<String>) -> Unit,
    onRetryUpload: (String) -> Unit,
    onCancelUpload: (String) -> Unit,
    onDownload: suspend (Attachment) -> File
) {
    val colors = FlesTheme.colors
    val groupedMessages = remember(messages) {
        messages.sortedBy { it.createdAt }.groupBy { dayLabel(it.createdAt) }.toList()
    }
    val listItemCount = groupedMessages.sumOf { (_, dayMessages) -> 1 + dayMessages.size }
    val latestMessageId = groupedMessages.lastOrNull()?.second?.lastOrNull()?.id
    val listState = rememberLazyListState()

    LaunchedEffect(folderId, latestMessageId, listItemCount) {
        if (listItemCount > 0) {
            listState.scrollToItem(listItemCount - 1)
        }
    }

    if (messages.isEmpty()) {
        EmptyState(
            title = "Pasta vazia",
            description = "Escreva uma nota, crie uma lista ou anexe arquivos pelo campo abaixo.",
            icon = Icons.Filled.Inbox,
            modifier = modifier.fillMaxSize().background(colors.chatBg)
        )
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier.background(colors.chatBg),
        contentPadding = PaddingValues(top = FlesTheme.space.sm, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)
    ) {
        groupedMessages.forEach { (day, dayMessages) ->
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = FlesTheme.space.xs), contentAlignment = Alignment.Center) {
                    Text(
                        day,
                        modifier = Modifier.clip(CircleShape).background(colors.card).padding(horizontal = FlesTheme.space.md, vertical = FlesTheme.space.xs),
                        color = colors.mutedForeground,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            items(dayMessages, key = { it.id }) { message ->
                MessageBubble(
                    message = message,
                    folderId = folderId,
                    channels = channels,
                    onToggleFavorite = onToggleFavorite,
                    onDelete = onDelete,
                    onMove = onMove,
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
        }
    }
}

@Composable
fun MessageBubble(
    message: Message,
    folderId: String,
    channels: List<Channel>,
    onToggleFavorite: (String) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onToggleListItem: (String, String) -> Unit,
    onAddListItem: (String, String) -> Unit,
    onUpdateListItem: (String, String, String) -> Unit,
    onDeleteListItem: (String, String) -> Unit,
    onReorderListItems: (String, List<String>) -> Unit,
    onRetryUpload: (String) -> Unit,
    onCancelUpload: (String) -> Unit,
    onDownload: suspend (Attachment) -> File
) {
    val colors = FlesTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    var moveOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isList = message.type == MessageType.List
    val shape = RoundedCornerShape(
        topStart = FlesTheme.radius.medium,
        topEnd = FlesTheme.radius.medium,
        bottomEnd = FlesTheme.radius.small,
        bottomStart = FlesTheme.radius.medium
    )
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().padding(horizontal = FlesTheme.space.screen),
        contentAlignment = Alignment.CenterEnd
    ) {
        val width = when {
            isList -> Modifier.widthIn(max = CHECKLIST_MAX_WIDTH).fillMaxWidth()
            message.attachments.isEmpty() -> Modifier.widthIn(max = maxWidth * 0.85f)
            else -> Modifier.widthIn(max = maxWidth * 0.92f)
        }
        Box(
            modifier = width
                .clip(shape)
                .background(colors.bubbleOwn)
                .combinedClickable(onLongClickLabel = "Opções da mensagem", onLongClick = { menuOpen = true }, onClick = {})
        ) {
            Column(
                modifier = Modifier.padding(FlesTheme.space.sm),
                verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)
            ) {
                if (isList) {
                    ListMessageCard(
                        message = message,
                        onToggle = { onToggleListItem(message.id, it) },
                        onAdd = { onAddListItem(message.id, it) },
                        onUpdate = { itemId, text -> onUpdateListItem(message.id, itemId, text) },
                        onRemove = { onDeleteListItem(message.id, it) },
                        onReorder = { onReorderListItems(message.id, it) },
                        onLongPress = { menuOpen = true }
                    )
                } else {
                    if (message.attachments.isNotEmpty()) {
                        AttachmentGrid(
                            attachments = message.attachments,
                            folder = channels.firstOrNull { it.id == folderId },
                            favorite = message.isFavorite,
                            onLongPress = { menuOpen = true },
                            onRetryUpload = { onRetryUpload(message.id) },
                            onCancelUpload = { onCancelUpload(message.id) },
                            onDownload = onDownload
                        )
                    }
                    if (message.content.isNotBlank()) {
                        Text(message.content, color = colors.bubbleOwnForeground, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = FlesTheme.space.xs))
                    }
                    if (message.attachments.isEmpty() && message.type != MessageType.Text && message.content.isBlank()) {
                        Text("Anexo indisponível", color = colors.bubbleOwnMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = FlesTheme.space.xs))
                    }
                }
                message.lastError?.takeIf { it.isNotBlank() }?.let { error ->
                    InlineNotice(error, modifier = Modifier.padding(horizontal = FlesTheme.space.xs), onBubble = true, filled = false)
                }
                Row(
                    modifier = Modifier.align(Alignment.End).padding(horizontal = FlesTheme.space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.xs)
                ) {
                    if (message.isFavorite) {
                        Icon(Icons.Filled.Star, "Favorita", modifier = Modifier.size(FlesTheme.icon.inline), tint = colors.bubbleOwnMuted)
                    }
                    Text(formatTime(message.createdAt), color = colors.bubbleOwnMuted, style = MaterialTheme.typography.labelSmall)
                    SyncIcon(message.syncStatus, tint = colors.bubbleOwnMuted)
                }
            }
            MessageMenu(
                open = menuOpen,
                isFavorite = message.isFavorite,
                onDismiss = { menuOpen = false },
                onFavorite = { onToggleFavorite(message.id) },
                onDelete = { confirmDelete = true },
                onMove = { moveOpen = true },
                exports = message.attachments.map { it.toExport(onDownload) }
            )
        }
    }
    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Excluir mensagem?",
            message = "A mensagem e os anexos dela serão removidos.",
            onClose = { confirmDelete = false },
            onConfirm = { onDelete(message.id) }
        )
    }
    if (moveOpen) {
        MoveMessageDialog(
            channels = channels.filter { it.id != folderId },
            onClose = { moveOpen = false },
            onMove = {
                moveOpen = false
                onMove(message.id, it)
            }
        )
    }
}

@Composable
private fun MessageMenu(
    open: Boolean,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    exports: List<ExportFile>
) {
    val exporter = rememberFileExporter()
    var saving by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val exporting = saving || sharing
    AppMenu(expanded = open, onDismiss = onDismiss) {
        FavoriteMenuItem(isFavorite, onClick = {
            onDismiss()
            onFavorite()
        })
        if (exports.isNotEmpty()) {
            AppMenuItem(Icons.Filled.Download, "Salvar no celular", busy = saving, enabled = !exporting, onClick = {
                saving = true
                exporter.save(exports) {
                    saving = false
                    onDismiss()
                }
            })
            AppMenuItem(Icons.Filled.Share, "Compartilhar", busy = sharing, enabled = !exporting, onClick = {
                sharing = true
                exporter.share(exports) {
                    sharing = false
                    onDismiss()
                }
            })
        }
        AppMenuItem(Icons.Filled.DriveFileMove, "Mover", onClick = {
            onDismiss()
            onMove()
        })
        AppMenuItem(Icons.Filled.Delete, "Excluir", destructive = true, onClick = {
            onDismiss()
            onDelete()
        })
    }
}

@Composable
fun AttachmentGrid(
    attachments: List<Attachment>,
    onRetryUpload: () -> Unit,
    folder: Channel? = null,
    favorite: Boolean = false,
    onLongPress: () -> Unit = {},
    onCancelUpload: () -> Unit,
    onDownload: suspend (Attachment) -> File
) {
    if (attachments.isEmpty()) return
    val media = attachments.filter { it.kind == FileKind.Image || it.kind == FileKind.Video }
    val docs = attachments.filter { it.kind != FileKind.Image && it.kind != FileKind.Video }
    val uploading = attachments.filter { it.uploadStatus != UploadStatus.Uploaded }
    var albumOpen by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)) {
        if (media.size == 1) {
            SingleMedia(media[0], onEnsureLocal = onDownload, onOpen = { viewerIndex = 0 }, onLongPress = onLongPress)
        } else if (media.size > 1) {
            MediaCollage(media = media, onEnsureLocal = onDownload, onOpen = { albumOpen = true }, onLongPress = onLongPress)
        }
        val mediaUploading = media.filter { it.uploadStatus != UploadStatus.Uploaded }
        if (mediaUploading.isNotEmpty()) UploadProgress(mediaUploading, Modifier.padding(horizontal = FlesTheme.space.xs))
        docs.forEach { attachment ->
            FileAttachmentCard(attachment, onDownload, attachment.toViewerFileItem(folder, favorite), onLongPress)
        }
        if (uploading.isNotEmpty()) {
            UploadActions(
                failed = uploading.any { it.uploadStatus == UploadStatus.Failed },
                onRetry = onRetryUpload,
                onCancel = onCancelUpload
            )
        }
    }

    if (albumOpen && media.size > 1) {
        MediaAlbumOverlay(
            media = media,
            onClose = { albumOpen = false },
            onPick = { index -> viewerIndex = index },
            onEnsureLocal = onDownload
        )
    }

    val openIndex = viewerIndex
    if (openIndex != null && media.isNotEmpty()) {
        val viewerFiles = remember(media, favorite, folder) { media.map { it.toViewerFileItem(folder, favorite) } }
        val byId = remember(media) { media.associateBy { it.id } }
        MediaPagerOverlay(
            files = viewerFiles,
            initialIndex = openIndex,
            onEnsureLocalFile = { fileItem ->
                val attachment = byId[fileItem.id]
                    ?: error("Attachment not found for ${fileItem.id}")
                onDownload(attachment)
            },
            onClose = { viewerIndex = null }
        )
    }
}

@Composable
private fun SingleMedia(
    attachment: Attachment,
    onEnsureLocal: suspend (Attachment) -> File,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth().height(MEDIA_HEIGHT).clip(RoundedCornerShape(FlesTheme.radius.small))) {
        MediaCell(attachment, onEnsureLocal, onOpen, Modifier.fillMaxSize(), onLongPress = onLongPress, single = true)
    }
}

@Composable
private fun MediaCollage(
    media: List<Attachment>,
    onEnsureLocal: suspend (Attachment) -> File,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    val gap = FlesTheme.space.xs
    val cell: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        MediaCell(
            media[index],
            onEnsureLocal,
            onOpen,
            modifier,
            overlayCount = if (index == 3 && media.size > 4) media.size - 4 else null,
            onLongPress = onLongPress
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(MEDIA_HEIGHT).clip(RoundedCornerShape(FlesTheme.radius.small)),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            cell(0, Modifier.weight(1f).fillMaxWidth())
            if (media.size >= 4) cell(2, Modifier.weight(1f).fillMaxWidth())
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            cell(1, Modifier.weight(1f).fillMaxWidth())
            if (media.size == 3) cell(2, Modifier.weight(1f).fillMaxWidth())
            if (media.size >= 4) cell(3, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun MediaCell(
    attachment: Attachment,
    onEnsureLocal: suspend (Attachment) -> File,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    overlayCount: Int? = null,
    onLongPress: (() -> Unit)? = null,
    single: Boolean = false
) {
    val colors = FlesTheme.colors
    val isVideo = attachment.kind == FileKind.Video
    val ready = attachment.uploadStatus == UploadStatus.Uploaded
    val videoModel = if (isVideo) {
        remember(attachment.id, attachment.localPath) {
            localFileUri(attachment.localPath)
        }
    } else null
    val imageModel = if (!isVideo) rememberMediaModel(
        source = attachment.previewLocalPath ?: attachment.previewUrl ?: attachment.localPath ?: attachment.url,
        cacheKey = attachment.id,
        ensureLocal = if (ready) ({ onEnsureLocal(attachment) }) else null,
    ) else null
    val duration = if (isVideo && overlayCount == null) formatVideoDuration(rememberVideoDuration(videoModel?.path)) else ""

    Box(
        modifier = modifier
            .background(if (isVideo) Color.Black else colors.muted)
            .combinedClickable(
                onClickLabel = "Abrir",
                role = Role.Button,
                onLongClickLabel = if (onLongPress != null) "Opções da mensagem" else null,
                onLongClick = onLongPress,
                onClick = { if (ready) onClick() }
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            imageModel != null -> MediaImage(model = imageModel, contentDescription = attachment.fileName, modifier = Modifier.fillMaxSize())
            videoModel != null -> MediaImage(model = videoModel, contentDescription = attachment.fileName, modifier = Modifier.fillMaxSize(), isVideoFrame = true)
            !isVideo && single -> Text("Toque para abrir", color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
        }
        if (isVideo && overlayCount == null) PlayBadge(size = if (single) 56.dp else 44.dp, contentDescription = "Vídeo")
        if (duration.isNotEmpty()) MediaBadge(duration, modifier = Modifier.align(Alignment.BottomEnd).padding(FlesTheme.space.sm))
        if (overlayCount != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(MediaScrim),
                contentAlignment = Alignment.Center
            ) {
                Text("+$overlayCount", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            }
        }
        if (!ready && !single) {
            MediaBadge(
                if (attachment.uploadStatus == UploadStatus.Failed) "Erro" else "${(attachment.uploadProgress * 100).toInt()}%",
                modifier = Modifier.align(Alignment.TopStart).padding(FlesTheme.space.sm)
            )
        }
    }
}

@Composable
private fun MediaAlbumOverlay(
    media: List<Attachment>,
    onClose: () -> Unit,
    onPick: (Int) -> Unit,
    onEnsureLocal: suspend (Attachment) -> File
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            MediaTopBar(title = "${media.size} ${if (media.size == 1) "item" else "itens"}", onClose = onClose)
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(FlesTheme.space.xs),
                horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.xs),
                verticalArrangement = Arrangement.spacedBy(FlesTheme.space.xs)
            ) {
                itemsIndexed(media, key = { _, a -> a.id }) { index, attachment ->
                    MediaCell(
                        attachment = attachment,
                        onEnsureLocal = onEnsureLocal,
                        onClick = { onPick(index) },
                        modifier = Modifier.aspectRatio(1f).fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun Attachment.toViewerFileItem(folder: Channel?, favorite: Boolean): FileItem = FileItem(
    id = id,
    name = fileName,
    kind = kind,
    size = size,
    folderId = folder?.id.orEmpty(),
    folderName = folder?.name.orEmpty(),
    messageId = messageId,
    isFavorite = favorite,
    createdAt = createdAt,
    url = url,
    mimeType = mimeType,
    compressed = compressed,
    extension = extension,
    previewColor = previewColor,
    localPath = localPath,
    previewLocalPath = previewLocalPath,
    syncStatus = syncStatus,
    lastError = lastError,
    isSecure = folder?.isSecure == true
)

@Composable
private fun FileAttachmentCard(attachment: Attachment, onDownload: suspend (Attachment) -> File, fileItem: FileItem, onLongPress: () -> Unit) {
    val colors = FlesTheme.colors
    val exporter = rememberFileExporter()
    val ready = attachment.uploadStatus == UploadStatus.Uploaded
    var busy by remember(attachment.id) { mutableStateOf(false) }
    var detailsOpen by remember(attachment.id) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlesTheme.radius.small))
            .background(colors.background.withAlpha(0.35f))
    ) {
        AppListRow(
            title = attachment.fileName,
            subtitle = formatBytes(attachment.size),
            titleLines = 2,
            onBubble = true,
            onClick = { if (ready) detailsOpen = true },
            onLongClick = onLongPress,
            contentPadding = PaddingValues(start = FlesTheme.space.sm, end = 0.dp, top = FlesTheme.space.sm, bottom = FlesTheme.space.sm),
            leading = { LeadingIcon(kindStyle(attachment.kind).icon, tone = fileTone(attachment.kind), contentDescription = kindStyle(attachment.kind).label) },
            trailing = if (ready) ({
                if (attachment.kind != FileKind.Audio) {
                    AppIconButton(
                        Icons.Filled.Download,
                        "Salvar no celular",
                        onClick = {
                            busy = true
                            exporter.save(listOf(attachment.toExport(onDownload))) { busy = false }
                        },
                        tint = colors.bubbleOwnForeground,
                        busy = busy
                    )
                }
                if (LocalFileActions.current != null) {
                    FileMoreButton(file = fileItem, tint = colors.bubbleOwnForeground, size = FlesTheme.icon.touch)
                }
            }) else null
        )
        if (!ready) {
            UploadProgress(listOf(attachment), Modifier.padding(start = FlesTheme.space.sm, end = FlesTheme.space.sm, bottom = FlesTheme.space.sm))
        }
        if (attachment.kind == FileKind.Audio) AudioAttachmentPlayer(attachment, ready, onDownload)
    }
    if (detailsOpen) AttachmentDetails(attachment, fileItem, onDownload) { detailsOpen = false }
}

@Composable
private fun AttachmentDetails(attachment: Attachment, fileItem: FileItem, onDownload: suspend (Attachment) -> File, onClose: () -> Unit) {
    val context = LocalContext.current
    FileDetailsDialog(
        file = fileItem,
        onClose = onClose,
        onEnsureLocalFile = { onDownload(attachment) },
        onOpenFile = { file, localFile -> openFile(context, localFile, file.name, file.mimeType).getOrThrow() }
    )
}

@Composable
private fun AudioAttachmentPlayer(attachment: Attachment, ready: Boolean, onDownload: suspend (Attachment) -> File) {
    val colors = FlesTheme.colors
    val scope = rememberCoroutineScope()
    var localFile by remember(attachment.id) { mutableStateOf<File?>(null) }
    var loading by remember(attachment.id) { mutableStateOf(false) }
    var error by remember(attachment.id) { mutableStateOf<String?>(null) }
    val playback = rememberAudioPlayback(localFile?.let { android.net.Uri.fromFile(it).toString() })
    InlineAudioPlayer(
        title = attachment.fileName,
        playback = playback,
        loading = loading,
        enabled = ready,
        foreground = colors.bubbleOwnForeground,
        accent = colors.bubbleOwnForeground,
        modifier = Modifier.padding(start = FlesTheme.space.sm, bottom = FlesTheme.space.sm),
        onPlayRequest = {
            if (!loading) {
                loading = true
                error = null
                scope.launch {
                    runCatching { onDownload(attachment) }
                        .onSuccess { localFile = it }
                        .onFailure { error = it.message ?: "Falha ao carregar áudio" }
                    loading = false
                }
            }
        }
    )
    error?.let {
        InlineNotice(it, modifier = Modifier.padding(start = FlesTheme.space.sm, end = FlesTheme.space.sm, bottom = FlesTheme.space.sm), onBubble = true, filled = false, maxLines = 2)
    }
}

@Composable
private fun UploadProgress(attachments: List<Attachment>, modifier: Modifier = Modifier) {
    val colors = FlesTheme.colors
    val statuses = attachments.map { it.uploadStatus }
    val failed = UploadStatus.Failed in statuses
    val label = when {
        failed -> "Erro"
        UploadStatus.Uploading in statuses -> "Enviando"
        UploadStatus.Retrying in statuses -> "Retomando"
        UploadStatus.Cancelled in statuses -> "Cancelado"
        else -> "Pausado"
    }
    val sent = attachments.sumOf { it.uploadedBytes }
    val total = attachments.sumOf { it.totalBytes }
    val progress = if (attachments.size == 1) attachments[0].uploadProgress else attachments.map { it.uploadProgress }.average().toFloat()
    val tint = if (failed) colors.bubbleError else colors.bubbleOwnForeground
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FlesTheme.space.xs)) {
        AppProgressBar(progress.coerceIn(0f, 1f), color = tint, trackColor = colors.bubbleOwnForeground.withAlpha(0.2f))
        Text(
            "$label · ${(progress * 100).toInt()}% · ${if (sent > 0) formatBytes(sent) else "0 B"} de ${formatBytes(total)}",
            color = tint,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.UploadActions(failed: Boolean, onRetry: () -> Unit, onCancel: () -> Unit) {
    val colors = FlesTheme.colors
    FlowRow(
        modifier = Modifier.align(Alignment.End),
        horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.xs, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(FlesTheme.space.xs)
    ) {
        AppButton("Cancelar envio", onClick = onCancel, variant = AppButtonVariant.Ghost, compact = true, contentColor = colors.bubbleOwnForeground)
        if (failed) AppButton("Tentar de novo", onClick = onRetry, leadingIcon = Icons.Filled.Refresh, compact = true)
    }
}

@Composable
fun ListMessageCard(
    message: Message,
    onToggle: (String) -> Unit,
    onAdd: (String) -> Unit,
    onUpdate: (String, String) -> Unit,
    onRemove: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onLongPress: () -> Unit = {}
) {
    val colors = FlesTheme.colors
    val items = message.listItems.sortedBy { it.position }
    val done = items.count { it.checked }
    val total = items.size
    var newItem by remember { mutableStateOf("") }
    val submit = {
        val text = newItem.trim()
        if (text.isNotBlank()) {
            onAdd(text)
            newItem = ""
        }
    }
    Column {
        Row(
            modifier = Modifier.padding(horizontal = FlesTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.md)
        ) {
            LeadingIcon(Icons.AutoMirrored.Filled.ListAlt)
            Column(modifier = Modifier.weight(1f)) {
                Text(message.content.ifBlank { "Lista" }, color = colors.bubbleOwnForeground, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("$done de $total concluídos", color = colors.bubbleOwnMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        AppProgressBar(
            if (total == 0) 0f else done.toFloat() / total.toFloat(),
            modifier = Modifier.padding(horizontal = FlesTheme.space.xs, vertical = FlesTheme.space.sm).fillMaxWidth(),
            color = colors.bubbleOwnForeground,
            trackColor = colors.bubbleOwnForeground.withAlpha(0.2f)
        )
        items.forEachIndexed { index, item ->
            key(item.id) {
                ListItemRow(
                    item = item,
                    reorderable = total > 1,
                    onToggle = { onToggle(item.id) },
                    onUpdate = { onUpdate(item.id, it) },
                    onRemove = { onRemove(item.id) },
                    onMoveUp = if (index > 0) ({ reorder(items, index, -1, onReorder) }) else null,
                    onMoveDown = if (index < items.lastIndex) ({ reorder(items, index, 1, onReorder) }) else null,
                    onLongPress = onLongPress
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = FlesTheme.space.xs, start = FlesTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ListTextInput(newItem, { newItem = it }, "Adicionar item", Modifier.weight(1f), onSubmit = submit)
            SubmitButton(Icons.Filled.Add, "Adicionar item", enabled = newItem.isNotBlank(), idleTint = colors.bubbleOwnMuted, onClick = submit)
        }
    }
}

@Composable
private fun ListItemRow(
    item: ListItem,
    reorderable: Boolean,
    onToggle: () -> Unit,
    onUpdate: (String) -> Unit,
    onRemove: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onLongPress: () -> Unit
) {
    val colors = FlesTheme.colors
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(item.text) }
    if (editing) {
        val focus = remember { FocusRequester() }
        val save = {
            editing = false
            if (text.isNotBlank()) onUpdate(text)
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Row(modifier = Modifier.padding(start = FlesTheme.space.xs), verticalAlignment = Alignment.CenterVertically) {
            ListTextInput(text, { text = it }, "Item", Modifier.weight(1f).focusRequester(focus), onSubmit = save)
            AppIconButton(Icons.Filled.Close, "Cancelar edição", onClick = { editing = false }, tint = colors.bubbleOwnForeground)
            AppIconButton(Icons.Filled.Check, "Salvar item", onClick = save, tint = colors.bubbleOwnForeground)
        }
        return
    }
    TextWithActions(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlesTheme.radius.small))
            .semantics { toggleableState = ToggleableState(item.checked) }
            .combinedClickable(
                role = Role.Checkbox,
                onLongClickLabel = "Opções da mensagem",
                onLongClick = onLongPress,
                onClick = onToggle
            ),
        text = {
            Row(
                modifier = Modifier.padding(horizontal = FlesTheme.space.xs, vertical = FlesTheme.space.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppCheck(item.checked, onCheckedChange = null, onBubble = true)
                Spacer(Modifier.width(FlesTheme.space.sm))
                Text(
                    item.text,
                    color = if (item.checked) colors.bubbleOwnMuted else colors.bubbleOwnForeground,
                    style = MaterialTheme.typography.bodyMedium,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null
                )
            }
        },
        actions = {
            Row {
                if (reorderable) {
                    ReorderButton(Icons.Filled.ArrowUpward, "Subir ${item.text}", onMoveUp)
                    ReorderButton(Icons.Filled.ArrowDownward, "Descer ${item.text}", onMoveDown)
                }
                AppIconButton(Icons.Filled.Edit, "Editar ${item.text}", onClick = {
                    text = item.text
                    editing = true
                }, tint = colors.bubbleOwnMuted)
                AppIconButton(Icons.Filled.Delete, "Excluir ${item.text}", onClick = onRemove, tint = colors.bubbleError)
            }
        }
    )
}

@Composable
private fun ReorderButton(icon: ImageVector, label: String, onClick: (() -> Unit)?) {
    if (onClick != null) AppIconButton(icon, label, onClick = onClick, tint = FlesTheme.colors.bubbleOwnMuted)
    else Spacer(Modifier.size(FlesTheme.icon.touch))
}

@Composable
private fun TextWithActions(
    text: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Layout(
        content = {
            Box { text() }
            Box { actions() }
        },
        modifier = modifier
    ) { (textNode, actionsNode), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val actionsBox = actionsNode.measure(loose)
        val sideWidth = (constraints.maxWidth - actionsBox.width).coerceAtLeast(0)
        val beside = textNode.maxIntrinsicWidth(Constraints.Infinity) <= sideWidth
        val textBox = textNode.measure(if (beside) loose.copy(maxWidth = sideWidth) else loose)
        val height = if (beside) maxOf(textBox.height, actionsBox.height) else textBox.height + actionsBox.height
        layout(constraints.maxWidth, height) {
            textBox.placeRelative(0, if (beside) (height - textBox.height) / 2 else 0)
            actionsBox.placeRelative(constraints.maxWidth - actionsBox.width, if (beside) (height - actionsBox.height) / 2 else textBox.height)
        }
    }
}

@Composable
private fun ListTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSubmit: () -> Unit
) {
    AppInput(
        value,
        onValueChange,
        placeholder,
        modifier = modifier,
        compact = true,
        container = FlesTheme.colors.card,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() })
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Composer(
    folderId: String,
    keyConfigured: Boolean,
    attachmentIo: AttachmentIo,
    sending: Boolean,
    onSend: (String, List<PendingAttachment>) -> Unit,
    onCreateList: (String, List<String>) -> Unit,
    onConfigureKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlesTheme.colors
    var text by remember { mutableStateOf("") }
    var pickerOpen by remember { mutableStateOf(false) }
    var listOpen by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    val pending = remember { mutableStateListOf<PendingAttachment>() }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        runCatching { uris.map { attachmentIo.pendingFromUri(it) } }
            .onSuccess {
                pending.addAll(it)
                attachmentError = null
            }
            .onFailure { attachmentError = it.message ?: "Não foi possível anexar o arquivo." }
    }
    val images = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        runCatching { uris.map { attachmentIo.pendingFromUri(it) } }
            .onSuccess {
                pending.addAll(it)
                attachmentError = null
            }
            .onFailure { attachmentError = it.message ?: "Não foi possível anexar o arquivo." }
    }
    if (!keyConfigured) {
        InlineNotice(
            "Configure sua chave de criptografia para enviar.",
            modifier = modifier.padding(horizontal = FlesTheme.space.screen, vertical = FlesTheme.space.sm).fillMaxWidth(),
            tone = NoticeTone.Warning,
            actionLabel = "Configurar",
            onAction = onConfigureKey
        )
        return
    }
    val canSend = (text.isNotBlank() || pending.isNotEmpty()) && !sending
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = FlesTheme.space.screen, vertical = FlesTheme.space.sm),
        verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)
    ) {
        if (pending.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm), modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                pending.forEachIndexed { index, item ->
                    PendingAttachmentRow(item = item, onRemove = { pending.removeAt(index) })
                }
            }
        }
        var focused by remember { mutableStateOf(false) }
        val shape = RoundedCornerShape(FlesTheme.radius.medium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.card)
                .border(1.5.dp, if (focused) colors.primary else Color.Transparent, shape)
                .onFocusChanged { focused = it.hasFocus },
            verticalAlignment = Alignment.Bottom
        ) {
            AppIconButton(Icons.Filled.Add, "Anexar ou criar lista", onClick = { pickerOpen = true }, iconSize = FlesTheme.icon.action)
            MessageComposerInput(value = text, onValueChange = { text = it }, modifier = Modifier.weight(1f))
            SubmitButton(Icons.AutoMirrored.Filled.Send, "Enviar", enabled = canSend, idleTint = colors.mutedForeground, busy = sending) {
                onSend(text, pending.toList())
                text = ""
                pending.clear()
            }
        }
        attachmentError?.let { InlineNotice(it, modifier = Modifier.fillMaxWidth()) }
    }
    if (pickerOpen) {
        ModalBottomSheet(
            onDismissRequest = { pickerOpen = false },
            shape = RoundedCornerShape(topStart = FlesTheme.radius.large, topEnd = FlesTheme.radius.large),
            containerColor = colors.card
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = FlesTheme.space.screen, end = FlesTheme.space.screen, bottom = FlesTheme.space.xl),
                horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.md)
            ) {
                AttachOption("Fotos e vídeos", Icons.Filled.PhotoLibrary, Modifier.weight(1f)) {
                    pickerOpen = false
                    runCatching {
                        images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }.onFailure { attachmentError = "Não foi possível abrir a galeria: ${it.message}" }
                }
                AttachOption("Arquivos", Icons.Filled.AttachFile, Modifier.weight(1f)) {
                    pickerOpen = false
                    runCatching { docs.launch(arrayOf("*/*")) }
                        .onFailure { attachmentError = "Não foi possível abrir arquivos: ${it.message}" }
                }
                AttachOption("Lista", Icons.AutoMirrored.Filled.ListAlt, Modifier.weight(1f)) {
                    pickerOpen = false
                    listOpen = true
                }
            }
        }
    }
    if (listOpen) CreateListDialog(onClose = { listOpen = false }, onCreate = onCreateList)
}

@Composable
private fun SubmitButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    idleTint: Color,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    val colors = FlesTheme.colors
    val active = enabled || busy
    val tint = if (active) colors.primaryForeground else idleTint
    Box(
        modifier = Modifier
            .size(FlesTheme.icon.touch)
            .clip(CircleShape)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(if (active) colors.primaryFill else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(FlesTheme.icon.regular), strokeWidth = 2.dp, color = tint)
            else Icon(icon, null, modifier = Modifier.size(FlesTheme.icon.regular), tint = tint)
        }
    }
}

@Composable
private fun MessageComposerInput(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures {
                focus.requestFocus()
                keyboard?.show()
            }
        }
    ) {
        AppInput(
            value,
            onValueChange,
            "Escreva uma nota",
            modifier = Modifier.fillMaxWidth().padding(vertical = FlesTheme.space.md).heightIn(max = 136.dp).focusRequester(focus),
            singleLine = false,
            plain = true,
            minHeight = FlesTheme.space.xl
        )
    }
}

@Composable
private fun PendingAttachmentRow(item: PendingAttachment, onRemove: () -> Unit) {
    val colors = FlesTheme.colors
    AppListRow(
        title = item.fileName,
        subtitle = formatBytes(item.size),
        container = colors.card,
        leading = { LeadingIcon(kindStyle(item.kind).icon, tone = fileTone(item.kind), contentDescription = kindStyle(item.kind).label) },
        trailing = { AppIconButton(Icons.Filled.Close, "Remover ${item.fileName}", onClick = onRemove, tint = colors.destructive) }
    )
}

@Composable
private fun CreateListDialog(onClose: () -> Unit, onCreate: (String, List<String>) -> Unit) {
    var title by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val colors = FlesTheme.colors
    AppDialog(
        title = "Nova lista",
        onDismiss = onClose,
        text = "Crie um checklist com vários itens. Você poderá marcar e reordenar depois.",
        confirmLabel = "Criar lista",
        onConfirm = {
            val filled = items.map { it.trim() }.filter { it.isNotBlank() }
            if (filled.isEmpty()) {
                error = "Adicione ao menos um item"
            } else {
                error = null
                onCreate(title.trim(), filled)
                onClose()
            }
        }
    ) {
        AppInput(title, { title = it }, "Ex.: Lista de compras", modifier = Modifier.fillMaxWidth(), label = "Título (opcional)")
        Text("Itens", color = colors.foreground, style = MaterialTheme.typography.titleSmall)
        items.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppInput(
                    value,
                    { items[index] = it },
                    "Item ${index + 1}",
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            if (index == items.lastIndex) items.add("") else defaultKeyboardAction(ImeAction.Next)
                        }
                    )
                )
                AppIconButton(
                    Icons.Filled.Close,
                    "Remover item ${index + 1}",
                    onClick = { if (items.size > 1) items.removeAt(index) },
                    tint = colors.mutedForeground,
                    enabled = items.size > 1
                )
            }
        }
        AppButton("Adicionar item", onClick = { items.add("") }, variant = AppButtonVariant.Ghost, leadingIcon = Icons.Filled.Add, compact = true)
        error?.let { InlineNotice(it) }
    }
}

@Composable
fun MoveMessageDialog(channels: List<Channel>, onClose: () -> Unit, onMove: (String) -> Unit) {
    val hiddenIds = remember(channels) { hiddenFolderIds(channels) }
    val ordered = remember(channels, hiddenIds) { channels.sortedBy { it.id in hiddenIds } }
    AppDialog(
        title = "Mover para",
        onDismiss = onClose,
        text = if (channels.isEmpty()) "Nenhuma outra pasta disponível." else null,
        scrollable = false,
        contentPadding = FlesTheme.space.md
    ) {
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(ordered, key = { it.id }) { channel ->
                FolderListItem(channel = channel, active = false, onClick = { onMove(channel.id) }, subtitle = if (channel.id in hiddenIds) "Oculta" else null)
            }
        }
    }
}

@Composable
private fun AttachOption(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(FlesTheme.radius.medium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = FlesTheme.space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)
    ) {
        LeadingIcon(icon, size = 56.dp, circle = true)
        Text(label, color = FlesTheme.colors.foreground, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
fun SyncIcon(status: SyncStatus, tint: Color) {
    val (icon, label) = when (status) {
        SyncStatus.Synced -> Icons.Filled.Check to "Sincronizado"
        SyncStatus.Failed -> Icons.Filled.ErrorOutline to "Falha ao sincronizar"
        else -> Icons.Filled.Schedule to "Aguardando sincronização"
    }
    Icon(icon, label, modifier = Modifier.size(FlesTheme.icon.inline), tint = if (status == SyncStatus.Failed) FlesTheme.colors.bubbleError else tint)
}

fun dayLabel(iso: String): String {
    val date = parseIsoCalendar(iso) ?: return ""
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val yesterday = today.clone() as Calendar
    yesterday.add(Calendar.DATE, -1)
    val day = date.clone() as Calendar
    day.set(Calendar.HOUR_OF_DAY, 0)
    day.set(Calendar.MINUTE, 0)
    day.set(Calendar.SECOND, 0)
    day.set(Calendar.MILLISECOND, 0)
    return when (day.timeInMillis) {
        today.timeInMillis -> "Hoje"
        yesterday.timeInMillis -> "Ontem"
        else -> SimpleDateFormat("dd 'de' MMMM 'de' yyyy", Locale.getDefault()).format(date.time)
    }
}

fun formatTime(iso: String): String {
    return runCatching {
        val t = iso.substringAfter('T').take(5)
        if (t.length == 5) t else ""
    }.getOrDefault("")
}

private fun reorder(items: List<ListItem>, index: Int, dir: Int, onReorder: (List<String>) -> Unit) {
    val ids = items.map { it.id }.toMutableList()
    val target = index + dir
    if (target !in ids.indices) return
    val tmp = ids[index]
    ids[index] = ids[target]
    ids[target] = tmp
    onReorder(ids)
}

private fun parseIsoCalendar(iso: String): Calendar? {
    val normalized = iso.replace(Regex("\\.\\d+"), "")
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ssX", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.getDefault()).parse(normalized)
        }.getOrNull()
        if (parsed != null) {
            return Calendar.getInstance().apply { time = parsed }
        }
    }
    return null
}

fun openFile(context: Context, file: File, name: String, mimeType: String): Result<Unit> {
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, name)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolveMimeType(name, mimeType))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent.createChooser(Intent(intent).setDataAndType(uri, "*/*"), name))
        }
    }
}
