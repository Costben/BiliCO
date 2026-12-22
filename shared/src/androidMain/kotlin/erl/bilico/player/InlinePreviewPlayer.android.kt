package erl.bilico.player

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import erl.bilico.platform.PlatformContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val inlinePreviewOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@OptIn(UnstableApi::class)
@Stable
actual class InlinePreviewPlayer actual constructor(context: PlatformContext) {
    private val appContext = context.androidContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var onFirstFrame: (() -> Unit)? = null
    private var onError: (() -> Unit)? = null
    private var mediaGeneration = 0L

    @Volatile
    private var activeGeneration = -1L

    @Volatile
    internal var attachedTextureView: TextureView? = null

    @Volatile
    internal var attachedAspectLayout: AspectRatioFrameLayout? = null

    private var _muted: Boolean = true

    internal val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_500, 8_000, 500, 1_000)
                .build(),
        )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ false,
        )
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
        }

    private val listener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            val tag = exoPlayer.currentMediaItem?.localConfiguration?.tag
            if (activeGeneration < 0L || tag != activeGeneration) return
            mainHandler.post { onFirstFrame?.invoke() }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio.coerceAtLeast(0.01f)) /
                    videoSize.height.toFloat()
                attachedAspectLayout?.setAspectRatio(ratio)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val tag = exoPlayer.currentMediaItem?.localConfiguration?.tag
            if (activeGeneration < 0L || tag != activeGeneration) return
            mainHandler.post { onError?.invoke() }
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    actual val currentPositionMs: Long
        get() = exoPlayer.currentPosition.coerceAtLeast(0L)

    actual val durationMs: Long
        get() = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    actual var muted: Boolean
        get() = _muted
        set(value) {
            _muted = value
            exoPlayer.volume = if (value) 0f else 1f
        }

    actual fun setCallbacks(
        onFirstFrame: () -> Unit,
        onError: () -> Unit,
    ) {
        this.onFirstFrame = onFirstFrame
        this.onError = onError
    }

    actual fun load(
        videoUrl: String,
        audioUrl: String?,
        headers: Map<String, String>,
        isLive: Boolean,
    ) {
        val httpFactory = OkHttpDataSource.Factory(inlinePreviewOkHttpClient).apply {
            if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
        }
        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)

        val generation = ++mediaGeneration
        activeGeneration = generation

        val videoItem = MediaItem.Builder()
            .setUri(Uri.parse(videoUrl))
            .setTag(generation)
            .build()

        val mediaSource = if (videoUrl.contains(".m3u8", ignoreCase = true)) {
            HlsMediaSource.Factory(dataSourceFactory).createMediaSource(videoItem)
        } else {
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(videoItem)
            if (audioUrl.isNullOrBlank()) {
                videoSource
            } else {
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(audioUrl)))
                MergingMediaSource(videoSource, audioSource)
            }
        }

        attachedTextureView?.let { exoPlayer.setVideoTextureView(it) }
        exoPlayer.repeatMode = if (isLive) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
        exoPlayer.volume = if (_muted) 0f else 1f
        if (isLive) {
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.seekToDefaultPosition()
        } else {
            exoPlayer.setMediaSource(mediaSource, 0L)
        }
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
    }

    actual fun stop() {
        mediaGeneration++
        activeGeneration = -1L
        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
    }

    actual fun release() {
        mediaGeneration++
        activeGeneration = -1L
        onFirstFrame = null
        onError = null
        exoPlayer.removeListener(listener)
        attachedTextureView?.let { exoPlayer.clearVideoTextureView(it) }
        attachedTextureView = null
        attachedAspectLayout = null
        exoPlayer.release()
    }

    internal fun attachTextureView(aspectLayout: AspectRatioFrameLayout, textureView: TextureView) {
        attachedAspectLayout = aspectLayout
        attachedTextureView = textureView
        exoPlayer.setVideoTextureView(textureView)
    }

    internal fun detachTextureView(textureView: TextureView) {
        if (attachedTextureView === textureView) {
            exoPlayer.clearVideoTextureView(textureView)
            attachedTextureView = null
            attachedAspectLayout = null
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
actual fun InlinePreviewSurface(
    player: InlinePreviewPlayer,
    modifier: Modifier,
) {
    val holder = androidx.compose.runtime.remember { arrayOfNulls<TextureView>(1) }
    DisposableEffect(player) {
        onDispose {
            holder[0]?.let { player.detachTextureView(it) }
            holder[0] = null
        }
    }
    AndroidView(
        factory = { ctx ->
            val container = FrameLayout(ctx).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
            }
            val aspectLayout = AspectRatioFrameLayout(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                )
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
            val textureView = TextureView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                )
            }
            aspectLayout.addView(textureView)
            container.addView(aspectLayout)
            holder[0] = textureView
            player.attachTextureView(aspectLayout, textureView)
            container
        },
        update = { container ->
            val aspectLayout = container.getChildAt(0) as? AspectRatioFrameLayout
            val textureView = aspectLayout?.getChildAt(0) as? TextureView
            if (aspectLayout != null && textureView != null && player.attachedTextureView !== textureView) {
                holder[0] = textureView
                player.attachTextureView(aspectLayout, textureView)
            }
        },
        onRelease = { container ->
            val aspectLayout = container.getChildAt(0) as? AspectRatioFrameLayout
            val textureView = aspectLayout?.getChildAt(0) as? TextureView
            if (textureView != null) {
                if (holder[0] === textureView) holder[0] = null
                player.detachTextureView(textureView)
            }
        },
        modifier = modifier,
    )
}
