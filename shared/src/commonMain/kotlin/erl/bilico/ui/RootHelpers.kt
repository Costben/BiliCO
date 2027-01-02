package erl.bilico.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.roundToInt
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.ScreenConfig
import erl.bilico.platform.platformUseRasterizedExitSnapshot
import erl.bilico.platform.platformUsesOffscreenExpandCompositing
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.platform.rememberPlatformScreenCornerRadius
import erl.bilico.platform.rememberPlatformStatusBarTopPx
import erl.bilico.player.LocalPlayerSurfaceAlpha
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleDefaults
import io.github.suqi8.coui.kmp.squircle.addSquircleRect
import io.github.suqi8.coui.kmp.utils.PredictiveBackMotionDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow

internal data class ExpandShape(
    private val widthPx: Float,
    private val heightPx: Float,
    private val radiusPx: Float,
    private val weight: Float = SquircleDefaults.WeightNormal,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val width = widthPx.coerceIn(0f, size.width)
        val height = heightPx.coerceIn(0f, size.height)
        val radius = radiusPx.coerceAtLeast(0f)
        if (width <= 0f || height <= 0f) return Outline.Rectangle(Rect.Zero)
        if (radius <= 0.5f) return Outline.Rectangle(Rect(0f, 0f, width, height))
        val path = Path().apply {
            addSquircleRect(
                width = width,
                height = height,
                cornerRadius = radius,
                squircleEnabled = true,
                capsuleCircleBlend = true,
                weight = weight,
            )
        }
        return Outline.Generic(path)
    }
}

@Composable
internal fun rememberScreenCornerRadius(): Dp = rememberPlatformScreenCornerRadius()

internal class FrozenPortrait {
    var configuration: ScreenConfig? = null
        private set
    var width = 0
        private set
    var height = 0
        private set
    val ready: Boolean get() = configuration != null && width > 0 && height > 0

    fun capture(configuration: ScreenConfig, width: Int, height: Int) {
        this.configuration = configuration
        this.width = width
        this.height = height
    }

    fun clear() {
        configuration = null
        width = 0
        height = 0
    }
}

internal const val LandedProgress = 0.2f
internal const val ExpandReturnFadeStart = 0.28f
private const val OrbFadeTailProgress = 0.14f

internal val ExpandReturnSpringSpec: SpringSpec<Float> = spring(
    dampingRatio = 0.78f,
    stiffness = 160f,
    visibilityThreshold = 0.001f,
)

internal val ExpandCancelSpringSpec: SpringSpec<Float> = spring(
    dampingRatio = 0.88f,
    stiffness = 280f,
    visibilityThreshold = 0.001f,
)

private val BounceShrinkDp = 2.5.dp
private val BounceShiftDp = 3.5.dp

internal class ExpandOriginVisibility(
    private val stack: List<NavEntry>,
) {
    fun isHidden(origin: ExpandOrigin, currentEntry: NavEntry?): Boolean {
        val startIndex = if (currentEntry != null) {
            val idx = stack.indexOfFirst { it === currentEntry }
            if (idx >= 0) idx + 1 else 1
        } else {
            1
        }
        for (i in stack.lastIndex downTo startIndex) {
            val entry = stack[i]
            if (!entry.expand || entry.minimizingToOrb) continue
            if (entry.progress.value <= 0.0005f && !entry.exiting && !entry.previewing) continue
            val active = entry.activeOrigin ?: continue
            if (active.layer.isReleased && active.rasterBitmap == null) continue
            if (active === origin) return true
            val sameRow = active.rowKey != null && active.rowKey == origin.rowKey
            if (!sameRow) continue
            val sameItem = if (active.itemKey != null || origin.itemKey != null) {
                active.itemKey == origin.itemKey
            } else {
                val activeBounds = active.bounds
                val originBounds = origin.bounds
                activeBounds != null &&
                    originBounds != null &&
                    abs(activeBounds.left - originBounds.left) < 2f &&
                    abs(activeBounds.width - originBounds.width) < 2f &&
                    abs(activeBounds.height - originBounds.height) < 2f
            }
            if (sameItem) return true
        }
        return false
    }
}

