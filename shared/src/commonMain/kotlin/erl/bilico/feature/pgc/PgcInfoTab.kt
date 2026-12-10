package erl.bilico.feature.pgc

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.BangumiDetail
import erl.bilico.data.model.BangumiEpisode
import erl.bilico.ui.components.COUISmoothCapsuleShape
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

@Composable
internal fun PgcInfoTab(
    detail: BangumiDetail?,
    isLoading: Boolean,
    error: String?,
    selectedEpIndex: Int,
    followed: Boolean,
    onToggleFollow: () -> Unit,
    onRetry: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onSelectSeason: (Long) -> Unit,
    onDownload: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    resetKey: Any? = Unit,
    modifier: Modifier = Modifier,
) {
    SkeletonRevealContainer(
        showSkeleton = detail == null && isLoading,
        resetKey = resetKey,
        modifier = modifier,
        skeleton = { PgcInfoSkeleton(topInset = topInset, bottomInset = bottomInset) },
    ) {
        when {
            detail == null -> ErrorState(
                message = error ?: "番剧加载失败",
                modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = bottomInset),
                onRetry = onRetry,
            )

            else -> PgcInfoContent(
                detail = detail,
                selectedEpIndex = selectedEpIndex,
                followed = followed,
                onToggleFollow = onToggleFollow,
                onSelectEpisode = onSelectEpisode,
                onSelectSeason = onSelectSeason,
                onDownload = onDownload,
                listState = listState,
                topInset = topInset,
                bottomInset = bottomInset,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PgcInfoSkeleton(
    topInset: Dp,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val shimmerProgress = rememberSkeletonShimmerProgress()
    val shimmerColors = rememberSkeletonShimmerColors()
    Column(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(
                start = 16.dp,
                top = topInset,
                end = 16.dp,
                bottom = 12.dp + bottomInset,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .height(22.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Box(
                Modifier
                    .width(68.dp)
                    .height(32.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(72.dp)
                    .height(28.dp)
                    .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
            )
            Spacer(Modifier.weight(1f))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .width(86.dp)
                        .height(12.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
                Box(
                    Modifier
                        .width(76.dp)
                        .height(12.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth(0.65f)
                .height(12.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        Box(
            Modifier
                .width(88.dp)
                .height(15.dp)
                .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
        )
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .shimmerPlaceholder(SquircleShape(8.dp), shimmerProgress, shimmerColors),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .shimmerPlaceholder(SquircleShape(10.dp), shimmerProgress, shimmerColors),
        )
    }
}

@Composable
private fun PgcInfoContent(
    detail: BangumiDetail,
    selectedEpIndex: Int,
    followed: Boolean,
    onToggleFollow: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onSelectSeason: (Long) -> Unit,
    onDownload: (() -> Unit)? = null,
    listState: LazyListState,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    var descExpanded by rememberSaveable(detail.seasonId) { mutableStateOf(false) }

    BindScrollToTop(listState)

    LazyColumn(
        state = listState,
        modifier = modifier.scrollEndHaptic(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = topInset,
            end = 16.dp,
            bottom = 12.dp + bottomInset,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SelectionContainer(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.title,
                        style = COUITheme.textStyles.title3,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (onDownload != null) {
                    Box(
                        modifier = Modifier
                            .clip(COUISmoothCapsuleShape)
                            .background(COUITheme.colorScheme.surfaceContainer)
                            .clickable(onClick = onDownload)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = COUIIcons.Download,
                            contentDescription = "离线缓存",
                            modifier = Modifier.size(18.dp),
                            tint = COUITheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = if (followed) "已追番" else "追番",
                    modifier = Modifier
                        .clip(COUISmoothCapsuleShape)
                        .background(
                            if (followed) {
                                COUITheme.colorScheme.surfaceContainer
                            } else {
                                COUITheme.colorScheme.primary
                            },
                        )
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (followed) {
                        COUITheme.colorScheme.onSurfaceSecondary
                    } else {
                        androidx.compose.ui.graphics.Color.White
                    },
                )
            }
        }

        if (detail.score.isNotBlank() || detail.viewsText.isNotBlank()) {
            item(key = "rating") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (detail.score.isNotBlank()) {
                        Text(
                            text = detail.score,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = COUITheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "评分",
                                fontSize = 11.sp,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                            Text(
                                text = detail.rankText,
                                fontSize = 11.sp,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${detail.viewsText}播放",
                            fontSize = 12.sp,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                        Text(
                            text = "${detail.followText}追番",
                            fontSize = 12.sp,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
            }
        }

        if (detail.metaText.isNotBlank()) {
            item(key = "meta") {
                Text(
                    text = detail.metaText,
                    fontSize = 12.sp,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                )
            }
        }

        if (detail.seasons.size > 1) {
            item(key = "seasons") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    detail.seasons.forEach { season ->
                        val active = season.seasonId == detail.seasonId
                        Text(
                            text = season.title,
                            modifier = Modifier
                                .clip(COUISmoothCapsuleShape)
                                .background(
                                    if (active) {
                                        COUITheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        COUITheme.colorScheme.surfaceContainer
                                    },
                                )
                                .clickable(enabled = !active) { onSelectSeason(season.seasonId) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            fontSize = 13.sp,
                            color = if (active) {
                                COUITheme.colorScheme.primary
                            } else {
                                COUITheme.colorScheme.onSurfaceSecondary
                            },
                        )
                    }
                }
            }
        }

        if (detail.episodes.isNotEmpty()) {
            item(key = "episodes-title") {
                Text(
                    text = "选集（${detail.episodes.size}）",
                    style = COUITheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                )
            }
            items(
                items = detail.episodes.withIndex().chunked(4),
                key = { row -> row.first().index },
                contentType = { "episode-row" },
            ) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { indexed ->
                        EpisodeChip(
                            episode = detail.episodes[indexed.index],
                            selected = indexed.index == selectedEpIndex,
                            onClick = { onSelectEpisode(indexed.index) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        val desc = detail.evaluate.trim()
        if (desc.isNotEmpty()) {
            item(key = "desc") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SquircleShape(10.dp))
                        .background(COUITheme.colorScheme.surfaceVariant)
                        .clickable { descExpanded = !descExpanded }
                        .padding(12.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = desc,
                            style = COUITheme.textStyles.body2,
                            maxLines = if (descExpanded) Int.MAX_VALUE else 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!descExpanded && desc.length > 100) {
                        Text(
                            text = "展开",
                            modifier = Modifier.padding(top = 6.dp),
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        item(key = "divider") {
            HorizontalDivider(color = COUITheme.colorScheme.dividerLine)
        }
    }
}

@Composable
private fun EpisodeChip(
    episode: BangumiEpisode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(SquircleShape(8.dp))
            .background(
                if (selected) {
                    COUITheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    COUITheme.colorScheme.surfaceContainer
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = episode.title.ifBlank { "第 ${episode.epId} 话" },
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) {
                    COUITheme.colorScheme.primary
                } else {
                    COUITheme.colorScheme.onSurface
                },
            )
            if (episode.badge.isNotBlank()) {
                Text(
                    text = episode.badge,
                    fontSize = 10.sp,
                    color = COUITheme.colorScheme.primary,
                )
            }
        }
    }
}
