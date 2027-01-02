package com.archieapps.relay.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.archieapps.relay.ui.theme.ButtonText
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.Tone
import com.archieapps.relay.ui.theme.withAlpha

enum class AppButtonVariant {
    Default,
    Destructive,
    Secondary,
    Ghost
}

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: AppButtonVariant = AppButtonVariant.Default,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false,
    contentColor: Color? = null
) {
    val colors = FlesTheme.colors
    val dimmed = !enabled && (variant == AppButtonVariant.Default || variant == AppButtonVariant.Destructive)
    val bg = if (dimmed) colors.muted else when (variant) {
        AppButtonVariant.Default -> colors.primaryFill
        AppButtonVariant.Destructive -> colors.destructiveFill
        AppButtonVariant.Secondary -> colors.secondary
        AppButtonVariant.Ghost -> Color.Transparent
    }
    val fg = if (dimmed) colors.mutedForeground else contentColor ?: when (variant) {
        AppButtonVariant.Default -> colors.primaryForeground
        AppButtonVariant.Destructive -> colors.destructiveForeground
        AppButtonVariant.Secondary -> colors.secondaryForeground
        AppButtonVariant.Ghost -> colors.foreground
    }
    Surface(
        modifier = modifier
            .height(if (compact) 44.dp else 52.dp)
            .alpha(if (enabled || dimmed) 1f else 0.5f)
            .clip(CircleShape)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick),
        shape = CircleShape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 16.dp else 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = fg)
            } else {
                if (leadingIcon != null) {
                    Icon(leadingIcon, null, modifier = Modifier.size(20.dp), tint = fg)
                    Spacer(Modifier.width(8.dp))
                }
                Text(text, color = fg, style = if (compact) MaterialTheme.typography.labelLarge else ButtonText, maxLines = 1)
            }
        }
    }
}

val ScreenHeaderPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)

@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    backLabel: String = "Voltar",
    leading: (@Composable () -> Unit)? = null,
    content: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    val root = onBack == null && leading == null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(ScreenHeaderPadding)
            .padding(start = if (root) 8.dp else 0.dp)
            .defaultMinSize(minHeight = 44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            CompositionLocalProvider(LocalHeaderAction provides true) {
                IconButtonBox(backIcon, onClick = onBack, iconSize = 22.dp, contentDescription = backLabel)
            }
            Spacer(Modifier.width(12.dp))
        }
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        if (content != null) {
            content()
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    modifier = Modifier.semantics { heading() },
                    color = FlesTheme.colors.foreground,
                    style = when {
                        subtitle != null -> MaterialTheme.typography.titleMedium
                        root -> MaterialTheme.typography.displaySmall
                        else -> MaterialTheme.typography.titleLarge
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        color = FlesTheme.colors.mutedForeground,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        CompositionLocalProvider(LocalHeaderAction provides true) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
    }
}

val LocalHeaderAction = staticCompositionLocalOf { false }

@Composable
fun IconButtonBox(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = FlesTheme.colors.foreground,
    background: Color = Color.Transparent,
    size: Dp = 36.dp,
    iconSize: Dp = 20.dp,
    contentDescription: String? = null
) {
    val header = LocalHeaderAction.current && background == Color.Transparent
    val iconTint = if (header && tint == FlesTheme.colors.foreground) FlesTheme.colors.foreground else tint
    Box(
        modifier = modifier
            .size(if (header) 44.dp else size)
            .clip(CircleShape)
            .background(if (header) FlesTheme.colors.card else background)
            .clickable(onClickLabel = contentDescription, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, modifier = Modifier.size(if (header) iconSize.coerceAtMost(22.dp) else iconSize), tint = iconTint)
    }
}

@Composable
fun AppInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    singleLine: Boolean = true,
    minHeight: Dp = 48.dp,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    label: String? = null,
    error: String? = null,
    compact: Boolean = false,
    plain: Boolean = false,
    enabled: Boolean = true,
    container: Color? = null,
    textStyle: TextStyle = if (compact || plain) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    if (label == null && error == null) {
        InputBox(value, onValueChange, placeholder, modifier, leadingIcon, singleLine, minHeight, visualTransformation, null, false, compact, plain, enabled, container, textStyle, keyboardOptions, keyboardActions, trailing)
        return
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null) {
            Text(label, color = FlesTheme.colors.foreground, style = MaterialTheme.typography.titleSmall)
        }
        InputBox(value, onValueChange, placeholder, Modifier.fillMaxWidth(), leadingIcon, singleLine, minHeight, visualTransformation, label, error != null, compact, plain, enabled, container, textStyle, keyboardOptions, keyboardActions, trailing)
        if (error != null) InlineNotice(error, filled = false)
    }
}

