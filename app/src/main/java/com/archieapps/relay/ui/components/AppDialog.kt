package com.archieapps.relay.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.archieapps.relay.ui.theme.FlesTheme

val LocalFieldContainer = staticCompositionLocalOf<Color?> { null }

@Composable
fun AppDialogSurface(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    maxWidth: Dp = 448.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = FlesTheme.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = modifier
                .padding(FlesTheme.space.xl)
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .then(if (title != null) Modifier.semantics { paneTitle = title } else Modifier),
            shape = RoundedCornerShape(FlesTheme.radius.large),
            color = colors.card,
            contentColor = colors.cardForeground
        ) {
            CompositionLocalProvider(LocalFieldContainer provides colors.background, LocalHeaderAction provides false) {
                Column(content = content)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    confirmLoading: Boolean = false,
    destructive: Boolean = false,
    dismissLabel: String? = "Cancelar",
    extraLabel: String? = null,
    onExtra: () -> Unit = {},
    scrollable: Boolean = true,
    contentPadding: Dp = FlesTheme.space.xl,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    AppDialogSurface(onDismiss = onDismiss, modifier = modifier, title = title) {
        Text(
            title,
            modifier = Modifier
                .padding(start = FlesTheme.space.xl, end = FlesTheme.space.xl, top = FlesTheme.space.xl)
                .semantics { heading() },
            color = colors.foreground,
            style = MaterialTheme.typography.titleLarge
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(top = FlesTheme.space.md),
            verticalArrangement = Arrangement.spacedBy(FlesTheme.space.md)
        ) {
            if (text != null) {
                Text(
                    text,
                    modifier = Modifier.padding(horizontal = FlesTheme.space.xl),
                    color = colors.mutedForeground,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (content != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = contentPadding),
                    verticalArrangement = Arrangement.spacedBy(FlesTheme.space.md),
                    content = content
                )
            }
        }
        if (dismissLabel != null || extraLabel != null || confirmLabel != null) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = FlesTheme.space.lg, end = FlesTheme.space.xl, top = FlesTheme.space.xl, bottom = FlesTheme.space.xl),
                horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.sm, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(FlesTheme.space.sm)
            ) {
                if (dismissLabel != null) AppButton(dismissLabel, onClick = onDismiss, variant = AppButtonVariant.Ghost, compact = true)
                if (extraLabel != null) AppButton(extraLabel, onClick = onExtra, variant = AppButtonVariant.Secondary, compact = true)
                if (confirmLabel != null) {
                    AppButton(
                        confirmLabel,
                        onClick = onConfirm,
                        variant = if (destructive) AppButtonVariant.Destructive else AppButtonVariant.Default,
                        enabled = confirmEnabled,
                        loading = confirmLoading,
                        compact = true
                    )
                }
            }
        }
    }
}
