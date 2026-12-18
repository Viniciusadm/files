package com.archieapps.relay.ui.components

import androidx.compose.ui.semantics.Role
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import com.archieapps.relay.data.repository.DownloadStatus
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.archieapps.relay.ui.model.FileKind
import com.archieapps.relay.ui.model.FileItem
import com.archieapps.relay.ui.model.SyncStatus
import com.archieapps.relay.ui.viewmodel.GalleryGroupMode
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class FilesViewMode {
    Grid,
    List
}

data class FileKindStyle(
    val icon: ImageVector,
    val label: String,
    val bg: Color,
    val fg: Color
)

fun kindStyle(kind: FileKind): FileKindStyle {
    return when (kind) {
        FileKind.Image -> FileKindStyle(Icons.Filled.Image, "Imagem", Color(0xFFFCE7F3), Color(0xFFDB2777))
        FileKind.Video -> FileKindStyle(Icons.Filled.Videocam, "Vídeo", Color(0xFFEDE9FE), Color(0xFF7C3AED))
        FileKind.Audio -> FileKindStyle(Icons.Filled.AudioFile, "Áudio", Color(0xFFD1FAE5), Color(0xFF059669))
        FileKind.Pdf -> FileKindStyle(Icons.Filled.PictureAsPdf, "PDF", Color(0xFFFEE2E2), Color(0xFFDC2626))
        FileKind.Archive -> FileKindStyle(Icons.Filled.Archive, "Compactado", Color(0xFFFEF3C7), Color(0xFFD97706))
        FileKind.Spreadsheet -> FileKindStyle(Icons.Filled.TableChart, "Planilha", Color(0xFFD1FAE5), Color(0xFF059669))
        FileKind.Presentation -> FileKindStyle(Icons.Filled.Slideshow, "Apresentação", Color(0xFFFFEDD5), Color(0xFFEA580C))
        FileKind.Document -> FileKindStyle(Icons.Filled.Description, "Documento", Color(0xFFDBEAFE), Color(0xFF2563EB))
        FileKind.Code -> FileKindStyle(Icons.Filled.Code, "Código", Color(0xFFE0F2FE), Color(0xFF0284C7))
        FileKind.Text -> FileKindStyle(Icons.Filled.Description, "Texto", Color(0xFFF1F5F9), Color(0xFF475569))
        FileKind.Link -> FileKindStyle(Icons.Filled.Link, "Link", Color(0xFFE0E7FF), Color(0xFF4F46E5))
        FileKind.Other -> FileKindStyle(Icons.Filled.InsertDriveFile, "Arquivo", Color(0xFFF1F5F9), Color(0xFF64748B))
    }
}

@Composable
fun FileIconBadge(kind: FileKind, modifier: Modifier = Modifier, large: Boolean = false) {
    val style = kindStyle(kind)
    Box(
        modifier = modifier
            .size(if (large) 56.dp else 36.dp)
            .clip(RoundedCornerShape(FlesTheme.radius.xl))
            .background(style.bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(style.icon, null, modifier = Modifier.size(if (large) 28.dp else 16.dp), tint = style.fg)
    }
}

@Composable
fun FilesToolbar(
    query: String,
    onQueryChange: (String) -> Unit,
    mode: FilesViewMode,
    onModeChange: (FilesViewMode) -> Unit,
    favoritesOnly: Boolean,
    onFavoritesToggle: () -> Unit,
    activeKind: FileKind?,
    onKindChange: (FileKind?) -> Unit,
    galleryGroupMode: GalleryGroupMode,
    onGroupModeChange: (GalleryGroupMode) -> Unit,
    showGroupToggle: Boolean,
) {
    val colors = FlesTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SharedSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = "Buscar fotos e vídeos"
        )
        if (showGroupToggle) {
            GalleryModeToggle(mode = galleryGroupMode, onChange = onGroupModeChange, modifier = Modifier.fillMaxWidth())
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (favoritesOnly) colors.favorite.withAlpha(0.18f) else colors.card)
                    .clickable(onClickLabel = "Só favoritos", role = Role.Switch, onClick = onFavoritesToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = "Favoritos",
                    modifier = Modifier.size(18.dp),
                    tint = if (favoritesOnly) colors.favorite else colors.mutedForeground
                )
            }
            listOf(FileKind.Image, FileKind.Video).forEach { kind ->
                val label = when (kind) {
                    FileKind.Image -> "Imagens"
                    FileKind.Video -> "Vídeos"
                    else -> kindStyle(kind).label + "s"
                }
                Badge(
                    label,
                    active = activeKind == kind,
                    modifier = Modifier.clip(CircleShape).clickable {
                        onKindChange(if (activeKind == kind) null else kind)
                    }
                )
            }
            Spacer(Modifier.weight(1f))
            ViewModeToggle(mode = mode, onModeChange = onModeChange)
        }
    }
}

