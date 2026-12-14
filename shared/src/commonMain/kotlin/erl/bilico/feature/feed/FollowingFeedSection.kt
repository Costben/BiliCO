package erl.bilico.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.model.DynamicItemUi
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.repository.DynamicFeedType
import erl.bilico.data.repository.DynamicRepository
import erl.bilico.data.session.SessionRepository
import erl.bilico.data.util.Formatters
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.quantizeCoverWidthPx
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.ui.LocalTopBarBounds
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.asRowScrollState
import erl.bilico.ui.attachToRow
import erl.bilico.ui.components.BiliFullPagePullToRefresh
import erl.bilico.ui.components.DoubleTapRefreshEffect
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.awaitChoreographyAndSpin
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.expandOrigin
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.rememberExpandOrigin
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FollowingFeedUiState(
    val items: List<FeedVideo> = emptyList(),
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isEnd: Boolean = false,
    val error: String? = null,
)

class FollowingFeedViewModel(
    private val repository: DynamicRepository,
    private val session: SessionRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(FollowingFeedUiState())
    val state: StateFlow<FollowingFeedUiState> = _state.asStateFlow()

    private var offset = ""
    private var baseline = ""
    private var inFlight = false
    private var generation = 0

    init {
        if (session.isLoggedIn()) {
            initialLoad()
        }
    }

    fun onLoginStateChanged(loggedIn: Boolean) {
        if (!loggedIn) {
            generation++
            inFlight = false
            offset = ""
            baseline = ""
            _state.value = FollowingFeedUiState()
            return
        }
        if (_state.value.items.isEmpty() && !inFlight) {
            initialLoad()
        }
    }

    private fun initialLoad() {
        _state.update { it.copy(isInitialLoading = true, isRefreshing = false, error = null) }
        load(firstPage = true)
    }

    fun refresh(
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        if (!session.isLoggedIn()) return
        _state.update { it.copy(isInitialLoading = false, isRefreshing = true) }
        if (inFlight) return
        _state.update { it.copy(error = null) }
        load(
            firstPage = true,
            minimumSpinMillis = minimumSpinMillis,
            minAfterBarrierMillis = minAfterBarrierMillis,
            waitBeforeCommit = waitBeforeCommit,
        )
    }

    fun loadMore() {
        val current = _state.value
        if (!session.isLoggedIn() || inFlight || current.isEnd || current.items.isEmpty()) return
        _state.update { it.copy(isLoadingMore = true) }
        load(firstPage = false)
    }

    private fun load(
        firstPage: Boolean,
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        inFlight = true
        val startedAt = currentTimeMillis()
        val requestGeneration = generation
        val requestOffset = if (firstPage) "" else offset
        val requestBaseline = if (firstPage) "" else baseline
        viewModelScope.launch {
            val result = repository.feed(DynamicFeedType.VIDEO, requestOffset, requestBaseline)
            if (firstPage && requestGeneration == generation && _state.value.isRefreshing) {
                awaitChoreographyAndSpin(startedAt, minimumSpinMillis, minAfterBarrierMillis, waitBeforeCommit)
            }
            result
                .onSuccess { page ->
                    if (requestGeneration != generation) return@onSuccess
                    offset = page.offset
                    baseline = page.baseline
                    val videos = page.items.mapNotNull { it.toFollowingFeedVideo() }
                    _state.update { current ->
                        val nextItems = if (firstPage) {
                            videos.distinctBy { it.bvid }
                        } else {
                            (current.items + videos).distinctBy { it.bvid }
                        }
                        current.copy(
                            items = nextItems,
                            isInitialLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            isEnd = !page.hasMore || page.items.isEmpty(),
                            error = null,
                        )
                    }
                }
                .onFailure { error ->
                    if (requestGeneration != generation) return@onFailure
                    _state.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            error = if (firstPage) error.message ?: "关注视频加载失败" else it.error,
                        )
                    }
                }
            inFlight = false
        }
    }
}

private fun DynamicItemUi.toFollowingFeedVideo(): FeedVideo? {
    val card = video ?: return null
    return FeedVideo(
        bvid = card.bvid,
        aid = card.aid,
        title = card.title.ifBlank { title }.ifBlank { content },
        cover = card.cover,
        upName = authorName,
        upMid = authorMid,
        upFace = authorFace,
        playCount = 0L,
        durationSec = 0,
        playCountText = card.playText,
        danmakuText = card.danmakuText,
        durationText = card.durationText,
        isFollowed = true,
        officialType = authorOfficialType,
        aspect = card.aspect,
    )
}

