@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.streambox.tv.player

import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.core.net.toUri
import android.view.TextureView
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.streambox.tv.subtitles.DownloadedSubtitle
import java.io.File
import java.util.Locale

/**
 * Player construction, rebuilt from the decompiled Media3PlayerFactory.
 *
 * Two deliberate changes from the original, both learned on the Shield
 * during MAX-STREAM:
 *  - the HTTP factory is wrapped in [DefaultDataSource.Factory] so
 *    file:// sidecar subtitles route to FileDataSource instead of
 *    failing with ERROR_CODE_IO_UNSPECIFIED (the original already did
 *    this, and it is kept);
 *  - rendering goes through a [TextureView] (see [VideoSurface])
 *    instead of PlayerView's default SurfaceView, which produced a
 *    solid blue picture on some TV hardware.
 */
object Media3PlayerFactory {

    // Many IPTV panels only serve streams to a VLC user-agent.
    private const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

    private fun httpFactory(connectTimeoutMs: Int, readTimeoutMs: Int) =
        DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(connectTimeoutMs)
            .setReadTimeoutMs(readTimeoutMs)

    private fun buildPlayer(
        context: Context,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        minBufferMs: Int,
        maxBufferMs: Int,
        bufferForPlaybackMs: Int,
        bufferForPlaybackAfterRebufferMs: Int
    ): ExoPlayer {
        // DefaultDataSource wraps the HTTP factory for scheme routing:
        // http(s) -> HTTP, file:// -> FileDataSource (sidecar subtitles).
        val dataSourceFactory =
            DefaultDataSource.Factory(context, httpFactory(connectTimeoutMs, readTimeoutMs))
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                minBufferMs,
                maxBufferMs,
                bufferForPlaybackMs,
                bufferForPlaybackAfterRebufferMs
            )
            .build()
        return ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    /** Live: small buffers and short timeouts so zapping/reconnect is fast. */
    fun createLivePlayer(context: Context): ExoPlayer = buildPlayer(
        context = context,
        connectTimeoutMs = 8_000,
        readTimeoutMs = 15_000,
        minBufferMs = 2_000,
        maxBufferMs = 12_000,
        bufferForPlaybackMs = 700,
        bufferForPlaybackAfterRebufferMs = 1_500
    )

    /** VOD: deeper buffers for stable movie/series playback. */
    fun createVodPlayer(context: Context): ExoPlayer = buildPlayer(
        context = context,
        connectTimeoutMs = 15_000,
        readTimeoutMs = 30_000,
        minBufferMs = 10_000,
        maxBufferMs = 45_000,
        bufferForPlaybackMs = 2_000,
        bufferForPlaybackAfterRebufferMs = 4_000
    )

    fun buildMediaItem(
        streamUrl: String,
        title: String,
        subtitle: DownloadedSubtitle? = null,
        isLive: Boolean = false
    ): MediaItem {
        val cleanUrl = streamUrl.trim()
        val builder = MediaItem.Builder()
            .setMediaId(cleanUrl)
            .setUri(cleanUrl.toUri())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
        inferMimeType(cleanUrl, isLive)?.let { builder.setMimeType(it) }
        if (subtitle != null) {
            val file = File(subtitle.filePath)
            val mime = when (file.extension.lowercase(Locale.ROOT)) {
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val config = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                .setMimeType(mime)
                .setLanguage(subtitle.language)
                .setLabel(subtitle.title)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(config))
        }
        return builder.build()
    }

    /**
     * Swap the media item for one carrying (or dropping) a sidecar
     * subtitle, keeping the current position and play state.
     */
    fun attachSubtitlePreservingPosition(
        player: ExoPlayer,
        streamUrl: String,
        title: String,
        subtitle: DownloadedSubtitle?
    ) {
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val shouldPlay = player.playWhenReady
        val params = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitle == null)
        if (subtitle != null && subtitle.language.isNotBlank()) {
            params.setPreferredTextLanguage(subtitle.language)
        }
        player.trackSelectionParameters = params.build()
        player.setMediaItem(buildMediaItem(streamUrl, title, subtitle, isLive = false), positionMs)
        player.playWhenReady = shouldPlay
        player.prepare()
    }

    fun inferMimeType(streamUrl: String, isLive: Boolean): String? {
        val lower = streamUrl.lowercase(Locale.ROOT)
        return when {
            ".m3u8" in lower || "output=m3u8" in lower || "type=m3u8" in lower ->
                MimeTypes.APPLICATION_M3U8
            ".mpd" in lower -> MimeTypes.APPLICATION_MPD
            isLive && (lower.endsWith(".ts") || ".ts?" in lower) -> MimeTypes.VIDEO_MP2T
            else -> null
        }
    }
}