internal val LocalExpandOriginVisibility = staticCompositionLocalOf<ExpandOriginVisibility?> { null }

private data class ExpandRectClipShape(
    private val widthPx: Float,
    private val heightPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = widthPx.coerceAtLeast(0f)
        val h = heightPx.coerceAtLeast(0f)
        return if (w <= 0f || h <= 0f) Outline.Rectangle(Rect.Zero) else Outline.Rectangle(Rect(0f, 0f, w, h))
    }
}

private data class ExpandLayerGeometry(
    val left: Float,
    val top: Float,
    val scale: Float,
    val clipW: Float,
    val clipH: Float,
    val radius: Float,
    val cornerWeight: Float,
    val p: Float,
    val pClamped: Float,
    val dragOffset: Offset,
)

internal data class DetailExpandCrop(
    val left: Float,
    val right: Float,
    val top: Float,
)

internal fun computeDetailExpandCrop(
    enabled: Boolean,
    leftInsetPx: Float,
    rightInsetPx: Float,
    topInsetPx: Float,
    p: Float,
    exiting: Boolean,
): DetailExpandCrop {
    val pClamped = p.coerceIn(0f, 1f)
    if (!enabled) {
        return DetailExpandCrop(
            left = 0f,
            right = 0f,
            top = topInsetPx * (1f - pClamped),
        )
    }
    val cropFraction = if (exiting) {
        1f - ((pClamped - 0.24f) / 0.76f).coerceIn(0f, 1f).pow(1.6f)
    } else {
        1f - pClamped
    }
    return DetailExpandCrop(
        left = leftInsetPx * cropFraction,
        right = rightInsetPx * cropFraction,
        top = topInsetPx * cropFraction,
    )
}

internal data class ExpandFrameRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val pClamped: Float,
)

internal fun Density.computeExpandFrame(
    bounds: Rect,
    stageWidth: Float,
    stageHeight: Float,
    dragOffset: Offset,
    p: Float,
    exiting: Boolean,
    minimizingToOrb: Boolean,
): ExpandFrameRect {
    val pClamped = p.coerceIn(0f, 1f)
    val width: Float
    val height: Float
    val left: Float
    val top: Float
    if (p < 0f) {
        val bounceFraction = (-p / 0.0189f).coerceIn(0f, 1.3f)
        val shrinkPx = BounceShrinkDp.toPx() * bounceFraction
        val maxShiftPx = BounceShiftDp.toPx() * bounceFraction
        width = (bounds.width - shrinkPx).coerceAtLeast(bounds.width * 0.85f)
        height = (bounds.height - shrinkPx).coerceAtLeast(bounds.height * 0.85f)
        val dirX = if (stageWidth > 0f) {
            ((bounds.center.x - stageWidth * 0.5f) / (stageWidth * 0.5f)).coerceIn(-1f, 1f)
        } else {
            0f
        }
        val dirY = if (stageHeight > 0f) {
            ((bounds.center.y - stageHeight * 0.5f) / (stageHeight * 0.5f)).coerceIn(-1f, 1f)
        } else {
            0f
        }
        left = bounds.left + (bounds.width - width) * 0.5f + dirX * maxShiftPx
        top = bounds.top + (bounds.height - height) * 0.5f + dirY * maxShiftPx
    } else {
        width = lerp(bounds.width, stageWidth, pClamped)
        val cardH = if (bounds.width > 0f) {
            bounds.height * (width / bounds.width)
        } else {
            lerp(bounds.height, stageHeight, pClamped)
        }
        val boundedCardH = if (bounds.height <= stageHeight) cardH.coerceAtMost(stageHeight) else cardH
        val cardTallerThanStage = bounds.width > 0f &&
            stageWidth > 0f &&
            stageHeight > 0f &&
            bounds.height <= stageHeight &&
            (bounds.height / bounds.width) > (stageHeight / stageWidth)
        height = when {
            exiting && minimizingToOrb -> lerp(boundedCardH, stageHeight, pClamped.pow(1.2f))
            exiting && cardTallerThanStage -> lerp(bounds.height, stageHeight, pClamped)
            exiting -> {
                val t = ((pClamped - 0.24f) / 0.76f).coerceIn(0f, 1f)
                lerp(boundedCardH, stageHeight, t.pow(1.6f))
            }
            else -> lerp(bounds.height, stageHeight, pClamped)
        }
        left = lerp(bounds.left, 0f, pClamped) + dragOffset.x
        top = lerp(bounds.top, 0f, pClamped) + dragOffset.y
    }
    return ExpandFrameRect(left = left, top = top, width = width, height = height, pClamped = pClamped)
}