@Composable
fun FilesViewControls(
    mode: FilesViewMode,
    onModeChange: (FilesViewMode) -> Unit,
    onSortClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ViewModeToggle(mode = mode, onModeChange = onModeChange)
    }
}

@Composable
private fun ViewModeToggle(mode: FilesViewMode, onModeChange: (FilesViewMode) -> Unit) {
    val colors = FlesTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.card)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(
            Triple(FilesViewMode.Grid, Icons.Filled.GridView, "Ver em grade"),
            Triple(FilesViewMode.List, Icons.Filled.ViewList, "Ver em lista")
        ).forEach { (option, icon, label) ->
            val on = mode == option
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (on) colors.foreground else Color.Transparent)
                    .clickable(onClickLabel = label, role = Role.RadioButton) { onModeChange(option) },
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, label, modifier = Modifier.size(18.dp), tint = if (on) colors.background else colors.mutedForeground)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridCard(
    file: FileItem,
    modifier: Modifier = Modifier,
    onEnsureLocalFile: (suspend (FileItem) -> File)? = null,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onDelete: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    val style = kindStyle(file.kind)
    val imageModel = if (file.isImagePreviewable()) rememberMediaModel(
        source = file.previewLocalPath ?: file.localPath,
        cacheKey = file.id,
        ensureLocal = onEnsureLocalFile?.let { ensure -> { ensure(file) } },
    ) else null
    val videoLocalPath = if (file.kind == FileKind.Video) {
        file.localPath?.removePrefix("file://")?.let { File(it).takeIf { f -> f.exists() }?.absolutePath }
    } else null
    val videoModel = videoLocalPath?.let { localFileUri(it) }
    val videoDuration = if (file.kind == FileKind.Video) rememberVideoDuration(videoLocalPath) else 0L
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .shadow(1.dp, RoundedCornerShape(FlesTheme.radius.x2l))
            .clip(RoundedCornerShape(FlesTheme.radius.x2l))
            .background(colors.card)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.primary else colors.border,
                shape = RoundedCornerShape(FlesTheme.radius.x2l)
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .background(file.previewColor ?: colors.muted)
        ) {
            when {
                videoModel != null -> {
                    MediaImage(
                        model = videoModel,
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxSize(),
                        isVideoFrame = true
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.withAlpha(0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(26.dp), tint = Color.White)
                    }
                }
                imageModel != null -> {
                    MediaImage(
                        model = imageModel,
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                file.kind == FileKind.Video -> {
                    FileIconBadge(file.kind, large = true, modifier = Modifier.align(Alignment.Center))
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.withAlpha(0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(24.dp), tint = Color.White)
                    }
                }
                else -> {
                    FileIconBadge(file.kind, large = true, modifier = Modifier.align(Alignment.Center))
                }
            }
            val activeDownload = LocalDownloadCenter.current?.downloads?.collectAsState()?.value
                ?.firstOrNull { it.attachmentId == file.id && it.status == DownloadStatus.Downloading }
            if (activeDownload != null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.withAlpha(0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    val fraction = activeDownload.fraction
                    if (fraction != null) {
                        CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(36.dp), color = Color.White, strokeWidth = 3.dp)
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(36.dp), color = Color.White, strokeWidth = 3.dp)
                    }
                }
            }
            val durationLabel = formatVideoDuration(videoDuration)
            if (durationLabel.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    shape = RoundedCornerShape(FlesTheme.radius.sm),
                    color = Color.Black.withAlpha(0.65f)
                ) {
                    Text(durationLabel, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                shape = RoundedCornerShape(FlesTheme.radius.md),
                color = colors.background.withAlpha(0.9f)
            ) {
                Text(style.label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = colors.foreground, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (file.isFavorite) {
                    Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(colors.background.withAlpha(0.9f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Star, null, modifier = Modifier.size(14.dp), tint = colors.favorite)
                    }
                }
                if (!selectionMode) {
                    Box {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(colors.background.withAlpha(0.9f))
                                .clickable { menuOpen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.MoreVert, null, modifier = Modifier.size(14.dp), tint = colors.foreground)
                        }
                        FileActionsMenu(
                            expanded = menuOpen,
                            onDismiss = { menuOpen = false },
                            isFavorite = file.isFavorite,
                            onDelete = onDelete,
                            onMove = onMove,
                            onToggleFavorite = onToggleFavorite,
                            onRename = onRename,
                            export = LocalDownloadCenter.current?.let { center -> file.toExport { center.ensure(it) } }
                        )
                    }
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.primaryFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp), tint = Color.White)
                }
            }
        }
        Text(
            file.name,
            modifier = Modifier.padding(10.dp),
            color = colors.foreground,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

data class GalleryFolderGroup(
    val folderId: String,
    val folderName: String,
    val count: Int,
    val cover: FileItem
)

@Composable
fun GalleryModeToggle(
    mode: GalleryGroupMode,
    onChange: (GalleryGroupMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlesTheme.colors
    val options = listOf(GalleryGroupMode.Folders to "Por pasta", GalleryGroupMode.All to "Tudo")
    val selected = options.indexOfFirst { it.first == mode }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(colors.card)
            .padding(4.dp)
    ) {
        val cell = maxWidth / options.size
        val x by animateDpAsState(cell * selected, spring(dampingRatio = 0.8f, stiffness = 450f), label = "galleryMode")
        Box(
            Modifier
                .offset(x = x)
                .width(cell)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(colors.foreground)
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, (option, label) ->
                val on = index == selected
                val fg by animateColorAsState(if (on) colors.background else colors.mutedForeground, label = "galleryModeText")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(role = Role.RadioButton) { onChange(option) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun GalleryFolderCard(
    group: GalleryFolderGroup,
    modifier: Modifier = Modifier,
    onEnsureLocalFile: (suspend (FileItem) -> File)? = null,
    onClick: () -> Unit = {}
) {
    val colors = FlesTheme.colors
    val cover = group.cover
    val imageModel = if (cover.isImagePreviewable()) rememberMediaModel(
        source = cover.previewLocalPath ?: cover.localPath,
        cacheKey = cover.id,
        ensureLocal = onEnsureLocalFile?.let { ensure -> { ensure(cover) } },
    ) else null
    val videoLocalPath = if (cover.kind == FileKind.Video) {
        cover.localPath?.removePrefix("file://")?.let { File(it).takeIf { f -> f.exists() }?.absolutePath }
    } else null
    val videoModel = videoLocalPath?.let { localFileUri(it) }
    Box(
        modifier = modifier
            .shadow(1.dp, RoundedCornerShape(FlesTheme.radius.x2l))
            .clip(RoundedCornerShape(FlesTheme.radius.x2l))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(FlesTheme.radius.x2l))
            .clickable(onClick = onClick)
            .aspectRatio(1f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cover.previewColor ?: colors.muted)
        ) {
            when {
                videoModel != null -> MediaImage(
                    model = videoModel,
                    contentDescription = group.folderName,
                    modifier = Modifier.fillMaxSize(),
                    isVideoFrame = true
                )
                imageModel != null -> MediaImage(
                    model = imageModel,
                    contentDescription = group.folderName,
                    modifier = Modifier.fillMaxSize()
                )
                else -> FileIconBadge(cover.kind, large = true, modifier = Modifier.align(Alignment.Center))
            }
        }
        if (cover.kind == FileKind.Video) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.withAlpha(0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp), tint = Color.White)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.withAlpha(0.7f))
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column {
                Text(
                    group.folderName,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (group.count == 1) "1 item" else "${group.count} itens",
                    color = Color.White.withAlpha(0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListRow(
    file: FileItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onDelete: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val videoLocalPath = if (file.kind == FileKind.Video) {
        file.localPath?.removePrefix("file://")?.let { File(it).takeIf { f -> f.exists() }?.absolutePath }
    } else null
    val videoModel = videoLocalPath?.let { localFileUri(it) }
    val imageModel = if (file.kind == FileKind.Image) rememberMediaModel(
        source = file.previewLocalPath ?: file.localPath,
        cacheKey = file.id,
    ) else null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(if (selected) colors.primary.withAlpha(0.08f) else Color.Transparent)
            .border(BorderStroke(0.5.dp, if (selected) colors.primary else colors.border))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Box(
                modifier = Modifier.size(20.dp).clip(CircleShape).background(colors.primaryFill),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Check, null, modifier = Modifier.size(14.dp), tint = Color.White)
            }
            Spacer(Modifier.width(10.dp))
        }
        when {
            videoModel != null -> Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(FlesTheme.radius.md))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                MediaImage(model = videoModel, contentDescription = file.name, modifier = Modifier.fillMaxSize(), isVideoFrame = true)
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.withAlpha(0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(14.dp), tint = Color.White)
                }
            }
            imageModel != null -> Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(FlesTheme.radius.md))
                    .background(colors.muted)
            ) {
                MediaImage(model = imageModel, contentDescription = file.name, modifier = Modifier.fillMaxSize())
            }
            else -> FileIconBadge(file.kind)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(file.name, color = colors.foreground, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatBytes(file.size)} · ${formatDate(file.createdAt)}", color = colors.mutedForeground, fontSize = 12.sp, maxLines = 1)
        }
        if (file.isFavorite) {
            Icon(Icons.Filled.Star, null, modifier = Modifier.size(14.dp), tint = colors.favorite)
            Spacer(Modifier.width(12.dp))
        }
        if (!selectionMode) {
            Box {
                Icon(
                    Icons.Filled.MoreVert,
                    null,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { menuOpen = true }
                        .padding(2.dp),
                    tint = colors.foreground
                )
                FileActionsMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    isFavorite = file.isFavorite,
                    onDelete = onDelete,
                    onMove = onMove,
                    onToggleFavorite = onToggleFavorite,
                    onRename = onRename,
                    export = LocalDownloadCenter.current?.let { center -> file.toExport { center.ensure(it) } }
                )
            }
        }
    }
}

