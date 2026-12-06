package app.lutusplay.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.lutusplay.AppGraph
import app.lutusplay.data.playback.ProgressEntry
import app.lutusplay.ui.components.MessagePane
import app.lutusplay.ui.theme.findActivity
import app.lutusplay.MainActivity
import app.lutusplay.data.playback.PlaybackHandoff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope

private val SPEEDS = listOf(1f, 1.25f, 1.5f, 0.75f, 2f)

@Composable
fun PlayerScreen(graph: AppGraph, onBack: () -> Unit) {
    val request = remember { PlaybackHandoff.current }
    if (request == null) {
        MessagePane(
            title = "Nothing to play",
            message = "This player was opened without a stream. Go back and pick a source.",
        )
        return
    }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }

    val player = remember {
        val dataSource = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(request.headers)
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .build()
    }

    BackHandler { onBack() }

    LaunchedEffect(player) {
        val builder = MediaItem.Builder().setUri(request.url)
        val subtitleConfigurations = request.subtitles.take(6).map { subtitle ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(mimeTypeFor(subtitle.url))
                .setLanguage(subtitle.lang)
                .setLabel(subtitle.label ?: subtitle.lang)
                .setSelectionFlags(0)
                .build()
        }
        if (subtitleConfigurations.isNotEmpty()) {
            builder.setSubtitleConfigurations(subtitleConfigurations)
        }
        player.setMediaItem(builder.build())
        player.prepare()
        player.playWhenReady = true
        request.target?.let { graph.tracker.onPlay(it) }
    }

    DisposableEffect(player) {
        onDispose {
            player.pause()
            val positionMs = player.currentPosition
            val durationMs = player.duration.coerceAtLeast(0L)
            val fraction = if (durationMs > 0) positionMs.toDouble() / durationMs else 0.0
            request.target?.let { target ->
                graph.tracker.onStop(target, fraction * 100.0)
                if (request.poster != null || positionMs > 0) {
                    CoroutineScope(Dispatchers.IO).launch {
                        graph.progressStore.record(
                            ProgressEntry(
                                id = target.id,
                                type = target.type,
                                title = target.title,
                                poster = request.poster,
                                season = target.season,
                                episode = target.episode,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (isActive) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            playing = player.isPlaying
            delay(500)
        }
    }

    LaunchedEffect(controlsVisible, playing) {
        if (controlsVisible && playing) {
            delay(3500)
            controlsVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTap = { offset ->
                        val delta = if (offset.x < size.width / 2) -10_000L else 10_000L
                        val target = (player.currentPosition + delta).coerceIn(0L, duration.coerceAtLeast(0L))
                        player.seekTo(target)
                    },
                )
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.65f),
                            0.35f to Color.Transparent,
                            0.7f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.8f),
                        ),
                    )
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        request.subtitle?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                            )
                        }
                    }
                    IconButton(onClick = {
                        (activity as? MainActivity)?.enterPictureInPicture()
                    }) {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                    }
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            if (player.isPlaying) player.pause() else player.play()
                        },
                    ) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Column(modifier = Modifier.fillMaxWidth()) {
                    val shown = seekPreview ?: position
                    Text(
                        text = "${formatTime(shown)}  /  ${formatTime(duration)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Slider(
                        value = shown.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
                        onValueChange = { seekPreview = it.toLong() },
                        onValueChangeFinished = {
                            seekPreview?.let { player.seekTo(it) }
                            seekPreview = null
                        },
                        valueRange = 0f..(duration.coerceAtLeast(1L)).toFloat(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Speed ${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}×",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .pointerInput(speed) {
                                    detectTapGestures(
                                        onTap = {
                                            val index = (SPEEDS.indexOf(speed) + 1) % SPEEDS.size
                                            speed = SPEEDS[index]
                                            player.setPlaybackSpeed(speed)
                                        },
                                    )
                                },
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Double-tap sides to seek",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

private fun mimeTypeFor(url: String): String {
    val path = url.substringBefore('?').lowercase()
    return when {
        path.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