/** "1:23:45" / "23:45" / "00:00" — same formatting as the original. */
fun formatPlaybackTime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun Player.seekForward10Seconds() {
    val duration = duration
    val target = currentPosition + 10_000L
    seekTo(if (duration > 0) target.coerceAtMost(duration) else target)
}

fun Player.seekBackward10Seconds() {
    seekTo((currentPosition - 10_000L).coerceAtLeast(0L))
}

/**
 * Fullscreen video surface: TextureView inside an AspectRatioFrameLayout
 * (correct aspect, no blue-surface bug), with a Media3 SubtitleView
 * overlay fed from the player's cue listener. PlayerView is not used:
 * it has no public surface-type switch in Media3 1.5, and its built-in
 * controller is not wanted — both players draw their own controls.
 */
@Composable
fun VideoSurface(
    player: ExoPlayer,
    modifier: Modifier = Modifier,
    subtitleTextSizeFraction: Float = 0.055f,
    subtitleShadow: String = "Outline",
    subtitleBackground: String = "None"
) {
    val subtitleViewHolder = remember { arrayOfNulls<SubtitleView>(1) }
    val frameHolder = remember { arrayOfNulls<AspectRatioFrameLayout>(1) }
    val textureViewHolder = remember { arrayOfNulls<TextureView>(1) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) {
                subtitleViewHolder[0]?.setCues(cueGroup.cues)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio =
                        videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    frameHolder[0]?.setAspectRatio(ratio)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            textureViewHolder[0]?.let { player.clearVideoTextureView(it) }
        }
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            val frame = AspectRatioFrameLayout(context).apply {
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                keepScreenOn = true
            }
            val textureView = TextureView(context).apply { keepScreenOn = true }
            frame.addView(
                textureView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            val subtitleView = SubtitleView(context).apply {
                setUserDefaultStyle()
                setUserDefaultTextSize()
                setFractionalTextSize(subtitleTextSizeFraction)
                setStyle(
                    CaptionStyleCompat(
                        AndroidColor.WHITE,
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        AndroidColor.BLACK,
                        null
                    )
                )
            }
            subtitleViewHolder[0] = subtitleView
            frame.addView(
                subtitleView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            frameHolder[0] = frame
            textureViewHolder[0] = textureView
            player.setVideoTextureView(textureView)
            frame
        },
        update = { frame ->
            subtitleViewHolder[0]?.let { view ->
                view.setFractionalTextSize(subtitleTextSizeFraction)
                val edge = when (subtitleShadow) {
                    "Shadow" -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                    "None" -> CaptionStyleCompat.EDGE_TYPE_NONE
                    else -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                }
                val bg = when (subtitleBackground) {
                    "Shaded" -> AndroidColor.argb(140, 0, 0, 0)
                    "Solid" -> AndroidColor.BLACK
                    else -> AndroidColor.TRANSPARENT
                }
                view.setStyle(
                    CaptionStyleCompat(
                        AndroidColor.WHITE, bg, bg, edge,
                        AndroidColor.BLACK, null
                    )
                )
            }
            val videoSize: VideoSize = player.videoSize
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                frame.setAspectRatio(ratio)
            }
        }
    )
}

/**
 * Pauses playback when the app leaves the foreground (Home button),
 * so no channel/movie audio keeps playing in the background, and
 * resumes on return if it was playing.
 */
@Composable
fun PauseOnBackground(player: ExoPlayer, onPause: () -> Unit = {}) {
    val lifecycleOwner = LocalContext.current as? androidx.activity.ComponentActivity
        ?: return
    var wasPlaying by remember(player) { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    wasPlaying = player.playWhenReady
                    if (player.playWhenReady) {
                        onPause()
                        player.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (wasPlaying) player.play()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
