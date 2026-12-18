package com.archieapps.relay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.theme.FlesTheme

enum class MainTab {
    Messages,
    Gallery,
    Files
}

private data class TabSpec(
    val tab: MainTab,
    val label: String,
    val icon: ImageVector
)

private val TabSpecs = listOf(
    TabSpec(MainTab.Messages, "Pastas", Icons.Outlined.Folder),
    TabSpec(MainTab.Gallery, "Galeria", Icons.Outlined.PhotoLibrary),
    TabSpec(MainTab.Files, "Arquivos", Icons.Outlined.InsertDriveFile)
)

@Composable
fun BottomNav(
    current: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlesTheme.colors
    Column(modifier = modifier.fillMaxWidth().background(colors.background)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
        Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
            TabSpecs.forEach { spec ->
                val on = spec.tab == current
                val text by animateColorAsState(if (on) colors.foreground else colors.mutedForeground, label = "navText")
                val tint by animateColorAsState(if (on) colors.primary else colors.mutedForeground, label = "navIcon")
                val mark by animateDpAsState(if (on) 28.dp else 0.dp, spring(dampingRatio = 0.65f, stiffness = 400f), label = "navMark")
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(spec.tab) }
                        .heightIn(min = 68.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(width = mark, height = 4.dp).clip(CircleShape).background(colors.primary))
                    Icon(spec.icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 10.dp).size(24.dp))
                    Text(
                        spec.label,
                        color = text,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                    )
                }
            }
        }
    }
}
