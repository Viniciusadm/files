package com.archieapps.relay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.underWhite

enum class MainSection {
    Messages,
    Gallery,
    Files,
    Settings,
    Key,
    SecureFolders,
    Search,
    Share
}

@Composable
fun AppShell(
    section: MainSection,
    onNavigateMessages: () -> Unit,
    onNavigateGallery: () -> Unit,
    onNavigateFiles: () -> Unit,
    showBottomNav: Boolean = true,
    content: @Composable () -> Unit
) {
    val currentTab = when (section) {
        MainSection.Messages -> MainTab.Messages
        MainSection.Gallery -> MainTab.Gallery
        MainSection.Files -> MainTab.Files
        else -> null
    }
    val navVisible = showBottomNav && currentTab != null
    Column(modifier = Modifier.fillMaxSize().background(FlesTheme.colors.background)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            content()
            DownloadsBanner(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(if (navVisible) Modifier else Modifier.navigationBarsPadding())
                    .padding(horizontal = FlesTheme.space.screen)
                    .padding(bottom = 12.dp)
            )
        }
        if (navVisible && currentTab != null) {
            BottomNav(
                current = currentTab,
                onSelect = { selected ->
                    when (selected) {
                        MainTab.Messages -> onNavigateMessages()
                        MainTab.Gallery -> onNavigateGallery()
                        MainTab.Files -> onNavigateFiles()
                    }
                }
            )
        }
    }
}

@Composable
fun CreateChannelDialog(
    secureEnabled: Boolean,
    onClose: () -> Unit,
    onCreate: (String, String, String, Boolean) -> Unit,
    title: String = "Nova pasta",
    confirmLabel: String = "Criar pasta",
    secureOptionVisible: Boolean = secureEnabled,
    initialSecure: Boolean = false
) {
    val colors = FlesTheme.colors
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("Folder") }
    var color by remember { mutableStateOf("#3390ec") }
    var isSecure by remember { mutableStateOf(initialSecure) }
    val icons = listOf("Folder", "Inbox", "Briefcase", "GraduationCap", "Image", "Star")
    val colorsList = mapOf(
        "#3390ec" to "Azul",
        "#22c55e" to "Verde",
        "#eab308" to "Amarelo",
        "#ef4444" to "Vermelho",
        "#8b5cf6" to "Roxo",
        "#06b6d4" to "Ciano"
    )
    AppDialog(
        title = title,
        onDismiss = onClose,
        confirmLabel = confirmLabel,
        confirmEnabled = name.trim().isNotBlank(),
        onConfirm = { onCreate(name, icon, color, isSecure) }
    ) {
        AppInput(
            name,
            { name = it },
            "Ex.: Receitas",
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
        )
        ChoiceRow(icons) { item ->
            val on = icon == item
            val background = if (on) colors.tones.blue.background else Color.Transparent
            val tint = if (on) colors.tones.blue.foreground else colors.mutedForeground
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(background)
                    .selectable(selected = on, role = Role.RadioButton) { icon = item },
                contentAlignment = Alignment.Center
            ) {
                Icon(folderIcon(item), folderIconLabel(item), modifier = Modifier.size(FlesTheme.icon.action), tint = tint)
            }
        }
        ChoiceRow(colorsList.keys.toList()) { item ->
            val on = color == item
            val fill = remember(item) { parseHexColor(item).underWhite() }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .selectable(selected = on, role = Role.RadioButton) { color = item }
                    .semantics { contentDescription = colorsList.getValue(item) },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Filled.Check, null, modifier = Modifier.size(FlesTheme.icon.regular), tint = Color.White)
                }
            }
        }
        if (secureOptionVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(FlesTheme.radius.small))
                    .toggleable(value = isSecure, role = Role.Checkbox) { isSecure = it }
                    .heightIn(min = FlesTheme.icon.touch),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.md)
            ) {
                AppCheck(checked = isSecure, onCheckedChange = null)
                Text("Segura", color = colors.foreground, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(items: List<String>, item: @Composable (String) -> Unit) {
    FlowRow(modifier = Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        items.forEach { item(it) }
    }
}

private fun parseHexColor(value: String): Color {
    return runCatching { Color(("FF" + value.removePrefix("#")).toLong(16)) }.getOrDefault(Color(0xFF3390EC))
}

private fun folderIconLabel(name: String): String = when (name) {
    "Inbox" -> "Ícone caixa de entrada"
    "Briefcase" -> "Ícone maleta"
    "GraduationCap" -> "Ícone capelo"
    "Image" -> "Ícone imagem"
    "Star" -> "Ícone estrela"
    else -> "Ícone pasta"
}
