package erl.bilico.feature.space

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import erl.bilico.feature.dynamic.DynamicCardSkeleton
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleShape

private val SPACE_ROW_COVER_WIDTH = 132.dp
private val SPACE_ROW_COVER_HEIGHT = SPACE_ROW_COVER_WIDTH * 9f / 16f

@Composable
internal fun SpaceProfileCardSkeleton(
    showFollow: Boolean,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Spacer(Modifier.width(14.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                Modifier
                                    .width(36.dp)
                                    .height(15.dp)
                                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                            )
                            Box(
                                Modifier
                                    .width(24.dp)
                                    .height(11.dp)
                                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(118.dp)
                        .height(18.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Spacer(Modifier.weight(1f))
                if (showFollow) {
                    Box(
                        Modifier
                            .width(72.dp)
                            .height(30.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .width(148.dp)
                    .height(13.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.90f)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.62f)
                    .height(12.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
        }
    }
}

@Composable
internal fun SpaceVideoListSkeleton(
    contentTop: Dp,
    headerSpacerOffsetPx: () -> Int = { 0 },
    horizontalPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val dir = LocalLayoutDirection.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentTop)
            .clipToBounds(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset { IntOffset(0, headerSpacerOffsetPx()) }
                .padding(
                    start = horizontalPadding.calculateLeftPadding(dir),
                    end = horizontalPadding.calculateRightPadding(dir),
                    bottom = 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(9) { index ->
                SpaceVideoSkeletonCard(
                    shortSecondLine = index % 2 == 1,
                    shimmerProgress = shimmerProgress,
                    shimmerColors = shimmerColors,
                )
            }
        }
    }
}

@Composable
private fun SpaceVideoSkeletonCard(
    shortSecondLine: Boolean,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    val inset = 8.dp
    val coverCorner = (CardDefaults.CornerRadius - inset).coerceAtLeast(0.dp)
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(inset),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .width(SPACE_ROW_COVER_WIDTH)
                    .aspectRatio(16f / 9f)
                    .shimmerPlaceholder(
                        SquircleShape(coverCorner, weight = CardDefaults.Weight),
                        shimmerProgress,
                        shimmerColors,
                    ),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp)
                    .heightIn(min = SPACE_ROW_COVER_HEIGHT),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.94f)
                            .height(14.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(if (shortSecondLine) 0.56f else 0.78f)
                            .height(14.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        Modifier
                            .width(104.dp)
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
    }
}

@Composable
internal fun SpaceVideoGridSkeleton(
    contentTop: Dp,
    columns: Int,
    gridSpacing: Dp,
    headerSpacerOffsetPx: () -> Int = { 0 },
    horizontalPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val dir = LocalLayoutDirection.current
    val colCount = columns.coerceAtLeast(1)
    val insideMargin = when {
        colCount >= 4 -> PaddingValues(9.dp)
        colCount == 3 -> PaddingValues(10.dp)
        else -> PaddingValues(horizontal = 13.dp, vertical = 12.dp)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentTop)
            .clipToBounds(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset { IntOffset(0, headerSpacerOffsetPx()) }
                .padding(
                    start = horizontalPadding.calculateLeftPadding(dir),
                    end = horizontalPadding.calculateRightPadding(dir),
                    bottom = 24.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            repeat(colCount) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(gridSpacing),
                ) {
                    repeat(if (colCount == 1) 3 else 4) { row ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = insideMargin,
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .shimmerPlaceholder(
                                            SquircleShape(10.dp),
                                            shimmerProgress,
                                            shimmerColors,
                                        ),
                                )
                                Spacer(Modifier.height(if (colCount >= 4) 6.dp else 8.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.92f)
                                        .height(14.dp)
                                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                                )
                                Spacer(Modifier.height(5.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth(if (row % 2 == 0) 0.58f else 0.72f)
                                        .height(14.dp)
                                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                                )
                                Spacer(Modifier.height(7.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        Modifier
                                            .width(44.dp)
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
                }
            }
        }
    }
}

@Composable
internal fun SpaceDynamicsSkeleton(
    contentTop: Dp,
    headerSpacerOffsetPx: () -> Int = { 0 },
    columns: Int = 1,
    gridSpacing: Dp = 10.dp,
    horizontalPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val dir = LocalLayoutDirection.current
    val colCount = columns.coerceAtLeast(1)
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentTop)
            .clipToBounds(),
    ) {
        if (colCount <= 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .offset { IntOffset(0, headerSpacerOffsetPx()) }
                    .padding(
                        start = horizontalPadding.calculateLeftPadding(dir),
                        end = horizontalPadding.calculateRightPadding(dir),
                        bottom = 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(4) { index ->
                    DynamicCardSkeleton(
                        withMedia = index % 2 == 0,
                        shortText = index % 2 == 1,
                        shimmerProgress = shimmerProgress,
                        shimmerColors = shimmerColors,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .offset { IntOffset(0, headerSpacerOffsetPx()) }
                    .padding(
                        start = horizontalPadding.calculateLeftPadding(dir),
                        end = horizontalPadding.calculateRightPadding(dir),
                        bottom = 24.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
            ) {
                repeat(colCount) { col ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        repeat(4) { row ->
                            DynamicCardSkeleton(
                                withMedia = (col + row) % 2 == 0,
                                shortText = (col + row) % 2 == 1,
                                shimmerProgress = shimmerProgress,
                                shimmerColors = shimmerColors,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SpaceOpusSkeleton(
    contentTop: Dp,
    columns: Int,
    gridSpacing: Dp,
    headerSpacerOffsetPx: () -> Int = { 0 },
    horizontalPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    val dir = LocalLayoutDirection.current
    val colCount = columns.coerceAtLeast(1)
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentTop)
            .clipToBounds(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset { IntOffset(0, headerSpacerOffsetPx()) }
                .padding(
                    start = horizontalPadding.calculateLeftPadding(dir),
                    end = horizontalPadding.calculateRightPadding(dir),
                    bottom = 24.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            repeat(colCount) { col ->
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(4) { row ->
                        val ratio = if ((col + row) % 2 == 0) 4f / 3f else 0.86f
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(0.dp),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(ratio)
                                        .shimmerPlaceholder(
                                            RectangleShape,
                                            shimmerProgress,
                                            shimmerColors,
                                        ),
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(0.92f)
                                            .height(13.dp)
                                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                                    )
                                    Box(
                                        Modifier
                                            .fillMaxWidth(0.58f)
                                            .height(13.dp)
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
}
