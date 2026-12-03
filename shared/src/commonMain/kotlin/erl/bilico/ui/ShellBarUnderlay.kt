package erl.bilico.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import erl.bilico.data.settings.HomeTabType
import erl.bilico.feature.dynamic.DynamicFilters
import erl.bilico.feature.dynamic.DynamicScrollStates
import erl.bilico.feature.feed.FeedScrollStates
import erl.bilico.ui.components.BiliSegmentTabRow
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.LocalScrollToTopController
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBar
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import kotlin.math.roundToInt

/**
 * 首页常驻顶栏材质：有分段胶囊时走一块连续的 [TwoRowTopAppBar] 玻璃（第一行留空给标题行的
 * 搜索框叠上来，第二行是标准 40dp 通栏胶囊）；没有分段时退回单行 [AppBarSurface]。
 *
 * 整条栏随标题行折叠上移 `collapsed × 44dp × 当前页权重`，让胶囊在滚动后吸到状态栏下沿。
 * 页面自己录了 `layerBackdrop`，所以材质一律 `platformRenderer = false`。
 */
@Composable
internal fun MainBarUnderlay(
    tab: Int,
    loggedIn: Boolean,
    collapsed: () -> Float,
    feedTabs: List<HomeTabType>,
    feedTabLabels: List<String>,
    feedPager: PagerState,
    feedScrollStates: FeedScrollStates,
    onSegment: (Int) -> Unit,
    dynamicPager: PagerState,
    dynamicScrollStates: DynamicScrollStates,
    meListState: LazyListState,
    onDynamicFilter: (Int) -> Unit,
    onFeedReselect: () -> Unit,
    onDynamicReselect: () -> Unit,
    onDoubleTap: () -> Unit,
    searchExpanded: Boolean,
    panelCovering: Boolean,
    bounds: TopBarBounds,
    modifier: Modifier = Modifier,
    /** 列表滚动像素所在的密度；本组件通常挂在钉住密度里，需要页面密度来换算渐显距离。 */
    scrollDensity: Density = LocalDensity.current,
) {
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pageBarHeight = statusBarTop + TitleRowHeight
    val titleHeightPx = with(density) { TitleRowHeight.toPx() }
    val contentGap = AppBarBlurOverlayDefaults.ExtraHeight + 4.dp
    val doubleTap = Modifier.pointerInput(onDoubleTap) {
        detectTapGestures(onDoubleTap = { onDoubleTap() })
    }
    val feedWeight = animateFloatAsState(if (tab == 0) 1f else 0f, tween(MainTabFadeMillis), label = "mainBarFeedWeight")
    val dynamicWeight = animateFloatAsState(if (tab == 1) 1f else 0f, tween(MainTabFadeMillis), label = "mainBarDynamicWeight")
    val meWeight = animateFloatAsState(if (tab == 2) 1f else 0f, tween(MainTabFadeMillis), label = "mainBarMeWeight")

    val feedHasTabs = feedTabs.size > 1
    val singleRowFeed = !feedHasTabs && (tab == 0 || feedWeight.value > 0.001f)
    val singleRowDynamic = !loggedIn && (tab == 1 || dynamicWeight.value > 0.001f)
    val singleRowMe = tab == 2 || meWeight.value > 0.001f
    val reportSingleRow = (!feedHasTabs && tab == 0) || (!loggedIn && tab == 1) || tab == 2

    val feedAlpha: () -> Float = {
        twoRowPagerScrollAlpha(
            pagerState = feedPager,
            pageCount = feedTabs.size,
            density = scrollDensity,
            contentGap = contentGap,
        ) { idx ->
            feedTabs.getOrNull(idx)?.let { feedScrollStates.stateFor(it).topBarScrollPx() } ?: 0f
        }
    }
    val dynamicAlpha: () -> Float = {
        twoRowPagerScrollAlpha(
            pagerState = dynamicPager,
            pageCount = DynamicFilters.size,
            density = scrollDensity,
            contentGap = contentGap,
        ) { idx ->
            DynamicFilters.getOrNull(idx)?.first?.let(dynamicScrollStates::scrollPxFor) ?: 0f
        }
    }
    val meAlpha: () -> Float = {
        AppBarBlurOverlayDefaults.scrollAlpha(meListState.topBarScrollPx(), scrollDensity)
    }
    // 只有一个分类时没有第二行，单行顶栏直接跟那一个列表的滚动走。
    val singleFeedAlpha: () -> Float = {
        val scrolled = feedTabs.firstOrNull()?.let { feedScrollStates.stateFor(it).topBarScrollPx() } ?: 0f
        AppBarBlurOverlayDefaults.scrollAlpha(scrolled, scrollDensity)
    }

    Box(modifier) {
        if (singleRowFeed || singleRowDynamic || singleRowMe) {
            AppBarSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (reportSingleRow) Modifier.reportTopBarBottom(bounds) else Modifier),
                containerColor = pageContainerColor(),
                scrollFraction = {
                    ((if (singleRowFeed) feedWeight.value * singleFeedAlpha() else 0f) +
                        (if (singleRowMe) meWeight.value * meAlpha() else 0f)).coerceIn(0f, 1f)
                },
                // 页面自己录了 layerBackdrop，系统窗口材质会把自身输出采样回去。
                platformRenderer = false,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(pageBarHeight)
                        .then(doubleTap),
                )
            }
        }

        if (feedHasTabs && (tab == 0 || feedWeight.value > 0.001f)) {
            CompositionLocalProvider(
                LocalEdgeToEdge provides true,
                LocalScrollToTopController provides null,
            ) {
                TwoRowTopAppBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, -(collapsed() * titleHeightPx * feedWeight.value).roundToInt()) }
                        .then(if (panelCovering) Modifier.clearAndSetSemantics {} else Modifier)
                        .then(if (panelCovering) Modifier else Modifier.reportTopBarBottom(bounds)),
                    firstRowHeight = TitleRowHeight,
                    secondRowHeight = TabRowDefaults.TabRowWithContourHeight,
                    containerColor = pageContainerColor(),
                    backdrop = LocalBackdrop.current,
                    scrollFraction = { (feedWeight.value * feedAlpha()).coerceIn(0f, 1f) },
                    platformRenderer = false,
                    secondRow = {
                        SegmentRow(
                            visible = !searchExpanded,
                            labels = feedTabLabels,
                            selectedIndex = feedPager.targetPage,
                            onSelected = onSegment,
                            onReselected = onFeedReselect,
                        )
                    },
                ) {
                    Box(Modifier.fillMaxSize().then(doubleTap))
                }
            }
        }

        if (loggedIn && (tab == 1 || dynamicWeight.value > 0.001f)) {
            CompositionLocalProvider(
                LocalEdgeToEdge provides true,
                LocalScrollToTopController provides null,
            ) {
                TwoRowTopAppBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, -(collapsed() * titleHeightPx * dynamicWeight.value).roundToInt()) }
                        .then(if (panelCovering) Modifier.clearAndSetSemantics {} else Modifier),
                    firstRowHeight = TitleRowHeight,
                    secondRowHeight = TabRowDefaults.TabRowWithContourHeight,
                    containerColor = pageContainerColor(),
                    backdrop = LocalBackdrop.current,
                    scrollFraction = { (dynamicWeight.value * dynamicAlpha()).coerceIn(0f, 1f) },
                    platformRenderer = false,
                    secondRow = {
                        AnimatedVisibility(
                            visible = !searchExpanded,
                            enter = fadeIn(animationSpec = tween(200)),
                            exit = fadeOut(animationSpec = tween(150)),
                        ) {
                            BiliSegmentTabRow(
                                tabs = DynamicFilters.map { it.second },
                                selectedTabIndex = dynamicPager.targetPage
                                    .coerceIn(0, (DynamicFilters.size - 1).coerceAtLeast(0)),
                                onTabSelected = onDynamicFilter,
                                onTabReselected = { _: Int -> onDynamicReselect() },
                                backdrop = LocalBackdrop.current,
                            )
                        }
                    },
                ) {
                    Box(Modifier.fillMaxSize().then(doubleTap))
                }
            }
        }
    }
}

/** 第二行的标准通栏胶囊：40dp 高，30dp 渐隐下只显示它自己，不再另铺一条底色。 */
@Composable
private fun SegmentRow(
    visible: Boolean,
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    onReselected: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(200)),
        exit = fadeOut(animationSpec = tween(150)),
    ) {
        BiliSegmentTabRow(
            tabs = labels,
            selectedTabIndex = selectedIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0)),
            onTabSelected = onSelected,
            onTabReselected = { _: Int -> onReselected() },
            backdrop = LocalBackdrop.current,
        )
    }
}
