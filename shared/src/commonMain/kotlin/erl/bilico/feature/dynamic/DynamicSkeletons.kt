package erl.bilico.feature.dynamic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.squircle.SquircleShape

@Composable
internal fun DynamicCardSkeleton(
    withMedia: Boolean,
    shortText: Boolean,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        Modifier
                            .width(96.dp)
                            .height(13.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                    Box(
                        Modifier
                            .width(68.dp)
                            .height(10.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth(0.92f)
                    .height(13.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .fillMaxWidth(if (shortText) 0.54f else 0.72f)
                    .height(13.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            if (withMedia) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .shimmerPlaceholder(SquircleShape(10.dp), shimmerProgress, shimmerColors),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                repeat(3) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .height(11.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DynamicFeedSkeleton(
    columns: Int,
    startPad: Dp,
    topPad: Dp,
    endPad: Dp,
    bottomPad: Dp,
    gridSpacing: Dp,
    videoOnly: Boolean,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val colCount = columns.coerceAtLeast(1)
    Row(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(start = startPad, top = topPad, end = endPad, bottom = bottomPad),
        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
    ) {
        repeat(colCount) { col ->
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(4) { row ->
                    val withMedia = videoOnly || (col + row) % 2 == 0
                    DynamicCardSkeleton(
                        withMedia = withMedia,
                        shortText = (col + row) % 2 == 1,
                        shimmerProgress = shimmerProgress,
                        shimmerColors = shimmerColors,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DynamicLiveGridSkeleton(
    columns: Int,
    startPad: Dp,
    topPad: Dp,
    endPad: Dp,
    bottomPad: Dp,
    spacing: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val colCount = columns.coerceAtLeast(1)
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(start = startPad, top = topPad, end = endPad, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        repeat(4) { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                repeat(colCount) { col ->
                    val shortTitle = (row + col) % 2 == 1
                    Card(
                        modifier = Modifier.weight(1f),
                        insideMargin = PaddingValues(6.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 10f)
                                    .shimmerPlaceholder(SquircleShape(10.dp), shimmerProgress, shimmerColors),
                            )
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.94f)
                                        .height(13.dp)
                                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                                )
                                Box(
                                    Modifier
                                        .fillMaxWidth(if (shortTitle) 0.56f else 0.78f)
                                        .height(13.dp)
                                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                                )
                                Spacer(Modifier.height(1.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.62f)
                                        .height(11.dp)
                                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
