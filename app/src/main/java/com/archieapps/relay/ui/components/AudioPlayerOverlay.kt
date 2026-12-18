package com.archieapps.relay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha
import kotlinx.coroutines.delay

private const val SKIP_MS = 10_000L

@Composable
fun AudioPlayerOverlay(
    title: String,
    uri: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val accent = FlesTheme.colors.primary
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var speedIndex by remember { mutableStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var resumeAfterScrub by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                    durationMs = player.duration.takeIf { it > 0 } ?: 0L
                }
                if (state == Player.STATE_ENDED) positionMs = durationMs
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0L)
            if (durationMs <= 0L) durationMs = player.duration.takeIf { it > 0 } ?: 0L
            delay(200)
        }
    }

    fun toggle() {
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
    }

    fun skip(by: Long) {
        val limit = if (durationMs > 0) durationMs else Long.MAX_VALUE
        val target = (player.currentPosition + by).coerceIn(0L, limit)
        player.seekTo(target)
        positionMs = target
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Áudio",
                    modifier = Modifier.weight(1f),
                    color = Color.White.withAlpha(0.7f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                PlayerControlButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .clip(CircleShape)
                        .background(accent.withAlpha(0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.GraphicEq, null, tint = accent, modifier = Modifier.size(64.dp))
                }
                Text(
                    title,
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SeekBar(
                        positionMs = if (scrubbing) scrubPositionMs else positionMs,
                        durationMs = durationMs,
                        onScrubStart = {
                            resumeAfterScrub = player.isPlaying
                            scrubbing = true
                            scrubPositionMs = positionMs
                            player.pause()
                        },
                        onScrubChange = { scrubPositionMs = it },
                        onScrubEnd = { target ->
                            player.seekTo(target)
                            positionMs = target
                            scrubbing = false
                            if (resumeAfterScrub) player.play()
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            formatVideoDuration(if (scrubbing) scrubPositionMs else positionMs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            formatVideoDuration(durationMs),
                            color = Color.White.withAlpha(0.7f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    PlayerControlButton(onClick = { skip(-SKIP_MS) }) {
                        Icon(Icons.Filled.Replay10, "Voltar 10 segundos", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { toggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isBuffering && !isPlaying) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color.White, strokeWidth = 3.dp)
                        } else {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (isPlaying) "Pausar" else "Tocar",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    PlayerControlButton(onClick = { skip(SKIP_MS) }) {
                        Icon(Icons.Filled.Forward10, "Avançar 10 segundos", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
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
