package erl.bilico.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import erl.bilico.ui.LocalNavEntry
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalRouteKeepSurface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.readValue
import kotlinx.cinterop.reinterpret
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.AVFoundation.AVLayerVideoGravityResize
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerItemVideoOutput
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.CoreGraphics.CGRectGetHeight
import platform.CoreGraphics.CGRectGetWidth
import platform.CoreGraphics.CGRectZero
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSNull
import platform.Foundation.NSNumber
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIScreen
import platform.UIKit.UIView

@OptIn(ExperimentalForeignApi::class)
private class PlayerContainerView(
    private val playerLayer: AVPlayerLayer,
) : UIView(frame = CGRectZero.readValue()) {
    private var lastWidth = -1.0
    private var lastHeight = -1.0

    init {
        backgroundColor = UIColor.blackColor
        clipsToBounds = true
        // 手势 100% 由上层 Compose PlayerGestureLayer 处理，禁用原生 UIKit 命中测试，
        // 避免手指滑到视频区域时触发 UIKitView 触摸仲裁延迟与 CoreAnimation 同步闪烁。
        userInteractionEnabled = false
        playerLayer.contentsScale = UIScreen.mainScreen.scale
        val noAction = NSNull.`null`()
        playerLayer.actions = mapOf(
            "bounds" to noAction,
            "position" to noAction,
            "frame" to noAction,
            "opacity" to noAction,
            "hidden" to noAction,
        )
        layer.addSublayer(playerLayer)
    }

    /**
     * 只有尺寸真的变了才动 [playerLayer]。
     *
     * 之前每次布局都无条件写一遍 frame，而且 `BiliPlayerSurface` 的 update 每帧都在
     * `setNeedsLayout()`，于是系统音量 HUD、转场这类 UIKit 动画窗口里，播放图层会一遍遍
     * 重新起隐式动画，画面看着一闪一闪。尺寸没变就直接返回，别的什么也不做。
     */
    override fun layoutSubviews() {
        super.layoutSubviews()
        val w = CGRectGetWidth(bounds)
        val h = CGRectGetHeight(bounds)
        if (w == lastWidth && h == lastHeight) return
        lastWidth = w
        lastHeight = h
        val animDuration = UIView.inheritedAnimationDuration
        CATransaction.begin()
        if (animDuration > 0.0) {
            CATransaction.setAnimationDuration(animDuration)
        } else {
            CATransaction.setDisableActions(true)
        }
        playerLayer.frame = bounds
        CATransaction.commit()
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun BiliPlayerSurface(
    player: BiliPlayer,
    resizeMode: VideoResizeMode,
    modifier: Modifier,
) {
    val isTop = LocalRouteIsTop.current
    val keepSurface = LocalRouteKeepSurface.current
    val navEntry = LocalNavEntry.current
    val exitingCommitted = navEntry != null && navEntry.exiting && !navEntry.previewing
    var wasExitingCommitted by remember(player) { mutableStateOf(false) }
    var frozenFrame by remember(player) { mutableStateOf<ImageBitmap?>(null) }
    if (exitingCommitted && !wasExitingCommitted) {
        wasExitingCommitted = true
        frozenFrame = player.captureCurrentFrame()
    } else if (!exitingCommitted && wasExitingCommitted) {
        wasExitingCommitted = false
        frozenFrame = null
    }
    val hasSnapshotFallback = exitingCommitted && frozenFrame != null
    val playerLayer = remember(player) {
        AVPlayerLayer.playerLayerWithPlayer(player.avPlayer)
    }
    LaunchedEffect(player, playerLayer, keepSurface, isTop) {
        if (keepSurface || isTop) {
            IosMediaSession.attachPlayerLayer(player, playerLayer)
        }
    }
    DisposableEffect(player, playerLayer) {
        IosMediaSession.attachPlayerLayer(player, playerLayer)
        onDispose {
            IosMediaSession.detachPlayerLayer(playerLayer)
        }
    }
    val alphaProvider = LocalPlayerSurfaceAlpha.current
    Box(modifier = modifier.background(Color.Black)) {
        UIKitView(
            factory = {
                PlayerContainerView(playerLayer).apply {
                    playerLayer.videoGravity = when (resizeMode) {
                        VideoResizeMode.FIT -> AVLayerVideoGravityResizeAspect
                        VideoResizeMode.ZOOM -> AVLayerVideoGravityResizeAspectFill
                        VideoResizeMode.FILL -> AVLayerVideoGravityResize
                    }
                    val nativeAlpha = if (hasSnapshotFallback) 0f else alphaProvider().coerceIn(0f, 1f)
                    alpha = nativeAlpha.toDouble()
                    hidden = nativeAlpha <= 0.01f
                }
            },
            update = { view ->
                val gravity = when (resizeMode) {
                    VideoResizeMode.FIT -> AVLayerVideoGravityResizeAspect
                    VideoResizeMode.ZOOM -> AVLayerVideoGravityResizeAspectFill
                    VideoResizeMode.FILL -> AVLayerVideoGravityResize
                }
                if (playerLayer.videoGravity != gravity) playerLayer.videoGravity = gravity
                val nativeAlpha = if (hasSnapshotFallback) 0.0 else alphaProvider().coerceIn(0f, 1f).toDouble()
                if (view.alpha != nativeAlpha) view.alpha = nativeAlpha
                val hide = hasSnapshotFallback || nativeAlpha <= 0.01
                if (view.hidden != hide) view.hidden = hide
            },
            properties = UIKitInteropProperties(
                interactionMode = null,
                isNativeAccessibilityEnabled = false,
            ),
            modifier = Modifier.fillMaxSize(),
        )
        val snapshot = if (hasSnapshotFallback) frozenFrame else null
        if (snapshot != null) {
            Canvas(Modifier.fillMaxSize()) {
                val cw = size.width
                val ch = size.height
                val sw = snapshot.width.toFloat().coerceAtLeast(1f)
                val sh = snapshot.height.toFloat().coerceAtLeast(1f)
                val dstW: Int
                val dstH: Int
                when (resizeMode) {
                    VideoResizeMode.FILL -> {
                        dstW = cw.roundToInt().coerceAtLeast(1)
                        dstH = ch.roundToInt().coerceAtLeast(1)
                    }
                    VideoResizeMode.ZOOM -> {
                        val s = max(cw / sw, ch / sh)
                        dstW = (sw * s).roundToInt().coerceAtLeast(1)
                        dstH = (sh * s).roundToInt().coerceAtLeast(1)
                    }
                    VideoResizeMode.FIT -> {
                        val s = min(cw / sw, ch / sh)
                        dstW = (sw * s).roundToInt().coerceAtLeast(1)
                        dstH = (sh * s).roundToInt().coerceAtLeast(1)
                    }
                }
                val dstX = ((cw - dstW) * 0.5f).roundToInt()
                val dstY = ((ch - dstH) * 0.5f).roundToInt()
                drawImage(
                    image = snapshot,
                    dstOffset = IntOffset(dstX, dstY),
                    dstSize = IntSize(dstW, dstH),
                )
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun createBiliPlayerVideoOutput(): AVPlayerItemVideoOutput {
    val attrs: Map<Any?, *> = mapOf(
        kCVPixelBufferPixelFormatTypeKey to NSNumber(unsignedInt = kCVPixelFormatType_32BGRA),
    )
    return AVPlayerItemVideoOutput(pixelBufferAttributes = attrs)
}

@OptIn(ExperimentalForeignApi::class)
internal fun captureBiliPlayerFrame(
    avPlayer: AVPlayer,
    videoOutput: AVPlayerItemVideoOutput?,
): ImageBitmap? {
    val output = videoOutput ?: return null
    val item = avPlayer.currentItem ?: return null
    if (item.status != AVPlayerItemStatusReadyToPlay) return null
    val hostTime = platform.QuartzCore.CACurrentMediaTime()
    val hostItemTime = output.itemTimeForHostTime(hostTime)
    val currentTime = avPlayer.currentTime()
    val pixelBuffer = output.copyPixelBufferForItemTime(hostItemTime, itemTimeForDisplay = null)
        ?: output.copyPixelBufferForItemTime(currentTime, itemTimeForDisplay = null)
        ?: return null
    try {
        if (CVPixelBufferLockBaseAddress(pixelBuffer, kCVPixelBufferLock_ReadOnly) != 0) return null
        try {
            val srcW = CVPixelBufferGetWidth(pixelBuffer).toInt()
            val srcH = CVPixelBufferGetHeight(pixelBuffer).toInt()
            val bytesPerRow = CVPixelBufferGetBytesPerRow(pixelBuffer).toInt()
            val baseAddr = CVPixelBufferGetBaseAddress(pixelBuffer) ?: return null
            if (srcW <= 0 || srcH <= 0 || bytesPerRow < srcW * 4) return null

            val maxDim = 240
            val scale = maxOf(srcW, srcH).toFloat() / maxDim.toFloat()
            val dstW = if (scale > 1f) (srcW / scale).toInt().coerceAtLeast(1) else srcW
            val dstH = if (scale > 1f) (srcH / scale).toInt().coerceAtLeast(1) else srcH
            val outBytes = ByteArray(dstW * dstH * 4)
            val srcPtr = baseAddr.reinterpret<ByteVar>()

            var dstIdx = 0
            for (y in 0 until dstH) {
                val sy = (y.toLong() * srcH / dstH).toInt().coerceIn(0, srcH - 1)
                val rowBase = sy * bytesPerRow
                for (x in 0 until dstW) {
                    val sx = (x.toLong() * srcW / dstW).toInt().coerceIn(0, srcW - 1)
                    val off = rowBase + sx * 4
                    outBytes[dstIdx] = srcPtr[off]
                    outBytes[dstIdx + 1] = srcPtr[off + 1]
                    outBytes[dstIdx + 2] = srcPtr[off + 2]
                    outBytes[dstIdx + 3] = 0xFF.toByte()
                    dstIdx += 4
                }
            }
            val info = ImageInfo(
                width = dstW,
                height = dstH,
                colorType = ColorType.BGRA_8888,
                alphaType = ColorAlphaType.OPAQUE,
            )
            return Image.makeRaster(info, outBytes, dstW * 4).toComposeImageBitmap()
        } finally {
            CVPixelBufferUnlockBaseAddress(pixelBuffer, kCVPixelBufferLock_ReadOnly)
        }
    } finally {
        CVPixelBufferRelease(pixelBuffer)
    }
}
