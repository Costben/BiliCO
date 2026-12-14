package erl.bilico.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalRouteTransition
import io.github.suqi8.coui.kmp.theme.COUITheme

private const val SKELETON_SHIMMER_DURATION_MS = 1250
private const val SKELETON_REVEAL_DURATION_MS = 220

@Composable
internal fun rememberSkeletonShimmerProgress(): State<Float> {
    val routeTransition = LocalRouteTransition.current
    val routeSettled by remember(routeTransition) {
        derivedStateOf {
            routeTransition == null || (!routeTransition.exiting() && routeTransition.progress() >= 0.999f)
        }
    }
    val active = LocalRouteIsTop.current && LocalPageVisible.current && routeSettled
    if (!active) {
        return remember { mutableFloatStateOf(0f) }
    }
    val transition = rememberInfiniteTransition(label = "bilico_skeleton_shimmer")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SKELETON_SHIMMER_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bilico_skeleton_shimmer_progress",
    )
}

@Composable
internal fun rememberSkeletonShimmerColors(): Pair<Color, Color> {
    val scheme = COUITheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    return remember(scheme.onSurface, dark) {
        val base = scheme.onSurface.copy(alpha = if (dark) 0.08f else 0.065f)
        val highlight = scheme.onSurface.copy(alpha = if (dark) 0.165f else 0.025f)
        base to highlight
    }
}

internal fun Modifier.shimmerPlaceholder(
    shape: Shape,
    progress: State<Float>,
    colors: Pair<Color, Color>,
): Modifier = clip(shape).drawBehind {
    val bandWidth = 140.dp.toPx()
    val travel = 480.dp.toPx()
    val startX = -bandWidth + progress.value * travel
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(colors.first, colors.second, colors.first),
            start = Offset(startX, 0f),
            end = Offset(startX + bandWidth, 54.dp.toPx()),
        ),
    )
}

/**
 * 骨架占位与真实内容之间的原位交叉溶解容器：
 * 真实内容首帧就绪后不直接硬切，而是按 0→1 淡入同时把骨架 1→0 淡出，避免加载完成时闪烁或空白。
 */
@Composable
internal fun SkeletonRevealContainer(
    showSkeleton: Boolean,
    resetKey: Any?,
    modifier: Modifier = Modifier,
    fillMaxSize: Boolean = true,
    expandOnReveal: Boolean = false,
    skeleton: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val revealAlpha = remember(resetKey) { Animatable(if (showSkeleton) 0f else 1f) }
    LaunchedEffect(resetKey, showSkeleton) {
        if (showSkeleton) {
            if (revealAlpha.value != 0f) revealAlpha.snapTo(0f)
        } else if (revealAlpha.value < 1f) {
            revealAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (expandOnReveal) 260 else SKELETON_REVEAL_DURATION_MS,
                    easing = if (expandOnReveal) FastOutSlowInEasing else LinearOutSlowInEasing,
                ),
            )
        }
    }

    val crossfading = !showSkeleton && revealAlpha.value < 0.999f
    val alphaValue = revealAlpha.value.coerceIn(0f, 1f)
    Box(
        modifier = if (expandOnReveal && !fillMaxSize) {
            modifier.animateContentSize(tween(durationMillis = 260, easing = FastOutSlowInEasing))
        } else {
            modifier
        },
    ) {
        if (!showSkeleton) {
            val baseModifier = if (fillMaxSize) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
            val contentModifier = if (crossfading) {
                val expandScale = if (expandOnReveal) lerp(0.975f, 1f, alphaValue) else 1f
                baseModifier.graphicsLayer {
                    alpha = alphaValue
                    if (expandOnReveal) {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = expandScale
                        scaleY = expandScale
                        translationY = (1f - alphaValue) * 10.dp.toPx()
                    }
                }
            } else {
                baseModifier
            }
            Box(contentModifier) {
                content()
            }
        }
        // 保持同一槽位挂载 skeleton，避免显隐交接时重建并重播展开动画。
        if (showSkeleton || crossfading) {
            val skeletonModifier = if (crossfading) {
                (if (fillMaxSize) Modifier.fillMaxSize() else Modifier.matchParentSize())
                    .clipToBounds()
                    .graphicsLayer {
                        alpha = 1f - alphaValue
                        if (expandOnReveal) {
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            val outScale = lerp(1f, 0.985f, alphaValue)
                            scaleX = outScale
                            scaleY = outScale
                        }
                    }
            } else {
                Modifier
            }
            Box(skeletonModifier) {
                skeleton()
            }
        }
    }
}
