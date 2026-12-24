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
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import erl.bilico.ui.LocalNavEntry
import erl.bilico.ui.LocalNavState
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalRouteKeepSurface
import erl.bilico.ui.Route
import erl.bilico.ui.isPlayback
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.interpretObjCPointer
import kotlinx.cinterop.readValue
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Pixmap
import org.jetbrains.skia.SamplingMode
import platform.AVFoundation.AVLayerVideoGravityResize
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerItemVideoOutput
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.presentationSize
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectGetHeight
import platform.CoreGraphics.CGRectGetWidth
import platform.CoreGraphics.CGRectMake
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
import platform.QuartzCore.CALayer
import platform.QuartzCore.CATransaction
import platform.QuartzCore.CATransform3DIdentity
import platform.QuartzCore.CATransform3DMakeRotation
import platform.UIKit.UIColor
import platform.UIKit.UIScreen
import platform.UIKit.UIView

@OptIn(ExperimentalForeignApi::class)
object IosFullscreenTransitionBridge {
    private var activeContainer: PlayerContainerView? = null
    var useCustomTransition: Boolean = true
    var transitionMode: Int = 0
    var onStageOrientationCommitted: ((Boolean) -> Unit)? = null

    internal fun register(view: PlayerContainerView) {
        activeContainer = view
    }

    internal fun unregister(view: PlayerContainerView) {
        if (activeContainer === view) {
            activeContainer = null
        }
    }

    fun activePlayerView(): UIView? = activeContainer

    fun borrowPlayerLayer(): AVPlayerLayer? =
        activeContainer?.borrowPlayerLayerForTransition()

    fun restorePlayerLayer() {
        activeContainer?.restorePlayerLayerAfterTransition()
    }

    fun notifyStageOrientationCommitted(isLandscape: Boolean) {
        onStageOrientationCommitted?.invoke(isLandscape)
    }
}

