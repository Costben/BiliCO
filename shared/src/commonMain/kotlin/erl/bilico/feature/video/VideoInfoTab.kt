package erl.bilico.feature.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.State
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.model.VideoDetail
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.DislikeFilledIcon
import erl.bilico.feature.comment.DislikeOutlineIcon
import erl.bilico.feature.comment.LikeFilledIcon
import erl.bilico.feature.comment.LikeOutlineIcon
import erl.bilico.feature.feed.rememberWatchLaterAction
import erl.bilico.ui.ExpandOrigin
import erl.bilico.ui.LocalTopBarBounds
import erl.bilico.ui.RowScrollState
import erl.bilico.ui.TopBarBounds
import erl.bilico.ui.asRowScrollState
import erl.bilico.ui.attachToRow
import erl.bilico.ui.components.CoinFilledIcon
import erl.bilico.ui.components.CoinOutlineIcon
import erl.bilico.ui.components.DanmakuStatIcon
import erl.bilico.ui.components.DownloadFilledIcon
import erl.bilico.ui.components.DownloadOutlineIcon
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.ExpandableSectionHeader
import erl.bilico.ui.components.RichCommentText
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import erl.bilico.ui.components.shimmerPlaceholder
import erl.bilico.ui.components.ShareOutlineIcon
import erl.bilico.ui.components.WatchLaterOutlineIcon
import erl.bilico.ui.components.StarFilledIcon
import erl.bilico.ui.components.StarOutlineIcon
import erl.bilico.ui.components.StatLabel
import erl.bilico.ui.expandOrigin
import erl.bilico.ui.hyperlinkColor
import erl.bilico.ui.rememberExpandOrigin
import io.github.suqi8.coui.kmp.anim.COUIOutEase
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