internal fun computeExpandScale(
    frameWidth: Float,
    frameHeight: Float,
    visibleWidth: Float,
    visibleHeight: Float,
    cropDetailCard: Boolean,
    minimizingToOrb: Boolean,
    tallOriginCard: Boolean = false,
): Float {
    val coverX = if (visibleWidth > 0f && frameWidth > 0f) frameWidth / visibleWidth else 1f
    val coverY = if (visibleHeight > 0f && frameHeight > 0f) frameHeight / visibleHeight else 1f
    val cover = maxOf(coverX, coverY)
    return when {
        minimizingToOrb -> cover
        cropDetailCard -> coverX
        tallOriginCard -> minOf(coverX, 1f)
        else -> minOf(cover, 1f)
    }
}

private fun Density.computeExpandLayerGeometry(
    entry: NavEntry,
    origin: ExpandOrigin,
    bounds: Rect,
    size: Size,
    screenCorner: Dp,
    exiting: Boolean,
    p: Float,
    dragOffset: Offset,
    cropDetailCard: Boolean,
    detailLeftInsetPx: Float,
    detailRightInsetPx: Float,
    topInsetPx: Float,
): ExpandLayerGeometry {
    val frame = computeExpandFrame(
        bounds = bounds,
        stageWidth = size.width,
        stageHeight = size.height,
        dragOffset = dragOffset,
        p = p,
        exiting = exiting,
        minimizingToOrb = entry.minimizingToOrb,
    )
    val crop = computeDetailExpandCrop(
        enabled = cropDetailCard && !entry.minimizingToOrb,
        leftInsetPx = detailLeftInsetPx,
        rightInsetPx = detailRightInsetPx,
        topInsetPx = topInsetPx,
        p = p,
        exiting = exiting,
    )
    val visibleWidth = (size.width - crop.left - crop.right).coerceAtLeast(1f)
    val visibleHeight = (size.height - crop.top).coerceAtLeast(1f)
    val scale = computeExpandScale(
        frameWidth = frame.width,
        frameHeight = frame.height,
        visibleWidth = visibleWidth,
        visibleHeight = visibleHeight,
        cropDetailCard = cropDetailCard && !entry.minimizingToOrb,
        minimizingToOrb = entry.minimizingToOrb,
        tallOriginCard = bounds.height > size.height,
    )
    val radius = lerp(origin.cornerRadius.toPx(), screenCorner.toPx(), frame.pClamped) / scale
    val originWeight = if (entry.minimizingToOrb) SquircleDefaults.WeightNormal else CardDefaults.Weight
    val cornerWeight = lerp(originWeight, SquircleDefaults.WeightNormal, frame.pClamped)
    val clipW = frame.width / scale
    val clipH = frame.height / scale
    return ExpandLayerGeometry(
        left = frame.left,
        top = frame.top,
        scale = scale,
        clipW = clipW,
        clipH = clipH,
        radius = radius,
        cornerWeight = cornerWeight,
        p = p,
        pClamped = frame.pClamped,
        dragOffset = dragOffset,
    )
}

