package com.archieapps.relay.ui.components

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.archieapps.relay.downloads.DownloadNotifier
import com.archieapps.relay.downloads.SavedDownload
import com.archieapps.relay.ui.model.Attachment
import com.archieapps.relay.ui.model.FileItem
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ExportFile(val name: String, val mimeType: String, val load: suspend () -> File)

enum class SaveTarget(val label: String) {
    Pictures("Galeria"),
    Movies("Galeria"),
    Downloads("Downloads")
}

fun saveTargetFor(mimeType: String): SaveTarget = when {
    mimeType.startsWith("image/") && mimeType != "image/svg+xml" -> SaveTarget.Pictures
    mimeType.startsWith("video/") -> SaveTarget.Movies
    else -> SaveTarget.Downloads
}

fun resolveMimeType(
    name: String,
    mimeType: String,
    lookup: (String) -> String? = { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
): String {
    if (mimeType.isNotBlank() && mimeType != "application/octet-stream") return mimeType
    val extension = name.substringAfterLast('.', "").lowercase()
    if (extension == "apk") return "application/vnd.android.package-archive"
    return lookup(extension) ?: "application/octet-stream"
}

fun savedMessage(targets: List<SaveTarget>): String {
    val places = targets.map { it.label }.distinct().joinToString(" e ")
    return if (targets.size == 1) "Salvo em $places" else "${targets.size} arquivos salvos em $places"
}

class FileExporter(private val context: Context, private val scope: CoroutineScope) {
    fun save(files: List<ExportFile>, onDone: () -> Unit = {}) = run("Não foi possível salvar.", onDone) {
        val saved = files.map { file ->
            val source = file.load()
            withContext(Dispatchers.IO) { writeToMediaStore(source, file.name, resolveMimeType(file.name, file.mimeType)) }
        }
        toast(savedMessage(saved.map { it.first }))
        DownloadNotifier(context.applicationContext).notify(saved.map { it.second })
    }

    fun open(file: ExportFile, onDone: () -> Unit = {}) = run("Não foi possível abrir.", onDone) {
        openFile(context, file.load(), file.name, file.mimeType).getOrThrow()
    }

    fun share(files: List<ExportFile>, onDone: () -> Unit = {}) = run("Não foi possível compartilhar.", onDone) {
        val uris = files.map { file -> FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file.load(), file.name) }
        val type = files.map { it.mimeType }.distinct().singleOrNull() ?: "*/*"
        val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            this.type = type
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
            clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    private fun run(fallback: String, onDone: () -> Unit, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                toast(error.message ?: fallback)
            } finally {
                onDone()
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    private fun writeToMediaStore(source: File, name: String, mimeType: String): Pair<SaveTarget, SavedDownload> {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { "Salvar exige Android 10 ou mais novo. Use Compartilhar." }
        val target = saveTargetFor(mimeType)
        val (collection, directory) = when (target) {
            SaveTarget.Pictures -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_PICTURES
            SaveTarget.Movies -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_MOVIES
            SaveTarget.Downloads -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_DOWNLOADS
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/Relay")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("Não foi possível salvar.")
        try {
            (resolver.openOutputStream(uri) ?: error("Não foi possível salvar.")).use { output ->
                source.inputStream().use { it.copyTo(output) }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
        return target to SavedDownload(uri, name, mimeType, target.label)
    }
}

@Composable
fun rememberFileExporter(): FileExporter {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) { FileExporter(context, scope) }
}

fun FileItem.toExport(load: suspend (FileItem) -> File) = ExportFile(name, mimeType) { load(this) }

fun Attachment.toExport(load: suspend (Attachment) -> File) = ExportFile(fileName, mimeType) { load(this) }