@Composable
fun FileActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFavorite: Boolean,
    onDelete: (() -> Unit)?,
    onMove: (() -> Unit)?,
    onToggleFavorite: (() -> Unit)?,
    onRename: (() -> Unit)?,
    export: ExportFile?
) {
    val colors = FlesTheme.colors
    val exporter = rememberFileExporter()
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (export != null) {
            DropdownMenuItem(
                text = { Text("Salvar no celular") },
                leadingIcon = { Icon(Icons.Filled.Download, null, tint = colors.primary) },
                onClick = { onDismiss(); exporter.save(listOf(export)) }
            )
            DropdownMenuItem(
                text = { Text("Compartilhar") },
                leadingIcon = { Icon(Icons.Filled.Share, null, tint = colors.primary) },
                onClick = { onDismiss(); exporter.share(listOf(export)) }
            )
        }
        if (onToggleFavorite != null) {
            DropdownMenuItem(
                text = { Text(if (isFavorite) "Desfavoritar" else "Favoritar") },
                leadingIcon = { Icon(if (isFavorite) Icons.Filled.StarOutline else Icons.Filled.Star, null, tint = colors.favorite) },
                onClick = { onDismiss(); onToggleFavorite() }
            )
        }
        if (onRename != null) {
            DropdownMenuItem(
                text = { Text("Renomear") },
                leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null, tint = colors.primary) },
                onClick = { onDismiss(); onRename() }
            )
        }
        if (onMove != null) {
            DropdownMenuItem(
                text = { Text("Mover") },
                leadingIcon = { Icon(Icons.Filled.DriveFileMove, null, tint = colors.primary) },
                onClick = { onDismiss(); onMove() }
            )
        }
        if (onDelete != null) {
            DropdownMenuItem(
                text = { Text("Excluir", color = colors.destructive) },
                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = colors.destructive) },
                onClick = { onDismiss(); onDelete() }
            )
        }
    }
}

