package com.archieapps.relay.ui.components

import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.archieapps.relay.ui.theme.DarkFlesColors
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha
import kotlinx.coroutines.delay

private const val SKIP_MS = 10_000L

class AudioPlayback(context: Context, uri: String) {
    private val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setMediaItem(MediaItem.fromUri(uri))
        prepare()
    }

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(true)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var speedIndex by mutableIntStateOf(0)
        private set
    var scrubbing by mutableStateOf(false)
        private set
    var scrubPositionMs by mutableLongStateOf(0L)
        private set
    private var resumeAfterScrub = false

    val shownPositionMs get() = if (scrubbing) scrubPositionMs else positionMs
    val speed get() = SPEED_STEPS[speedIndex]

    private val listener = object : Player.Listener {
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

    init {
        player.addListener(listener)
    }

    fun tick() {
        if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0L)
        if (durationMs <= 0L) durationMs = player.duration.takeIf { it > 0 } ?: 0L
    }

    fun play() {
        AudioFocus.claim(this)
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
    }

    fun pause() = player.pause()

    fun toggle() = if (player.isPlaying) pause() else play()

    fun skip(by: Long) {
        val limit = if (durationMs > 0) durationMs else Long.MAX_VALUE
        val target = (player.currentPosition + by).coerceIn(0L, limit)
        player.seekTo(target)
        positionMs = target
    }

    fun startScrub() {
        resumeAfterScrub = player.isPlaying
        scrubbing = true
        scrubPositionMs = positionMs
        player.pause()
    }

    fun scrubTo(position: Long) {
        scrubPositionMs = position
    }

    fun endScrub(position: Long) {
        player.seekTo(position)
        positionMs = position
        scrubbing = false
        if (resumeAfterScrub) play()
    }

    fun cycleSpeed() {
        speedIndex = (speedIndex + 1) % SPEED_STEPS.size
        player.playbackParameters = PlaybackParameters(speed)
    }

    fun release() {
        AudioFocus.forget(this)
        player.removeListener(listener)
        player.release()
    }
}

private object AudioFocus {
    private var current: AudioPlayback? = null

    fun claim(playback: AudioPlayback) {
        current?.takeIf { it !== playback }?.pause()
        current = playback
    }

    fun forget(playback: AudioPlayback) {
        if (current === playback) current = null
    }
}

@Composable
fun rememberAudioPlayback(uri: String?): AudioPlayback? {
    val context = LocalContext.current
    val playback = remember(uri) { uri?.let { AudioPlayback(context.applicationContext, it) } }
    DisposableEffect(playback) {
        onDispose { playback?.release() }
    }
    LaunchedEffect(playback) {
        if (playback == null) return@LaunchedEffect
        while (true) {
            playback.tick()
            delay(200)
        }
    }
    return playback
}

@Composable
fun InlineAudioPlayer(
    title: String,
    playback: AudioPlayback?,
    loading: Boolean,
    onPlayRequest: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    foreground: Color = FlesTheme.colors.foreground
) {
    val colors = FlesTheme.colors
    var fullscreen by remember { mutableStateOf(false) }
    var pendingPlay by remember { mutableStateOf(false) }
    LaunchedEffect(playback) {
        if (playback != null && pendingPlay) {
            pendingPlay = false
            playback.play()
        }
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (enabled) colors.primaryFill else colors.primaryFill.withAlpha(0.4f))
                .clickable(enabled = enabled && !loading) {
                    if (playback == null) {
                        pendingPlay = true
                        onPlayRequest()
                    } else {
                        playback.toggle()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val waiting = loading || (playback != null && playback.isBuffering && !playback.isPlaying && playback.durationMs == 0L)
            when {
                waiting -> CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                playback?.isPlaying == true -> Icon(Icons.Filled.Pause, "Pausar", tint = Color.White, modifier = Modifier.size(22.dp))
                else -> Icon(Icons.Filled.PlayArrow, "Tocar", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            SeekBar(
                positionMs = playback?.shownPositionMs ?: 0L,
                durationMs = playback?.durationMs ?: 0L,
                onScrubStart = { playback?.startScrub() },
                onScrubChange = { playback?.scrubTo(it) },
                onScrubEnd = { playback?.endScrub(it) },
                color = colors.primary,
                trackColor = foreground.withAlpha(0.2f)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    formatVideoDuration(playback?.shownPositionMs ?: 0L).ifEmpty { "0:00" },
                    color = foreground.withAlpha(0.75f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatVideoDuration(playback?.durationMs ?: 0L),
                    color = foreground.withAlpha(0.75f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (playback != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(FlesTheme.radius.full))
                    .background(foreground.withAlpha(0.1f))
                    .clickable { playback.cycleSpeed() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val speed = playback.speed
                Text(if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x", color = foreground, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled && !loading) {
                    if (playback == null) {
                        pendingPlay = true
                        onPlayRequest()
                    }
                    fullscreen = true
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Fullscreen, "Tela cheia", tint = foreground.withAlpha(0.8f), modifier = Modifier.size(22.dp))
        }
    }
    if (fullscreen && playback != null) {
        AudioPlayerOverlay(title = title, playback = playback, onClose = { fullscreen = false })
    }
}

@Composable
fun AudioPlayerOverlay(
    title: String,
    playback: AudioPlayback,
    onClose: () -> Unit
) {
    val accent = DarkFlesColors.primary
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
                        positionMs = playback.shownPositionMs,
                        durationMs = playback.durationMs,
                        onScrubStart = playback::startScrub,
                        onScrubChange = playback::scrubTo,
                        onScrubEnd = playback::endScrub
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            formatVideoDuration(playback.shownPositionMs).ifEmpty { "0:00" },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            formatVideoDuration(playback.durationMs),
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
                    PlayerControlButton(onClick = { playback.skip(-SKIP_MS) }) {
                        Icon(Icons.Filled.Replay10, "Voltar 10 segundos", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(FlesTheme.colors.primaryFill)
                            .clickable { playback.toggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (playback.isBuffering && !playback.isPlaying && playback.durationMs == 0L) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color.White, strokeWidth = 3.dp)
                        } else {
                            Icon(
                                if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (playback.isPlaying) "Pausar" else "Tocar",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    PlayerControlButton(onClick = { playback.skip(SKIP_MS) }) {
                        Icon(Icons.Filled.Forward10, "Avançar 10 segundos", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
                SpeedChip(speed = playback.speed, onClick = playback::cycleSpeed)
            }
        }
    }
}
