package com.archieapps.relay.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.archieapps.relay.data.repository.DownloadCenter
import com.archieapps.relay.data.repository.DownloadItem
import com.archieapps.relay.data.repository.DownloadStatus
import com.archieapps.relay.ui.theme.FlesTheme
import kotlin.math.roundToInt

/** Disponibiliza o DownloadCenter para a faixa de downloads sem prop drilling. */
val LocalDownloadCenter = staticCompositionLocalOf<DownloadCenter?> { null }

/**
 * Faixa fixa que aparece sozinha enquanto há downloads. Mostra o progresso agregado
 * e expande para a lista completa, com repetir/dispensar por item.
 */
@Composable
fun DownloadsBanner(modifier: Modifier = Modifier) {
    val center = LocalDownloadCenter.current ?: return
    val items by center.downloads.collectAsState()
    if (items.isEmpty()) return

    val colors = FlesTheme.colors
    var expanded by remember { mutableStateOf(false) }

    val active = items.filter { it.status == DownloadStatus.Downloading }
    val failed = items.count { it.status == DownloadStatus.Failed }
    val knownFractions = active.mapNotNull { it.fraction }
    val aggregate = if (knownFractions.isNotEmpty()) knownFractions.average().toFloat() else null

    AppCard(modifier = modifier.fillMaxWidth(), elevation = 6.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (expanded) "Recolher downloads" else "Mostrar downloads", role = Role.Button) { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Download, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            active.isNotEmpty() -> "Baixando ${active.size} ${itemWord(active.size)}"
                            failed > 0 -> if (failed == 1) "1 download com falha" else "$failed downloads com falha"
                            else -> "Downloads concluídos"
                        },
                        color = colors.cardForeground,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (active.isNotEmpty()) {
                        Spacer(Modifier.size(6.dp))
                        AppProgressBar(aggregate)
                    }
                }
                Spacer(Modifier.width(10.dp))
                if (active.isNotEmpty() && aggregate != null) {
                    Text(
                        "${(aggregate * 100).roundToInt()}%",
                        color = colors.mutedForeground,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    null,
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(FlesTheme.icon.action)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { item ->
                        DownloadRow(
                            item = item,
                            onRetry = { center.retry(item.attachmentId) },
                            onDismiss = { center.dismiss(item.attachmentId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(item: DownloadItem, onRetry: () -> Unit, onDismiss: () -> Unit) {
    val colors = FlesTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.file.name.ifBlank { "Arquivo" },
                color = colors.cardForeground,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            when (item.status) {
                DownloadStatus.Downloading -> {
                    Spacer(Modifier.size(4.dp))
                    AppProgressBar(item.fraction)
                    Spacer(Modifier.size(4.dp))
                    Text(progressLabel(item), color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
                }
                DownloadStatus.Completed -> Text("Concluído", color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
                DownloadStatus.Failed -> Text(item.error ?: "Falha ao baixar", color = colors.destructive, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        when (item.status) {
            DownloadStatus.Completed -> Icon(Icons.Filled.CheckCircle, null, tint = colors.success, modifier = Modifier.size(FlesTheme.icon.regular))
            DownloadStatus.Failed -> AppIconButton(Icons.Filled.Refresh, "Tentar de novo", onClick = onRetry, tint = colors.primary)
            DownloadStatus.Downloading -> Unit
        }
        AppIconButton(Icons.Filled.Close, "Dispensar", onClick = onDismiss, tint = colors.mutedForeground)
    }
}

private fun itemWord(n: Int) = if (n == 1) "item" else "itens"

private fun progressLabel(item: DownloadItem): String {
    return if (item.totalBytes > 0L) {
        "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
    } else if (item.downloadedBytes > 0L) {
        formatBytes(item.downloadedBytes)
    } else {
        "Iniciando…"
    }
}
