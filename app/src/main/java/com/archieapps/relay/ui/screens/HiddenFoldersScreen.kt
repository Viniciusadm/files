package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.components.FolderActions
import com.archieapps.relay.ui.components.ScreenHeader
import com.archieapps.relay.ui.components.SelectableHeader
import com.archieapps.relay.ui.components.buildChannelTree
import com.archieapps.relay.ui.components.rememberFolderSelectionBar
import com.archieapps.relay.ui.components.rememberSelection
import com.archieapps.relay.ui.components.visibleChannelIds
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.hiddenFolderIds
import com.archieapps.relay.ui.theme.FlesTheme

@Composable
fun HiddenFoldersScreen(
    channels: List<Channel>,
    onBack: () -> Unit,
    onThreadClick: (String) -> Unit,
    folderActions: FolderActions
) {
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    val hiddenIds = remember(channels) { hiddenFolderIds(channels) }
    val nodes = remember(channels, hiddenIds) { buildChannelTree(channels.filter { it.id in hiddenIds }) }
    val selection = rememberSelection(visibleChannelIds(nodes) { expandedMap[it] == true })
    val selectionBar = rememberFolderSelectionBar(selection, channels, folderActions)
    Column(modifier = Modifier.fillMaxSize().background(FlesTheme.colors.background)) {
        SelectableHeader(bar = selectionBar, onClose = selection.clear) {
            ScreenHeader("Ocultas", onBack = onBack)
        }
        if (nodes.isEmpty()) {
            EmptyState(
                title = "Nenhuma pasta oculta",
                description = "Em Pastas, segure uma pasta e toque em Ocultar.",
                icon = Icons.Filled.VisibilityOff,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp)
            ) {
                renderChannelNodes(
                    nodes = nodes,
                    depth = 0,
                    expandedMap = expandedMap,
                    onThreadClick = onThreadClick,
                    selection = selection
                )
            }
        }
    }
}