@Composable
internal fun ExpandLayer(
    entry: NavEntry,
    screenCorner: Dp,
    progress: () -> Float,
    fade: () -> Float,
    offset: () -> Offset = { Offset.Zero },
    content: @Composable () -> Unit,
) {
    val origin = entry.activeOrigin
    val bounds = origin?.bounds
    val density = LocalDensity.current
    val statusBarTop = rememberPlatformStatusBarTopPx()
    val surface = pageContainerColor()
    val isPlayback = entry.route.isPlayback()
    val exiting = entry.exiting || entry.previewing
    val squircleEnabled = io.github.suqi8.coui.kmp.squircle.isSquircleEnabled()
    val expandCornerMask = remember {
        if (supportsGpuSquircleCornerMask()) GpuSquircleCornerMask() else null
    }
    val snapshotCornerMask = remember {
        if (supportsGpuSquircleCornerMask()) GpuSquircleCornerMask() else null
    }
    val snapshotCompositeLayer = rememberGraphicsLayer()
    val snapshotClipPath = remember { Path() }
    val useGpuMask = expandCornerMask != null && !entry.hasSurfaceView
    val isLandscape = LocalScreenConfig.current.isLandscape
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = rememberHorizontalSafePadding()
    val cropDetailCard = entry.route is Route.Opus && !isLandscape
    val detailTopBarHeight = glassBarContentTop(pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight), 10.dp)
    val detailTopInsetPx = with(density) { detailTopBarHeight.toPx() }
    val detailLeftInsetPx = if (cropDetailCard) {
        with(density) { (12.dp + safePadding.calculateLeftPadding(layoutDirection)).toPx() }
    } else {
        0f
    }
    val detailRightInsetPx = if (cropDetailCard) {
        with(density) { (12.dp + safePadding.calculateRightPadding(layoutDirection)).toPx() }
    } else {
        0f
    }
    val landingBar = if (entry.minimizingToOrb) null else entry.landingBottomBar
    val parentSurfaceAlpha = LocalPlayerSurfaceAlpha.current
    val surfaceAlphaProvider: () -> Float = remember(entry, parentSurfaceAlpha) {
        {
            val routeAlpha = if (!platformUsesOffscreenExpandCompositing &&
                entry.minimizingToOrb &&
                (entry.exiting || entry.previewing)
            ) {
                (progress() / OrbFadeTailProgress).coerceIn(0f, 1f)
            } else {
                1f
            }
            (parentSurfaceAlpha() * routeAlpha).coerceIn(0f, 1f)
        }
    }
    fun frameProgress(p: Float): Float = if (exiting && entry.minimizingToOrb) p.coerceIn(0f, 1f) else p
    fun contentAlpha(p: Float): Float {
        val pClamped = p.coerceIn(0f, 1f)
        return when {
            entry.minimizingToOrb -> 1f
            exiting -> 1f - ((ExpandReturnFadeStart - pClamped) / 0.22f).coerceIn(0f, 1f)
            else -> ((fade() - 0.02f) / 0.24f).coerceIn(0f, 1f)
        }
    }

    DisposableEffect(origin, snapshotCompositeLayer) {
        onDispose {
            origin?.layer?.alpha = 1f
            snapshotCompositeLayer.setOffscreenCaching(false)
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind {
                if (entry.expand && origin != null && bounds != null && !exiting && progress() > 0.0005f) {
                    drawRect(Color.Black, alpha = 0.3f * progress())
                }
            },
    ) {
        val rootWidthPx = constraints.maxWidth.toFloat()
        val rootHeightPx = constraints.maxHeight.toFloat()
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!entry.expand || origin == null || bounds == null) {
                        translationX = 0f
                        translationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 1f
                        clip = false
                        compositingStrategy = CompositingStrategy.Auto
                        return@graphicsLayer
                    }
                    val stageSize = Size(
                        if (size.width > 0f) size.width else rootWidthPx,
                        if (size.height > 0f) size.height else rootHeightPx,
                    )
                    val geo = computeExpandLayerGeometry(
                        entry = entry,
                        origin = origin,
                        bounds = bounds,
                        size = stageSize,
                        screenCorner = screenCorner,
                        exiting = exiting,
                        p = frameProgress(progress()),
                        dragOffset = offset(),
                        cropDetailCard = cropDetailCard,
                        detailLeftInsetPx = detailLeftInsetPx,
                        detailRightInsetPx = detailRightInsetPx,
                        topInsetPx = if (cropDetailCard) detailTopInsetPx else statusBarTop,
                    )
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = geo.left
                    translationY = geo.top
                    scaleX = geo.scale
                    scaleY = geo.scale
                    alpha = if (entry.minimizingToOrb && exiting) {
                        (progress() / OrbFadeTailProgress).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    if (geo.p < 1f || geo.dragOffset != Offset.Zero) {
                        if (useGpuMask) {
                            shape = ExpandRectClipShape(geo.clipW, geo.clipH)
                            clip = true
                            compositingStrategy = if (geo.radius > 0.5f) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        } else {
                            shape = ExpandShape(geo.clipW, geo.clipH, geo.radius, geo.cornerWeight)
                            clip = true
                            compositingStrategy = CompositingStrategy.Auto
                        }
                    } else {
                        clip = false
                        compositingStrategy = CompositingStrategy.Auto
                    }
                }
                .drawWithContent {
                    if (!entry.expand || origin == null || bounds == null) {
                        drawContent()
                        return@drawWithContent
                    }
                    val p = frameProgress(progress())
                    if (!exiting && p <= 0.0005f) return@drawWithContent
                    drawContent()
                    val dragOffset = offset()
                    if (useGpuMask && expandCornerMask != null && (p < 1f || dragOffset != Offset.Zero)) {
                        val stageSize = Size(
                            if (size.width > 0f) size.width else rootWidthPx,
                            if (size.height > 0f) size.height else rootHeightPx,
                        )
                        val geo = computeExpandLayerGeometry(
                            entry = entry,
                            origin = origin,
                            bounds = bounds,
                            size = stageSize,
                            screenCorner = screenCorner,
                            exiting = exiting,
                            p = p,
                            dragOffset = dragOffset,
                            cropDetailCard = cropDetailCard,
                            detailLeftInsetPx = detailLeftInsetPx,
                            detailRightInsetPx = detailRightInsetPx,
                            topInsetPx = if (cropDetailCard) detailTopInsetPx else statusBarTop,
                        )
                        if (geo.radius > 0.5f) {
                            expandCornerMask.drawMask(
                                scope = this,
                                width = geo.clipW,
                                height = geo.clipH,
                                topLeft = geo.radius,
                                topRight = geo.radius,
                                bottomRight = geo.radius,
                                bottomLeft = geo.radius,
                                weight = geo.cornerWeight,
                                squircleEnabled = squircleEnabled,
                                aaPx = (1f / geo.scale).coerceAtLeast(0.5f),
                            )
                        }
                    }
                },
        ) {
            val snapshotAlpha = remember(surface) { SnapshotAlphaChannel(surface) }
            val useIosAlphaChannel = !platformUsesOffscreenExpandCompositing &&
                !entry.minimizingToOrb &&
                !isPlayback &&
                landingBar != null
            snapshotAlpha.alpha = {
                if (!entry.expand || origin == null || bounds == null || !useIosAlphaChannel) {
                    1f
                } else {
                    contentAlpha(frameProgress(progress()))
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!entry.expand || origin == null || bounds == null) {
                            alpha = 1f
                            translationX = 0f
                            translationY = 0f
                            compositingStrategy = CompositingStrategy.Auto
                            return@graphicsLayer
                        }
                        val p = frameProgress(progress())
                        val crop = computeDetailExpandCrop(
                            enabled = cropDetailCard && !entry.minimizingToOrb,
                            leftInsetPx = detailLeftInsetPx,
                            rightInsetPx = detailRightInsetPx,
                            topInsetPx = if (cropDetailCard) detailTopInsetPx else statusBarTop,
                            p = p,
                            exiting = exiting,
                        )
                        translationX = -crop.left
                        translationY = -crop.top
                        val fadeDetail = !isPlayback && !entry.minimizingToOrb &&
                            (landingBar != null || !hasUsableExpandSnapshot(origin, bounds))
                        if (fadeDetail) {
                            val ca = contentAlpha(p)
                            if (useIosAlphaChannel && snapshotAlpha.handlesAlpha) {
                                alpha = 1f
                                compositingStrategy = CompositingStrategy.Auto
                            } else {
                                alpha = ca
                                compositingStrategy = if (platformUsesOffscreenExpandCompositing && ca in 0.001f..0.999f) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                            }
                        } else {
                            alpha = 1f
                            compositingStrategy = if (platformUsesOffscreenExpandCompositing &&
                                exiting && entry.minimizingToOrb && !entry.hasSurfaceView
                            ) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        }
                    },
            ) {
                CompositionLocalProvider(
                    LocalPlayerSurfaceAlpha provides surfaceAlphaProvider,
                    LocalSnapshotAlphaChannel provides if (useIosAlphaChannel) snapshotAlpha else null,
                ) {
                    Box(
                        if (isPlayback) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    if (!useIosAlphaChannel || !snapshotAlpha.handlesAlpha) {
                                        drawRect(surface)
                                    }
                                }
                        },
                    ) { content() }
                }
            }
        }
        // 原卡片快照放在外层屏幕坐标系，避免比屏幕高的动态卡片被缩小后的详情层裁切或反向放大。
        if (entry.expand && origin != null && bounds != null && !entry.minimizingToOrb) {
            val drawSnapshot: DrawScope.() -> Unit = {
                val p = frameProgress(progress())
                val alpha = if (landingBar != null) 1f else 1f - contentAlpha(p)
                val frame = computeExpandFrame(
                    bounds = bounds,
                    stageWidth = size.width,
                    stageHeight = size.height,
                    dragOffset = offset(),
                    p = p,
                    exiting = exiting,
                    minimizingToOrb = false,
                )
                val cornerWeight = lerp(CardDefaults.Weight, SquircleDefaults.WeightNormal, frame.pClamped)
                drawScreenSpaceCardSnapshot(
                    origin = origin,
                    compositeLayer = snapshotCompositeLayer,
                    backdropSurface = surface,
                    bounds = bounds,
                    frame = frame,
                    alpha = alpha,
                    cornerRadius = origin.cornerRadius,
                    screenCorner = screenCorner,
                    cornerWeight = cornerWeight,
                    squircleEnabled = squircleEnabled,
                    clipPathBuffer = snapshotClipPath,
                    gpuCornerMask = snapshotCornerMask,
                )
            }
            if (landingBar == null) {
                Box(Modifier.fillMaxSize().drawBehind(drawSnapshot))
            } else {
                // C34: 只在底栏下画一份完整卡片，让上方详情按原曲线淡出，保留卡片回弹。
                DisposableEffect(landingBar, drawSnapshot) {
                    landingBar.returningCard = drawSnapshot
                    onDispose {
                        if (landingBar.returningCard === drawSnapshot) landingBar.returningCard = null
                    }
                }
            }
        }
    }
}