@Composable
private fun InputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier,
    leadingIcon: ImageVector?,
    singleLine: Boolean,
    minHeight: Dp,
    visualTransformation: VisualTransformation,
    label: String?,
    invalid: Boolean,
    compact: Boolean,
    plain: Boolean,
    enabled: Boolean,
    container: Color?,
    textStyle: TextStyle,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    trailing: (@Composable RowScope.() -> Unit)?
) {
    val colors = FlesTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(
        when {
            compact -> FlesTheme.radius.small
            singleLine -> 24.dp
            else -> FlesTheme.radius.medium
        }
    )
    val outline = when {
        invalid -> colors.destructive
        focused -> colors.primary
        else -> Color.Transparent
    }
    val box = if (plain) {
        Modifier.defaultMinSize(minHeight = minHeight)
    } else {
        Modifier
            .defaultMinSize(minHeight = if (compact) minHeight.coerceAtMost(44.dp) else minHeight.coerceAtLeast(48.dp))
            .clip(shape)
            .background(container ?: LocalFieldContainer.current ?: colors.card)
            .border(1.5.dp, outline, shape)
            .padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (singleLine) 0.dp else 12.dp)
    }
    Row(
        modifier = modifier.then(box),
        verticalAlignment = if (singleLine || plain) Alignment.CenterVertically else Alignment.Top
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, null, modifier = Modifier.size(20.dp), tint = colors.mutedForeground)
            Spacer(Modifier.width(10.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
            enabled = enabled,
            textStyle = textStyle.copy(color = colors.foreground),
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            cursorBrush = SolidColor(colors.primary),
            interactionSource = interactionSource,
            visualTransformation = visualTransformation,
            decorationBox = { inner ->
                Box(contentAlignment = if (textStyle.textAlign == TextAlign.Center) Alignment.Center else Alignment.TopStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = colors.mutedForeground, style = textStyle, maxLines = if (singleLine) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            }
        )
        trailing?.invoke(this)
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = FlesTheme.colors.card,
    elevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(FlesTheme.radius.medium)
    CompositionLocalProvider(LocalFieldContainer provides FlesTheme.colors.background) {
        if (onClick != null) {
            Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, shadowElevation = elevation, content = content)
        } else {
            Surface(modifier = modifier, shape = shape, color = color, shadowElevation = elevation, content = content)
        }
    }
}

@Composable
fun Badge(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    val colors = FlesTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(FlesTheme.radius.full),
        color = if (active) colors.primaryFill else colors.card
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            color = if (active) colors.primaryForeground else colors.mutedForeground,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
fun EmptyState(
    title: String,
    description: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    tone: Tone? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LeadingIcon(
            icon,
            tone = tone ?: Tone(colors.card, colors.mutedForeground),
            size = 64.dp,
            iconSize = FlesTheme.icon.hero,
            circle = true
        )
        Spacer(Modifier.height(16.dp))
        Text(title, modifier = Modifier.semantics { heading() }, color = colors.foreground, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (description != null) {
            Spacer(Modifier.height(4.dp))
            Text(description, color = colors.mutedForeground, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        if (content != null) {
            Spacer(Modifier.height(16.dp))
            content()
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            AppButton(text = actionLabel, onClick = onAction, leadingIcon = actionIcon)
        }
        if (secondaryLabel != null && onSecondary != null) {
            Spacer(Modifier.height(8.dp))
            AppButton(text = secondaryLabel, onClick = onSecondary, variant = AppButtonVariant.Ghost)
        }
    }
}

@Composable
fun Skeleton(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    radius: Dp = FlesTheme.radius.md
) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(FlesTheme.colors.muted.withAlpha(alpha))
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        color = FlesTheme.colors.foreground,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
