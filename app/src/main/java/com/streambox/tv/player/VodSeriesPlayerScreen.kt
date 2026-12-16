@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.streambox.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.streambox.core.designsystem.DisplayFontFamily
import com.streambox.core.designsystem.StreamColors
import com.streambox.core.designsystem.tvFocus
import com.streambox.tv.StreamBoxStore
import com.streambox.ui.ScreensaverState
import com.streambox.tv.subtitles.DownloadedSubtitle
import com.streambox.tv.subtitles.OnlineSubtitleItem
import com.streambox.tv.subtitles.OpenSubtitlesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One playable movie/episode in the VOD playlist (contract API). */
data class VodPlaybackItem(
    val id: String,
    val title: String,
    val streamUrl: String,
    val posterUrl: String = "",
    val season: Int? = null,
    val episode: Int? = null,
    val seriesId: String = ""
)

private const val CONTROLS_AUTO_HIDE_MS = 5_000L

private fun subtitleLanguageCode(language: String): String = when (language.lowercase()) {
    "arabic" -> "ar"
    "english" -> "en"
    "french" -> "fr"
    "spanish" -> "es"
    "german" -> "de"
    "turkish" -> "tr"
    else -> language.take(2).lowercase().ifBlank { "en" }
}

/** Strip release tags / SxxExx so OpenSubtitles search matches. */
private fun cleanSearchTitle(title: String): String =
    title
        .replace(Regex("(?i)\\bS\\d{1,2}E\\d{1,3}\\b"), " ")
        .replace(Regex("(?i)\\b(1080p|720p|480p|2160p|4k|bluray|web[- ]?dl|webrip|hdrip|x264|x265|hevc)\\b"), " ")
        .replace(Regex("[._\\[\\]()]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { title }

/**
 * Movie / series player, rebuilt from the decompiled
 * VodSeriesPlayerScreen: resume + progress saving, +-10s seek with
 * badge, next/previous episode, auto-play-next from Settings, online
 * subtitle picker (OpenSubtitles, key from Settings only) with
 * sidecar attach, and embedded subtitle track selection.
 *
 * Keys: with controls hidden, Left/Right seek 10s and Center/Up/Down
 * reveal the bar; with the bar visible, arrows navigate its buttons.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun VodPlayerScreen(
    items: List<VodPlaybackItem>,
    initialIndex: Int,
    startFromBeginning: Boolean = false,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        ScreensaverState.playingCount++
        onDispose { ScreensaverState.playingCount-- }
    }
    var settings by remember { mutableStateOf(StreamBoxStore.settings(context)) }
    val player = remember { Media3PlayerFactory.createVodPlayer(context) }

    var index by remember {
        mutableIntStateOf(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    }
    val item = items.getOrNull(index)

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var seekBadge by remember { mutableStateOf<String?>(null) }
    var attachedSubtitle by remember { mutableStateOf<DownloadedSubtitle?>(null) }
    var subtitleFallbackTried by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showSubtitlePicker by remember { mutableStateOf(false) }
    var showTrackPicker by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var currentTracks by remember { mutableStateOf<Tracks?>(null) }

    // Latest values for the player listener, which is registered once.
    val latestItem by rememberUpdatedState(item)
    val latestIndex by rememberUpdatedState(index)

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
    LaunchedEffect(controlsVisible) {
        if (controlsVisible && !showSubtitlePicker && !showTrackPicker) {
            runCatching { playFocus.requestFocus() }
        }
    }

    fun bumpInteraction() {
        controlsVisible = true
        interactionTick++
    }

    fun saveProgressNow() {
        val current = latestItem ?: return
        val duration = player.duration
        val position = player.currentPosition
        if (duration > 0 && position >= 0) {
            PlaybackProgressStore.saveProgress(
                context = context,
                itemId = current.id,
                progressTitleKey = current.streamUrl,
                positionMs = position,
                durationMs = duration
            )
            if (current.seriesId.isNotBlank()) {
                val fraction = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                StreamBoxStore.saveProgress(context, current.seriesId, fraction, position, duration)
            }
        }
    }

    PauseOnBackground(player) { saveProgressNow() }

    fun goTo(newIndex: Int) {
        if (newIndex !in items.indices || newIndex == index) return
        saveProgressNow()
        index = newIndex
        bumpInteraction()
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
        bumpInteraction()
    }

    fun seekBy(forward: Boolean) {
        if (forward) player.seekForward10Seconds() else player.seekBackward10Seconds()
        seekBadge = if (forward) "+10s" else "-10s"
        // Silent: seeking never shows the control bar.
    }

    // Load / reload when the playlist item changes, resuming if enabled.
    LaunchedEffect(index) {
        val current = item ?: return@LaunchedEffect
        errorMessage = null
        attachedSubtitle = null
        subtitleFallbackTried = false
        isBuffering = true
        positionMs = 0L
        durationMs = 0L
        val resumeMs = if (settings.resumePlayback && !startFromBeginning) {
            PlaybackProgressStore.getResumePositionMs(context, current.id)
                .takeIf { it > 0 }
                ?: StreamBoxStore.progressPositionMs(context, current.streamUrl)
        } else {
            0L
        }
        player.setMediaItem(
            Media3PlayerFactory.buildMediaItem(current.streamUrl, current.title),
            resumeMs
        )
        player.prepare()
        player.playWhenReady = true
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        errorMessage = null
                        durationMs = player.duration.coerceAtLeast(0L)
                    }
                    Player.STATE_ENDED -> {
                        saveProgressNow()
                        if (settings.autoPlayNext && latestIndex < items.lastIndex) {
                            index = latestIndex + 1
                        } else {
                            controlsVisible = true
                        }
                    }
                    else -> Unit
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                // Safety net: a bad sidecar subtitle must not kill playback.
                val current = latestItem
                if (attachedSubtitle != null && !subtitleFallbackTried && current != null) {
                    subtitleFallbackTried = true
                    attachedSubtitle = null
                    statusMessage = "That subtitle broke playback — continuing without it"
                    Media3PlayerFactory.attachSubtitlePreservingPosition(
                        player, current.streamUrl, current.title, null
                    )
                } else {
                    isBuffering = false
                    errorMessage =
                        "Playback failed. Check stream or network connection. " +
                            "(${error.errorCodeName})"
                }
            }
        }
        player.addListener(listener)
        onDispose {
            saveProgressNow()
            player.removeListener(listener)
            player.release()
        }
    }

    // Position ticker + progress saving every 2 seconds.
    LaunchedEffect(index) {
        var tick = 0
        while (true) {
            delay(1_000L)
            tick++
            positionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0) durationMs = player.duration
            if (player.isPlaying && tick % 10 == 0) saveProgressNow()
        }
    }

    // Controls auto-hide; focus movement on the bar resets the timer.
    LaunchedEffect(controlsVisible, interactionTick, showSubtitlePicker, showTrackPicker) {
        if (controlsVisible && !showSubtitlePicker && !showTrackPicker) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekBadge) {
        if (seekBadge != null) {
            delay(800L)
            seekBadge = null
        }
    }
    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(4_000L)
            statusMessage = null
        }
    }

    BackHandler {
        when {
            showExitConfirm -> showExitConfirm = false
            showSubtitlePicker -> showSubtitlePicker = false
            showTrackPicker -> showTrackPicker = false
            else -> showExitConfirm = true
        }
    }

    if (item == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Nothing to play",
                color = StreamColors.TextPrimary,
                fontSize = 22.sp
            )
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (controlsVisible) {
                            controlsVisible = false
                        } else {
                            bumpInteraction()
                        }
                    },
                    onDoubleTap = { offset ->
                        seekBy(forward = offset.x > size.width / 2)
                    }
                )
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (showSubtitlePicker || showTrackPicker || showExitConfirm) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.MediaPlayPause -> {
                        togglePlayPause(); true
                    }
                    Key.DirectionLeft -> {
                        if (!controlsVisible) {
                            seekBy(forward = false); true
                        } else {
                            false
                        }
                    }
                    Key.DirectionRight -> {
                        if (!controlsVisible) {
                            seekBy(forward = true); true
                        } else {
                            false
                        }
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!controlsVisible) {
                            bumpInteraction(); true
                        } else {
                            false
                        }
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!controlsVisible) {
                            bumpInteraction(); true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
    ) {
        VideoSurface(
            player = player,
            modifier = Modifier.fillMaxSize(),
            subtitleTextSizeFraction = when (settings.subtitleFontSize) {
                "Small" -> 0.04f
                "Large" -> 0.07f
                "Extra Large" -> 0.09f
                else -> 0.055f
            },
            subtitleShadow = settings.subtitleShadow,
            subtitleBackground = settings.subtitleBgColor
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                color = StreamColors.NeonCyan,
                modifier = Modifier.align(Alignment.Center).size(56.dp)
            )
        }

        seekBadge?.let { badge ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 28.dp, vertical = 16.dp)
            ) {
                Text(
                    text = badge,
                    color = StreamColors.NeonCyan,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        errorMessage?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(StreamColors.SurfaceGlass)
                    .padding(horizontal = 36.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = message,
                    color = StreamColors.TextPrimary,
                    fontSize = 20.sp
                )
                VodControlChip(label = "Retry", icon = Icons.Filled.PlayArrow) {
                    errorMessage = null
                    player.prepare()
                    player.playWhenReady = true
                    bumpInteraction()
                }
            }
        }

        statusMessage?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(text = message, color = StreamColors.TextPrimary, fontSize = 17.sp)
            }
        }

        if (controlsVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.6f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.8f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 64.dp, top = 40.dp, end = 64.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Now Playing: ${item.title}",
                    color = StreamColors.TextPrimary,
                    fontFamily = DisplayFontFamily,
                    fontSize = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val episodeLabel = if (item.season != null && item.episode != null) {
                    "S${item.season} E${item.episode}"
                } else {
                    ""
                }
                val playlistLabel = if (items.size > 1) {
                    "${index + 1} / ${items.size}"
                } else {
                    ""
                }
                val subtitleLabel = attachedSubtitle?.let { "CC: ${it.title}" } ?: ""
                val meta = listOf(episodeLabel, playlistLabel, subtitleLabel)
                    .filter { it.isNotBlank() }
                    .joinToString("  •  ")
                if (meta.isNotBlank()) {
                    Text(text = meta, color = StreamColors.TextSecondary, fontSize = 17.sp)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 64.dp, end = 64.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Progress bar.
                val fraction = if (durationMs > 0) {
                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .pointerInput(durationMs) {
                            detectTapGestures { offset ->
                                if (durationMs > 0) {
                                    val target = (offset.x / size.width)
                                        .coerceIn(0f, 1f)
                                    player.seekTo(
                                        (target * durationMs).toLong()
                                    )
                                    bumpInteraction()
                                }
                            }
                        }
                        .pointerInput(durationMs) {
                            detectDragGestures { change, _ ->
                                if (durationMs > 0) {
                                    val target = (change.position.x / size.width)
                                        .coerceIn(0f, 1f)
                                    player.seekTo(
                                        (target * durationMs).toLong()
                                    )
                                    bumpInteraction()
                                }
                            }
                        }
                        .clip(RoundedCornerShape(4.dp))
                        .background(StreamColors.ProgressTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StreamColors.NeonCyan)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatPlaybackTime(positionMs),
                        color = StreamColors.TextPrimary,
                        fontSize = 17.sp
                    )
                    Text(
                        text = formatPlaybackTime(durationMs),
                        color = StreamColors.TextSecondary,
                        fontSize = 17.sp
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VodControlChip(
                        label = "Back",
                        icon = Icons.Filled.ArrowBack,
                        onFocus = { bumpInteraction() }
                    ) {
                        showExitConfirm = true
                    }
                    if (items.size > 1) {
                        VodControlChip(
                            label = "Previous",
                            icon = Icons.Filled.SkipPrevious,
                            enabled = index > 0,
                            onFocus = { bumpInteraction() }
                        ) { goTo(index - 1) }
                    }
                    VodControlChip(
                        label = "-10s",
                        icon = Icons.Filled.Replay10,
                        onFocus = { bumpInteraction() }
                    ) { seekBy(forward = false) }
                    VodPlayPauseButton(
                        isPlaying = isPlaying,
                        focusRequester = playFocus,
                        onFocus = { bumpInteraction() },
                        onClick = { togglePlayPause() }
                    )
                    VodControlChip(
                        label = "+10s",
                        icon = Icons.Filled.Forward10,
                        onFocus = { bumpInteraction() }
                    ) { seekBy(forward = true) }
                    if (items.size > 1) {
                        VodControlChip(
                            label = "Next",
                            icon = Icons.Filled.SkipNext,
                            enabled = index < items.lastIndex,
                            onFocus = { bumpInteraction() }
                        ) { goTo(index + 1) }
                    }
                    VodControlChip(
                        label = "Subtitles",
                        icon = Icons.Filled.Subtitles,
                        onFocus = { bumpInteraction() }
                    ) {
                        showTrackPicker = false
                        showSubtitlePicker = true
                    }
                    VodControlChip(
                        label = "CC Tracks",
                        icon = Icons.Filled.ClosedCaption,
                        onFocus = { bumpInteraction() }
                    ) {
                        showSubtitlePicker = false
                        showTrackPicker = true
                    }
                }
            }
        }

        if (showExitConfirm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .focusGroup()
                        .onPreviewKeyEvent { event ->
                            event.type == KeyEventType.KeyDown &&
                                (event.key == Key.DirectionUp ||
                                    event.key == Key.DirectionDown)
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(StreamColors.SurfaceGlass)
                        .padding(horizontal = 36.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Do you want to exit?",
                        color = StreamColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        VodControlChip(
                            label = "No",
                            icon = Icons.Filled.PlayArrow,
                            autoFocus = true
                        ) { showExitConfirm = false }
                        VodControlChip(
                            label = "Yes",
                            icon = Icons.Filled.ArrowBack
                        ) {
                            saveProgressNow()
                            onBack()
                        }
                    }
                }
            }
        }

        if (showSubtitlePicker) {
            OnlineSubtitlePickerOverlay(
                item = item,
                apiKey = settings.openSubtitlesApiKey,
                languageName = settings.subtitleLanguage,
                settings = settings,
                onSettingsChange = { updated ->
                    settings = updated
                    StreamBoxStore.saveSettings(context, updated)
                },
                attached = attachedSubtitle,
                onClose = { showSubtitlePicker = false },
                onTurnOff = {
                    attachedSubtitle = null
                    Media3PlayerFactory.attachSubtitlePreservingPosition(
                        player, item.streamUrl, item.title, null
                    )
                    statusMessage = "Subtitles off"
                    showSubtitlePicker = false
                },
                onDownloaded = { downloaded ->
                    attachedSubtitle = downloaded
                    subtitleFallbackTried = false
                    Media3PlayerFactory.attachSubtitlePreservingPosition(
                        player, item.streamUrl, item.title, downloaded
                    )
                    statusMessage = "Subtitle attached: ${downloaded.title}"
                    showSubtitlePicker = false
                    bumpInteraction()
                }
            )
        }

        if (showTrackPicker) {
            EmbeddedTrackPickerOverlay(
                tracks = currentTracks,
                onClose = { showTrackPicker = false },
                onSelect = { group, trackIndex ->
                    val builder = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    if (group != null && trackIndex >= 0) {
                        builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                    } else {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    }
                    player.trackSelectionParameters = builder.build()
                    attachedSubtitle = null
                    statusMessage = if (group == null) "Subtitles off" else "Subtitle track selected"
                    showTrackPicker = false
                    bumpInteraction()
                }
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VodPlayPauseButton(
    isPlaying: Boolean,
    focusRequester: FocusRequester? = null,
    onFocus: () -> Unit,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .then(
                if (focusRequester != null) {
                    Modifier.focusRequester(focusRequester)
                } else {
                    Modifier
                }
            )
            .tvFocus(scale = 1.08f, corner = 25.dp, onFocus = { if (it) onFocus() })
            .clip(CircleShape)
            .background(StreamColors.NeonCyan)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = StreamColors.TextOnAccent,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VodControlChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    autoFocus: Boolean = false,
    onFocus: () -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val chipFocus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) runCatching { chipFocus.requestFocus() }
    }
    Row(
        modifier = Modifier
            .focusRequester(chipFocus)
            .tvFocus(scale = 1.05f, corner = 50.dp, onFocus = {
                focused = it
                if (it) onFocus()
            })
            .clip(RoundedCornerShape(50))
            .background(
                if (focused) {
                    Brush.horizontalGradient(
                        listOf(StreamColors.NeonCyan, StreamColors.NeonCyan)
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(StreamColors.SurfaceGlass, StreamColors.SurfaceGlass)
                    )
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                focused -> StreamColors.TextOnAccent
                enabled -> StreamColors.NeonCyan
                else -> StreamColors.TextDim
            },
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = when {
                focused -> StreamColors.TextOnAccent
                enabled -> StreamColors.TextPrimary
                else -> StreamColors.TextDim
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OnlineSubtitlePickerOverlay(
    item: VodPlaybackItem,
    apiKey: String,
    languageName: String,
    settings: com.streambox.tv.StreamBoxSettingsState,
    onSettingsChange: (com.streambox.tv.StreamBoxSettingsState) -> Unit,
    attached: DownloadedSubtitle?,
    onClose: () -> Unit,
    onTurnOff: () -> Unit,
    onDownloaded: (DownloadedSubtitle) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<OnlineSubtitleItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var pickerError by remember { mutableStateOf<String?>(null) }
    val firstResultFocus = remember { FocusRequester() }

    LaunchedEffect(results) {
        if (results.isNotEmpty()) {
            runCatching { firstResultFocus.requestFocus() }
        }
    }

    LaunchedEffect(item.id) {
        if (apiKey.isBlank()) {
            pickerError = "Add your OpenSubtitles API key in Settings to search online subtitles."
            return@LaunchedEffect
        }
        loading = true
        pickerError = null
        try {
            results = OpenSubtitlesRepository(apiKey).search(
                title = cleanSearchTitle(item.title),
                language = subtitleLanguageCode(languageName),
                season = item.season,
                episode = item.episode
            )
            if (results.isEmpty()) {
                pickerError = "No subtitles found for this title."
            }
        } catch (e: Exception) {
            pickerError = "Subtitle search failed: ${e.message ?: "unknown error"}"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(470.dp)
            .background(StreamColors.SurfaceDark.copy(alpha = 0.88f))
            .padding(horizontal = 28.dp, vertical = 32.dp)
    ) {
        Text(
            text = "ONLINE SUBTITLES",
            color = StreamColors.TextPrimary,
            fontFamily = DisplayFontFamily,
            fontSize = 22.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${cleanSearchTitle(item.title)}  •  $languageName",
            color = StreamColors.TextSecondary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VodControlChip(label = "Close", icon = Icons.Filled.ArrowBack) { onClose() }
            if (attached != null) {
                VodControlChip(label = "Turn Off CC", icon = Icons.Filled.ClosedCaption) {
                    onTurnOff()
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "SUBTITLE STYLE",
            color = StreamColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Small", "Medium", "Large", "Extra Large").forEach { size ->
                VodControlChip(
                    label = if (settings.subtitleFontSize == size) "● $size" else size,
                    icon = Icons.Filled.ClosedCaption
                ) { onSettingsChange(settings.copy(subtitleFontSize = size)) }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("None", "Outline", "Shadow").forEach { shadow ->
                VodControlChip(
                    label = if (settings.subtitleShadow == shadow) {
                        "● Shadow: $shadow"
                    } else {
                        "Shadow: $shadow"
                    },
                    icon = Icons.Filled.ClosedCaption
                ) { onSettingsChange(settings.copy(subtitleShadow = shadow)) }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("None", "Shaded", "Solid").forEach { bg ->
                VodControlChip(
                    label = if (settings.subtitleBgColor == bg) {
                        "● Background: $bg"
                    } else {
                        "Background: $bg"
                    },
                    icon = Icons.Filled.ClosedCaption
                ) { onSettingsChange(settings.copy(subtitleBgColor = bg)) }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        // Live preview so the style is visible while adjusting.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "هذه ترجمة تجريبية لمعاينة الخط",
                color = Color.White,
                fontSize = when (settings.subtitleFontSize) {
                    "Small" -> 16.sp
                    "Large" -> 26.sp
                    "Extra Large" -> 32.sp
                    else -> 21.sp
                },
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when (settings.subtitleBgColor) {
                            "Shaded" -> Color.Black.copy(alpha = 0.55f)
                            "Solid" -> Color.Black
                            else -> Color.Transparent
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                style = androidx.compose.ui.text.TextStyle(
                    shadow = if (settings.subtitleShadow == "None") {
                        null
                    } else {
                        androidx.compose.ui.graphics.Shadow(
                            color = Color.Black,
                            offset = androidx.compose.ui.geometry.Offset(2f, 2f),
                            blurRadius = if (settings.subtitleShadow == "Shadow") 6f else 2f
                        )
                    }
                )
            )
        }
        Spacer(modifier = Modifier.height(18.dp))

        when {
            loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    color = StreamColors.NeonCyan,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "Loading online subtitles...",
                    color = StreamColors.TextPrimary,
                    fontSize = 18.sp
                )
            }
            pickerError != null -> Text(
                text = pickerError ?: "",
                color = StreamColors.TextSecondary,
                fontSize = 18.sp
            )
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(results, key = { it.id }) { result ->
                    val downloading = downloadingId == result.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (result == results.firstOrNull()) {
                                    Modifier.focusRequester(firstResultFocus)
                                } else {
                                    Modifier
                                }
                            )
                            .tvFocus(scale = 1.02f, corner = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StreamColors.SurfaceGlass)
                            .clickable(enabled = downloadingId == null) {
                                downloadingId = result.id
                                scope.launch {
                                    try {
                                        val downloaded =
                                            OpenSubtitlesRepository(apiKey).download(context, result)
                                        onDownloaded(downloaded)
                                    } catch (e: Exception) {
                                        pickerError =
                                            "Download failed: ${e.message ?: "unknown error"}"
                                    } finally {
                                        downloadingId = null
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (downloading) "Downloading ${result.title}" else result.title,
                            color = StreamColors.TextPrimary,
                            fontSize = 18.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(
                                result.language.uppercase(),
                                "${result.downloadCount} downloads",
                                if (result.rating > 0) "★ ${result.rating}" else "",
                                result.release
                            ).filter { it.isNotBlank() }.joinToString("  •  "),
                            color = StreamColors.TextMuted,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EmbeddedTrackPickerOverlay(
    tracks: Tracks?,
    onClose: () -> Unit,
    onSelect: (Tracks.Group?, Int) -> Unit
) {
    val textGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_TEXT } ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(480.dp)
            .background(StreamColors.SurfaceDark.copy(alpha = 0.96f))
            .padding(horizontal = 28.dp, vertical = 32.dp)
    ) {
        Text(
            text = "SUBTITLE TRACKS",
            color = StreamColors.TextPrimary,
            fontFamily = DisplayFontFamily,
            fontSize = 22.sp
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VodControlChip(label = "Close", icon = Icons.Filled.ArrowBack) { onClose() }
            VodControlChip(label = "Turn Off CC", icon = Icons.Filled.ClosedCaption) {
                onSelect(null, -1)
            }
        }
        Spacer(modifier = Modifier.height(18.dp))

        if (textGroups.isEmpty()) {
            Text(
                text = "No embedded subtitle tracks in this stream. " +
                    "Use Subtitles to search online.",
                color = StreamColors.TextSecondary,
                fontSize = 18.sp
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                textGroups.forEach { group ->
                    items(group.length) { trackIndex ->
                        val format = group.getTrackFormat(trackIndex)
                        val label = listOfNotNull(
                            format.label,
                            format.language?.uppercase(),
                            format.codecs
                        ).filter { it.isNotBlank() }.joinToString("  •  ")
                            .ifBlank { "Track ${trackIndex + 1}" }
                        val selected = group.isTrackSelected(trackIndex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvFocus(scale = 1.02f, corner = 12.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) StreamColors.SurfaceLiveSelected
                                    else StreamColors.SurfaceGlass
                                )
                                .clickable { onSelect(group, trackIndex) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = if (selected) StreamColors.NeonCyan
                                else StreamColors.TextPrimary,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
