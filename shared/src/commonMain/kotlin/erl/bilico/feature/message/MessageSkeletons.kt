package erl.bilico.feature.message

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import io.github.suqi8.coui.kmp.basic.Card

@Composable
internal fun MessageListSkeleton(
    contentTop: Dp,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(
                start = 12.dp,
                top = contentTop,
                end = 12.dp,
                bottom = 24.dp + navBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(7) { index ->
            MessageRowSkeletonCard(
                index = index,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
            )
        }
    }
}

@Composable
internal fun SessionListSkeleton(
    contentTop: Dp,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(
                start = 12.dp,
                top = contentTop,
                end = 12.dp,
                bottom = 24.dp + navBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(9) { index ->
            SessionRowSkeletonCard(
                index = index,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
            )
        }
    }
}

@Composable
private fun MessageRowSkeletonCard(
    index: Int,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    val nameWidth = when (index % 3) {
        0 -> 96.dp
        1 -> 78.dp
        else -> 114.dp
    }
    val secondLineWidth = when (index % 3) {
        0 -> 0.72f
        1 -> 0.56f
        else -> 0.84f
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp),
    ) {
        Row {
            Box(
                Modifier
                    .size(40.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(nameWidth)
                            .height(14.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                    Box(
                        Modifier
                            .width(38.dp)
                            .height(10.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth(0.58f)
                        .height(11.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.94f)
                        .height(13.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                if (index % 2 == 0) {
                    Box(
                        Modifier
                            .fillMaxWidth(secondLineWidth)
                            .height(13.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
                Box(
                    Modifier
                        .width(88.dp)
                        .height(10.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
    }
}

@Composable
private fun SessionRowSkeletonCard(
    index: Int,
    shimmerProgress: State<Float>,
    shimmerColors: Pair<Color, Color>,
) {
    val nameWidth = when (index % 3) {
        0 -> 92.dp
        1 -> 118.dp
        else -> 80.dp
    }
    val previewFraction = when (index % 3) {
        0 -> 0.78f
        1 -> 0.56f
        else -> 0.68f
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(nameWidth)
                            .height(15.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                    Box(
                        Modifier
                            .width(34.dp)
                            .height(10.dp)
                            .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth(previewFraction)
                        .height(13.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
    }
}
