package erl.bilico.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import erl.bilico.ui.LocalNavEntry
import erl.bilico.ui.LocalNavState
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalRouteKeepSurface
import erl.bilico.ui.isPlayback
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.effect.Anime4KEffect
import androidx.media3.ui.AspectRatioFrameLayout
import erl.bilico.platform.PlatformContext
import okhttp3.OkHttpClient
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val MIN_FULL_CAPTURE_EDGE_PX = 360
private const val FALLBACK_COLLAPSED_CAPTURE_EDGE_PX = 720

private val sharedMediaOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@OptIn(UnstableApi::class)
@Stable
actual class BiliPlayer actual constructor(context: PlatformContext) {
    private val appContext = context.androidContext
    private val listeners = CopyOnWriteArrayList<BiliPlayerListener>()

    @Volatile
    internal var attachedTextureView: TextureView? = null

    @Volatile
    internal var attachedAspectLayout: AspectRatioFrameLayout? = null

    @Volatile
    internal var attachedFallbackView: ImageView? = null

    @Volatile
    internal var attachedBlackCoverView: View? = null

    @Volatile
    internal var lastFrameBitmap: Bitmap? = null

    @Volatile
    internal var hasRenderedFrameOnSurface: Boolean = false

    @Volatile
    internal var awaitingFreshMedia: Boolean = false

    private var mediaGeneration: Long = 0L

    @Volatile
    private var activeMediaGeneration: Long = -1L

    private var isLiveMedia: Boolean = false
    private var superResolutionMode: Int = 0

    /** 视频特效管线（PlaybackVideoGraphWrapper）是否已经装进当前 ExoPlayer；装上后画面尺寸等回调走特效管线，所以只在真正开超分时才装。 */
    private var effectsPipelineInstalled: Boolean = false

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
                .build(),
        )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            setSeekParameters(SeekParameters.CLOSEST_SYNC)
        }

    private var _videoSize = VideoDimensions()
    internal var pixelWidthHeightRatio: Float = 1f
        private set

    private val internalListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            val currentTag = exoPlayer.currentMediaItem?.localConfiguration?.tag
            if (awaitingFreshMedia || activeMediaGeneration < 0L || currentTag != activeMediaGeneration) return
            hasRenderedFrameOnSurface = true
            hideFallbackView()
            lastFrameBitmap = null
            syncSurfaceCover()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val currentTag = exoPlayer.currentMediaItem?.localConfiguration?.tag
            val matchesActiveMedia = activeMediaGeneration >= 0L && currentTag == activeMediaGeneration
            if (!awaitingFreshMedia && matchesActiveMedia) {
                if (isPlaying) {
                    if (hasRenderedFrameOnSurface) {
                        hideFallbackView()
                        lastFrameBitmap = null
                        syncSurfaceCover()
                    }
                } else if (hasRenderedFrameOnSurface) {
                    if (!(exoPlayer.playbackState == Player.STATE_ENDED && lastFrameBitmap != null)) {
                        captureLastFrame(force = true)
                    }
                }
            }
            listeners.forEach { it.onIsPlayingChanged(isPlaying) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            listeners.forEach { it.onPlayIntentChanged(hasPlayIntent) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && !awaitingFreshMedia) {
                if (hasRenderedFrameOnSurface) {
                    captureLastFrame(force = true)
                } else {
                    syncFallbackViewVisibility()
                }
            }
            val mapped = mapState(playbackState)
            listeners.forEach {
                it.onPlaybackStateChanged(mapped)
                it.onPlayIntentChanged(hasPlayIntent)
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _videoSize = VideoDimensions(videoSize.width, videoSize.height)
                pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
                attachedAspectLayout?.setAspectRatio(
                    (videoSize.width.toFloat() * pixelWidthHeightRatio) / videoSize.height.toFloat(),
                )
                listeners.forEach { it.onVideoSizeChanged(videoSize.width, videoSize.height) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            listeners.forEach { it.onPlayerError(describeExoError(error)) }
        }
    }

    init {
        exoPlayer.addListener(internalListener)
    }

    actual val currentPosition: Long
        get() = exoPlayer.currentPosition.coerceAtLeast(0L)

    actual val duration: Long
        get() = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it >= 0L } ?: 0L

    actual val bufferedPosition: Long
        get() = exoPlayer.bufferedPosition.coerceAtLeast(0L)

    actual val isPlaying: Boolean
        get() = exoPlayer.isPlaying

    actual val playWhenReady: Boolean
        get() = exoPlayer.playWhenReady

    actual val playbackState: Int
        get() = mapState(exoPlayer.playbackState)

    actual val speed: Float
        get() = exoPlayer.playbackParameters.speed

    actual var volume: Float
        get() = exoPlayer.volume
        set(value) {
            exoPlayer.volume = value.coerceIn(0f, 1f)
        }

    actual val videoSize: VideoDimensions
        get() = _videoSize

    actual fun setMedia(
        videoUrl: String,
        audioUrl: String?,
        headers: Map<String, String>,
        startPositionMs: Long,
        playWhenReady: Boolean,
        isLive: Boolean,
    ) {
        val httpFactory = OkHttpDataSource.Factory(sharedMediaOkHttpClient).apply {
            if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
        }
        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)

        val generation = ++mediaGeneration
        activeMediaGeneration = generation
        val videoItem = MediaItem.Builder()
            .setUri(Uri.parse(videoUrl))
            .setMediaId(videoUrl)
            .setTag(generation)
            .build()

        val isHls = videoUrl.contains(".m3u8", ignoreCase = true)
        val mediaSource = if (isHls) {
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

        isLiveMedia = isLive
        awaitingFreshMedia = true
        clearFallbackFrame()
        if (exoPlayer.playbackState != Player.STATE_IDLE) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        if (isLive) {
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.seekToDefaultPosition()
        } else {
            exoPlayer.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
        }
        attachedTextureView?.let { exoPlayer.setVideoTextureView(it) }
        awaitingFreshMedia = false
        exoPlayer.playWhenReady = playWhenReady
        if (!isLive && superResolutionMode > 0) installSuperResolutionEffect()
        exoPlayer.prepare()
    }

    actual fun prepareForMediaSwitch() {
        mediaGeneration++
        activeMediaGeneration = -1L
        awaitingFreshMedia = true
        attachedTextureView?.let { exoPlayer.clearVideoTextureView(it) }
        clearFallbackFrame()
    }

    actual fun prepareForPoolReuse() {
        awaitingFreshMedia = false
        isLiveMedia = false
        mediaGeneration++
        activeMediaGeneration = -1L
        attachedTextureView?.let { exoPlayer.clearVideoTextureView(it) }
        clearFallbackFrame()
        attachedTextureView = null
        attachedAspectLayout = null
        attachedFallbackView = null
        attachedBlackCoverView = null
        _videoSize = VideoDimensions()
        pixelWidthHeightRatio = 1f
        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.volume = 1f
        exoPlayer.setPlaybackSpeed(1f)
        superResolutionMode = 0
        clearSuperResolutionEffect()
    }

    actual fun clearMediaItems() {
        mediaGeneration++
        activeMediaGeneration = -1L
        clearFallbackFrame()
        exoPlayer.clearMediaItems()
    }

    actual fun stop() {
        mediaGeneration++
        activeMediaGeneration = -1L
        clearFallbackFrame()
        exoPlayer.stop()
    }

    actual fun play() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            if (isLiveMedia) {
                exoPlayer.seekToDefaultPosition()
            } else {
                exoPlayer.seekTo(0L)
            }
        }
        exoPlayer.play()
    }

    actual fun pause() {
        exoPlayer.pause()
    }

    actual fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
    }

    actual fun setPlaybackSpeed(speed: Float) {
        exoPlayer.setPlaybackSpeed(speed.coerceIn(0.25f, 4f))
    }

    actual fun setSuperResolutionMode(mode: Int) {
        val next = mode.coerceIn(0, 2)
        if (next == superResolutionMode) return
        superResolutionMode = next
        if (isLiveMedia) return
        if (next > 0) {
            val needsRestart = !effectsPipelineInstalled && exoPlayer.mediaItemCount > 0
            installSuperResolutionEffect()
            // 特效管线只能在渲染器启用时建立：首次开超分时重新 prepare 一次，位置与播放状态保持不变。
            if (needsRestart) {
                exoPlayer.stop()
                exoPlayer.prepare()
            }
        } else if (effectsPipelineInstalled) {
            exoPlayer.setVideoEffects(emptyList())
        }
    }

    private fun installSuperResolutionEffect() {
        effectsPipelineInstalled = true
        exoPlayer.setVideoEffects(listOf(Anime4KEffect(quality = superResolutionMode >= 2)))
    }

    private fun clearSuperResolutionEffect() {
        if (!effectsPipelineInstalled) return
        exoPlayer.setVideoEffects(emptyList())
    }

    actual fun addListener(listener: BiliPlayerListener) {
        listeners.addIfAbsent(listener)
    }

    actual fun removeListener(listener: BiliPlayerListener) {
        listeners.remove(listener)
    }

    actual fun captureCurrentFrame(): ImageBitmap? {
        if (awaitingFreshMedia) return null
        if (hasRenderedFrameOnSurface) {
            val tv = attachedTextureView
            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                runCatching { tv.bitmap?.asImageBitmap() }.getOrNull()?.let { return it }
            }
        }
        return lastFrameBitmap?.asImageBitmap()
    }

    actual fun release() {
        awaitingFreshMedia = false
        attachedTextureView?.let { exoPlayer.clearVideoTextureView(it) }
        clearFallbackFrame()
        attachedTextureView = null
        attachedAspectLayout = null
        attachedFallbackView = null
        attachedBlackCoverView = null
        exoPlayer.removeListener(internalListener)
        listeners.clear()
        clearSuperResolutionEffect()
        exoPlayer.release()
    }

    internal fun attachSurface(
        aspectLayout: AspectRatioFrameLayout,
        textureView: TextureView,
        fallbackView: ImageView,
        blackCoverView: View,
    ) {
        val previousTv = attachedTextureView
        if (!awaitingFreshMedia && previousTv != null && previousTv !== textureView) {
            preserveFrameBeforeDetach(previousTv)
        }
        hasRenderedFrameOnSurface = false
        if (awaitingFreshMedia) {
            lastFrameBitmap = null
        }
        attachedAspectLayout = aspectLayout
        attachedTextureView = textureView
        attachedFallbackView = fallbackView
        attachedBlackCoverView = blackCoverView
        val dim = _videoSize
        if (dim.width > 0 && dim.height > 0) {
            aspectLayout.setAspectRatio((dim.width.toFloat() * pixelWidthHeightRatio) / dim.height.toFloat())
        }
        if (awaitingFreshMedia) {
            if (previousTv != null) {
                exoPlayer.clearVideoTextureView(previousTv)
            }
        } else {
            exoPlayer.setVideoTextureView(textureView)
        }
        syncFallbackViewVisibility()
    }

    internal fun detachSurface(textureView: TextureView) {
        if (attachedTextureView !== textureView) return
        if (!awaitingFreshMedia) {
            preserveFrameBeforeDetach(textureView)
        }
        hasRenderedFrameOnSurface = false
        exoPlayer.clearVideoTextureView(textureView)
        attachedTextureView = null
        attachedAspectLayout = null
        attachedFallbackView = null
        attachedBlackCoverView = null
    }

    internal fun onSurfaceDetachedFromWindow(textureView: TextureView) {
        if (attachedTextureView !== textureView) return
        if (!awaitingFreshMedia) {
            preserveFrameBeforeDetach(textureView)
        }
        hasRenderedFrameOnSurface = false
        syncFallbackViewVisibility()
    }

    internal fun syncFallbackViewVisibility() {
        val view = attachedFallbackView
        val frame = if (awaitingFreshMedia) null else lastFrameBitmap
        if (!hasRenderedFrameOnSurface && frame != null && view != null) {
            view.setImageBitmap(frame)
            view.visibility = View.VISIBLE
        } else {
            hideFallbackView()
        }
        syncSurfaceCover()
    }

    private fun syncSurfaceCover() {
        val cover = attachedBlackCoverView ?: return
        val showCover = awaitingFreshMedia || (!hasRenderedFrameOnSurface && lastFrameBitmap == null)
        cover.visibility = if (showCover) View.VISIBLE else View.GONE
    }

    private fun hideFallbackView() {
        attachedFallbackView?.let { view ->
            view.visibility = View.GONE
            view.setImageBitmap(null)
        }
    }

    private fun clearFallbackFrame() {
        hasRenderedFrameOnSurface = false
        lastFrameBitmap = null
        hideFallbackView()
        syncSurfaceCover()
    }

    private fun preserveFrameBeforeDetach(textureView: TextureView) {
        if (awaitingFreshMedia || !hasRenderedFrameOnSurface) return
        if (exoPlayer.playbackState == Player.STATE_ENDED && lastFrameBitmap != null) return
        val isFull = maxOf(textureView.width, textureView.height) >= MIN_FULL_CAPTURE_EDGE_PX
        captureLastFrame(force = lastFrameBitmap == null || isFull)
    }

    private fun captureLastFrame(force: Boolean) {
        val tv = attachedTextureView ?: return
        if (!force && lastFrameBitmap != null && maxOf(tv.width, tv.height) < MIN_FULL_CAPTURE_EDGE_PX) {
            return
        }
        captureTextureBitmap(tv)?.let { lastFrameBitmap = it }
    }

    private fun captureTextureBitmap(tv: TextureView): Bitmap? {
        if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) return null
        val maxSide = maxOf(tv.width, tv.height)
        return runCatching {
            if (maxSide >= MIN_FULL_CAPTURE_EDGE_PX) {
                tv.bitmap
            } else {
                val aspect = resolveCaptureAspect(tv)
                val targetW: Int
                val targetH: Int
                if (aspect >= 1f) {
                    targetW = FALLBACK_COLLAPSED_CAPTURE_EDGE_PX
                    targetH = (FALLBACK_COLLAPSED_CAPTURE_EDGE_PX / aspect).roundToInt().coerceAtLeast(1)
                } else {
                    targetH = FALLBACK_COLLAPSED_CAPTURE_EDGE_PX
                    targetW = (FALLBACK_COLLAPSED_CAPTURE_EDGE_PX * aspect).roundToInt().coerceAtLeast(1)
                }
                tv.getBitmap(targetW, targetH)
            }
        }.getOrNull()
    }

    private fun resolveCaptureAspect(tv: TextureView): Float {
        val dim = _videoSize
        if (dim.width > 0 && dim.height > 0) {
            return ((dim.width.toFloat() * pixelWidthHeightRatio) / dim.height.toFloat()).coerceAtLeast(0.01f)
        }
        return (tv.width.toFloat() / tv.height.toFloat()).coerceAtLeast(0.01f)
    }

    private fun mapState(state: Int): Int = when (state) {
        Player.STATE_BUFFERING -> PlayerStates.STATE_BUFFERING
        Player.STATE_READY -> PlayerStates.STATE_READY
        Player.STATE_ENDED -> PlayerStates.STATE_ENDED
        else -> PlayerStates.STATE_IDLE
    }

    private fun describeExoError(error: PlaybackException): String {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                val host = cause.dataSpec.uri.host.orEmpty()
                val suffix = if (host.isBlank()) "" else "（$host）"
                return "播放失败：服务器返回 ${cause.responseCode}$suffix"
            }
            if (cause is HttpDataSource.HttpDataSourceException) {
                val host = cause.dataSpec.uri.host.orEmpty()
                val suffix = if (host.isBlank()) "" else "（$host）"
                val reason = when (val inner = cause.cause) {
                    is ConnectException -> "连接被拒绝"
                    is UnknownHostException -> "域名解析失败"
                    is SocketTimeoutException -> "连接超时"
                    null -> "读取失败"
                    else -> inner.javaClass.simpleName
                }
                return "播放失败：$reason$suffix"
            }
            cause = cause.cause
        }
        return "播放失败：${error.errorCodeName}"
    }
}

