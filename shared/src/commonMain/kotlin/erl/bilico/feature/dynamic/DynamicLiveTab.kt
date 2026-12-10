package erl.bilico.feature.dynamic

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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.rememberHorizontalSafePadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.feature.feed.feedSegmentRowHeight
import erl.bilico.feature.live.LiveListViewModel
import erl.bilico.feature.live.LiveRoomCard
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshHoldMillis
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.pageContainerColor
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.FullPagePullToRefresh
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

/**
 * 动态页的「直播」筛选：只看关注的主播里当前在播的那批。
 *
 * 数据来自直播关注列表接口，和动态流没有关系，所以走独立的分页 ViewModel，
 * 但列表外壳、下拉刷新与顶栏折叠规则跟动态流保持一致。
 */
@Composable
internal fun DynamicLiveTab(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    active: Boolean,
    onCollapse: (Float) -> Unit,
    refreshTick: Int,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val viewModel: LiveListViewModel = viewModel(key = "dynamic-live") {
        LiveListViewModel(container.live, following = true)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    BindScrollToTop(gridState, enabled = active)
    val scope = rememberCoroutineScope()
    val pullState = rememberFullPagePullToRefreshState()
    val titleHeightPx = with(LocalDensity.current) { TitleRowHeight.toPx() }
    val showSkeleton = state.isInitialLoading && state.items.isEmpty()

    LaunchedEffect(gridState, active, showSkeleton) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            if (showSkeleton) {
                0f
            } else {
                val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
                when {
                    first == null -> {
                        if (gridState.firstVisibleItemIndex > 0) titleHeightPx
                        else gridState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, titleHeightPx)
                    }
                    first.index > 0 -> titleHeightPx
                    else -> (-first.offset.y).toFloat().coerceIn(0f, titleHeightPx)
                }
            }
        }
            .distinctUntilChanged()
            .collect(onCollapse)
    }
    LaunchedEffect(gridState, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val current = viewModel.state.value
                val size = current.items.size
                if (lastVisible != null && size > 0 && !current.isEnd && lastVisible >= size - 4) {
                    viewModel.loadMore()
                }
            }
    }

    val segmentTop = topInset + 8.dp

    // 双击「直播」筛选或双击顶栏：直接停在被下拉位置刷新，回顶对齐该位置，刷新完再回顶。
    // 切走底栏会把这一页拆掉。进来时先记住当时的计数，回来重组不会把上次那次再刷一遍。
    val refreshBaseline = remember { mutableIntStateOf(refreshTick) }
    LaunchedEffect(refreshTick) {
        if (refreshTick == refreshBaseline.intValue || !active) return@LaunchedEffect
        pullState.snapToRefreshing { viewModel.refresh() }
        if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
            if (gridState.firstVisibleItemIndex > 6) {
                gridState.scrollToItem(6)
            }
            gridState.animateScrollToItem(0)
        }
    }

    val columns = adaptiveGridColumns(LocalScreenConfig.current, portraitColumns = 2, minCardWidthDp = 240)
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    FullPagePullToRefresh(
        isRefreshing = state.isRefreshing,
        onRefresh = {
            scope.launch {
                if (gridState.firstVisibleItemIndex > 0) gridState.scrollToItem(0)
                viewModel.refresh()
            }
        },
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        // 和网格一样让出分段胶囊高度，刷新球才不会被胶囊压住。
        contentPadding = PaddingValues(top = segmentTop + feedSegmentRowHeight()),
        colors = fullPagePullToRefreshColors(backgroundColor = pageContainerColor()),
        refreshTexts = FullPageRefreshTexts,
        completeHoldDurationMillis = FullPageRefreshHoldMillis,
    ) {
        val startPad = 12.dp + safePadding.calculateLeftPadding(layoutDirection)
        val topPad = segmentTop + feedSegmentRowHeight()
        val endPad = 12.dp + safePadding.calculateRightPadding(layoutDirection)
        val bottomPad = 66.dp + navBottomPadding()
        SkeletonRevealContainer(
            showSkeleton = showSkeleton,
            resetKey = "dynamic-live",
            modifier = Modifier.fillMaxSize(),
            skeleton = {
                DynamicLiveGridSkeleton(
                    columns = columns,
                    startPad = startPad,
                    topPad = topPad,
                    endPad = endPad,
                    bottomPad = bottomPad,
                )
            },
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = startPad,
                    top = topPad,
                    end = endPad,
                    bottom = bottomPad,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.items.isEmpty() && !state.isInitialLoading) {
                    item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth()) {
                            if (state.error != null) {
                                ErrorState(state.error.orEmpty()) {
                                    scope.launch { viewModel.refresh() }
                                }
                            } else {
                                EmptyState("关注的主播暂时都没在播")
                            }
                        }
                    }
                }
                items(
                    items = state.items,
                    key = { it.roomId },
                    contentType = { "dynamic-live-card" },
                ) { room ->
                    LiveRoomCard(room = room, onClick = { nav.push(Route.LiveRoom(room.roomId)) })
                }
                if (state.items.isNotEmpty()) {
                    item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                state.isLoadingMore -> LoadingState(verticalPadding = 16.dp, compact = true)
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
}
