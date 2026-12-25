package erl.bilico.player

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import erl.bilico.platform.AndroidPlatformBridge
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<BiliPlayerListener>()

    @Volatile
    internal var attachedTextureView: TextureView? = null

    @Volatile
    internal var attachedSurfaceView: SurfaceView? = null

    internal val attachedVideoView: View?
        get() = attachedSurfaceView ?: attachedTextureView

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
    private var hdrRendering: Boolean = false
    private var isAudioOnlyMedia: Boolean = false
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
        isHdr: Boolean,
        audioOnly: Boolean,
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
        isAudioOnlyMedia = audioOnly
        hdrRendering = isHdr && !audioOnly
        awaitingFreshMedia = true
        clearFallbackFrame()
        if (exoPlayer.playbackState != Player.STATE_IDLE) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .build()
        if (isLive) {
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.seekToDefaultPosition()
        } else {
            exoPlayer.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
        }
        if (audioOnly) {
            clearExoVideoView(attachedTextureView, attachedSurfaceView)
        } else {
            bindAttachedVideoView()
        }
        awaitingFreshMedia = false
        exoPlayer.playWhenReady = playWhenReady
        if (hdrRendering || isAudioOnlyMedia) {
            clearSuperResolutionEffect()
        } else if (!isLive && superResolutionMode > 0) {
            installSuperResolutionEffect()
        }
        exoPlayer.prepare()
    }

    actual fun prepareForMediaSwitch() {
        mediaGeneration++
        activeMediaGeneration = -1L
        awaitingFreshMedia = true
        clearExoVideoView(attachedTextureView, attachedSurfaceView)
        clearFallbackFrame()
    }

    actual fun prepareForPoolReuse() {
        awaitingFreshMedia = false
        isLiveMedia = false
        isAudioOnlyMedia = false
        hdrRendering = false
        mediaGeneration++
        activeMediaGeneration = -1L
        clearExoVideoView(attachedTextureView, attachedSurfaceView)
        clearFallbackFrame()
        attachedTextureView = null
        attachedSurfaceView = null
        attachedAspectLayout = null
        attachedFallbackView = null
        attachedBlackCoverView = null
        _videoSize = VideoDimensions()
        pixelWidthHeightRatio = 1f
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .build()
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
        if (isLiveMedia || hdrRendering || isAudioOnlyMedia) return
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

    internal fun setHdrRendering(enabled: Boolean) {
        if (hdrRendering == enabled) return
        hdrRendering = enabled
        if (enabled) {
            clearSuperResolutionEffect()
        } else if (!isLiveMedia && !isAudioOnlyMedia && superResolutionMode > 0 && exoPlayer.mediaItemCount > 0) {
            installSuperResolutionEffect()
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
        clearExoVideoView(attachedTextureView, attachedSurfaceView)
        clearFallbackFrame()
        attachedTextureView = null
        attachedSurfaceView = null
        attachedAspectLayout = null
        attachedFallbackView = null
        attachedBlackCoverView = null
        exoPlayer.removeListener(internalListener)
        listeners.clear()
        clearSuperResolutionEffect()
        exoPlayer.release()
    }

    private fun bindAttachedVideoView() {
        attachedSurfaceView?.let { exoPlayer.setVideoSurfaceView(it) }
            ?: attachedTextureView?.let { exoPlayer.setVideoTextureView(it) }
    }

    private fun clearExoVideoView(textureView: TextureView?, surfaceView: SurfaceView?) {
        textureView?.let { exoPlayer.clearVideoTextureView(it) }
        surfaceView?.let { exoPlayer.clearVideoSurfaceView(it) }
    }

    internal fun attachSurface(
        aspectLayout: AspectRatioFrameLayout,
        textureView: TextureView?,
        surfaceView: SurfaceView?,
        fallbackView: ImageView,
        blackCoverView: View,
    ) {
        val previousTv = attachedTextureView
        val previousSv = attachedSurfaceView
        val previousView = previousSv ?: previousTv
        val nextView = surfaceView ?: textureView
        if (!awaitingFreshMedia && previousView != null && previousView !== nextView) {
            preserveFrameBeforeDetach(previousView)
        }
        hasRenderedFrameOnSurface = false
        if (awaitingFreshMedia) {
            lastFrameBitmap = null
        }
        attachedAspectLayout = aspectLayout
        attachedTextureView = textureView
        attachedSurfaceView = surfaceView
        attachedFallbackView = fallbackView
        attachedBlackCoverView = blackCoverView
        val dim = _videoSize
        if (dim.width > 0 && dim.height > 0) {
            aspectLayout.setAspectRatio((dim.width.toFloat() * pixelWidthHeightRatio) / dim.height.toFloat())
        }
        if (awaitingFreshMedia) {
            clearExoVideoView(previousTv, previousSv)
        } else {
            if (previousTv != null && previousTv !== textureView) {
                exoPlayer.clearVideoTextureView(previousTv)
            }
            if (previousSv != null && previousSv !== surfaceView) {
                exoPlayer.clearVideoSurfaceView(previousSv)
            }
            bindAttachedVideoView()
        }
        syncFallbackViewVisibility()
    }

    internal fun detachSurface(view: View) {
        if (attachedVideoView !== view) return
        if (!awaitingFreshMedia) {
            preserveFrameBeforeDetach(view)
        }
        hasRenderedFrameOnSurface = false
        clearExoVideoView(attachedTextureView, attachedSurfaceView)
        attachedTextureView = null
        attachedSurfaceView = null
        attachedAspectLayout = null
        attachedFallbackView = null
        attachedBlackCoverView = null
    }

    internal fun onSurfaceResized(view: View) {
        if (attachedVideoView !== view || exoPlayer.isPlaying) return
        if (exoPlayer.playbackState != Player.STATE_READY) return
        exoPlayer.seekTo(exoPlayer.currentPosition)
    }

    internal fun onSurfaceDetachedFromWindow(view: View) {
        if (attachedVideoView !== view) return
        if (!awaitingFreshMedia) {
            preserveFrameBeforeDetach(view)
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

    private fun preserveFrameBeforeDetach(view: View) {
        if (awaitingFreshMedia || !hasRenderedFrameOnSurface) return
        if (exoPlayer.playbackState == Player.STATE_ENDED && lastFrameBitmap != null) return
        val isFull = maxOf(view.width, view.height) >= MIN_FULL_CAPTURE_EDGE_PX
        captureLastFrame(force = lastFrameBitmap == null || isFull)
    }

    private fun captureLastFrame(force: Boolean) {
        val sv = attachedSurfaceView
        if (sv != null) {
            if (!force && lastFrameBitmap != null && maxOf(sv.width, sv.height) < MIN_FULL_CAPTURE_EDGE_PX) {
                return
            }
            captureSurfaceBitmapAsync(sv, activeMediaGeneration)
            return
        }
        val tv = attachedTextureView ?: return
        if (!force && lastFrameBitmap != null && maxOf(tv.width, tv.height) < MIN_FULL_CAPTURE_EDGE_PX) {
            return
        }
        captureTextureBitmap(tv)?.let { lastFrameBitmap = it }
    }

    private fun captureSurfaceBitmapAsync(sv: SurfaceView, generation: Long) {
        if (generation < 0L) return
        val surface = sv.holder?.surface ?: return
        if (!surface.isValid || sv.width <= 0 || sv.height <= 0) return
        val targetSize = resolveCaptureSize(sv)
        val bitmap = runCatching {
            Bitmap.createBitmap(targetSize.first, targetSize.second, Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return
        runCatching {
            PixelCopy.request(
                sv,
                bitmap,
                { result ->
                    if (result == PixelCopy.SUCCESS &&
                        !awaitingFreshMedia &&
                        activeMediaGeneration == generation
                    ) {
                        lastFrameBitmap = bitmap
                        if (!hasRenderedFrameOnSurface) syncFallbackViewVisibility()
                    } else {
                        bitmap.recycle()
                    }
                },
                mainHandler,
            )
        }.onFailure {
            bitmap.recycle()
        }
    }

    private fun captureTextureBitmap(tv: TextureView): Bitmap? {
        if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) return null
        val maxSide = maxOf(tv.width, tv.height)
        return runCatching {
            if (maxSide >= MIN_FULL_CAPTURE_EDGE_PX) {
                tv.bitmap
            } else {
                val (targetW, targetH) = resolveCaptureSize(tv)
                tv.getBitmap(targetW, targetH)
            }
        }.getOrNull()
    }

    private fun resolveCaptureSize(view: View): Pair<Int, Int> {
        val maxSide = maxOf(view.width, view.height)
        if (maxSide >= MIN_FULL_CAPTURE_EDGE_PX) {
            return view.width to view.height
        }
        val aspect = resolveCaptureAspect(view)
        return if (aspect >= 1f) {
            FALLBACK_COLLAPSED_CAPTURE_EDGE_PX to
                (FALLBACK_COLLAPSED_CAPTURE_EDGE_PX / aspect).roundToInt().coerceAtLeast(1)
        } else {
            (FALLBACK_COLLAPSED_CAPTURE_EDGE_PX * aspect).roundToInt().coerceAtLeast(1) to
                FALLBACK_COLLAPSED_CAPTURE_EDGE_PX
        }
    }

    private fun resolveCaptureAspect(view: View): Float {
        val dim = _videoSize
        if (dim.width > 0 && dim.height > 0) {
            return ((dim.width.toFloat() * pixelWidthHeightRatio) / dim.height.toFloat()).coerceAtLeast(0.01f)
        }
        return (view.width.toFloat() / view.height.toFloat()).coerceAtLeast(0.01f)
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
    val videoView: View,
    val textureView: TextureView?,
    val surfaceView: SurfaceView?,
    val fallbackView: ImageView,
    val blackCoverView: View,
)

private class PlayerTextureView(
    context: Context,
    private val onResized: (View) -> Unit,
    private val onWindowDetach: (View) -> Unit,
) : TextureView(context) {
    private val notifyResized = Runnable { onResized(this) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw <= 0 || oldh <= 0 || (w == oldw && h == oldh)) return
        removeCallbacks(notifyResized)
        postDelayed(notifyResized, 120L)
    }

    override fun onDetachedFromWindow() {
        onWindowDetach(this)
        super.onDetachedFromWindow()
    }
}

private class PlayerSurfaceView(
    context: Context,
    private val onWindowDetach: (View) -> Unit,
) : SurfaceView(context) {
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
    hdrVideo: Boolean,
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
    val windowHdrActive = hdrVideo && isTop
    DisposableEffect(windowHdrActive) {
        val window = AndroidPlatformBridge.currentActivity()?.window
        if (windowHdrActive && window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            window.colorMode != ActivityInfo.COLOR_MODE_HDR
        ) {
            window.colorMode = ActivityInfo.COLOR_MODE_HDR
        }
        onDispose {
            val anotherTopHasSurface = nav?.stack?.lastOrNull { !it.exiting }
                ?.let { it !== navEntry && it.hasSurfaceView } == true
            val currentWindow = AndroidPlatformBridge.currentActivity()?.window
            if (windowHdrActive && !anotherTopHasSurface && currentWindow != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                currentWindow.colorMode != ActivityInfo.COLOR_MODE_DEFAULT
            ) {
                currentWindow.colorMode = ActivityInfo.COLOR_MODE_DEFAULT
            }
        }
    }
    key(hdrVideo) {
        val ownVideoView = remember(player, hdrVideo) { arrayOfNulls<View>(1) }
        DisposableEffect(player, hdrVideo) {
            player.setHdrRendering(hdrVideo)
            onDispose {
                val owned = ownVideoView[0]
                ownVideoView[0] = null
                if (owned != null) {
                    player.detachSurface(owned)
                }
            }
        }
        AndroidView(
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    clipChildren = true
                    clipToPadding = true
                }
                val aspectLayout = AspectRatioFrameLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER,
                    )
                }
                val textureView = if (hdrVideo) {
                    null
                } else {
                    PlayerTextureView(
                        context = ctx,
                        onResized = { resized -> player.onSurfaceResized(resized) },
                    ) { detached ->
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
                }
                val surfaceView = if (hdrVideo) {
                    PlayerSurfaceView(ctx) { detached ->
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
                } else {
                    null
                }
                val videoView: View = surfaceView ?: requireNotNull(textureView)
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
                aspectLayout.addView(videoView)
                aspectLayout.addView(fallbackView)
                container.addView(aspectLayout)
                container.addView(blackCoverView)
                container.tag = SurfaceViews(aspectLayout, videoView, textureView, surfaceView, fallbackView, blackCoverView)
                ownVideoView[0] = videoView
                player.attachSurface(aspectLayout, textureView, surfaceView, fallbackView, blackCoverView)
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
                    if (player.attachedVideoView !== views.videoView) {
                        ownVideoView[0] = views.videoView
                        player.attachSurface(
                            views.aspectLayout,
                            views.textureView,
                            views.surfaceView,
                            views.fallbackView,
                            views.blackCoverView,
                        )
                    } else {
                        player.syncFallbackViewVisibility()
                    }
                } else if (player.attachedVideoView === views.videoView) {
                    if (ownVideoView[0] === views.videoView) {
                        ownVideoView[0] = null
                    }
                    player.detachSurface(views.videoView)
                }
                val alpha = alphaProvider().coerceIn(0f, 1f)
                views.textureView?.alpha = alpha
                views.surfaceView?.visibility = if (alpha <= 0.001f) View.INVISIBLE else View.VISIBLE
                views.fallbackView.alpha = alpha
                views.blackCoverView.alpha = alpha
            },
            onRelease = { container ->
                val views = container.tag as SurfaceViews
                if (ownVideoView[0] === views.videoView) {
                    ownVideoView[0] = null
                }
                player.detachSurface(views.videoView)
            },
            modifier = modifier,
        )
    }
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