@Composable
fun RenameFileDialog(
    initialName: String,
    onClose: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Renomear arquivo") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            AppButton(
                text = "Salvar",
                onClick = {
                    val trimmed = value.trim()
                    if (trimmed.isNotBlank()) {
                        onConfirm(trimmed)
                        onClose()
                    }
                }
            )
        },
        dismissButton = { AppButton("Cancelar", variant = AppButtonVariant.Ghost, onClick = onClose) }
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onClose: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            AppButton(
                text = "Excluir",
                variant = AppButtonVariant.Destructive,
                onClick = { onClose(); onConfirm() }
            )
        },
        dismissButton = { AppButton("Cancelar", variant = AppButtonVariant.Ghost, onClick = onClose) }
    )
}

@Composable
fun FileDetailsDialog(
    file: FileItem,
    onClose: () -> Unit,
    onEnsureLocalFile: suspend (FileItem) -> File,
    onOpenFile: suspend (FileItem, File) -> Unit
) {
    val colors = FlesTheme.colors
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val previewable = file.isImagePreviewable() || file.isTextPreviewable()
    var localFile by remember(file.id, file.localPath) { mutableStateOf(file.existingLocalFile()) }
    var previewLoading by remember(file.id) { mutableStateOf(false) }
    var previewError by remember(file.id) { mutableStateOf<String?>(null) }
    var previewText by remember(file.id) { mutableStateOf<String?>(null) }
    var opening by remember(file.id) { mutableStateOf(false) }
    var saving by remember(file.id) { mutableStateOf(false) }
    val exporter = rememberFileExporter()
    var openError by remember(file.id) { mutableStateOf<String?>(null) }
    var videoPlayerOpen by remember(file.id) { mutableStateOf(false) }

    LaunchedEffect(file.id, file.localPath) {
        if (!previewable) return@LaunchedEffect
        previewLoading = true
        previewError = null
        previewText = null
        val result = runCatching {
            val loaded = localFile ?: onEnsureLocalFile(file)
            loaded to if (file.isTextPreviewable()) loaded.readTextPreview() else null
        }
        result.onSuccess { (loaded, text) ->
            localFile = loaded
            previewText = text
        }.onFailure {
            previewError = it.message ?: "Falha ao carregar preview"
        }
        previewLoading = false
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .padding(16.dp),
            shape = RoundedCornerShape(FlesTheme.radius.x2l),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .padding(16.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FileIconBadge(file.kind)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(file.name, color = colors.foreground, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(kindStyle(file.kind).label, color = colors.mutedForeground, fontSize = 12.sp)
                    }
                    IconButtonBox(Icons.Filled.Close, onClick = onClose, size = 34.dp, iconSize = 18.dp, contentDescription = "Fechar")
                }

                FilePreviewPanel(
                    file = file,
                    localFile = localFile,
                    previewText = previewText,
                    loading = previewLoading,
                    error = previewError,
                    onPlayVideo = if (file.kind == FileKind.Video || file.kind == FileKind.Audio) {
                        {
                            if (localFile != null) {
                                videoPlayerOpen = true
                            } else if (!opening) {
                                opening = true
                                openError = null
                                scope.launch {
                                    runCatching { onEnsureLocalFile(file) }
                                        .onSuccess {
                                            localFile = it
                                            videoPlayerOpen = true
                                        }
                                        .onFailure { openError = it.message ?: if (file.kind == FileKind.Audio) "Falha ao carregar áudio" else "Falha ao carregar vídeo" }
                                    opening = false
                                }
                            }
                        }
                    } else null
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FileDetailRow("Tamanho", formatBytes(file.size))
                    FileDetailRow("Pasta", file.folderName)
                    FileDetailRow("Data", formatDate(file.createdAt))
                    FileDetailRow("Formato", file.mimeType.ifBlank { "application/octet-stream" })
                    FileDetailRow("Estado", file.syncStatus.label())
                    file.lastError?.takeIf { it.isNotBlank() }?.let { FileDetailRow("Erro", it, error = true) }
                    openError?.let { FileDetailRow("Abertura", it, error = true) }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(
                        text = "Salvar",
                        onClick = {
                            if (!saving) {
                                saving = true
                                exporter.save(listOf(file.toExport { localFile ?: onEnsureLocalFile(it) })) { saving = false }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        variant = AppButtonVariant.Outline,
                        loading = saving,
                        leadingIcon = Icons.Filled.Download
                    )
                    AppButton(
                        text = "Abrir",
                        onClick = {
                            if (opening) return@AppButton
                            opening = true
                            openError = null
                            scope.launch {
                                runCatching {
                                    val loaded = localFile ?: onEnsureLocalFile(file)
                                    localFile = loaded
                                    onOpenFile(file, loaded)
                                }.onFailure {
                                    openError = it.message ?: "Falha ao abrir arquivo"
                                }
                                opening = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                        loading = opening,
                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew
                    )
                }
            }
        }
    }

    if (videoPlayerOpen) {
        val playableFile = localFile
        if (playableFile != null && file.kind == FileKind.Audio) {
            AudioPlayerOverlay(
                title = file.name,
                uri = android.net.Uri.fromFile(playableFile).toString(),
                onClose = { videoPlayerOpen = false }
            )
        } else if (playableFile != null) {
            VideoPlayerOverlay(
                title = file.name,
                uri = android.net.Uri.fromFile(playableFile).toString(),
                onClose = { videoPlayerOpen = false }
            )
        }
    }
}

@Composable
private fun FilePreviewPanel(
    file: FileItem,
    localFile: File?,
    previewText: String?,
    loading: Boolean,
    error: String?,
    onPlayVideo: (() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp, max = 320.dp)
            .clip(RoundedCornerShape(FlesTheme.radius.xl))
            .background(colors.muted.withAlpha(0.6f))
            .border(BorderStroke(0.5.dp, colors.border), RoundedCornerShape(FlesTheme.radius.xl))
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            loading -> CircularProgressIndicator(color = colors.primary)
            error != null -> Text(error, color = colors.destructive, fontSize = 13.sp, lineHeight = 18.sp)
            file.kind == FileKind.Video -> {
                val videoModel = localFileUri(localFile?.absolutePath)
                val durationLabel = formatVideoDuration(rememberVideoDuration(localFile?.absolutePath))
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(FlesTheme.radius.lg))
                        .background(Color.Black)
                        .clickable(enabled = onPlayVideo != null) { onPlayVideo?.invoke() },
                    contentAlignment = Alignment.Center
                ) {
                    MediaImage(
                        model = videoModel,
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        isVideoFrame = true
                    )
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.withAlpha(0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(36.dp), tint = Color.White)
                    }
                    if (durationLabel.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            shape = RoundedCornerShape(FlesTheme.radius.sm),
                            color = Color.Black.withAlpha(0.65f)
                        ) {
                            Text(durationLabel, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
            file.kind == FileKind.Audio -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(FlesTheme.radius.lg))
                        .clickable(enabled = onPlayVideo != null) { onPlayVideo?.invoke() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, "Tocar", modifier = Modifier.size(36.dp), tint = Color.White)
                    }
                    Text("Tocar áudio", color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            file.isImagePreviewable() -> {
                val imageModel = localFileUri(localFile?.absolutePath)
                if (imageModel != null) {
                    MediaImage(
                        model = imageModel,
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text("Preview indisponível", color = colors.mutedForeground, fontSize = 13.sp)
                }
            }
            file.isTextPreviewable() -> {
                Text(
                    previewText ?: "Preview indisponível",
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.foreground,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis
                )
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FileIconBadge(file.kind, large = true)
                Text("Preview não disponível.", color = colors.mutedForeground, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun FileDetailRow(label: String, value: String, error: Boolean = false) {
    val colors = FlesTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, modifier = Modifier.width(78.dp), color = colors.mutedForeground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(
            value,
            modifier = Modifier.weight(1f),
            color = if (error) colors.destructive else colors.foreground,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "—"
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024f)
    if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024f * 1024f))
    return String.format("%.1f GB", bytes / (1024f * 1024f * 1024f))
}

fun formatDate(iso: String): String {
    if (iso.length < 10) return "—"
    return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4)
}

private fun FileItem.existingLocalFile(): File? {
    if (isSecure) return null
    val path = localPath?.removePrefix("file://") ?: return null
    return File(path).takeIf { it.exists() }
}

private fun FileItem.isImagePreviewable(): Boolean {
    return kind == FileKind.Image || mimeType.startsWith("image/")
}

private fun FileItem.isTextPreviewable(): Boolean {
    val ext = extension.lowercase()
    return kind == FileKind.Text ||
        kind == FileKind.Code ||
        mimeType.startsWith("text/") ||
        ext in setOf("txt", "md", "json", "xml", "csv", "log", "kt", "java", "js", "ts", "tsx", "jsx", "css", "html")
}

private suspend fun File.readTextPreview(): String = withContext(Dispatchers.IO) {
    inputStream().use { input ->
        val bytes = ByteArray(12_000)
        val count = input.read(bytes).coerceAtLeast(0)
        val text = bytes.decodeToString(0, count).replace("\u0000", "")
        if (length() > count) "$text\n..." else text
    }.ifBlank { "Arquivo de texto vazio." }
}

private fun SyncStatus.label(): String {
    return when (this) {
        SyncStatus.Synced -> "Disponível"
        SyncStatus.PendingCreate -> "Aguardando criação"
        SyncStatus.PendingUpdate -> "Aguardando atualização"
        SyncStatus.PendingDelete -> "Aguardando exclusão"
        SyncStatus.PendingUpload -> "Aguardando envio"
        SyncStatus.Uploading -> "Enviando"
        SyncStatus.Downloading -> "Baixando"
        SyncStatus.Failed -> "Falhou"
    }
}
