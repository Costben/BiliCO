package erl.bilico.feature.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.model.VideoCollection
import erl.bilico.data.model.VideoDetail
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.model.VideoPart
import erl.bilico.data.settings.DetailPartsLayout
import erl.bilico.data.settings.TripleLikeStyle
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.di.LocalAppContainer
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
import erl.bilico.ui.nestedBlockColor
import erl.bilico.ui.rememberExpandOrigin
import io.github.suqi8.coui.kmp.anim.COUIOutEase
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.ExpandArrow
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalDismissState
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
        expandOnReveal = true,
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
    val showDetailChapters by container.settings.detailShowChapters.collectAsState()
    val showChapterThumbnails by container.settings.detailChapterThumbnails.collectAsState()
    val partsLayout by container.settings.detailPartsLayout.collectAsState()
    val partsDefaultExpanded by container.settings.detailPartsDefaultExpanded.collectAsState()
    var collectionExpanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
    var partsExpanded by rememberSaveable(detail.bvid, partsDefaultExpanded) {
        mutableStateOf(partsDefaultExpanded)
    }
    var selectionTab by rememberSaveable(detail.bvid) { mutableIntStateOf(0) }
    var partsDialogVisible by remember { mutableStateOf(false) }
    val downloadTasks by container.downloads.tasks.collectAsState()
    val downloadedCids = remember(downloadTasks, detail.bvid) {
        container.downloads.completedPartsForVideo(detail.bvid).map { it.cid }.toSet()
    }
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

    if (partsDialogVisible && detail.pages.size > 1) {
        PartsDialog(
            pages = detail.pages,
            selectedCid = selectedCid,
            downloadedCids = downloadedCids,
            onSelectPart = { index ->
                partsDialogVisible = false
                onSelectPart(index)
            },
            onDismiss = { partsDialogVisible = false },
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.scrollEndHaptic(),
        contentPadding = PaddingValues(
            top = topInset,
            bottom = 12.dp + bottomInset,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "up") {
            Box(Modifier.padding(horizontal = 16.dp)) {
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
        }

        item(key = "intro") {
            Box(Modifier.padding(horizontal = 16.dp)) {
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
        }

        if (detail.tags.isNotEmpty()) {
            item(key = "tags") {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    VideoTagChips(detail.tags, onTagClick = onTagClick)
                }
            }
        }

        item(key = "actions") {
            Box(Modifier.padding(horizontal = 16.dp)) {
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

        videoSelectionsAndRelatedItems(
            detail = detail,
            selectedCid = selectedCid,
            chapters = chapters,
            showDetailChapters = showDetailChapters,
            showChapterThumbnails = showChapterThumbnails,
            partsLayout = partsLayout,
            partsDefaultExpanded = partsDefaultExpanded,
            downloadedCids = downloadedCids,
            positionMsProvider = positionMsProvider,
            onSelectChapter = onSelectChapter,
            onOpenChapters = onOpenChapters,
            onOpenParts = { partsDialogVisible = true },
            collectionExpanded = collectionExpanded,
            onCollectionExpandedChange = { collectionExpanded = it },
            partsExpanded = partsExpanded,
            onPartsExpandedChange = { partsExpanded = it },
            selectionTab = selectionTab,
            onSelectionTabChange = { selectionTab = it },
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
        expandOnReveal = true,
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
                val topPad by animateDpAsState(if (compactHeight) 10.dp else 16.dp, tween(220, easing = ColorOSMoveEase))
                val bottomPad by animateDpAsState((if (compactHeight) 10.dp else 16.dp) + bottomInset, tween(220, easing = ColorOSMoveEase))
                val rowSpacing by animateDpAsState(if (compactHeight) 6.dp else 10.dp, tween(220, easing = ColorOSMoveEase))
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
                            .heightIn(min = minContentHeight)
                            .animateContentSize(tween(240, easing = ColorOSMoveEase)),
                        verticalArrangement = Arrangement.spacedBy(rowSpacing),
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
        expandOnReveal = true,
        skeleton = { VideoRecommendSkeleton(topInset = topInset, bottomInset = bottomInset, showCardFrame = relatedCardFrame) },
    ) {
        when {
            detail == null -> ErrorState(
                message = error ?: "视频加载失败",
                modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = bottomInset),
                onRetry = onRetry,
            )

            else -> {
                val showDetailChapters by container.settings.detailShowChapters.collectAsState()
                val showChapterThumbnails by container.settings.detailChapterThumbnails.collectAsState()
                val partsLayout by container.settings.detailPartsLayout.collectAsState()
                val partsDefaultExpanded by container.settings.detailPartsDefaultExpanded.collectAsState()
                var collectionExpanded by rememberSaveable(detail.bvid) { mutableStateOf(false) }
                var partsExpanded by rememberSaveable(detail.bvid, partsDefaultExpanded) {
                    mutableStateOf(partsDefaultExpanded)
                }
                var selectionTab by rememberSaveable(detail.bvid) { mutableIntStateOf(0) }
                var partsDialogVisible by remember { mutableStateOf(false) }
                val downloadTasks by container.downloads.tasks.collectAsState()
                val downloadedCids = remember(downloadTasks, detail.bvid) {
                    container.downloads.completedPartsForVideo(detail.bvid).map { it.cid }.toSet()
                }
                val blocks by container.blocks.snapshot.collectAsState()
                val visibleRelated = remember(related, blocks) {
                    related.filter { blocks.shouldShowFeedVideo(it, isRelated = true) }
                }
                val hasCollection = detail.collection != null && detail.collection.episodes.size > 1
                val hasParts = detail.pages.size > 1
                val hasTopBlocks = (showDetailChapters && chapters.isNotEmpty()) || hasCollection || hasParts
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

                if (partsDialogVisible && detail.pages.size > 1) {
                    PartsDialog(
                        pages = detail.pages,
                        selectedCid = selectedCid,
                        downloadedCids = downloadedCids,
                        onSelectPart = { index ->
                            partsDialogVisible = false
                            onSelectPart(index)
                        },
                        onDismiss = { partsDialogVisible = false },
                    )
                }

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
                            top = topInset,
                            bottom = 12.dp + bottomInset,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        videoSelectionsAndRelatedItems(
                            detail = detail,
                            selectedCid = selectedCid,
                            chapters = chapters,
                            showDetailChapters = showDetailChapters,
                            showChapterThumbnails = showChapterThumbnails,
                            partsLayout = partsLayout,
                            partsDefaultExpanded = partsDefaultExpanded,
                            downloadedCids = downloadedCids,
                            positionMsProvider = positionMsProvider,
                            onSelectChapter = onSelectChapter,
                            onOpenChapters = onOpenChapters,
                            onOpenParts = { partsDialogVisible = true },
                            collectionExpanded = collectionExpanded,
                            onCollectionExpandedChange = { collectionExpanded = it },
                            partsExpanded = partsExpanded,
                            onPartsExpandedChange = { partsExpanded = it },
                            selectionTab = selectionTab,
                            onSelectionTabChange = { selectionTab = it },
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
    val settings = LocalAppContainer.current?.settings
    val tripleStyle = settings?.tripleLikeStyle?.collectAsState()?.value ?: TripleLikeStyle.RING_PULSE
    val tripleState = rememberTripleActionAnimState(tripleStyle)
    val accentColor = COUITheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tripleActionRowEffects(tripleState, accentColor),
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
            tripleState = tripleState,
            tripleRole = TripleActionRole.LIKE,
            modifier = Modifier.weight(1f),
        )
        if (showDislike) {
            VideoAction(
                icon = if (disliked) DislikeFilledIcon else DislikeOutlineIcon,
                label = if (disliked) "取消点踩" else "点踩",
                text = "点踩",
                active = disliked,
                onClick = onDislike,
                tripleState = tripleState,
                modifier = Modifier.weight(1f),
            )
        }
        VideoAction(
            icon = if (coined > 0) CoinFilledIcon else CoinOutlineIcon,
            label = if (coined > 0) "已投币" else "投币",
            text = Formatters.formatStat(detail.coin),
            active = coined > 0,
            onClick = onCoin,
            tripleState = tripleState,
            tripleRole = TripleActionRole.COIN,
            modifier = Modifier.weight(1f),
        )
        VideoAction(
            icon = if (favorited) StarFilledIcon else StarOutlineIcon,
            label = if (favorited) "取消收藏" else "收藏",
            text = Formatters.formatStat(detail.favorite),
            active = favorited,
            onClick = onFavorite,
            tripleState = tripleState,
            tripleRole = TripleActionRole.FAVORITE,
            modifier = Modifier.weight(1f),
        )
        VideoAction(
            icon = WatchLaterOutlineIcon,
            label = "稍后再看",
            text = "再看",
            active = false,
            onClick = onWatchLater,
            tripleState = tripleState,
            modifier = Modifier.weight(1f),
        )
        if (onDownload != null) {
            VideoAction(
                icon = if (downloaded) DownloadFilledIcon else DownloadOutlineIcon,
                label = "离线缓存",
                text = if (downloaded) "已缓存" else "缓存",
                active = downloaded,
                onClick = onDownload,
                tripleState = tripleState,
                modifier = Modifier.weight(1f),
            )
        }
        VideoAction(
            icon = ShareOutlineIcon,
            label = "分享",
            text = "分享",
            active = false,
            onClick = onShare,
            tripleState = tripleState,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun LazyListScope.videoSelectionsAndRelatedItems(
    detail: VideoDetail,
    selectedCid: Long,
    chapters: List<VideoChapter>,
    showDetailChapters: Boolean,
    showChapterThumbnails: Boolean,
    partsLayout: DetailPartsLayout,
    partsDefaultExpanded: Boolean,
    downloadedCids: Set<Long>,
    positionMsProvider: () -> Long,
    onSelectChapter: (VideoChapter) -> Unit,
    onOpenChapters: () -> Unit,
    onOpenParts: () -> Unit,
    collectionExpanded: Boolean,
    onCollectionExpandedChange: (Boolean) -> Unit,
    partsExpanded: Boolean,
    onPartsExpandedChange: (Boolean) -> Unit,
    selectionTab: Int,
    onSelectionTabChange: (Int) -> Unit,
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
    if (showDetailChapters && chapters.isNotEmpty()) {
        item(key = "chapters-section") {
            VideoChaptersSection(
                chapters = chapters,
                positionMs = positionMsProvider,
                showThumbnails = showChapterThumbnails,
                onSelectChapter = onSelectChapter,
                onOpenAll = onOpenChapters,
            )
        }
    }

    val collection = detail.collection
    val hasCollection = collection != null && collection.episodes.size > 1
    val hasParts = detail.pages.size > 1

    if (partsDefaultExpanded) {
        if (hasCollection) {
            item(key = "collection-section") {
                val selectedEpisodeIndex = remember(collection.episodes, detail.bvid, selectedCid) {
                    collection.episodes.indexOfFirst { ep ->
                        ep.bvid == detail.bvid && (ep.cid <= 0L || ep.cid == selectedCid)
                    }
                }
                SeasonCompactCard(
                    resetKey = detail.bvid,
                    collection = collection,
                    selectedEpisodeIndex = selectedEpisodeIndex,
                    expanded = collectionExpanded,
                    onExpandedChange = onCollectionExpandedChange,
                    onSelectEpisode = onSelectEpisode,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        if (hasParts) {
            item(key = "parts-section") {
                val selectedPartIndex = remember(detail.pages, selectedCid) {
                    detail.pages.indexOfFirst { it.cid == selectedCid }
                }
                if (partsLayout == DetailPartsLayout.HORIZONTAL) {
                    VideoPartsHorizontalSection(
                        pages = detail.pages,
                        selectedIndex = selectedPartIndex,
                        downloadedCids = downloadedCids,
                        onSelectPart = onSelectPart,
                        onOpenAll = onOpenParts,
                    )
                } else {
                    val currentPartTitle = detail.pages.getOrNull(selectedPartIndex)?.let { part ->
                        part.title.ifBlank { "第 ${part.index} P" }
                    }.orEmpty()
                    CollapsibleSelectionCard(
                        title = "视频选集",
                        nowPlaying = currentPartTitle,
                        countLabel = "${(selectedPartIndex + 1).coerceAtLeast(1)}/${detail.pages.size}",
                        expanded = partsExpanded,
                        onExpandedChange = onPartsExpandedChange,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        VerticalSelectionList(
                            resetKey = detail.bvid,
                            count = detail.pages.size,
                            selectedIndex = selectedPartIndex,
                            itemKey = { index -> "${detail.pages[index].cid}-$index" },
                        ) { index ->
                            val part = detail.pages[index]
                            PartRow(
                                part = part,
                                selected = index == selectedPartIndex,
                                downloaded = part.cid in downloadedCids,
                                onClick = { onSelectPart(index) },
                            )
                        }
                    }
                }
            }
        }
    } else {
        when {
            hasParts && hasCollection -> {
                item(key = "unified-selection-section") {
                    val selectedPartIndex = remember(detail.pages, selectedCid) {
                        detail.pages.indexOfFirst { it.cid == selectedCid }
                    }
                    val selectedEpisodeIndex = remember(collection.episodes, detail.bvid, selectedCid) {
                        collection.episodes.indexOfFirst { ep ->
                            ep.bvid == detail.bvid && (ep.cid <= 0L || ep.cid == selectedCid)
                        }
                    }
                    val currentPartTitle = detail.pages.getOrNull(selectedPartIndex)?.let { part ->
                        part.title.ifBlank { "第 ${part.index} P" }
                    }.orEmpty()
                    val currentEpTitle = collection.episodes.getOrNull(selectedEpisodeIndex)?.title.orEmpty()
                    val headerNowPlaying = if (selectionTab == 1 && currentEpTitle.isNotBlank()) {
                        currentEpTitle
                    } else {
                        currentPartTitle
                    }
                    val headerCount = if (selectionTab == 1) {
                        "${(selectedEpisodeIndex + 1).coerceAtLeast(1)}/${collection.episodes.size}"
                    } else {
                        "${(selectedPartIndex + 1).coerceAtLeast(1)}/${detail.pages.size}"
                    }
                    CollapsibleSelectionCard(
                        title = if (selectionTab == 1) "合集" else "视频选集",
                        nowPlaying = headerNowPlaying,
                        countLabel = headerCount,
                        expanded = partsExpanded,
                        onExpandedChange = onPartsExpandedChange,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SelectionModePill(
                                text = "分P（${detail.pages.size}）",
                                selected = selectionTab == 0,
                                onClick = { onSelectionTabChange(0) },
                            )
                            SelectionModePill(
                                text = "合集（${collection.episodes.size}）",
                                selected = selectionTab == 1,
                                onClick = { onSelectionTabChange(1) },
                            )
                            Spacer(Modifier.weight(1f))
                            if (selectionTab == 0 && partsLayout == DetailPartsLayout.HORIZONTAL) {
                                Text(
                                    text = "全部",
                                    fontSize = 12.sp,
                                    color = COUITheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(SquircleShape(6.dp))
                                        .clickable(onClick = onOpenParts)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (selectionTab == 0) {
                            if (partsLayout == DetailPartsLayout.HORIZONTAL) {
                                VideoPartsHorizontalRow(
                                    pages = detail.pages,
                                    selectedIndex = selectedPartIndex,
                                    downloadedCids = downloadedCids,
                                    onSelectPart = onSelectPart,
                                    cardContainerColor = nestedBlockColor(),
                                    horizontalPadding = 0.dp,
                                )
                            } else {
                                VerticalSelectionList(
                                    resetKey = detail.bvid,
                                    count = detail.pages.size,
                                    selectedIndex = selectedPartIndex,
                                    itemKey = { index -> "${detail.pages[index].cid}-$index" },
                                ) { index ->
                                    val part = detail.pages[index]
                                    PartRow(
                                        part = part,
                                        selected = index == selectedPartIndex,
                                        downloaded = part.cid in downloadedCids,
                                        onClick = { onSelectPart(index) },
                                    )
                                }
                            }
                        } else {
                            VerticalSelectionList(
                                resetKey = detail.bvid,
                                count = collection.episodes.size,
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
                }
            }

            hasParts -> {
                item(key = "parts-section") {
                    val selectedPartIndex = remember(detail.pages, selectedCid) {
                        detail.pages.indexOfFirst { it.cid == selectedCid }
                    }
                    val currentPartTitle = detail.pages.getOrNull(selectedPartIndex)?.let { part ->
                        part.title.ifBlank { "第 ${part.index} P" }
                    }.orEmpty()
                    CollapsibleSelectionCard(
                        title = "视频选集",
                        nowPlaying = currentPartTitle,
                        countLabel = "${(selectedPartIndex + 1).coerceAtLeast(1)}/${detail.pages.size}",
                        expanded = partsExpanded,
                        onExpandedChange = onPartsExpandedChange,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        if (partsLayout == DetailPartsLayout.HORIZONTAL) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                VideoPartsHorizontalRow(
                                    pages = detail.pages,
                                    selectedIndex = selectedPartIndex,
                                    downloadedCids = downloadedCids,
                                    onSelectPart = onSelectPart,
                                    cardContainerColor = nestedBlockColor(),
                                    horizontalPadding = 0.dp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    Text(
                                        text = "共${detail.pages.size}集 ›",
                                        fontSize = 12.sp,
                                        color = COUITheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(SquircleShape(6.dp))
                                            .clickable(onClick = onOpenParts)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        } else {
                            VerticalSelectionList(
                                resetKey = detail.bvid,
                                count = detail.pages.size,
                                selectedIndex = selectedPartIndex,
                                itemKey = { index -> "${detail.pages[index].cid}-$index" },
                            ) { index ->
                                val part = detail.pages[index]
                                PartRow(
                                    part = part,
                                    selected = index == selectedPartIndex,
                                    downloaded = part.cid in downloadedCids,
                                    onClick = { onSelectPart(index) },
                                )
                            }
                        }
                    }
                }
            }

            hasCollection -> {
                item(key = "collection-section") {
                    val selectedEpisodeIndex = remember(collection.episodes, detail.bvid, selectedCid) {
                        collection.episodes.indexOfFirst { ep ->
                            ep.bvid == detail.bvid && (ep.cid <= 0L || ep.cid == selectedCid)
                        }
                    }
                    SeasonCompactCard(
                        resetKey = detail.bvid,
                        collection = collection,
                        selectedEpisodeIndex = selectedEpisodeIndex,
                        expanded = collectionExpanded,
                        onExpandedChange = onCollectionExpandedChange,
                        onSelectEpisode = onSelectEpisode,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    if (showTopDivider && (visibleRelated.isNotEmpty() || isRelatedLoading)) {
        item(key = "divider") {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = COUITheme.colorScheme.dividerLine,
            )
        }
    }

    if (visibleRelated.isNotEmpty()) {
        if (showTopDivider) {
            item(key = "related-title") {
                Text(
                    text = "其他推荐视频",
                    style = COUITheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { alpha = relatedAlpha() },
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
            Box(
                Modifier
                    .padding(horizontal = 16.dp)
                    .graphicsLayer {
                        val a = relatedAlpha()
                        alpha = a
                        if (a < 0.999f) {
                            val s = 0.975f + 0.025f * a
                            scaleX = s
                            scaleY = s
                            translationY = (1f - a) * 8.dp.toPx()
                        }
                    },
            ) {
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
                        .padding(horizontal = 16.dp)
                        .width(96.dp)
                        .height(15.dp)
                        .shimmerPlaceholder(CircleShape, shimmerProgress, shimmerColors),
                )
            }
        }
        items(4, key = { "related-skeleton-$it" }, contentType = { "related-skeleton" }) { index ->
            Box(Modifier.padding(horizontal = 16.dp)) {
                RelatedVideoSkeletonRow(
                    shortSecondLine = index % 2 == 1,
                    shimmerProgress = shimmerProgress,
                    shimmerColors = shimmerColors,
                    showCardFrame = showCardFrame,
                )
            }
        }
    }
}

@Composable
private fun VideoPartsHorizontalSection(
    pages: List<VideoPart>,
    selectedIndex: Int,
    downloadedCids: Set<Long>,
    onSelectPart: (Int) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentTitle = pages.getOrNull(selectedIndex)?.let { part ->
        part.title.ifBlank { "第 ${part.index} P" }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SelectionStripHeader(
            title = "视频选集",
            nowPlaying = currentTitle,
            actionText = "共${pages.size}集",
            onActionClick = onOpenAll,
            horizontalPadding = 16.dp,
        )
        VideoPartsHorizontalRow(
            pages = pages,
            selectedIndex = selectedIndex,
            downloadedCids = downloadedCids,
            onSelectPart = onSelectPart,
        )
    }
}

@Composable
private fun VideoPartsHorizontalRow(
    pages: List<VideoPart>,
    selectedIndex: Int,
    downloadedCids: Set<Long>,
    onSelectPart: (Int) -> Unit,
    cardContainerColor: Color = COUITheme.colorScheme.surfaceContainer,
    horizontalPadding: Dp = 16.dp,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0),
    )
    LaunchedEffect(selectedIndex, pages.size) {
        if (selectedIndex in pages.indices) {
            val visible = listState.layoutInfo.visibleItemsInfo
            val fullyVisible = visible.any { item ->
                item.index == selectedIndex &&
                    item.offset >= 0 &&
                    item.offset + item.size <= listState.layoutInfo.viewportEndOffset
            }
            if (!fullyVisible) {
                listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
            }
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            items = pages,
            key = { index, item -> "${item.cid}-$index" },
        ) { index, part ->
            val selected = index == selectedIndex
            val title = part.title.ifBlank { "第 ${part.index} P" }
            HorizontalSelectionCard(
                title = title,
                badgeText = "${index + 1}",
                selected = selected,
                downloaded = part.cid in downloadedCids,
                containerColor = cardContainerColor,
                onClick = { if (!selected) onSelectPart(index) },
            )
        }
    }
}

@Composable
private fun SeasonCompactCard(
    resetKey: Any?,
    collection: VideoCollection,
    selectedEpisodeIndex: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectEpisode: (VideoEpisode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val count = collection.episodes.size
    val displayIndex = (selectedEpisodeIndex + 1).coerceIn(1, count.coerceAtLeast(1))
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SquircleShape(6.dp))
            .background(scheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onExpandedChange(!expanded) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "合集：${collection.title.ifBlank { "合集" }}",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            SelectionWaveIcon(color = scheme.primary)
            Text(
                text = "$displayIndex/$count",
                style = COUITheme.textStyles.footnote2.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.onSurfaceSecondary,
            )
            ExpandArrow(expanded = expanded)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220, easing = COUIOutEase), expandFrom = Alignment.Top) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180, easing = COUIOutEase), shrinkTowards = Alignment.Top) + fadeOut(tween(120)),
        ) {
            VerticalSelectionList(
                resetKey = resetKey,
                count = count,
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
}

@Composable
private fun CollapsibleSelectionCard(
    title: String,
    nowPlaying: String,
    countLabel: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SquircleShape(10.dp))
            .background(scheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onExpandedChange(!expanded) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                text = if (nowPlaying.isNotBlank()) "正在播放：$nowPlaying" else "",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = scheme.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = countLabel,
                style = COUITheme.textStyles.footnote2.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.primary,
            )
            ExpandArrow(expanded = expanded)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220, easing = COUIOutEase), expandFrom = Alignment.Top) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180, easing = COUIOutEase), shrinkTowards = Alignment.Top) + fadeOut(tween(120)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SelectionModePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Text(
        text = text,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        color = if (selected) scheme.onPrimary else scheme.onSurfaceSecondary,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) scheme.primary else nestedBlockColor())
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun VerticalSelectionList(
    resetKey: Any?,
    count: Int,
    selectedIndex: Int,
    itemKey: (Int) -> Any,
    itemContent: @Composable (Int) -> Unit,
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

@Composable
private fun PartsDialog(
    pages: List<VideoPart>,
    selectedCid: Long,
    downloadedCids: Set<Long>,
    onSelectPart: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedIndex = remember(pages, selectedCid) {
        pages.indexOfFirst { it.cid == selectedCid }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0),
    )
    var pendingIndex by remember { mutableStateOf<Int?>(null) }

    PlayerModalHost(
        inlineInStage = false,
        onDismiss = {
            val picked = pendingIndex
            pendingIndex = null
            if (picked != null) onSelectPart(picked) else onDismiss()
        },
    ) {
        val dismiss = LocalDismissState.current ?: onDismiss
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = "视频选集（${pages.size}）",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = COUITheme.textStyles.footnote1,
                color = COUITheme.colorScheme.onSurfaceSecondary,
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = SELECTION_LIST_MAX_HEIGHT)
                    .scrollEndHaptic(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(
                    items = pages,
                    key = { index, item -> "dialog-part-${item.cid}-$index" },
                ) { index, part ->
                    val selected = part.cid == selectedCid
                    PartRow(
                        part = part,
                        selected = selected,
                        downloaded = part.cid in downloadedCids,
                        onClick = {
                            if (!selected) {
                                pendingIndex = index
                            }
                            dismiss()
                        },
                    )
                }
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