@Composable
internal fun VideoInfoTab(
    detail: VideoDetail?,
    isLoading: Boolean,
    error: String?,
    selectedCid: Long,
    onRetry: () -> Unit,
    onSelectPart: (Int) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenVideo: (String, String, ExpandOrigin?) -> Unit,
    related: List<FeedVideo>,
    container: AppContainer,
    liked: Boolean,
    disliked: Boolean,
    coined: Int,
    favorited: Boolean,
    following: Boolean,
    upFollowers: Long?,
    upOfficialType: Int = -1,
    upOfficialDesc: String = "",
    onLike: () -> Unit,
    onTriple: (() -> Unit)? = null,
    onDislike: () -> Unit,
    showDislike: Boolean = true,
    onCoin: () -> Unit,
    onFavorite: () -> Unit,
    onWatchLater: () -> Unit,
    onFollow: () -> Unit,
    onShare: () -> Unit,
    onDownload: (() -> Unit)? = null,
    downloaded: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    chapters: List<VideoChapter> = emptyList(),
    positionMsProvider: () -> Long = { 0L },
    onSelectChapter: (VideoChapter) -> Unit = {},
    onOpenChapters: () -> Unit = {},
    onTagClick: (String) -> Unit = {},
    sponsorLabel: String? = null,
    promotedBadge: Boolean = false,
    bvid: String = detail?.bvid.orEmpty(),
    isRelatedLoading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val relatedCardFrame by container.settings.relatedVideoCardFrame.collectAsState()
    SkeletonRevealContainer(
        showSkeleton = detail == null && isLoading,
        resetKey = bvid,
        modifier = modifier,
        skeleton = {
            VideoInfoSkeleton(
                topInset = topInset,
                bottomInset = bottomInset,
                showCardFrame = relatedCardFrame,
            )
        },
    ) {
        when {
            detail == null -> ErrorState(
                message = error ?: "视频加载失败",
                modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = bottomInset),
                onRetry = onRetry,
            )

            else -> InfoContent(
                detail = detail,
                selectedCid = selectedCid,
                onSelectPart = onSelectPart,
                onSelectEpisode = onSelectEpisode,
                onOpenUser = onOpenUser,
                onOpenVideo = onOpenVideo,
                related = related,
                isRelatedLoading = isRelatedLoading,
                container = container,
                liked = liked,
                disliked = disliked,
                coined = coined,
                favorited = favorited,
                following = following,
                upFollowers = upFollowers,
                upOfficialType = upOfficialType,
                upOfficialDesc = upOfficialDesc,
                onLike = onLike,
                onTriple = onTriple,
                onDislike = onDislike,
                showDislike = showDislike,
                onCoin = onCoin,
                onFavorite = onFavorite,
                onWatchLater = onWatchLater,
                onFollow = onFollow,
                onShare = onShare,
                onDownload = onDownload,
                downloaded = downloaded,
                listState = listState,
                topInset = topInset,
                bottomInset = bottomInset,
                chapters = chapters,
                positionMsProvider = positionMsProvider,
                onSelectChapter = onSelectChapter,
                onOpenChapters = onOpenChapters,
                onTagClick = onTagClick,
                sponsorLabel = sponsorLabel,
                promotedBadge = promotedBadge,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun InfoContent(
    detail: VideoDetail,
    selectedCid: Long,
    onSelectPart: (Int) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenVideo: (String, String, ExpandOrigin?) -> Unit,
    related: List<FeedVideo>,
    isRelatedLoading: Boolean,
    container: AppContainer,
    liked: Boolean,
    disliked: Boolean,
    coined: Int,
    favorited: Boolean,
    following: Boolean,
    upFollowers: Long?,
    upOfficialType: Int = -1,
    upOfficialDesc: String = "",
    onLike: () -> Unit,
    onTriple: (() -> Unit)? = null,
    onDislike: () -> Unit,
    showDislike: Boolean = true,
    onCoin: () -> Unit,
    onFavorite: () -> Unit,
    onWatchLater: () -> Unit,
    onFollow: () -> Unit,
    onShare: () -> Unit,
    onDownload: (() -> Unit)? = null,
    downloaded: Boolean = false,
    listState: LazyListState,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    chapters: List<VideoChapter> = emptyList(),
    positionMsProvider: () -> Long = { 0L },
    onSelectChapter: (VideoChapter) -> Unit = {},
    onOpenChapters: () -> Unit = {},
    onTagClick: (String) -> Unit = {},
    sponsorLabel: String? = null,
    promotedBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // 标题与简介共用一次展开：点一下标题，标题放开的同时简介也跟着放开。
    var expanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
    // 分P 与合集默认收起，几十条剧集不会一进页面就铺满。
    var collectionExpanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
    var partsExpanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
    val density = LocalDensity.current
    val avatarPx = with(density) { 44.dp.roundToPx() }
    val blocks by container.blocks.snapshot.collectAsState()
    val visibleRelated = remember(related, blocks) {
        related.filter { blocks.shouldShowFeedVideo(it, isRelated = true) }
    }
    val showRelatedSkeleton = isRelatedLoading && visibleRelated.isEmpty()
    val relatedRevealAlpha = remember(detail.bvid) { Animatable(if (showRelatedSkeleton) 0f else 1f) }
    LaunchedEffect(detail.bvid, showRelatedSkeleton) {
        if (showRelatedSkeleton) {
            if (relatedRevealAlpha.value != 0f) relatedRevealAlpha.snapTo(0f)
        } else if (relatedRevealAlpha.value < 1f) {
            relatedRevealAlpha.animateTo(1f, tween(200, easing = LinearOutSlowInEasing))
        }
    }
    val relatedShimmerProgress = if (showRelatedSkeleton) rememberSkeletonShimmerProgress() else null
    val relatedShimmerColors = if (showRelatedSkeleton) rememberSkeletonShimmerColors() else null

    BindScrollToTop(listState)
    val rowScrollState = remember(listState) { listState.asRowScrollState() }
    val topBarBounds = LocalTopBarBounds.current
    val relatedCardFrame by container.settings.relatedVideoCardFrame.collectAsState()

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
        item(key = "up") {
            UpRow(
                detail = detail,
                followers = upFollowers,
                officialType = upOfficialType,
                officialDesc = upOfficialDesc,
                following = following,
                avatarPx = avatarPx,
                onOpenUser = onOpenUser,
                onFollow = onFollow,
            )
        }

        item(key = "intro") {
            VideoIntroBlock(
                detail = detail,
                expanded = expanded,
                onToggleExpanded = { expanded = !expanded },
                promotedBadge = promotedBadge,
                sponsorLabel = sponsorLabel,
                onOpenUser = onOpenUser,
                descCollapsedLines = DESC_COLLAPSED_LINES,
                showBvidRow = true,
            )
        }

        if (detail.tags.isNotEmpty()) {
            item(key = "tags") { VideoTagChips(detail.tags, onTagClick = onTagClick) }
        }

        item(key = "actions") {
            VideoActionsRow(
                detail = detail,
                liked = liked,
                disliked = disliked,
                coined = coined,
                favorited = favorited,
                showDislike = showDislike,
                downloaded = downloaded,
                onLike = onLike,
                onTriple = onTriple,
                onDislike = onDislike,
                onCoin = onCoin,
                onFavorite = onFavorite,
                onWatchLater = onWatchLater,
                onDownload = onDownload,
                onShare = onShare,
            )
        }

        videoSelectionsAndRelatedItems(
            detail = detail,
            selectedCid = selectedCid,
            chapters = chapters,
            positionMsProvider = positionMsProvider,
            onSelectChapter = onSelectChapter,
            onOpenChapters = onOpenChapters,
            collectionExpanded = collectionExpanded,
            onCollectionExpandedChange = { collectionExpanded = it },
            partsExpanded = partsExpanded,
            onPartsExpandedChange = { partsExpanded = it },
            onSelectEpisode = onSelectEpisode,
            onSelectPart = onSelectPart,
            visibleRelated = visibleRelated,
            isRelatedLoading = showRelatedSkeleton,
            relatedAlpha = { relatedRevealAlpha.value },
            shimmerProgress = relatedShimmerProgress,
            shimmerColors = relatedShimmerColors,
            container = container,
            onOpenVideo = onOpenVideo,
            showTopDivider = true,
            showCardFrame = relatedCardFrame,
            rowScrollState = rowScrollState,
            topBarBounds = topBarBounds,
        )
    }
}

/** 方案 B 左侧视频下方的固定核心摘要：UP 主、标题与折叠简介、以及底部卡片化操作栏。 */
@Composable
internal fun VideoSplitSummaryPanel(
    detail: VideoDetail?,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpenUser: (Long) -> Unit,
    liked: Boolean,
    disliked: Boolean,
    coined: Int,
    favorited: Boolean,
    following: Boolean,
    upFollowers: Long?,
    upOfficialType: Int = -1,
    upOfficialDesc: String = "",
    onLike: () -> Unit,
    onTriple: (() -> Unit)? = null,
    onDislike: () -> Unit,
    showDislike: Boolean = true,
    onCoin: () -> Unit,
    onFavorite: () -> Unit,
    onWatchLater: () -> Unit,
    onFollow: () -> Unit,
    onShare: () -> Unit,
    onDownload: (() -> Unit)? = null,
    downloaded: Boolean = false,
    bottomInset: Dp = 0.dp,
    onTagClick: (String) -> Unit = {},
    sponsorLabel: String? = null,
    promotedBadge: Boolean = false,
    bvid: String = detail?.bvid.orEmpty(),
    modifier: Modifier = Modifier,
) {
    SkeletonRevealContainer(
        showSkeleton = detail == null && isLoading,
        resetKey = bvid,
        modifier = modifier,
        skeleton = { VideoSplitSummarySkeleton(bottomInset = bottomInset) },
    ) {
        when {
            detail == null -> ErrorState(
                message = error ?: "视频加载失败",
                modifier = Modifier.fillMaxSize().padding(bottom = bottomInset),
                onRetry = onRetry,
            )

            else -> {
            var expanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
            val density = LocalDensity.current
            val avatarPx = with(density) { 40.dp.roundToPx() }
            BoxWithConstraints(
                modifier = modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
            ) {
                val compactHeight = maxHeight < 180.dp
                val topPad = if (compactHeight) 10.dp else 16.dp
                val bottomPad = (if (compactHeight) 10.dp else 16.dp) + bottomInset
                val minContentHeight = (maxHeight - topPad - bottomPad).coerceAtLeast(0.dp)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, top = topPad, end = 16.dp, bottom = bottomPad),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minContentHeight),
                        verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 10.dp),
                    ) {
                        UpRow(
                            detail = detail,
                            followers = upFollowers,
                            officialType = upOfficialType,
                            officialDesc = upOfficialDesc,
                            following = following,
                            avatarPx = avatarPx,
                            onOpenUser = onOpenUser,
                            onFollow = onFollow,
                        )

                        VideoIntroBlock(
                            detail = detail,
                            expanded = expanded,
                            onToggleExpanded = { expanded = !expanded },
                            promotedBadge = promotedBadge,
                            sponsorLabel = sponsorLabel,
                            onOpenUser = onOpenUser,
                            descCollapsedLines = if (compactHeight) 1 else DESC_COLLAPSED_LINES,
                            showBvidRow = !compactHeight || expanded,
                        )

                        if (detail.tags.isNotEmpty()) {
                            VideoTagChips(detail.tags, onTagClick = onTagClick)
                        }

                        Spacer(Modifier.weight(1f))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SquircleShape(16.dp))
                                .background(COUITheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 6.dp, vertical = if (compactHeight) 4.dp else 6.dp),
                        ) {
                            VideoActionsRow(
                                detail = detail,
                                liked = liked,
                                disliked = disliked,
                                coined = coined,
                                favorited = favorited,
                                showDislike = showDislike,
                                downloaded = downloaded,
                                onLike = onLike,
                                onTriple = onTriple,
                                onDislike = onDislike,
                                onCoin = onCoin,
                                onFavorite = onFavorite,
                                onWatchLater = onWatchLater,
                                onDownload = onDownload,
                                onShare = onShare,
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

/** 方案 B 右侧「选集 / 推荐」页签：章节、合集、分P 与相关推荐视频。 */
@Composable
internal fun VideoRecommendTab(
    detail: VideoDetail?,
    isLoading: Boolean,
    error: String?,
    selectedCid: Long,
    onRetry: () -> Unit,
    onSelectPart: (Int) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    onOpenVideo: (String, String, ExpandOrigin?) -> Unit,
    related: List<FeedVideo>,
    container: AppContainer,
    listState: LazyListState = rememberLazyListState(),
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    chapters: List<VideoChapter> = emptyList(),
    positionMsProvider: () -> Long = { 0L },
    onSelectChapter: (VideoChapter) -> Unit = {},
    onOpenChapters: () -> Unit = {},
    bvid: String = detail?.bvid.orEmpty(),
    isRelatedLoading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val relatedCardFrame by container.settings.relatedVideoCardFrame.collectAsState()
    SkeletonRevealContainer(
        showSkeleton = detail == null && isLoading,
        resetKey = bvid,
        modifier = modifier,
        skeleton = { VideoRecommendSkeleton(topInset = topInset, bottomInset = bottomInset, showCardFrame = relatedCardFrame) },
    ) {
        when {
            detail == null -> ErrorState(
                message = error ?: "视频加载失败",
                modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = bottomInset),
                onRetry = onRetry,
            )

            else -> {
                var collectionExpanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
                var partsExpanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
                val blocks by container.blocks.snapshot.collectAsState()
                val visibleRelated = remember(related, blocks) {
                    related.filter { blocks.shouldShowFeedVideo(it, isRelated = true) }
                }
                val hasCollection = detail.collection != null && detail.collection.episodes.size > 1
                val hasParts = detail.pages.size > 1
                val hasTopBlocks = chapters.isNotEmpty() || hasCollection || hasParts
                val showRelatedSkeleton = isRelatedLoading && visibleRelated.isEmpty()
                val hasAnyContent = hasTopBlocks || visibleRelated.isNotEmpty() || showRelatedSkeleton

                val relatedRevealAlpha = remember(detail.bvid) { Animatable(if (showRelatedSkeleton) 0f else 1f) }
                LaunchedEffect(detail.bvid, showRelatedSkeleton) {
                    if (showRelatedSkeleton) {
                        if (relatedRevealAlpha.value != 0f) relatedRevealAlpha.snapTo(0f)
                    } else if (relatedRevealAlpha.value < 1f) {
                        relatedRevealAlpha.animateTo(1f, tween(200, easing = LinearOutSlowInEasing))
                    }
                }
                val relatedShimmerProgress = if (showRelatedSkeleton) rememberSkeletonShimmerProgress() else null
                val relatedShimmerColors = if (showRelatedSkeleton) rememberSkeletonShimmerColors() else null

                if (!hasAnyContent) {
                    EmptyState(
                        text = "暂无推荐或选集",
                        modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = bottomInset),
                    )
                } else {
                    BindScrollToTop(listState)
                    val rowScrollState = remember(listState) { listState.asRowScrollState() }
                    val topBarBounds = LocalTopBarBounds.current
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = topInset,
                            end = 16.dp,
                            bottom = 12.dp + bottomInset,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        videoSelectionsAndRelatedItems(
                            detail = detail,
                            selectedCid = selectedCid,
                            chapters = chapters,
                            positionMsProvider = positionMsProvider,
                            onSelectChapter = onSelectChapter,
                            onOpenChapters = onOpenChapters,
                            collectionExpanded = collectionExpanded,
                            onCollectionExpandedChange = { collectionExpanded = it },
                            partsExpanded = partsExpanded,
                            onPartsExpandedChange = { partsExpanded = it },
                            onSelectEpisode = onSelectEpisode,
                            onSelectPart = onSelectPart,
                            visibleRelated = visibleRelated,
                            isRelatedLoading = showRelatedSkeleton,
                            relatedAlpha = { relatedRevealAlpha.value },
                            shimmerProgress = relatedShimmerProgress,
                            shimmerColors = relatedShimmerColors,
                            container = container,
                            onOpenVideo = onOpenVideo,
                            showTopDivider = hasTopBlocks,
                            showCardFrame = relatedCardFrame,
                            rowScrollState = rowScrollState,
                            topBarBounds = topBarBounds,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoIntroBlock(
    detail: VideoDetail,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    promotedBadge: Boolean,
    sponsorLabel: String?,
    onOpenUser: (Long) -> Unit,
    descCollapsedLines: Int,
    showBvidRow: Boolean,
) {
    val density = LocalDensity.current
    val desc = detail.desc.trim()
    // 收起时把换行压成空格：简介里的空行会让省略号单独占一行，白吃一行高度。
    val descPreview = remember(desc) { desc.replace(Regex("\\s*\\n+\\s*"), " ").trim() }
    val accent = COUITheme.colorScheme.primary
    val descStyle = COUITheme.textStyles.body2
    val measurer = rememberTextMeasurer()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SquircleShape(10.dp))
            .clickable(onClick = onToggleExpanded)
            .animateContentSize(),
    ) {
        VideoTitleRow(
            detail = detail,
            expanded = expanded,
            promotedBadge = promotedBadge,
        )

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatLabel(COUIIcons.Play, Formatters.formatStat(detail.view))
            Spacer(Modifier.width(10.dp))
            StatLabel(DanmakuStatIcon, Formatters.formatStat(detail.danmaku))
            Spacer(Modifier.width(10.dp))
            Text(
                text = Formatters.formatDateTime(detail.pubdate),
                style = COUITheme.textStyles.footnote2,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                maxLines = 1,
            )
        }

        if (showBvidRow && detail.bvid.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            VideoBvidRow(bvid = detail.bvid, sponsorLabel = sponsorLabel)
        }

        if (desc.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // 留一点右侧余量，免得「…展开」正好顶到边缘。
                val textWidthPx = with(density) {
                    (maxWidth - DESC_ICON_SIZE - DESC_ICON_GAP - DESC_END_RESERVE).roundToPx()
                }
                val collapsedPrefix = remember(descPreview, accent, textWidthPx, descCollapsedLines) {
                    collapsedDescPrefix(
                        measurer = measurer,
                        preview = descPreview,
                        style = descStyle,
                        accent = accent,
                        widthPx = textWidthPx,
                        maxLines = descCollapsedLines,
                    )
                }
                val showFullDesc = expanded || collapsedPrefix == null
                Row {
                    Icon(
                        imageVector = COUIIcons.Info,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(DESC_ICON_SIZE),
                        tint = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                    Spacer(Modifier.width(DESC_ICON_GAP))
                    RichCommentText(
                        content = if (showFullDesc) desc else collapsedPrefix.orEmpty(),
                        emotes = emptyMap(),
                        mentions = detail.descMentions,
                        selectable = showFullDesc,
                        style = descStyle,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                        prefixColor = hyperlinkColor(),
                        suffixText = if (showFullDesc) null else "展开",
                        suffixColor = accent,
                        maxLines = if (showFullDesc) Int.MAX_VALUE else descCollapsedLines,
                        onOpenUser = onOpenUser,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoActionsRow(
    detail: VideoDetail,
    liked: Boolean,
    disliked: Boolean,
    coined: Int,
    favorited: Boolean,
    showDislike: Boolean,
    downloaded: Boolean,
    onLike: () -> Unit,
    onTriple: (() -> Unit)?,
    onDislike: () -> Unit,
    onCoin: () -> Unit,
    onFavorite: () -> Unit,
    onWatchLater: () -> Unit,
    onDownload: (() -> Unit)?,
    onShare: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VideoAction(
            icon = if (liked) LikeFilledIcon else LikeOutlineIcon,
            label = if (liked) "取消点赞" else "点赞",
            text = Formatters.formatStat(detail.like),
            active = liked,
            onClick = onLike,
            onLongClick = onTriple,
            modifier = Modifier.weight(1f),
        )
        if (showDislike) {
            VideoAction(
                icon = if (disliked) DislikeFilledIcon else DislikeOutlineIcon,
                label = if (disliked) "取消点踩" else "点踩",
                text = "点踩",
                active = disliked,
                onClick = onDislike,
                modifier = Modifier.weight(1f),
            )
        }
        VideoAction(
            icon = if (coined > 0) CoinFilledIcon else CoinOutlineIcon,
            label = if (coined > 0) "已投币" else "投币",
            text = Formatters.formatStat(detail.coin),
            active = coined > 0,
            onClick = onCoin,
            modifier = Modifier.weight(1f),
        )
        VideoAction(
            icon = if (favorited) StarFilledIcon else StarOutlineIcon,
            label = if (favorited) "取消收藏" else "收藏",
            text = Formatters.formatStat(detail.favorite),
            active = favorited,
            onClick = onFavorite,
            modifier = Modifier.weight(1f),
        )
        VideoAction(
            icon = WatchLaterOutlineIcon,
            label = "稍后再看",
            text = "再看",
            active = false,
            onClick = onWatchLater,
            modifier = Modifier.weight(1f),
        )
        if (onDownload != null) {
            VideoAction(
                icon = if (downloaded) DownloadFilledIcon else DownloadOutlineIcon,
                label = "离线缓存",
                text = if (downloaded) "已缓存" else "缓存",
                active = downloaded,
                onClick = onDownload,
                modifier = Modifier.weight(1f),
            )
        }
        VideoAction(
            icon = ShareOutlineIcon,
            label = "分享",
            text = "分享",
            active = false,
            onClick = onShare,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun LazyListScope.videoSelectionsAndRelatedItems(
    detail: VideoDetail,
    selectedCid: Long,
    chapters: List<VideoChapter>,
    positionMsProvider: () -> Long,
    onSelectChapter: (VideoChapter) -> Unit,
    onOpenChapters: () -> Unit,
    collectionExpanded: Boolean,
    onCollectionExpandedChange: (Boolean) -> Unit,
    partsExpanded: Boolean,
    onPartsExpandedChange: (Boolean) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    onSelectPart: (Int) -> Unit,
    visibleRelated: List<FeedVideo>,
    isRelatedLoading: Boolean = false,
    relatedAlpha: () -> Float = { 1f },
    shimmerProgress: State<Float>? = null,
    shimmerColors: Pair<Color, Color>? = null,
    container: AppContainer,
    onOpenVideo: (String, String, ExpandOrigin?) -> Unit,
    showTopDivider: Boolean,
    showCardFrame: Boolean = true,
    rowScrollState: RowScrollState? = null,
    topBarBounds: TopBarBounds? = null,
) {
    if (chapters.isNotEmpty()) {
        item(key = "chapters-section") {
            VideoChaptersSection(
                chapters = chapters,
                positionMs = positionMsProvider,
                onSelectChapter = onSelectChapter,
                onOpenAll = onOpenChapters,
            )
        }
    }

    val collection = detail.collection
    if (collection != null && collection.episodes.size > 1) {
        item(key = "collection-section") {
            val selectedEpisodeIndex = remember(collection.episodes, detail.bvid, selectedCid) {
                collection.episodes.indexOfFirst { ep ->
                    ep.bvid == detail.bvid && (ep.cid <= 0L || ep.cid == selectedCid)
                }
            }
            ExpandableSelectionCard(
                resetKey = detail.bvid,
                title = "${collection.title.ifBlank { "合集" }}（${collection.episodes.size}）",
                count = collection.episodes.size,
                expanded = collectionExpanded,
                onExpandedChange = onCollectionExpandedChange,
                selectedIndex = selectedEpisodeIndex,
                itemKey = { index ->
                    val ep = collection.episodes[index]
                    "${ep.bvid}-${ep.cid}-$index"
                },
            ) { index ->
                val episode = collection.episodes[index]
                CollectionRow(
                    index = index + 1,
                    episode = episode,
                    selected = index == selectedEpisodeIndex,
                    onClick = { onSelectEpisode(episode) },
                )
            }
        }
    }

    if (detail.pages.size > 1) {
        item(key = "parts-section") {
            val selectedPartIndex = remember(detail.pages, selectedCid) {
                detail.pages.indexOfFirst { it.cid == selectedCid }
            }
            ExpandableSelectionCard(
                resetKey = detail.bvid,
                title = "分P（${detail.pages.size}）",
                count = detail.pages.size,
                expanded = partsExpanded,
                onExpandedChange = onPartsExpandedChange,
                selectedIndex = selectedPartIndex,
                itemKey = { index -> "${detail.pages[index].cid}-$index" },
            ) { index ->
                PartRow(
                    part = detail.pages[index],
                    selected = index == selectedPartIndex,
                    onClick = { onSelectPart(index) },
                )
            }
        }
    }

    if (showTopDivider && (visibleRelated.isNotEmpty() || isRelatedLoading)) {
        item(key = "divider") {
            HorizontalDivider(color = COUITheme.colorScheme.dividerLine)
        }
    }

    if (visibleRelated.isNotEmpty()) {
        if (showTopDivider) {
            item(key = "related-title") {
                Text(
                    text = "其他推荐视频",
                    style = COUITheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.graphicsLayer { alpha = relatedAlpha() },
                )
            }
        }
        items(visibleRelated, key = { "related-${it.bvid}" }) { video ->
            val rowKey = "related-${video.bvid}"
            val originCorner = if (showCardFrame) CardDefaults.CornerRadius else 10.dp
            val origin = rememberExpandOrigin(cornerRadius = originCorner)
            SideEffect {
                origin.attachToRow(rowScrollState, rowKey, topBarBounds, itemKey = video.bvid)
            }
            Box(Modifier.graphicsLayer { alpha = relatedAlpha() }) {
                RelatedVideoRow(
                    video = video,
                    modifier = Modifier.expandOrigin(origin),
                    showCardFrame = showCardFrame,
                    onWatchLater = rememberWatchLaterAction(container, video),
                    onOpen = { coverUrl -> onOpenVideo(video.bvid, coverUrl, origin) },
                )
            }
        }
    } else if (isRelatedLoading && shimmerProgress != null && shimmerColors != null) {
        if (showTopDivider) {
            item(key = "related-skeleton-title") {
                Box(
                    Modifier
                        .width(96.dp)
                        .height(15.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
        items(4, key = { "related-skeleton-$it" }, contentType = { "related-skeleton" }) { index ->
            RelatedVideoSkeletonRow(
                shortSecondLine = index % 2 == 1,
                shimmerProgress = shimmerProgress,
                shimmerColors = shimmerColors,
                showCardFrame = showCardFrame,
            )
        }
    }
}

/**
 * 合集 / 分P 共用的可折叠选集卡片。
 * 展开区使用限高 [LazyColumn] 按需组合并直接定位到当前选集，避免长合集一次性铺开导致
 * 高度超过路径命中上限而点击失效、以及展开后整页跳动二次滚动的拖沓感。
 */
@Composable
private fun ExpandableSelectionCard(
    resetKey: Any?,
    title: String,
    count: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    selectedIndex: Int,
    itemKey: (Int) -> Any,
    itemContent: @Composable (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SquircleShape(12.dp))
            .background(COUITheme.colorScheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        ExpandableSectionHeader(
            text = title,
            expanded = expanded,
            modifier = Modifier.clickable(role = Role.Button) { onExpandedChange(!expanded) },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220, easing = COUIOutEase), expandFrom = Alignment.Top) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180, easing = COUIOutEase), shrinkTowards = Alignment.Top) + fadeOut(tween(120)),
        ) {
            val initialIndex = remember(resetKey, count) {
                (selectedIndex - 1).coerceIn(0, (count - 1).coerceAtLeast(0))
            }
            val selectionListState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
            LaunchedEffect(selectedIndex) {
                if (selectedIndex in 0 until count) {
                    val visible = selectionListState.layoutInfo.visibleItemsInfo
                    if (visible.isNotEmpty() && visible.none { it.index == selectedIndex }) {
                        selectionListState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
                    }
                }
            }
            LazyColumn(
                state = selectionListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .heightIn(max = SELECTION_LIST_MAX_HEIGHT),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(count = count, key = itemKey) { index -> itemContent(index) }
            }
        }
    }
}

private val SELECTION_LIST_MAX_HEIGHT = 340.dp

/** 简介下面的标签：按接口给的顺序铺开，点击后以该标签为关键词进入搜索。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoTagChips(
    tags: List<String>,
    onTagClick: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            Text(
                text = tag,
                modifier = Modifier
                    .clip(SquircleShape(6.dp))
                    .background(COUITheme.colorScheme.surfaceContainer)
                    .clickable(enabled = tag.isNotBlank()) { onTagClick(tag) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                style = COUITheme.textStyles.footnote2,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
