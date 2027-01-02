package com.archieapps.relay.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    val isPreparing get() = isBuffering && !isPlaying && durationMs == 0L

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
    foreground: Color = FlesTheme.colors.foreground,
    accent: Color = FlesTheme.colors.primary
) {
    var fullscreen by remember { mutableStateOf(false) }
    var pendingPlay by remember { mutableStateOf(false) }
    LaunchedEffect(playback) {
        if (playback != null && pendingPlay) {
            pendingPlay = false
            playback.play()
        }
    }
    Row(modifier = modifier.fillMaxWidth()) {
        PlayPauseButton(
            playing = playback?.isPlaying == true,
            waiting = loading || playback?.isPreparing == true,
            enabled = enabled,
            size = 40.dp,
            disabledColor = foreground,
            onClick = {
                if (playback == null) {
                    pendingPlay = true
                    onPlayRequest()
                } else {
                    playback.toggle()
                }
            }
        )
        Spacer(Modifier.width(FlesTheme.space.sm))
        AudioTimeline(playback, color = accent, foreground = foreground, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(FlesTheme.space.xs))
        if (playback != null) {
            SpeedChip(playback.speed, onClick = playback::cycleSpeed, container = foreground.withAlpha(0.1f), contentColor = foreground)
        }
        AppIconButton(
            Icons.Filled.Fullscreen,
            "Tela cheia",
            onClick = {
                if (playback == null) {
                    pendingPlay = true
                    onPlayRequest()
                }
                fullscreen = true
            },
            tint = foreground,
            iconSize = FlesTheme.icon.action,
            enabled = enabled && !loading,
            disabledTint = foreground
        )
    }
    if (fullscreen && playback != null) {
        AudioPlayerOverlay(title = title, playback = playback, onClose = { fullscreen = false })
    }
}

@Composable
private fun PlayPauseButton(
    playing: Boolean,
    waiting: Boolean,
    onClick: () -> Unit,
    size: Dp,
    enabled: Boolean = true,
    disabledColor: Color = Color.White
) {
    val tint = if (enabled) FlesTheme.colors.primaryForeground else disabledColor
    Box(
        modifier = Modifier
            .size(maxOf(size, FlesTheme.icon.touch))
            .clip(CircleShape)
            .clickable(enabled = enabled && !waiting, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (playing) "Pausar" else "Tocar" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(size).clip(CircleShape).background(if (enabled) FlesTheme.colors.primaryFill else disabledColor.withAlpha(0.12f)),
            contentAlignment = Alignment.Center
        ) {
            if (waiting) CircularProgressIndicator(modifier = Modifier.size(size * 0.45f), color = tint, strokeWidth = 2.dp)
            else Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = tint, modifier = Modifier.size(size * 0.58f))
        }
    }
}

@Composable
private fun AudioTimeline(playback: AudioPlayback?, color: Color, foreground: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        SeekBar(
            positionMs = playback?.shownPositionMs ?: 0L,
            durationMs = playback?.durationMs ?: 0L,
            onScrubStart = { playback?.startScrub() },
            onScrubChange = { playback?.scrubTo(it) },
            onScrubEnd = { playback?.endScrub(it) },
            color = color,
            trackColor = foreground.withAlpha(0.25f)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(top = 34.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(playbackTime(playback?.shownPositionMs ?: 0L), color = foreground, style = MaterialTheme.typography.labelSmall)
            Text(formatVideoDuration(playback?.durationMs ?: 0L), color = foreground, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun AudioPlayerOverlay(
    title: String,
    playback: AudioPlayback,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            MediaTopBar(title = "Áudio", onClose = onClose)
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val short = maxHeight < 420.dp
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(FlesTheme.space.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (short) FlesTheme.space.md else FlesTheme.space.xl, Alignment.CenterVertically)
                ) {
                    if (!short) LeadingIcon(Icons.Filled.GraphicEq, tone = DarkFlesColors.tones.blue, size = 132.dp, circle = true)
                    Text(
                        title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    AudioTimeline(playback, color = Color.White, foreground = Color.White, modifier = Modifier.fillMaxWidth())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FlesTheme.space.xl)
                    ) {
                        MediaIconButton(Icons.Filled.Replay10, "Voltar 10 segundos", onClick = { playback.skip(-SKIP_MS) })
                        PlayPauseButton(playing = playback.isPlaying, waiting = playback.isPreparing, onClick = { playback.toggle() }, size = PLAYER_BUTTON)
                        MediaIconButton(Icons.Filled.Forward10, "Avançar 10 segundos", onClick = { playback.skip(SKIP_MS) })
                    }
                    SpeedChip(speed = playback.speed, onClick = playback::cycleSpeed)
                }
            }
        }
    }
}
