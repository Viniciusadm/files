package com.archieapps.relay.ui.components

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha
import kotlinx.coroutines.delay

internal val PLAYER_BUTTON = 72.dp
internal val SPEED_STEPS = listOf(1f, 1.5f, 2f, 0.5f)

object VideoLoop {
    var enabled by mutableStateOf(true)
}

@Composable
fun VideoPlayerOverlay(
    title: String,
    uri: String,
    onClose: () -> Unit
) {
    var controlsVisible by remember { mutableStateOf(true) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            VideoPlayerContent(
                title = title,
                uri = uri,
                showTitleBar = true,
                controlsVisible = controlsVisible,
                onToggleControls = { controlsVisible = !controlsVisible },
                onControlsAutoHide = { controlsVisible = false },
                onClose = onClose
            )
        }
    }
}

@Composable
fun VideoPlayerContent(
    title: String,
    uri: String,
    showTitleBar: Boolean,
    controlsVisible: Boolean,
    onToggleControls: () -> Unit,
    onControlsAutoHide: () -> Unit,
    onClose: () -> Unit,
    autoPlay: Boolean = false,
    onPlayingChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reportPlaying by rememberUpdatedState(onPlayingChange)

    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = if (VideoLoop.enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = autoPlay
        }
    }
    LaunchedEffect(player, VideoLoop.enabled) {
        player.repeatMode = if (VideoLoop.enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var speedIndex by remember { mutableStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                reportPlaying(playWhenReady && player.playbackState != Player.STATE_ENDED)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) reportPlaying(false)
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                    durationMs = player.duration.takeIf { it > 0 } ?: 0L
                }
            }
        }
        player.addListener(listener)
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing && isPlaying) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
            if (durationMs <= 0L) {
                durationMs = player.duration.takeIf { it > 0 } ?: 0L
            }
            delay(200)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, scrubbing) {
        if (controlsVisible && isPlaying && !scrubbing) {
            delay(3500)
            onControlsAutoHide()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggleControls() })
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    this.player = player
                }
            }
        )

        if (isBuffering && !controlsVisible) {
            LoadingState(modifier = Modifier.align(Alignment.Center), color = Color.White)
        }

        if (controlsVisible) {
            if (showTitleBar) {
                MediaTopBar(title = title, onClose = onClose, modifier = Modifier.align(Alignment.TopCenter))
            }

            PlayBadge(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .semantics { contentDescription = if (isPlaying) "Pausar" else "Tocar" }
                    .clickable(role = Role.Button) {
                        if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0)
                            player.play()
                        } else if (player.isPlaying) player.pause() else player.play()
                    },
                size = PLAYER_BUTTON,
                icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                loading = isBuffering
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(MediaScrim)
                    .navigationBarsPadding()
                    .padding(horizontal = FlesTheme.space.screen, vertical = FlesTheme.space.sm)
            ) {
                SeekBar(
                    positionMs = if (scrubbing) scrubPositionMs else positionMs,
                    durationMs = durationMs,
                    onScrubStart = {
                        scrubbing = true
                        scrubPositionMs = positionMs
                        player.pause()
                    },
                    onScrubChange = { newPos -> scrubPositionMs = newPos },
                    onScrubEnd = { finalPos ->
                        player.seekTo(finalPos)
                        positionMs = finalPos
                        scrubbing = false
                        player.play()
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${playbackTime(if (scrubbing) scrubPositionMs else positionMs)} / ${playbackTime(durationMs)}",
                        modifier = Modifier.weight(1f),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium
                    )
                    AppChip(
                        "Repetir",
                        onClick = { VideoLoop.enabled = !VideoLoop.enabled },
                        selected = VideoLoop.enabled,
                        icon = if (VideoLoop.enabled) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        iconOnly = true,
                        container = Color.White.withAlpha(0.12f),
                        contentColor = Color.White
                    )
                    Spacer(Modifier.width(FlesTheme.space.sm))
                    SpeedChip(
                        speed = SPEED_STEPS[speedIndex],
                        onClick = {
                            speedIndex = (speedIndex + 1) % SPEED_STEPS.size
                            player.playbackParameters = PlaybackParameters(SPEED_STEPS[speedIndex])
                        }
                    )
                }
            }
        }
    }
}

internal fun playbackTime(ms: Long) = formatVideoDuration(ms).ifEmpty { "0:00" }

@Composable
internal fun SpeedChip(
    speed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = Color.White.withAlpha(0.12f),
    contentColor: Color = Color.White
) {
    val label = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x".replace('.', ',')
    AppChip(
        label,
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "Velocidade $label" },
        toggle = false,
        container = container,
        contentColor = contentColor
    )
}

@Composable
internal fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    onScrubStart: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    color: Color = Color.White,
    trackColor: Color = Color.White.withAlpha(0.3f)
) {
    var widthPx by remember { mutableStateOf(0) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress by remember(positionMs, safeDuration) {
        derivedStateOf { (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) }
    }
    var dragPosition by remember { mutableLongStateOf(positionMs) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(FlesTheme.icon.touch)
            .semantics {
                contentDescription = "Posição"
                stateDescription = "${playbackTime(positionMs)} de ${playbackTime(durationMs)}"
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                if (durationMs > 0L) {
                    setProgress { target ->
                        onScrubStart()
                        onScrubEnd((target.coerceIn(0f, 1f) * durationMs).toLong())
                        true
                    }
                }
            }
            .onSizeChanged { widthPx = it.width }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val ratio = (startOffset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        dragPosition = (ratio * durationMs).toLong()
                        onScrubStart()
                        onScrubChange(dragPosition)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val ratio = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        dragPosition = (ratio * durationMs).toLong()
                        onScrubChange(dragPosition)
                    },
                    onDragEnd = { onScrubEnd(dragPosition) },
                    onDragCancel = { onScrubEnd(dragPosition) }
                )
            }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures(onTap = { offset ->
                    val ratio = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                    val target = (ratio * durationMs).toLong()
                    onScrubStart()
                    onScrubChange(target)
                    onScrubEnd(target)
                })
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(trackColor)
                .align(Alignment.Center)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(3.dp)
                .clip(CircleShape)
                .background(color)
                .align(Alignment.CenterStart)
        )
        val thumbOffsetPx = (progress * widthPx).toInt()
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offsetPx(thumbOffsetPx)
                .size(14.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

private fun Modifier.offsetPx(x: Int): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.place(x - placeable.width / 2, 0)
        }
    }
)