/** 首页「关注」分段：按时间展示已关注 UP 主发布的最新视频。 */
@Composable
internal fun FollowingFeedSection(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    listState: LazyGridState,
    active: Boolean,
    onCollapse: (Float) -> Unit,
    refreshTick: Int,
    pullTopInset: Dp = topInset,
) {
    BindScrollToTop(listState, enabled = active)
    val account by container.session.account.collectAsStateWithLifecycle()
    val loggedIn = account != null
    val viewModel: FollowingFeedViewModel = viewModel {
        FollowingFeedViewModel(container.dynamic, container.session)
    }
    LaunchedEffect(loggedIn) { viewModel.onLoginStateChanged(loggedIn) }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val blocks by container.blocks.snapshot.collectAsStateWithLifecycle()
    val visibleItems = remember(state.items, blocks) {
        state.items.filter { blocks.shouldShowFeedVideo(it) }
    }
    val scope = rememberCoroutineScope()
    val pullState = rememberFullPagePullToRefreshState()
    val density = LocalDensity.current
    val screenConfig = LocalScreenConfig.current
    val screenWidthDp = screenConfig.screenWidthDp
    val coverAspect by container.settings.feed.coverAspect.collectAsStateWithLifecycle()
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val generalColumns by container.settings.feed.columns.collectAsStateWithLifecycle()
    val foldableColumns by container.settings.feed.foldableColumns.collectAsStateWithLifecycle()
    val preferredColumns = if (foldableMode && screenConfig.maxScreenWidthDp >= WideScreenMinWidthDp) {
        foldableColumns
    } else {
        generalColumns
    }
    val columns = adaptiveGridColumns(
        screenConfig = screenConfig,
        portraitColumns = preferredColumns,
        minCardWidthDp = if (preferredColumns <= 1) 420 else 280,
        maxColumns = 4,
    )
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    val gridSpacing = when {
        columns >= 4 -> 6.dp
        columns == 3 -> 8.dp
        else -> 10.dp
    }
    val coverWidthPx = remember(screenWidthDp, density, columns, gridSpacing) {
        val totalGap = 24.dp + gridSpacing * (columns - 1)
        val maxPx = if (columns <= 1) 1080 else 640
        val raw = with(density) { ((screenWidthDp.dp - totalGap) / columns.toFloat()).roundToPx() }
            .coerceIn(1, maxPx)
        quantizeCoverWidthPx(raw)
    }
    val coverHeightPx = remember(coverWidthPx, coverAspect) {
        (coverWidthPx / coverAspect.ratio).toInt()
    }
    val titleHeightPx = with(density) { TitleRowHeight.toPx() }

    LaunchedEffect(listState, active, loggedIn) {
        if (!active) return@LaunchedEffect
        if (!loggedIn) {
            onCollapse(0f)
            return@LaunchedEffect
        }
        snapshotFlow {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            if (first == null || first.index > 0) titleHeightPx
            else (-first.offset.y).toFloat().coerceIn(0f, titleHeightPx)
        }
            .distinctUntilChanged()
            .collect(onCollapse)
    }

    DoubleTapRefreshEffect(
        refreshTick = refreshTick,
        active = active,
        enabled = loggedIn,
        pullState = pullState,
        isRefreshing = { viewModel.state.value.isRefreshing },
        isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        scrollNearTopAndAnimate = {
            if (listState.firstVisibleItemIndex > 6) listState.scrollToItem(6)
            listState.animateScrollToItem(0)
        },
        onStartRefresh = { minSpin, postBarrier, barrier ->
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
    )

    val visibleCountState = rememberUpdatedState(visibleItems.size)
    LaunchedEffect(listState, loggedIn, columns) {
        if (!loggedIn) return@LaunchedEffect
        val prefetchThreshold = maxOf(6, columns * 3)
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index to visibleCountState.value
        }
            .distinctUntilChanged()
            .collect { (lastVisible, size) ->
                if (lastVisible != null && size > 0 && lastVisible >= size - prefetchThreshold) {
                    viewModel.loadMore()
                }
            }
    }

    if (!loggedIn) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset, bottom = 66.dp + navBottomPadding()),
            contentAlignment = Alignment.Center,
        ) {
            EmptyState(
                text = "登录后查看关注 UP 主的视频",
                action = {
                    TextButton(text = "去登录", onClick = { nav.popToMe() })
                },
            )
        }
        return
    }

    val rowScrollState = remember(listState) { listState.asRowScrollState() }
    val topBar = LocalTopBarBounds.current
    BiliFullPagePullToRefresh(
        isRefreshing = state.isRefreshing,
        onRefreshWithBarrier = { minSpin, postBarrier, barrier ->
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        contentPadding = PaddingValues(top = pullTopInset),
        colors = fullPagePullToRefreshColors(backgroundColor = pageContainerColor()),
        refreshTexts = FullPageRefreshTexts,
    ) {
        LazyVerticalGrid(
            state = listState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize().scrollEndHaptic(),
            contentPadding = PaddingValues(
                start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
                top = topInset,
                end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
                bottom = 66.dp + navBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
            verticalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            if (visibleItems.isEmpty()) {
                item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
                    when {
                        state.isInitialLoading -> LoadingState()
                        state.error != null -> ErrorState(state.error.orEmpty()) { viewModel.refresh() }
                        else -> EmptyState("暂时没有关注 UP 主的新视频")
                    }
                }
            }

            items(
                items = visibleItems,
                key = { it.bvid },
                contentType = { "following-card" },
            ) { video ->
                val origin = rememberExpandOrigin()
                SideEffect {
                    origin.attachToRow(rowScrollState, video.bvid, topBar)
                }
                FeedCard(
                    video = video,
                    aspect = coverAspect,
                    coverWidthPx = coverWidthPx,
                    coverHeightPx = coverHeightPx,
                    columns = columns,
                    modifier = Modifier.expandOrigin(origin),
                    onOpen = {
                        nav.push(
                            Route.Video(
                                bvid = video.bvid,
                                cover = Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx),
                                initialAspect = VideoAspectCache.resolve(video.bvid, video.aspect),
                            ),
                            origin,
                        )
                    },
                    onWatchLater = rememberWatchLaterAction(container, video),
                )
            }

            if (visibleItems.isNotEmpty()) {
                item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when {
                            state.isLoadingMore -> LoadingState()
                            state.isEnd -> Text(
                                text = "没有更多了",
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
