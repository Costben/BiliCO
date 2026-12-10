package erl.bilico.feature.comment

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.theme.COUITheme

internal data class CommentSkeletonSpec(
    val nameFraction: Float,
    val lines: List<Float>,
    val showReplyPreview: Boolean = false,
)

internal val CommentTabSkeletonSpecs = listOf(
    CommentSkeletonSpec(nameFraction = 0.28f, lines = listOf(0.92f, 0.64f), showReplyPreview = true),
    CommentSkeletonSpec(nameFraction = 0.34f, lines = listOf(0.86f, 0.48f)),
    CommentSkeletonSpec(nameFraction = 0.24f, lines = listOf(0.74f)),
    CommentSkeletonSpec(nameFraction = 0.38f, lines = listOf(0.94f, 0.88f, 0.42f)),
    CommentSkeletonSpec(nameFraction = 0.30f, lines = listOf(0.80f, 0.54f)),
)

@Composable
internal fun CommentSkeletonList(
    topInset: Dp,
    topGap: Dp,
    bottomInset: Dp,
    includeHeader: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val barShape = CircleShape
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(
                start = 12.dp,
                top = topGap + topInset,
                end = 12.dp,
                bottom = bottomInset,
            ),
    ) {
        if (includeHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(68.dp)
                        .height(15.dp)
                        .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .width(96.dp)
                        .height(26.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
        CommentTabSkeletonSpecs.forEach { spec ->
            CommentSkeletonCard(
                spec = spec,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
            )
        }
    }
}

@Composable
internal fun CommentSkeletonCard(
    spec: CommentSkeletonSpec,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        CommentSkeletonBody(
            spec = spec,
            shimmerProgress = shimmerProgress,
            shimmerColors = shimmerColors,
        )
    }
}

@Composable
internal fun CommentSkeletonBody(
    spec: CommentSkeletonSpec,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
    modifier: Modifier = Modifier,
) {
    val nestedTone = COUITheme.colorScheme.surfaceContainer
    val barShape = CircleShape
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(spec.nameFraction)
                        .height(13.dp)
                        .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                )
                Box(
                    Modifier
                        .width(36.dp)
                        .height(11.dp)
                        .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                )
            }
            spec.lines.forEach { lineFraction ->
                Box(
                    Modifier
                        .fillMaxWidth(lineFraction)
                        .height(12.dp)
                        .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                )
            }
            if (spec.showReplyPreview) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(nestedTone)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.76f)
                            .height(10.dp)
                            .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.52f)
                            .height(10.dp)
                            .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(54.dp)
                        .height(10.dp)
                        .shimmerPlaceholder(barShape, shimmerProgress, shimmerColors),
                )
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(
                        Modifier
                            .size(13.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                    Box(
                        Modifier
                            .size(13.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
            }
        }
    }
}

private const val COMMENT_REVEAL_DURATION_MS = 240

internal class InlineCommentRevealState(
    val revealAlpha: Animatable<Float, AnimationVector1D>,
    val showSkeleton: Boolean,
    val crossfading: Boolean,
    val shimmerProgress: State<Float>?,
    val shimmerColors: Pair<Color, Color>?,
)

@Composable
internal fun rememberInlineCommentRevealState(
    showSkeleton: Boolean,
    resetKey: Any?,
): InlineCommentRevealState {
    val revealAlpha = remember(resetKey) { Animatable(if (showSkeleton) 0f else 1f) }
    val crossfading by remember(revealAlpha) {
        derivedStateOf { revealAlpha.value < 0.999f }
    }
    LaunchedEffect(resetKey, showSkeleton) {
        if (showSkeleton) {
            if (revealAlpha.value != 0f) revealAlpha.snapTo(0f)
        } else if (revealAlpha.value < 1f) {
            revealAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = COMMENT_REVEAL_DURATION_MS, easing = LinearOutSlowInEasing),
            )
        }
    }
    val keepShimmer = showSkeleton || crossfading
    val shimmerProgress = if (keepShimmer) rememberSkeletonShimmerProgress() else null
    val shimmerColors = if (keepShimmer) rememberSkeletonShimmerColors() else null
    return InlineCommentRevealState(
        revealAlpha = revealAlpha,
        showSkeleton = showSkeleton,
        crossfading = crossfading,
        shimmerProgress = shimmerProgress,
        shimmerColors = shimmerColors,
    )
}

/** 评论卡片内原位交叉溶解：保持外层卡片底色稳定不闪，内容区同步完成骨架 1→0 与评论 0→1 过渡。 */
@Composable
internal fun CommentRevealCrossfadeContainer(
    crossfading: Boolean,
    revealAlpha: () -> Float,
    skeletonSpec: CommentSkeletonSpec?,
    shimmerProgress: State<Float>?,
    shimmerColors: Pair<Color, Color>?,
    content: @Composable () -> Unit,
) {
    if (!crossfading) {
        content()
        return
    }
    Box(Modifier.fillMaxWidth()) {
        val alphaVal = revealAlpha().coerceIn(0f, 1f)
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = alphaVal },
        ) {
            content()
        }
        if (skeletonSpec != null && shimmerProgress != null && shimmerColors != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clipToBounds()
                    .graphicsLayer { alpha = (1f - alphaVal).coerceIn(0f, 1f) },
                contentAlignment = Alignment.TopStart,
            ) {
                CommentSkeletonBody(
                    spec = skeletonSpec,
                    shimmerProgress = shimmerProgress,
                    shimmerColors = shimmerColors,
                    modifier = Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true),
                )
            }
        }
    }
}

/** 真实评论为空或少于骨架占位数量时，将尾部多余的骨架卡片原地平滑淡出（1→0）。 */
@Composable
internal fun CommentSkeletonFadeOutStack(
    specs: List<CommentSkeletonSpec>,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    if (specs.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = alphaProvider().coerceIn(0f, 1f) },
    ) {
        specs.forEach { spec ->
            CommentSkeletonCard(
                spec = spec,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
            )
        }
    }
}
