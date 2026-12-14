package erl.bilico.feature.video

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme

private val RELATED_COVER_WIDTH = 152.dp

@Composable
private fun rememberSkeletonExpandProgress(): Float {
    val expand = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        expand.animateTo(1f, tween(durationMillis = 240, easing = ColorOSMoveEase))
    }
    return expand.value
}

@Composable
internal fun VideoInfoSkeleton(
    topInset: Dp,
    bottomInset: Dp,
    showCardFrame: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val expandProgress = rememberSkeletonExpandProgress()
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0f)
                val s = lerp(0.97f, 1f, expandProgress)
                scaleX = s
                scaleY = s
                alpha = lerp(0.65f, 1f, expandProgress)
            }
            .padding(
                start = 16.dp,
                top = topInset,
                end = 16.dp,
                bottom = 12.dp + bottomInset,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VideoUpRowSkeleton(
            avatarSize = 44.dp,
            shimmerProgress = shimmerProgress,
            shimmerColors = shimmerColors,
        )
        VideoIntroSkeleton(
            compact = false,
            shimmerProgress = shimmerProgress,
            shimmerColors = shimmerColors,
        )
        VideoActionsRowSkeleton(
            actionCount = 6,
            shimmerProgress = shimmerProgress,
            shimmerColors = shimmerColors,
        )
        HorizontalDivider(color = COUITheme.colorScheme.dividerLine)
        Box(
            Modifier
                .width(96.dp)
                .height(15.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        repeat(4) { index ->
            RelatedVideoSkeletonRow(
                shortSecondLine = index % 2 == 1,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
                showCardFrame = showCardFrame,
            )
        }
    }
}

@Composable
internal fun VideoSplitSummarySkeleton(
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val expandProgress = rememberSkeletonExpandProgress()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
    ) {
        val compactHeight = maxHeight < 180.dp
        val topPad by animateDpAsState(if (compactHeight) 10.dp else 16.dp, tween(220, easing = ColorOSMoveEase))
        val bottomPad by animateDpAsState((if (compactHeight) 10.dp else 16.dp) + bottomInset, tween(220, easing = ColorOSMoveEase))
        val rowSpacing by animateDpAsState(if (compactHeight) 6.dp else 10.dp, tween(220, easing = ColorOSMoveEase))
        val actionsPadV by animateDpAsState(if (compactHeight) 6.dp else 8.dp, tween(220, easing = ColorOSMoveEase))
        val minContentHeight = (maxHeight - topPad - bottomPad).coerceAtLeast(0.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    val s = lerp(0.97f, 1f, expandProgress)
                    scaleX = s
                    scaleY = s
                    alpha = lerp(0.65f, 1f, expandProgress)
                }
                .padding(start = 16.dp, top = topPad, end = 16.dp, bottom = bottomPad),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minContentHeight)
                    .animateContentSize(tween(240, easing = ColorOSMoveEase)),
                verticalArrangement = Arrangement.spacedBy(rowSpacing),
            ) {
                VideoUpRowSkeleton(
                    avatarSize = 40.dp,
                    shimmerProgress = shimmerProgress,
                    shimmerColors = shimmerColors,
                )
                VideoIntroSkeleton(
                    compact = compactHeight,
                    shimmerProgress = shimmerProgress,
                    shimmerColors = shimmerColors,
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SquircleShape(16.dp))
                        .background(COUITheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 6.dp, vertical = actionsPadV),
                ) {
                    VideoActionsRowSkeleton(
                        actionCount = 6,
                        shimmerProgress = shimmerProgress,
                        shimmerColors = shimmerColors,
                    )
                }
            }
        }
    }
}

@Composable
internal fun VideoRecommendSkeleton(
    topInset: Dp,
    bottomInset: Dp,
    showCardFrame: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val expandProgress = rememberSkeletonExpandProgress()
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0f)
                val s = lerp(0.97f, 1f, expandProgress)
                scaleX = s
                scaleY = s
                alpha = lerp(0.65f, 1f, expandProgress)
            }
            .padding(
                start = 16.dp,
                top = topInset,
                end = 16.dp,
                bottom = 12.dp + bottomInset,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(SquircleShape(12.dp))
                .background(COUITheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .width(128.dp)
                    .height(14.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
        }
        HorizontalDivider(color = COUITheme.colorScheme.dividerLine)
        Box(
            Modifier
                .width(96.dp)
                .height(15.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        repeat(5) { index ->
            RelatedVideoSkeletonRow(
                shortSecondLine = index % 2 == 1,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
                showCardFrame = showCardFrame,
            )
        }
    }
}

@Composable
internal fun RelatedVideoSkeletonRow(
    shortSecondLine: Boolean,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
    modifier: Modifier = Modifier,
    showCardFrame: Boolean = true,
) {
    val coverWidth = if (showCardFrame) 144.dp else RELATED_COVER_WIDTH
    if (showCardFrame) {
        val coverShape = SquircleShape(
            (CardDefaults.CornerRadius - 8.dp).coerceAtLeast(0.dp),
            weight = CardDefaults.Weight,
        )
        Card(
            modifier = modifier.fillMaxWidth(),
            insideMargin = PaddingValues(8.dp),
        ) {
            RelatedVideoSkeletonBody(
                shortSecondLine = shortSecondLine,
                coverWidth = coverWidth,
                coverShape = coverShape,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            RelatedVideoSkeletonBody(
                shortSecondLine = shortSecondLine,
                coverWidth = coverWidth,
                coverShape = SquircleShape(8.dp),
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
            )
        }
    }
}

@Composable
private fun RelatedVideoSkeletonBody(
    shortSecondLine: Boolean,
    coverWidth: Dp,
    coverShape: androidx.compose.ui.graphics.Shape,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .width(coverWidth)
                .aspectRatio(16f / 9f)
                .shimmerPlaceholder(coverShape, shimmerProgress, shimmerColors),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.95f)
                    .height(14.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .fillMaxWidth(if (shortSecondLine) 0.56f else 0.78f)
                    .height(14.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .width(84.dp)
                    .height(11.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .width(42.dp)
                        .height(11.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Box(
                    Modifier
                        .width(38.dp)
                        .height(11.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
    }
}

@Composable
private fun VideoUpRowSkeleton(
    avatarSize: Dp,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(avatarSize)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .width(108.dp)
                    .height(14.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .width(136.dp)
                    .height(11.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .width(68.dp)
                .height(30.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
    }
}

@Composable
private fun VideoIntroSkeleton(
    compact: Boolean,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.92f)
                .height(17.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        Box(
            Modifier
                .fillMaxWidth(0.64f)
                .height(17.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .width(48.dp)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .width(44.dp)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .width(96.dp)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
        }
        if (!compact) {
            Box(
                Modifier
                    .width(92.dp)
                    .height(11.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .fillMaxWidth(0.94f)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .fillMaxWidth(0.68f)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
        }
    }
}

@Composable
private fun VideoActionsRowSkeleton(
    actionCount: Int,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(actionCount) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Box(
                    Modifier
                        .width(26.dp)
                        .height(10.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
    }
}