private class SurfaceViews(
    val aspectLayout: AspectRatioFrameLayout,
    val textureView: TextureView,
    val fallbackView: ImageView,
    val blackCoverView: View,
)

private class PlayerTextureView(
    context: Context,
    private val onWindowDetach: (TextureView) -> Unit,
) : TextureView(context) {
    override fun onDetachedFromWindow() {
        onWindowDetach(this)
        super.onDetachedFromWindow()
    }
}

@OptIn(UnstableApi::class)
@Composable
actual fun BiliPlayerSurface(
    player: BiliPlayer,
    resizeMode: VideoResizeMode,
    modifier: Modifier,
) {
    val alphaProvider = LocalPlayerSurfaceAlpha.current
    val isTop = LocalRouteIsTop.current
    val keepSurface = LocalRouteKeepSurface.current
    val nav = LocalNavState.current
    val navEntry = LocalNavEntry.current
    val otherPlaybackExiting = nav != null && navEntry != null && nav.stack.any {
        it !== navEntry && it.route.isPlayback() && it.exiting
    }
    val ownTextureView = remember(player) { arrayOfNulls<TextureView>(1) }
    DisposableEffect(player) {
        onDispose {
            val owned = ownTextureView[0]
            ownTextureView[0] = null
            if (owned != null) {
                player.detachSurface(owned)
            }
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
            }
            val textureView = PlayerTextureView(ctx) { detached ->
                player.onSurfaceDetachedFromWindow(detached)
            }.apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    requestedFrameRate = 120f
                }
            }
            val fallbackView = ImageView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                )
                scaleType = ImageView.ScaleType.FIT_XY
                visibility = View.GONE
            }
            val blackCoverView = View(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(AndroidColor.BLACK)
                visibility = View.VISIBLE
            }
            aspectLayout.addView(textureView)
            aspectLayout.addView(fallbackView)
            container.addView(aspectLayout)
            container.addView(blackCoverView)
            container.tag = SurfaceViews(aspectLayout, textureView, fallbackView, blackCoverView)
            ownTextureView[0] = textureView
            player.attachSurface(aspectLayout, textureView, fallbackView, blackCoverView)
            container
        },
        update = { container ->
            val views = container.tag as SurfaceViews
            views.aspectLayout.resizeMode = when (resizeMode) {
                VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
            val dim = player.videoSize
            if (dim.width > 0 && dim.height > 0) {
                views.aspectLayout.setAspectRatio((dim.width.toFloat() * player.pixelWidthHeightRatio) / dim.height.toFloat())
            }
            val shouldAttach = (keepSurface || isTop) && !otherPlaybackExiting
            if (shouldAttach) {
                if (player.attachedTextureView !== views.textureView) {
                    ownTextureView[0] = views.textureView
                    player.attachSurface(views.aspectLayout, views.textureView, views.fallbackView, views.blackCoverView)
                } else {
                    player.syncFallbackViewVisibility()
                }
            } else if (player.attachedTextureView === views.textureView) {
                if (ownTextureView[0] === views.textureView) {
                    ownTextureView[0] = null
                }
                player.detachSurface(views.textureView)
            }
            val alpha = alphaProvider().coerceIn(0f, 1f)
            views.textureView.alpha = alpha
            views.fallbackView.alpha = alpha
            views.blackCoverView.alpha = alpha
        },
        onRelease = { container ->
            val views = container.tag as SurfaceViews
            if (ownTextureView[0] === views.textureView) {
                ownTextureView[0] = null
            }
            player.detachSurface(views.textureView)
        },
        modifier = modifier,
    )
}

internal actual val platformSupportsMediaPrewarm: Boolean = true

@OptIn(UnstableApi::class)
internal actual fun prewarmMediaSubsystem(context: PlatformContext) {
    runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        sharedMediaOkHttpClient.connectionPool
        ExoPlayer.Builder::class.java
        DefaultLoadControl::class.java
        ProgressiveMediaSource::class.java
    }
}
