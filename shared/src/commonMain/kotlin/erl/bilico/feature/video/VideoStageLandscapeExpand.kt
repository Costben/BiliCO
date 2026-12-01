package erl.bilico.feature.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

internal const val COLOROS_VIDEO_ROTATE_DURATION_MS = 450

internal val ColorOSMoveEase = CubicBezierEasing(0.3f, 0.0f, 0.1f, 1.0f)

internal const val ORIENTATION_SETTLE_TIMEOUT_MS = 1500L

/** 横屏分栏与全屏之间左右扩展 / 收回的动画时长。 */
private const val LANDSCAPE_FULLSCREEN_TRANSITION_MS = 320

internal fun isPortraitVideoStage(videoAspect: Float, inLandscapeFullscreen: Boolean): Boolean =
    (videoAspect > 0f && videoAspect < 1f) || (videoAspect <= 0f && !inLandscapeFullscreen)

/**
 * 横屏分栏 ↔ 全屏的横向扩展进度：0 表示停在左侧分栏宽度，1 表示铺满全屏。
 * 只在同一横屏窗口内切换全屏时补间；转屏、切换竖屏舞台或开关横屏设置都直接吸附到目标值。
 */
@Composable
internal fun rememberLandscapeExpand(
    fullscreen: Boolean,
    windowLandscape: Boolean,
    portraitStage: Boolean,
    allowLandscape: Boolean,
): Animatable<Float, AnimationVector1D> {
    val expand = remember {
        Animatable(if (allowLandscape && windowLandscape && !portraitStage && fullscreen) 1f else 0f)
    }
    var prevFullscreen by remember { mutableStateOf(fullscreen) }
    var prevLandscape by remember { mutableStateOf(windowLandscape) }
    LaunchedEffect(fullscreen, windowLandscape, portraitStage, allowLandscape) {
        val target = if (fullscreen) 1f else 0f
        val animate = allowLandscape && windowLandscape && !portraitStage &&
            fullscreen != prevFullscreen &&
            windowLandscape == prevLandscape
        prevFullscreen = fullscreen
        prevLandscape = windowLandscape
        if (animate) {
            expand.animateTo(
                target,
                tween(LANDSCAPE_FULLSCREEN_TRANSITION_MS, easing = ColorOSMoveEase),
            )
        } else {
            expand.snapTo(target)
        }
    }
    return expand
}

/** 播放器底下的渐黑遮罩：竖屏折叠与全屏过渡时渐入。 */
@Composable
internal fun StageScrimLayer(
    splitLandscape: Boolean,
    windowLandscape: Boolean,
    progress: () -> Float,
    portraitResizable: Boolean,
    collapseAlpha: () -> Float,
    slotHeightPx: Float,
    statusBarPx: Float,
) {
    Box(
        modifier = Modifier.drawBehind {
            if (splitLandscape) return@drawBehind
            val p = if (windowLandscape) 1f else progress()
            if (p < 0.9995f) {
                val slotAlpha = if (portraitResizable) (1f - collapseAlpha()).coerceIn(0f, 1f) else 1f
                if (slotAlpha > 0.001f) {
                    drawRect(
                        color = Color.Black.copy(alpha = slotAlpha),
                        topLeft = Offset(0f, statusBarPx),
                        size = Size(size.width, slotHeightPx),
                    )
                }
            }
            if (p > 0.0005f) drawRect(Color.Black.copy(alpha = p.coerceIn(0f, 1f)))
        },
    )
}

/** 竖屏附加层与折叠顶栏（横屏分栏时不参与绘制）。 */
@Composable
internal fun StagePortraitOverlayLayer(
    splitLandscape: Boolean,
    windowLandscape: Boolean,
    inStage: Boolean,
    portraitResizable: Boolean,
    barFading: Boolean,
    slotHeight: MutableFloatState,
    returnHome: () -> Unit,
    collapseAlpha: () -> Float,
    portraitOverlay: @Composable BoxScope.() -> Unit,
    portraitCollapsedBar: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier.drawWithContent {
            if ((splitLandscape || !windowLandscape) && !inStage) drawContent()
        },
        content = {
            if ((splitLandscape || !windowLandscape) && !inStage) {
                CompositionLocalProvider(
                    LocalPortraitSlotHeight provides slotHeight,
                    LocalStageReturnHome provides returnHome,
                ) {
                    portraitOverlay()
                    if (!windowLandscape && portraitResizable) {
                        CollapsedBarSlot(barFading) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    alpha = collapseAlpha()
                                },
                            ) { portraitCollapsedBar() }
                        }
                    }
                }
            }
        },
    )
}
