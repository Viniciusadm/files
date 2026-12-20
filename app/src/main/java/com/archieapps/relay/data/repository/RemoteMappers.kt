package com.archieapps.relay.data.repository

import androidx.compose.ui.graphics.Color
import com.archieapps.relay.data.remote.RemoteAttachment
import com.archieapps.relay.data.remote.RemoteChannel
import com.archieapps.relay.data.remote.RemoteListItem
import com.archieapps.relay.data.remote.RemoteMessage
import com.archieapps.relay.ui.model.Attachment
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.FileItem
import com.archieapps.relay.ui.model.FileKind
import com.archieapps.relay.ui.model.ListItem
import com.archieapps.relay.ui.model.Message
import com.archieapps.relay.ui.model.MessageType
import com.archieapps.relay.ui.model.SyncStatus
import com.archieapps.relay.ui.model.UploadStatus

suspend fun RemoteChannel.toUi(cryptoRepository: CryptoRepository): Channel {
    return Channel(
        id = id.orEmpty(),
        remoteId = id,
        name = cryptoRepository.tryDecryptString(name),
        lastMessage = cryptoRepository.tryDecryptString(lastMessage),
        updatedAt = updatedAt.orEmpty(),
        icon = icon ?: "Folder",
        color = parseColor(color),
        isSecure = isSecure == true,
        isHidden = isHidden == true,
        parentId = parentId,
        syncStatus = SyncStatus.Synced
    )
}

suspend fun RemoteMessage.toUi(cryptoRepository: CryptoRepository): Message {
    val uiAttachments = attachments.orEmpty().map { it.toUi(cryptoRepository) }
    return Message(
        id = id.orEmpty(),
        remoteId = id,
        folderId = folderId.orEmpty(),
        type = type.toMessageType(uiAttachments),
        content = cryptoRepository.tryDecryptString(content),
        createdAt = createdAt.orEmpty(),
        updatedAt = updatedAt.orEmpty(),
        isFavorite = isFavorite.asBoolean(),
        syncStatus = SyncStatus.Synced,
        attachments = uiAttachments,
        listItems = listItems.orEmpty().map { it.toUi(cryptoRepository) }
    )
}

suspend fun RemoteListItem.toUi(cryptoRepository: CryptoRepository): ListItem {
    return ListItem(
        id = id.orEmpty(),
        remoteId = id,
        messageId = messageId.orEmpty(),
        text = cryptoRepository.tryDecryptString(text),
        checked = isChecked.asBoolean(),
        position = position.asInt()
    )
}

suspend fun RemoteAttachment.toUi(cryptoRepository: CryptoRepository): Attachment {
    return Attachment(
        id = id.orEmpty(),
        remoteId = id,
        messageId = messageId.orEmpty(),
        fileName = cryptoRepository.tryDecryptString(fileName),
        mimeType = mimeType ?: "application/octet-stream",
        size = size.asLong(),
        kind = fileKind.toFileKind(mimeType, fileName, extension),
        createdAt = createdAt.orEmpty(),
        url = url.orEmpty(),
        previewUrl = previewUrl,
        compressed = compressed.asBoolean(),
        extension = extension.orEmpty(),
        previewColor = if (fileKind == "image") Color(0xFFDBEAFE) else null
    )
}

fun Message.toFileItem(channel: Channel): List<FileItem> {
    return attachments
        .filter { it.uploadStatus == UploadStatus.Uploaded }
        .map {
        FileItem(
            id = it.id,
            name = it.fileName,
            kind = it.kind,
            size = it.size,
            folderId = folderId,
            folderName = channel.name,
            messageId = id,
            isFavorite = isFavorite,
            createdAt = it.createdAt,
            url = it.url,
            mimeType = it.mimeType,
            compressed = it.compressed,
            extension = it.extension,
            previewColor = it.previewColor,
            localPath = it.localPath,
            previewLocalPath = it.previewLocalPath,
            syncStatus = it.syncStatus,
            lastError = it.lastError,
            isSecure = channel.isSecure
        )
    }
}

private fun parseColor(value: String?): Color {
    val hex = value?.removePrefix("#")?.takeIf { it.length == 6 || it.length == 8 } ?: "3390EC"
    return runCatching {
        val argb = if (hex.length == 6) "FF$hex" else hex
        Color(argb.toLong(16))
    }.getOrDefault(Color(0xFF3390EC))
}

private fun String?.toMessageType(attachments: List<Attachment>): MessageType {
    return when (this) {
        "list" -> MessageType.List
        "image" -> MessageType.Image
        "document" -> MessageType.Document
        "mixed" -> MessageType.Mixed
        "text" -> MessageType.Text
        else -> when {
            attachments.isEmpty() -> MessageType.Text
            attachments.all { it.kind == FileKind.Image } -> MessageType.Image
            attachments.size > 1 -> MessageType.Mixed
            else -> MessageType.Document
        }
    }
}

private fun String?.toFileKind(mimeType: String?, fileName: String?, extension: String?): FileKind {
    val kind = this?.lowercase()
    if (kind != null) {
        when (kind) {
            "image" -> return FileKind.Image
            "video" -> return FileKind.Video
            "audio" -> return FileKind.Audio
            "document" -> return FileKind.Document
            "pdf" -> return FileKind.Pdf
            "archive" -> return FileKind.Archive
            "code" -> return FileKind.Code
            "link" -> return FileKind.Link
        }
    }
    val mime = mimeType.orEmpty().lowercase()
    val ext = (extension ?: fileName?.substringAfterLast('.', "")).orEmpty().lowercase()
    return when {
        mime.startsWith("image/") -> FileKind.Image
        mime.startsWith("video/") -> FileKind.Video
        mime.startsWith("audio/") -> FileKind.Audio
        mime == "application/pdf" || ext == "pdf" -> FileKind.Pdf
        ext in setOf("zip", "rar", "7z", "tar", "gz") -> FileKind.Archive
        ext in setOf("xls", "xlsx", "csv") -> FileKind.Spreadsheet
        ext in setOf("ppt", "pptx") -> FileKind.Presentation
        ext in setOf("js", "ts", "kt", "java", "py", "php", "html", "css", "json") -> FileKind.Code
        ext in setOf("txt", "md") -> FileKind.Text
        mime == "text/uri-list" || ext == "url" -> FileKind.Link
        mime.contains("document") || ext in setOf("doc", "docx", "odt") -> FileKind.Document
        else -> FileKind.Other
    }
}

private fun Any?.asBoolean(): Boolean {
    return when (this) {
        is Boolean -> this
        is Number -> toInt() == 1
        is String -> equals("true", ignoreCase = true) || this == "1"
        else -> false
    }
}

private fun Any?.asLong(): Long {
    return when (this) {
        is Number -> toLong()
        is String -> toLongOrNull() ?: 0L
        else -> 0L
    }
}

private fun Any?.asInt(): Int {
    return when (this) {
        is Number -> toInt()
        is String -> toIntOrNull() ?: 0
        else -> 0
    }
}
