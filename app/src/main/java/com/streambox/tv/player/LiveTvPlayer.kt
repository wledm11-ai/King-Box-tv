@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.streambox.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.streambox.core.designsystem.DisplayFontFamily
import com.streambox.core.designsystem.StreamColors
import com.streambox.tv.LiveChannel
import com.streambox.ui.ScreensaverState
import kotlinx.coroutines.delay

private const val MAX_AUTO_RETRIES = 6
private const val NAME_BANNER_MS = 3_000L

/**
 * Fullscreen live player: no buttons. Up/Down zaps channels, OK shows
 * the channel name for 3 seconds, Back returns to the preview.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LivePlayerScreen(
    channel: LiveChannel,
    channels: List<LiveChannel>,
    onSelectChannel: (LiveChannel) -> Unit,
    onExit: () -> Unit,
    sharedPlayer: androidx.media3.exoplayer.ExoPlayer? = null
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        ScreensaverState.playingCount++
        onDispose { ScreensaverState.playingCount-- }
    }
    val ownPlayer = remember { Media3PlayerFactory.createLivePlayer(context) }
    val player = sharedPlayer ?: ownPlayer
    PauseOnBackground(player)

    var isBuffering by remember { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    var retryAttempt by remember { mutableIntStateOf(0) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var nameVisible by remember { mutableStateOf(true) }
    var nameTick by remember { mutableIntStateOf(0) }

    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { rootFocus.requestFocus() }
    }

    fun showName() {
        nameVisible = true
        nameTick++
    }

    fun zap(offset: Int) {
        if (channels.isEmpty()) return
        val currentIndex = channels.indexOfFirst { it.id == channel.id }
        val base = if (currentIndex >= 0) currentIndex else 0
        val next = channels[(base + offset).mod(channels.size)]
        if (next.id != channel.id) onSelectChannel(next)
        showName()
    }

    LaunchedEffect(channel.id, channel.streamUrl, retryNonce) {
        errorMessage = null
        hasRenderedFirstFrame = false
        isBuffering = true
        showName()
        if (retryAttempt > 0) delay(1_000L * retryAttempt)
        if (channel.streamUrl.isBlank()) {
            errorMessage = "No stream URL available for this channel."
            isBuffering = false
            return@LaunchedEffect
        }
        if (player.currentMediaItem?.mediaId == channel.streamUrl.trim() &&
            player.playbackState != Player.STATE_IDLE
        ) {
            // Same stream already playing in the preview: keep it
            // running, just move the surface to fullscreen.
            hasRenderedFirstFrame = true
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            player.playWhenReady = true
            return@LaunchedEffect
        }
        player.setMediaItem(
            Media3PlayerFactory.buildMediaItem(channel.streamUrl, channel.name, isLive = true)
        )
        player.prepare()
        player.playWhenReady = true
    }

    LaunchedEffect(nameVisible, nameTick) {
        if (nameVisible) {
            delay(NAME_BANNER_MS)
            nameVisible = false
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        retryAttempt = 0
                        errorMessage = null
                    }
                    Player.STATE_ENDED -> {
                        if (retryAttempt < MAX_AUTO_RETRIES) {
                            retryAttempt++
                            retryNonce++
                        } else {
                            errorMessage = "Live stream ended unexpectedly."
                        }
                    }
                    else -> Unit
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
            }

            override fun onPlayerError(error: PlaybackException) {
                if (retryAttempt < MAX_AUTO_RETRIES) {
                    retryAttempt++
                    retryNonce++
                } else {
                    isBuffering = false
                    errorMessage =
                        "Unable to play stream: ${error.errorCodeName} (${error.errorCode})"
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            if (sharedPlayer == null) player.release()
        }
    }

    BackHandler { onExit() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        nameVisible = true
                        nameTick++
                    },
                    onDoubleTap = { onExit() }
                )
            }
            .pointerInput(Unit) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDrag += dragAmount
                    },
                    onDragEnd = {
                        if (totalDrag < -80f) zap(+1)
                        else if (totalDrag > 80f) zap(-1)
                    }
                )
            }
            .onPreviewKeyEvent { event ->
                val isOk = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter || event.key == Key.NumPadEnter
                if (isOk) {
                    // Exit on key UP and swallow both halves, so the
                    // same press cannot click whatever gains focus next.
                    if (event.type == KeyEventType.KeyUp) onExit()
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                when (event.key) {
                    Key.DirectionUp -> { zap(+1); true }
                    Key.DirectionDown -> { zap(-1); true }
                    else -> false
                }
            }
    ) {
        if (!hasRenderedFirstFrame && channel.tvgLogo.isNotBlank()) {
            AsyncImage(
                model = channel.tvgLogo,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                alpha = 0.28f,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(320.dp)
            )
        }

        VideoSurface(player = player, modifier = Modifier.fillMaxSize())

        if (errorMessage != null || (isBuffering && !hasRenderedFirstFrame)) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(StreamColors.SurfaceGlass)
                    .padding(horizontal = 36.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (errorMessage == null) {
                    CircularProgressIndicator(
                        color = StreamColors.NeonCyan,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
                Text(
                    text = if (errorMessage != null) {
                        "Stream unavailable"
                    } else if (retryAttempt > 0) {
                        "Reconnecting stream ($retryAttempt/$MAX_AUTO_RETRIES)..."
                    } else {
                        "Buffering live stream..."
                    },
                    color = StreamColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium
                )
                errorMessage?.let { message ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = StreamColors.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            }
        }

        if (nameVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 64.dp, top = 40.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StreamColors.LiveRed)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "● LIVE",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = channel.name,
                    color = StreamColors.TextPrimary,
                    fontFamily = DisplayFontFamily,
                    fontSize = 34.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.groupTitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = channel.groupTitle,
                        color = StreamColors.TextSecondary,
                        fontSize = 18.sp
                    )
                }
            }
        }
    }
}