private fun hasUsableExpandSnapshot(origin: ExpandOrigin, bounds: Rect): Boolean {
    if (bounds.width <= 0f || bounds.height <= 0f) return false
    val srcW = origin.rasterBitmap?.width ?: origin.layer.size.width
    val srcH = origin.rasterBitmap?.height ?: origin.layer.size.height
    return srcW > 0 && srcH > 0
}

private fun DrawScope.drawScreenSpaceCardSnapshot(
    origin: ExpandOrigin,
    compositeLayer: GraphicsLayer,
    backdropSurface: Color?,
    bounds: Rect,
    frame: ExpandFrameRect,
    alpha: Float,
    cornerRadius: Dp,
    screenCorner: Dp,
    cornerWeight: Float,
    squircleEnabled: Boolean,
    clipPathBuffer: Path,
    gpuCornerMask: GpuSquircleCornerMask?,
) {
    val layer = origin.layer
    if (alpha <= 0.001f) {
        if (origin.rasterBitmap == null && !layer.isReleased && layer.alpha != 1f) layer.alpha = 1f
        compositeLayer.setOffscreenCaching(false)
        return
    }
    val rasterizeOrigin = platformUseRasterizedExitSnapshot || !platformUsesOffscreenExpandCompositing
    if (rasterizeOrigin && !layer.isReleased && layer.size.width > 0 && layer.size.height > 0 &&
        (origin.rasterBitmap == null || origin.rasterKey != origin.refreshKey)
    ) {
        origin.rasterBitmap = rasterizeLayerToImageBitmap(layer, scale = 1f)
        origin.rasterKey = origin.refreshKey
    }
    val rasterBitmap = origin.rasterBitmap
    val srcW = rasterBitmap?.width ?: layer.size.width
    val srcH = rasterBitmap?.height ?: layer.size.height
    if (srcW <= 0 || srcH <= 0 || bounds.width <= 0f || bounds.height <= 0f) {
        compositeLayer.setOffscreenCaching(false)
        return
    }
    val width = frame.width
    val height = frame.height
    if (width <= 0f || height <= 0f) {
        compositeLayer.setOffscreenCaching(false)
        return
    }
    val radius = lerp(cornerRadius.toPx(), screenCorner.toPx(), frame.pClamped).coerceAtLeast(0f)
    val scale = minOf(width / srcW, height / srcH)
    val drawnWidth = srcW * scale
    val drawnHeight = srcH * scale
    val offsetX = (width - drawnWidth) / 2f
    val offsetY = (height - drawnHeight) / 2f
    fun DrawScope.drawSnapshotContent(contentAlpha: Float) {
        withTransform({ translate(offsetX, offsetY) }) {
            if (rasterBitmap != null) {
                drawImage(
                    image = rasterBitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(
                        drawnWidth.roundToInt().coerceAtLeast(1),
                        drawnHeight.roundToInt().coerceAtLeast(1),
                    ),
                    alpha = contentAlpha,
                )
            } else if (!layer.isReleased) {
                layer.alpha = contentAlpha
                withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
                    drawLayer(layer)
                }
            }
        }
    }
    val compositeW = ceil(width).toInt().coerceAtLeast(1)
    val compositeH = ceil(height).toInt().coerceAtLeast(1)
    val hasCorner = radius > 0.5f
    if (gpuCornerMask != null && !compositeLayer.isReleased && compositeW <= 4096 && compositeH <= 4096) {
        compositeLayer.setOffscreenCaching(true)
        compositeLayer.alpha = alpha
        compositeLayer.record(size = IntSize(compositeW, compositeH)) {
            if (backdropSurface != null) {
                drawRect(
                    color = backdropSurface,
                    size = Size(compositeW.toFloat(), compositeH.toFloat()),
                )
            }
            drawSnapshotContent(contentAlpha = 1f)
            if (hasCorner) {
                gpuCornerMask.drawMask(
                    scope = this,
                    width = width,
                    height = height,
                    topLeft = radius,
                    topRight = radius,
                    bottomRight = radius,
                    bottomLeft = radius,
                    weight = cornerWeight,
                    squircleEnabled = squircleEnabled,
                    aaPx = 1f,
                )
            }
        }
        withTransform({ translate(frame.left, frame.top) }) {
            drawLayer(compositeLayer)
        }
        return
    }
    clipPathBuffer.rewind()
    if (hasCorner) {
        clipPathBuffer.addSquircleRect(
            width = width,
            height = height,
            cornerRadius = radius,
            squircleEnabled = squircleEnabled,
            capsuleCircleBlend = true,
            weight = cornerWeight,
        )
    } else {
        clipPathBuffer.addRect(Rect(0f, 0f, width, height))
    }
    withTransform({ translate(frame.left, frame.top) }) {
        clipPath(clipPathBuffer) {
            if (backdropSurface != null && alpha < 0.999f && !compositeLayer.isReleased) {
                val compositeSize = IntSize(compositeW, compositeH)
                compositeLayer.setOffscreenCaching(true)
                compositeLayer.alpha = alpha
                compositeLayer.record(size = compositeSize) {
                    drawRect(
                        color = backdropSurface,
                        size = Size(compositeSize.width.toFloat(), compositeSize.height.toFloat()),
                    )
                    drawSnapshotContent(contentAlpha = 1f)
                }
                drawLayer(compositeLayer)
            } else {
                compositeLayer.setOffscreenCaching(false)
                if (backdropSurface != null) {
                    drawRect(
                        color = backdropSurface,
                        size = Size(ceil(width), ceil(height)),
                    )
                }
                drawSnapshotContent(contentAlpha = alpha)
            }
        }
    }
}

