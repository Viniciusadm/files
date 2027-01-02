package com.archieapps.relay.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.deleteMessage
import com.archieapps.relay.ui.model.deleteTitle
import com.archieapps.relay.ui.model.hiddenChange
import com.archieapps.relay.ui.model.hiddenFolderIds
import com.archieapps.relay.ui.model.nestedFolderCount
import com.archieapps.relay.ui.model.parents
import com.archieapps.relay.ui.model.topmostFolders

class FolderActions(
    val onRename: (id: String, name: String) -> Unit,
    val onDelete: (ids: List<String>) -> Unit,
    val onSetHidden: (ids: List<String>, hidden: Boolean) -> Unit,
    val onCreateSubfolder: (parentId: String, name: String, icon: String, color: String, isSecure: Boolean) -> Unit,
    val onOpenFiles: (id: String) -> Unit
)

@Composable
fun rememberFolderSelectionBar(
    selection: Selection,
    channels: List<Channel>,
    actions: FolderActions,
    offerOpenFiles: Boolean = true
): SelectionBar? {
    var renameId by remember { mutableStateOf<String?>(null) }
    var subfolderId by remember { mutableStateOf<String?>(null) }
    var deleteOpen by remember(selection.active) { mutableStateOf(false) }
    val change = remember(selection.ids, channels) { hiddenChange(selection.ids, channels, hiddenFolderIds(channels)) }

    channels.firstOrNull { it.id == renameId }?.let { target ->
        RenameChannelDialog(
            currentName = target.name,
            onClose = { renameId = null },
            onConfirm = { name ->
                renameId = null
                actions.onRename(target.id, name)
                selection.clear()
            }
        )
    }
    channels.firstOrNull { it.id == subfolderId }?.let { target ->
        CreateChannelDialog(
            secureEnabled = false,
            title = "Nova subpasta",
            confirmLabel = "Criar subpasta",
            secureOptionVisible = false,
            initialSecure = target.isSecure,
            onClose = { subfolderId = null },
            onCreate = { name, icon, color, isSecure ->
                subfolderId = null
                actions.onCreateSubfolder(target.id, name, icon, color, isSecure)
                selection.clear()
            }
        )
    }
    if (!selection.active) return null

    val count = selection.ids.size
    if (deleteOpen) {
        ConfirmDeleteDialog(
            title = deleteTitle(folders = count, files = 0),
            message = deleteMessage(folders = count, nested = nestedFolderCount(selection.ids, channels), files = 0),
            onClose = { deleteOpen = false },
            onConfirm = { actions.onDelete(topmostFolders(selection.ids, channels.parents())) }
        )
    }
    val visibility = change?.let {
        SelectionAction(
            icon = if (it.hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            label = if (it.hidden) "Ocultar" else "Mostrar de novo"
        ) {
            actions.onSetHidden(it.ids, it.hidden)
            selection.clear()
        }
    }
    val delete = SelectionAction(Icons.Filled.Delete, "Excluir", destructive = true) { deleteOpen = true }
    val single = selection.ids.singleOrNull()?.let { id ->
        listOfNotNull(
            SelectionAction(Icons.Filled.PhotoLibrary, "Ver arquivos") { actions.onOpenFiles(id) }.takeIf { offerOpenFiles },
            SelectionAction(Icons.Filled.CreateNewFolder, "Nova subpasta") { subfolderId = id },
            SelectionAction(Icons.Filled.Edit, "Renomear") { renameId = id }
        )
    }.orEmpty()
    return SelectionBar(
        title = if (count == 1) "1 selecionada" else "$count selecionadas",
        actions = listOfNotNull(visibility, delete),
        menu = single + listOfNotNull(visibility, delete)
    )
}
