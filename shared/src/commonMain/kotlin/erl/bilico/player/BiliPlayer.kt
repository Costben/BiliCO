package erl.bilico.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import erl.bilico.platform.PlatformContext

val LocalPlayerSurfaceAlpha = staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * 播放舞台当前被应用自绘旋转的角度（顺时针为正，单位度）。
 *
 * 只有 iOS 这类没有无缝转屏接口的平台会给出非零值：窗口保持竖屏，由 Compose 旋转整个舞台。
 * 原生视频层不在 Compose 的绘制里，需要读取同一个角度自己跟着转，否则画面会和舞台脱开。
 */
val LocalStageRotateZ = staticCompositionLocalOf<() -> Float> { { 0f } }

/** 播放舞台当前在应用内转场期间相对全屏测量尺寸的缩放比，供 iOS 原生视频层同步缩放。 */
val LocalStageVideoScale = staticCompositionLocalOf<() -> Float> { { 1f } }

object PlayerStates {
    const val STATE_IDLE = 1
    const val STATE_BUFFERING = 2
    const val STATE_READY = 3
    const val STATE_ENDED = 4
}

data class VideoDimensions(
    val width: Int = 0,
    val height: Int = 0,
)

enum class VideoResizeMode(val label: String) {
    FIT("自动"),
    ZOOM("裁剪"),
    FILL("拉伸"),
}

interface BiliPlayerListener {
    fun onIsPlayingChanged(isPlaying: Boolean) {}
    fun onPlayIntentChanged(hasPlayIntent: Boolean) {}
    fun onPlaybackStateChanged(state: Int) {}
    fun onVideoSizeChanged(width: Int, height: Int) {}
    fun onPlayerError(message: String) {}
}

val BiliPlayer.hasPlayIntent: Boolean
    get() = playWhenReady && playbackState != PlayerStates.STATE_ENDED

@Stable
expect class BiliPlayer(context: PlatformContext) {
    val currentPosition: Long
    val duration: Long
    val bufferedPosition: Long
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val playbackState: Int
    val speed: Float
    var volume: Float
    val videoSize: VideoDimensions

    fun setMedia(
        videoUrl: String,
        audioUrl: String? = null,
        headers: Map<String, String> = emptyMap(),
        startPositionMs: Long = 0L,
        playWhenReady: Boolean = true,
        isLive: Boolean = false,
        isHdr: Boolean = false,
        audioOnly: Boolean = false,
    )

    fun prepareForMediaSwitch()
    fun prepareForPoolReuse()
    fun clearMediaItems()
    fun stop()
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setSuperResolutionMode(mode: Int)
    fun addListener(listener: BiliPlayerListener)
    fun removeListener(listener: BiliPlayerListener)
    fun captureCurrentFrame(): ImageBitmap?
    fun release()
}

internal expect val platformSupportsMediaPrewarm: Boolean

internal expect fun prewarmMediaSubsystem(context: PlatformContext)

@Composable
expect fun BiliPlayerSurface(
    player: BiliPlayer,
    resizeMode: VideoResizeMode = VideoResizeMode.FIT,
    hdrVideo: Boolean = false,
    modifier: Modifier = Modifier,
)