@Stable
internal class LayerPipelineWarmup {
    var active by mutableStateOf(false)
        internal set
}

@Composable
internal fun rememberLayerPipelineWarmup(nav: NavState): LayerPipelineWarmup {
    val warmup = remember { LayerPipelineWarmup() }
    LaunchedEffect(warmup) {
        delay(450L)
        if (nav.stack.size != 1) return@LaunchedEffect
        warmupExitSnapshotter()
        warmup.active = true
        repeat(2) {
            withFrameNanos { }
            if (nav.stack.size != 1) {
                warmup.active = false
                return@LaunchedEffect
            }
        }
        warmup.active = false
    }
    return warmup
}

internal suspend fun NavEntry.returnFlingOffset(initialVelocity: Offset = Offset.Zero) {
    offset.animateTo(
        targetValue = Offset.Zero,
        animationSpec = PredictiveBackMotionDefaults.flingReturnSpringSpec(),
        initialVelocity = initialVelocity,
    )
}

internal fun finishPredictivePop(
    nav: NavState,
    entry: NavEntry,
    lastProgress: Float,
    moved: Boolean,
    offsetVelocity: Offset = Offset.Zero,
) {
    val flinging = entry.offset.value != Offset.Zero || offsetVelocity != Offset.Zero
    if (entry.expand) {
        nav.pop(
            initialProgressVelocity = if (!entry.minimizingToOrb) {
                if (lastProgress <= 0.02f) -0.55f else -0.35f
            } else {
                0f
            },
            initialOffsetVelocity = offsetVelocity,
        )
    } else if (lastProgress <= 0.02f && moved && !flinging) {
        nav.completePredictivePop(entry)
    } else {
        nav.pop(initialOffsetVelocity = offsetVelocity)
    }
}

internal fun GraphicsLayer.setOffscreenCaching(enabled: Boolean) {
    if (isReleased) return
    val target = if (enabled) LayerCompositingStrategy.Offscreen else LayerCompositingStrategy.Auto
    if (compositingStrategy != target) {
        compositingStrategy = target
    }
}

internal fun openUserByName(
    rawName: String,
    nav: NavState,
    container: AppContainer,
    scope: CoroutineScope,
) {
    val name = rawName.trim().removePrefix("@").ifEmpty { return }
    scope.launch {
        val exactMid = container.search.searchUsers(name, page = 1).getOrNull()?.items
            ?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.mid
        if (exactMid != null && exactMid > 0L) nav.push(Route.Space(exactMid)) else nav.push(Route.Search(name))
    }
}