@OptIn(ExperimentalForeignApi::class)
internal class PlayerContainerView(
    private val playerLayer: AVPlayerLayer,
) : UIView(frame = CGRectZero.readValue()) {
    private var lastWidth = -1.0
    private var lastHeight = -1.0
    private var lastRotateZ = 0.0
    private var lastNaturalWidth = 0.0
    private var lastNaturalHeight = 0.0

    /** 舞台被应用自绘旋转的角度（顺时针为正，度）。 */
    private var rotateZ = 0.0
    private var lastScale = 1.0
    private var stageScale = 1.0

    /** 旋转前的视频尺寸（pt），也就是 Compose 测量出来的原尺寸。 */
    private var naturalWidth = 0.0
    private var naturalHeight = 0.0

    /**
     * 视频区域的黑底。
     *
     * 容器本身铺的是旋转后的轴对齐包围盒，四周空白必须透明，否则旋转过程中会露出一个黑方块；
     * 视频自身的黑边则由这层和播放层一起旋转来提供。
     */
    private val backingLayer = CALayer()

    private var layerBorrowedForTransition = false
    private val noImplicitActions: Map<Any?, *>

    init {
        backgroundColor = UIColor.clearColor
        clipsToBounds = true
        // 手势 100% 由上层 Compose PlayerGestureLayer 处理，禁用原生 UIKit 命中测试，
        // 避免手指滑到视频区域时触发 UIKitView 触摸仲裁延迟与 CoreAnimation 同步闪烁。
        userInteractionEnabled = false
        playerLayer.contentsScale = UIScreen.mainScreen.scale
        backingLayer.backgroundColor = UIColor.blackColor.CGColor
        backingLayer.contentsScale = UIScreen.mainScreen.scale
        val noAction = NSNull.`null`()
        val actions: Map<Any?, *> = mapOf(
            "bounds" to noAction,
            "position" to noAction,
            "frame" to noAction,
            "transform" to noAction,
            "opacity" to noAction,
            "hidden" to noAction,
        )
        noImplicitActions = actions
        playerLayer.actions = actions
        backingLayer.actions = actions
        layer.addSublayer(backingLayer)
        layer.addSublayer(playerLayer)
    }

    fun borrowPlayerLayerForTransition(): AVPlayerLayer {
        if (!layerBorrowedForTransition) {
            layerBorrowedForTransition = true
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.removeFromSuperlayer()
            CATransaction.commit()
        }
        return playerLayer
    }

    fun restorePlayerLayerAfterTransition() {
        if (!layerBorrowedForTransition) return
        layerBorrowedForTransition = false
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        playerLayer.transform = CATransform3DIdentity.readValue()
        playerLayer.actions = noImplicitActions
        layer.addSublayer(playerLayer)
        lastWidth = -1.0
        setNeedsLayout()
        layoutIfNeeded()
        CATransaction.commit()
    }

    /** 写入舞台当前角度、缩放比与视频原尺寸；只在真的变化时才请求重新布局。 */
    fun applyTransform(degrees: Double, scale: Double, videoWidth: Double, videoHeight: Double) {
        if (degrees == rotateZ &&
            scale == stageScale &&
            videoWidth == naturalWidth &&
            videoHeight == naturalHeight
        ) return
        rotateZ = degrees
        stageScale = scale
        naturalWidth = videoWidth
        naturalHeight = videoHeight
        setNeedsLayout()
    }

    /**
     * 不旋转时 [playerLayer] 铺满容器；旋转时容器是旋转后的包围盒，
     * 两个图层按原尺寸居中并绕自身中心转到同一角度，正好铺满这个包围盒。
     *
     * 只有尺寸真的变了才动图层。
     *
     * 之前每次布局都无条件写一遍 frame，而且 `BiliPlayerSurface` 的 update 每帧都在
     * `setNeedsLayout()`，于是系统音量 HUD、转场这类 UIKit 动画窗口里，播放图层会一遍遍
     * 重新起隐式动画，画面看着一闪一闪。尺寸没变就直接返回，别的什么也不做。
     */
    override fun layoutSubviews() {
        super.layoutSubviews()
        val w = CGRectGetWidth(bounds)
        val h = CGRectGetHeight(bounds)
        if (w == lastWidth && h == lastHeight &&
            rotateZ == lastRotateZ &&
            stageScale == lastScale &&
            naturalWidth == lastNaturalWidth &&
            naturalHeight == lastNaturalHeight
        ) return
        lastWidth = w
        lastHeight = h
        lastRotateZ = rotateZ
        lastScale = stageScale
        lastNaturalWidth = naturalWidth
        lastNaturalHeight = naturalHeight
        val animDuration = UIView.inheritedAnimationDuration
        CATransaction.begin()
        if (animDuration > 0.0) {
            CATransaction.setAnimationDuration(animDuration)
        } else {
            CATransaction.setDisableActions(true)
        }
        if (rotateZ == 0.0 || naturalWidth <= 0.0 || naturalHeight <= 0.0) {
            backingLayer.transform = CATransform3DIdentity.readValue()
            backingLayer.frame = bounds
            if (!layerBorrowedForTransition) {
                playerLayer.transform = CATransform3DIdentity.readValue()
                playerLayer.frame = bounds
            }
        } else {
            val transform = CATransform3DMakeRotation(rotateZ * PI / 180.0, 0.0, 0.0, 1.0)
            val videoBounds = CGRectMake(0.0, 0.0, naturalWidth * stageScale, naturalHeight * stageScale)
            val center = CGPointMake(w * 0.5, h * 0.5)
            backingLayer.transform = transform
            backingLayer.bounds = videoBounds
            backingLayer.position = center
            if (!layerBorrowedForTransition) {
                playerLayer.transform = transform
                playerLayer.bounds = videoBounds
                playerLayer.position = center
            }
        }
        CATransaction.commit()
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun BiliPlayerSurface(
    player: BiliPlayer,
    resizeMode: VideoResizeMode,
    hdrVideo: Boolean,
    modifier: Modifier,
) {
    val isTop = LocalRouteIsTop.current
    val keepSurface = LocalRouteKeepSurface.current
    val navEntry = LocalNavEntry.current
    val nav = LocalNavState.current
    val exitingOrPreviewing = navEntry != null && (navEntry.exiting || navEntry.previewing)
    val otherPlaybackExiting = nav != null && navEntry != null && nav.stack.any {
        it !== navEntry && it.route.isPlayback() && it.exiting
    }
    val surfaceInactive = !isTop && !keepSurface
    val freezeForTransition = exitingOrPreviewing || surfaceInactive || otherPlaybackExiting
    val routeBvid = (navEntry?.route as? Route.Video)?.bvid
    var frozenBvid by remember(player) { mutableStateOf(routeBvid) }
    var wasFrozen by remember(player) { mutableStateOf(false) }
    var frozenFrame by remember(player) { mutableStateOf<ImageBitmap?>(null) }
    if (frozenBvid != routeBvid) {
        frozenBvid = routeBvid
        wasFrozen = false
        frozenFrame = null
    }
    if (freezeForTransition && !wasFrozen) {
        wasFrozen = true
        frozenFrame = player.captureCurrentFrame()
    } else if (!freezeForTransition && wasFrozen) {
        wasFrozen = false
        if (!player.suppressSurfaceUntilMediaReset) {
            frozenFrame = null
        }
    }
    if (!freezeForTransition && !player.suppressSurfaceUntilMediaReset && frozenFrame != null) {
        frozenFrame = null
    }
    val hasSnapshotFallback = frozenFrame != null && (freezeForTransition || player.suppressSurfaceUntilMediaReset)
    val playerLayer = remember(player) {
        AVPlayerLayer.playerLayerWithPlayer(player.avPlayer)
    }
    LaunchedEffect(player, playerLayer, keepSurface, isTop, otherPlaybackExiting) {
        if ((keepSurface || isTop) && !otherPlaybackExiting) {
            IosMediaSession.attachPlayerLayer(player, playerLayer)
        }
    }
    DisposableEffect(player, playerLayer) {
        if ((keepSurface || isTop) && !otherPlaybackExiting) {
            IosMediaSession.attachPlayerLayer(player, playerLayer)
        }
        onDispose {
            IosMediaSession.detachPlayerLayer(playerLayer)
        }
    }
    val alphaProvider = LocalPlayerSurfaceAlpha.current
    val stageRotateZ = LocalStageRotateZ.current
    val stageVideoScale = LocalStageVideoScale.current
    val density = LocalDensity.current
    var surfaceSizePx by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = modifier
            .background(Color.Black)
            .onSizeChanged { surfaceSizePx = it },
    ) {
        val surfaceWidth = with(density) { surfaceSizePx.width.toDp().value.toDouble() }
        val surfaceHeight = with(density) { surfaceSizePx.height.toDp().value.toDouble() }
        val unmountNativeSurface = freezeForTransition || player.suppressSurfaceUntilMediaReset
        var containerView by remember(player) { mutableStateOf<PlayerContainerView?>(null) }
        DisposableEffect(player, containerView, isTop, unmountNativeSurface) {
            val view = containerView
            if (view != null && isTop && !unmountNativeSurface) {
                IosFullscreenTransitionBridge.register(view)
            }
            onDispose {
                if (view != null) {
                    IosFullscreenTransitionBridge.unregister(view)
                    view.restorePlayerLayerAfterTransition()
                }
            }
        }
        if (!unmountNativeSurface) {
            UIKitView(
                factory = {
                    PlayerContainerView(playerLayer).also { containerView = it }.apply {
                        playerLayer.videoGravity = when (resizeMode) {
                            VideoResizeMode.FIT -> AVLayerVideoGravityResizeAspect
                            VideoResizeMode.ZOOM -> AVLayerVideoGravityResizeAspectFill
                            VideoResizeMode.FILL -> AVLayerVideoGravityResize
                        }
                        val hideSurface = hasSnapshotFallback || player.suppressSurfaceUntilMediaReset
                        val nativeAlpha = if (hideSurface) 0f else alphaProvider().coerceIn(0f, 1f)
                        alpha = nativeAlpha.toDouble()
                        hidden = hideSurface || nativeAlpha <= 0.01f
                    }
                },
                update = { view ->
                    val gravity = when (resizeMode) {
                        VideoResizeMode.FIT -> AVLayerVideoGravityResizeAspect
                        VideoResizeMode.ZOOM -> AVLayerVideoGravityResizeAspectFill
                        VideoResizeMode.FILL -> AVLayerVideoGravityResize
                    }
                    if (playerLayer.videoGravity != gravity) playerLayer.videoGravity = gravity
                    val hideSurface = hasSnapshotFallback || player.suppressSurfaceUntilMediaReset
                    val nativeAlpha = if (hideSurface) 0.0 else alphaProvider().coerceIn(0f, 1f).toDouble()
                    if (view.alpha != nativeAlpha) view.alpha = nativeAlpha
                    val hide = hideSurface || nativeAlpha <= 0.01
                    if (view.hidden != hide) view.hidden = hide
                    view.applyTransform(
                        degrees = stageRotateZ().toDouble(),
                        scale = stageVideoScale().toDouble(),
                        videoWidth = surfaceWidth,
                        videoHeight = surfaceHeight,
                    )
                },
                properties = UIKitInteropProperties(
                    interactionMode = null,
                    isNativeAccessibilityEnabled = false,
                ),
                modifier = Modifier.fillMaxSize().stageRotationFrame(stageRotateZ, stageVideoScale),
            )
        }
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

/**
 * 每帧读一次舞台角度，强制 interop 视图在这一帧重新布局。
 *
 * Compose 只在布局阶段把 UIKitView 换算成根坐标包围盒；旋转若只发生在绘制期，
 * 原生视图的位置和尺寸不会跟着变，画面就会和 Compose 绘制的舞台脱开。
 */
private fun Modifier.stageRotationFrame(
    rotateZ: () -> Float,
    videoScale: () -> Float,
): Modifier = layout { measurable, constraints ->
    rotateZ()
    videoScale()
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@OptIn(ExperimentalForeignApi::class)
internal fun createBiliPlayerVideoOutput(): AVPlayerItemVideoOutput {
    val pixelFormatKey: Any = kCVPixelBufferPixelFormatTypeKey?.let {
        interpretObjCPointer<Any>(it.rawValue)
    } ?: "PixelFormatType"
    val attrs: Map<Any?, *> = mapOf(
        pixelFormatKey to NSNumber(unsignedInt = kCVPixelFormatType_32BGRA),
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
    val hasDecodedFrame = item.presentationSize.useContents { width > 0.0 && height > 0.0 }
    if (!hasDecodedFrame) return null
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
            if (srcW <= 0 || srcH <= 0 || bytesPerRow < srcW * 4 || (bytesPerRow and 3) != 0) return null

            val maxDim = 640
            val scale = maxOf(srcW, srcH).toFloat() / maxDim.toFloat()
            val dstW = if (scale > 1f) (srcW / scale).toInt().coerceAtLeast(1) else srcW
            val dstH = if (scale > 1f) (srcH / scale).toInt().coerceAtLeast(1) else srcH
            val srcInfo = ImageInfo(
                ColorInfo(ColorType.BGRA_8888, ColorAlphaType.OPAQUE, ColorSpace.sRGB),
                srcW,
                srcH,
            )
            val dstInfo = ImageInfo(
                ColorInfo(ColorType.BGRA_8888, ColorAlphaType.OPAQUE, ColorSpace.sRGB),
                dstW,
                dstH,
            )
            val dstBitmap = Bitmap()
            if (dstBitmap.allocPixelsFlags(dstInfo, zeroPixels = false)) {
                val srcPixmap = Pixmap.make(srcInfo, baseAddr.rawValue, bytesPerRow, null)
                val dstPixmap = dstBitmap.peekPixels()
                val scaledOk = try {
                    dstPixmap != null && srcPixmap.scalePixels(dstPixmap, SamplingMode.LINEAR)
                } finally {
                    srcPixmap.close()
                }
                if (scaledOk) {
                    dstBitmap.setImmutable()
                    return dstBitmap.asComposeImageBitmap()
                }
                dstBitmap.close()
            }
            val outBytes = ByteArray(dstW * dstH * 4)
            val srcPixels = baseAddr.reinterpret<IntVar>()
            val srcStride = bytesPerRow shr 2
            val sxMap = IntArray(dstW) { x -> (x.toLong() * srcW / dstW).toInt().coerceIn(0, srcW - 1) }
            val alphaMask = 0xFF000000.toInt()

            outBytes.usePinned { pinned ->
                val dstPixels = pinned.addressOf(0).reinterpret<IntVar>()
                var dstIdx = 0
                for (y in 0 until dstH) {
                    val sy = (y.toLong() * srcH / dstH).toInt().coerceIn(0, srcH - 1)
                    val rowBase = sy * srcStride
                    for (x in 0 until dstW) {
                        dstPixels[dstIdx++] = srcPixels[rowBase + sxMap[x]] or alphaMask
                    }
                }
            }
            return Image.makeRaster(dstInfo, outBytes, dstW * 4).toComposeImageBitmap()
        } finally {
            CVPixelBufferUnlockBaseAddress(pixelBuffer, kCVPixelBufferLock_ReadOnly)
        }
    } finally {
        CVPixelBufferRelease(pixelBuffer)
    }
}
