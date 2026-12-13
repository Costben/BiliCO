package erl.bilico.feature.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.rememberHorizontalSafePadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.components.BiliFullPagePullToRefresh
import erl.bilico.ui.components.DoubleTapRefreshEffect
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.pageContainerColor
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

@Composable
fun LiveListScreen(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    refreshTick: Int,
    gridState: LazyGridState = rememberLazyGridState(),
    active: Boolean = true,
    onCollapse: ((Float) -> Unit)? = null,
    pullTopInset: Dp = topInset,
) {
    BindScrollToTop(gridState, enabled = active)
    val viewModel: LiveListViewModel = viewModel { LiveListViewModel(container.live) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val pullState = rememberFullPagePullToRefreshState()
    val titleHeightPx = with(LocalDensity.current) { TitleRowHeight.toPx() }

    // 顶上这一条胶囊的高度要一起让出去，否则第一排卡会钻到胶囊底下。
    val contentTop = topInset

    // 嵌在推荐页里时，滚动要把顶栏一起折起来。
    LaunchedEffect(gridState, onCollapse) {
        val report = onCollapse ?: return@LaunchedEffect
        snapshotFlow {
            val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
            if (first == null || first.index > 0) titleHeightPx
            else (-first.offset.y).toFloat().coerceIn(0f, titleHeightPx)
        }
            .distinctUntilChanged()
            .collect(report)
    }

    DoubleTapRefreshEffect(
        refreshTick = refreshTick,
        active = active,
        pullState = pullState,
        isRefreshing = { viewModel.state.value.isRefreshing },
        isAtTop = { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 },
        scrollNearTopAndAnimate = {
            if (gridState.firstVisibleItemIndex > 6) {
                gridState.scrollToItem(6)
            }
            gridState.animateScrollToItem(0)
        },
        onStartRefresh = { minSpin, postBarrier, barrier ->
            viewModel.refresh(
                minimumSpinMillis = minSpin,
                minAfterBarrierMillis = postBarrier,
                waitBeforeCommit = barrier,
            )
        },
    )

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val size = viewModel.state.value.items.size
                if (lastVisible != null && size > 0 && lastVisible >= size - 4) {
                    viewModel.loadMore()
                }
            }
    }

    val columns = adaptiveGridColumns(LocalScreenConfig.current, portraitColumns = 2, minCardWidthDp = 240)
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    BiliFullPagePullToRefresh(
        isRefreshing = state.isRefreshing,
        onRefreshWithBarrier = { minSpin, postBarrier, barrier ->
            if (gridState.firstVisibleItemIndex > 0) {
                scope.launch { gridState.scrollToItem(0) }
            }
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
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize().scrollEndHaptic(),
            contentPadding = PaddingValues(
                start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
                top = contentTop + 12.dp,
                end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
                bottom = 66.dp + navBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.items.isEmpty()) {
                item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth()) {
                        when {
                            state.isInitialLoading -> LoadingState()
                            state.error != null -> ErrorState(state.error.orEmpty()) {
                                scope.launch { viewModel.refresh() }
                            }

                            else -> EmptyState("暂时没有直播")
                        }
                    }
                }
            }
            items(
                items = state.items,
                key = { it.roomId },
                contentType = { "live-card" },
            ) { room ->
                LiveRoomCard(room = room, onClick = { nav.push(Route.LiveRoom(room.roomId)) })
            }
            if (state.items.isNotEmpty() && state.isLoadingMore) {
                item(key = "loading-more", span = { GridItemSpan(maxLineSpan) }) {
                    LoadingState()
                }
            }
        }
    }
}
