package com.archieapps.relay.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.archieapps.relay.ui.theme.Nunito
import com.archieapps.relay.ui.theme.ButtonText
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.archieapps.relay.ui.theme.withAlpha

enum class AppButtonVariant {
    Default,
    Destructive,
    Outline,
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
    leadingIcon: ImageVector? = null
) {
    val colors = FlesTheme.colors
    val dimmed = !enabled && (variant == AppButtonVariant.Default || variant == AppButtonVariant.Destructive)
    val bg = if (dimmed) colors.muted else when (variant) {
        AppButtonVariant.Default -> colors.primaryFill
        AppButtonVariant.Destructive -> colors.destructiveFill
        AppButtonVariant.Outline -> colors.secondary
        AppButtonVariant.Secondary -> colors.secondary
        AppButtonVariant.Ghost -> Color.Transparent
    }
    val fg = if (dimmed) colors.mutedForeground else when (variant) {
        AppButtonVariant.Default -> colors.primaryForeground
        AppButtonVariant.Destructive -> colors.destructiveForeground
        AppButtonVariant.Outline -> colors.foreground
        AppButtonVariant.Secondary -> colors.secondaryForeground
        AppButtonVariant.Ghost -> colors.foreground
    }
    Surface(
        modifier = modifier
            .height(52.dp)
            .alpha(if (enabled || dimmed) 1f else 0.5f)
            .clip(CircleShape)
            .clickable(enabled = enabled && !loading, onClick = onClick),
        shape = CircleShape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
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
                Text(text, color = fg, style = ButtonText, maxLines = 1)
            }
        }
    }
}

val ScreenHeaderPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(ScreenHeaderPadding)
            .padding(start = if (onBack == null) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalHeaderAction provides true) {
            if (onBack != null) {
                IconButtonBox(Icons.AutoMirrored.Filled.ArrowBack, onClick = onBack, iconSize = 22.dp, contentDescription = "Voltar")
                Spacer(Modifier.width(12.dp))
            }
        }
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = FlesTheme.colors.foreground,
            fontSize = if (onBack == null) 28.sp else 20.sp,
            lineHeight = if (onBack == null) 34.sp else 26.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = if (onBack == null) (-0.4).sp else 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
    minHeight: Dp = 36.dp,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val colors = FlesTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(if (singleLine) 24.dp else 20.dp)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight.coerceAtLeast(48.dp))
            .clip(shape)
            .background(colors.card)
            .border(1.5.dp, if (focused) colors.primary else Color.Transparent, shape)
            .padding(horizontal = 18.dp, vertical = if (singleLine) 0.dp else 12.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, null, modifier = Modifier.size(20.dp), tint = colors.mutedForeground)
            Spacer(Modifier.width(10.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            textStyle = TextStyle(color = colors.foreground, fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
            singleLine = singleLine,
            cursorBrush = SolidColor(colors.primary),
            interactionSource = interactionSource,
            visualTransformation = visualTransformation,
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(placeholder, color = colors.mutedForeground, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = if (singleLine) 1 else Int.MAX_VALUE)
                    }
                    inner()
                }
            }
        )
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = FlesTheme.colors.card,
        content = content
    )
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
    onAction: (() -> Unit)? = null
) {
    val colors = FlesTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.card),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, modifier = Modifier.size(30.dp), tint = colors.mutedForeground)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = colors.foreground, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        if (description != null) {
            Spacer(Modifier.height(4.dp))
            Text(description, color = colors.mutedForeground, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            AppButton(text = actionLabel, onClick = onAction)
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
