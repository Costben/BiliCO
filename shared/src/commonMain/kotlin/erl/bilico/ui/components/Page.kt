package erl.bilico.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.adaptiveGridColumns
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.platform.rememberSingleColumnHorizontalPadding
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.PublishVerticalRailTopButtons
import erl.bilico.ui.backRailButton
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import erl.bilico.ui.rememberGridTopBarScrollBehavior
import erl.bilico.ui.rememberListTopBarScrollBehavior
import erl.bilico.ui.twoRowBarContentTop
import erl.bilico.ui.twoRowPagerScrollAlpha
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.LocalPlatformAppBarMaterialEnabled
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TwoRowSegmentTopAppBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * 二级页的统一外壳：玻璃顶栏 + 铺到屏幕边缘的列表。
 *
 * 列表录进 backdrop，顶栏浮在上面采样它做渐变模糊；末项靠 contentPadding 抬到导航条之上。
 * 页面内容全部以列表项给出，滚动时顶栏才有东西可采。
 *
 * 顶栏默认走窗口级材质（ColorOS 的系统模糊）。页面里有会开关 backdrop 录制的弹层时——
 * 菜单、对话框——系统会在录制停止后丢几帧模糊，看起来就是顶栏闪一下；这种页面传
 * [platformBarMaterial] = false，改用 COUI 自己的引擎采样 [backdrop]，不会掉。
 */
@Composable
fun SecondaryPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    listState: LazyListState = rememberLazyListState(),
    actions: @Composable RowScope.() -> Unit = {},
    topBar: (@Composable () -> Unit)? = null,
    platformBarMaterial: Boolean = true,
    refreshing: Boolean? = null,
    onRefresh: (() -> Unit)? = null,
    // 调用方要把底栏之类的浮层也磨砂时，传自己的 backdrop 进来，让它们采到的是同一份列表。
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    // 底栏浮在列表上时，列表要多留出它那一份高度，末条消息才不会被压住。
    contentBottomPadding: Dp? = null,
    content: LazyListScope.() -> Unit,
) {
    val pageColor = pageContainerColor()
    val defaultBottomPadding = 24.dp + navBottomPadding()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val glassExtraHeight = if (subtitle.isNotBlank()) 32.dp else AppBarBlurOverlayDefaults.ExtraHeight
    val contentTop = glassBarContentTop(topBarHeight, 10.dp) +
        if (subtitle.isNotBlank()) 14.dp else 0.dp
    val scrollBehavior = rememberListTopBarScrollBehavior(listState)

    BindScrollToTop(listState)

    Box(modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, backdrop)
                .background(pageColor)
        ) {
            val list: @Composable (userScrollEnabled: Boolean, useDefaultOverscroll: Boolean) -> Unit =
                { userScrollEnabled, useDefaultOverscroll ->
                    val horizontalPadding = rememberSingleColumnHorizontalPadding()
                    val direction = LocalLayoutDirection.current
                    val defaultOverscroll = if (useDefaultOverscroll) rememberOverscrollEffect() else null
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = userScrollEnabled,
                        overscrollEffect = defaultOverscroll,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .scrollEndHaptic(),
                        contentPadding = PaddingValues(
                            start = horizontalPadding.calculateLeftPadding(direction),
                            top = contentTop,
                            end = horizontalPadding.calculateRightPadding(direction),
                            bottom = contentBottomPadding ?: defaultBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                }
            if (onRefresh != null) {
                BiliFullPagePullToRefresh(
                    isRefreshing = refreshing == true,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = contentTop),
                    colors = fullPagePullToRefreshColors(backgroundColor = pageColor),
                    refreshTexts = FullPageRefreshTexts,
                    content = { list(true, true) },
                )
            } else {
                ShortListOverscrollHost(
                    listState = listState,
                    modifier = Modifier.fillMaxSize(),
                ) { listScrollEnabled ->
                    list(listScrollEnabled, false)
                }
            }
        }

        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
            LocalPlatformAppBarMaterialEnabled provides platformBarMaterial,
        ) {
            PinnedBarDensity {
                if (topBar != null) {
                    Box(Modifier.align(Alignment.TopCenter)) {
                        topBar()
                    }
                } else {
                    val railActive = LocalVerticalRailActive.current
                    PublishVerticalRailTopButtons(
                        ownerKey = "secondary_page_$title",
                        topButtons = listOf(backRailButton(onClick = onBack)),
                    )
                    SmallTopAppBar(
                        title = title,
                        modifier = Modifier.align(Alignment.TopCenter),
                        color = pageColor,
                        subtitle = subtitle,
                        showDivider = false,
                        gradientGlass = BlurEffectsEnabled,
                        gradientGlassExtraHeight = glassExtraHeight,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = { if (!railActive) BackIconButton(onClick = onBack) },
                        actions = actions,
                    )
                }
            }
        }
    }
}

@Composable
fun ShortListOverscrollHost(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (listScrollEnabled: Boolean) -> Unit,
) {
    val fallbackScrollState = rememberScrollableState { 0f }
    val fitsInViewport by remember(listState, enabled) {
        derivedStateOf { enabled && !listState.canScrollForward && !listState.canScrollBackward }
    }
    Box(
        modifier = modifier
            .overScrollVertical(nestedScrollToParent = false)
            .scrollable(
                state = fallbackScrollState,
                orientation = Orientation.Vertical,
                enabled = fitsInViewport,
                overscrollEffect = null,
            ),
    ) {
        content(!fitsInViewport)
    }
}
@Composable
fun SecondaryGridPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    content: LazyGridScope.() -> Unit,
) {
    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val scrollBehavior = rememberGridTopBarScrollBehavior(gridState)

    BindScrollToTop(gridState)

    Box(modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, backdrop)
                .background(pageColor)
        ) {
            val gridColumns = adaptiveGridColumns(LocalScreenConfig.current, portraitColumns = 2, minCardWidthDp = 180)
            val safePadding = rememberHorizontalSafePadding()
            val direction = LocalLayoutDirection.current
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(gridColumns),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = 12.dp + safePadding.calculateLeftPadding(direction),
                    top = glassBarContentTop(topBarHeight, 10.dp),
                    end = 12.dp + safePadding.calculateRightPadding(direction),
                    bottom = 24.dp + navBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }

        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                val railActive = LocalVerticalRailActive.current
                PublishVerticalRailTopButtons(
                    ownerKey = "secondary_grid_$title",
                    topButtons = listOf(backRailButton(onClick = onBack)),
                )
                SmallTopAppBar(
                    title = title,
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = pageColor,
                    showDivider = false,
                    gradientGlass = BlurEffectsEnabled,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = { if (!railActive) BackIconButton(onClick = onBack) },
                )
            }
        }
    }
}

/**
 * [SecondaryPage] 的横向分页版本，顶栏对齐 ColorOS 17「与电脑互联」双行分段样式：
 * 标题行（52dp）与 40dp 通栏胶囊共用同一块连续玻璃，内容按页左右滑动。
 *
 * 顶栏直接走 COUI 的 `TwoRowSegmentTopAppBar`；需要自定义第一行（例如搜索栏）时，
 * 传入 [firstRow]，内部改用 `TwoRowTopAppBar` + 同一套标准胶囊。
 * 页面自己录 `layerBackdrop` 再交给顶栏采样，所以材质一律 `platformRenderer = false`。
 */
@Composable
fun SecondaryPagerPage(
    title: String,
    onBack: () -> Unit,
    pagerState: PagerState,
    tabs: List<String>,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    firstRow: (@Composable () -> Unit)? = null,
    onTabReselected: ((Int) -> Unit)? = null,
    tabContent: (@Composable (index: Int, label: String, selected: Boolean) -> Unit)? = null,
    contentGap: Dp = 8.dp,
    scrollPxForPage: (Int) -> Float,
    page: @Composable (index: Int, contentTop: Dp) -> Unit,
) {
    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val contentTop = twoRowBarContentTop(contentGap)
    val selectedIndex = pagerState.currentPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val scrollFraction: () -> Float = {
        twoRowPagerScrollAlpha(
            pagerState = pagerState,
            pageCount = tabs.size,
            density = density,
            contentGap = contentGap,
            scrollPxForPage = scrollPxForPage,
        )
    }

    Box(modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, backdrop)
                .background(pageColor)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // 静默预组合相邻页签，页外加载动画由 PagerPageVisibilityScope 自动暂停。
                beyondViewportPageCount = 1,
            ) { index ->
                PagerPageVisibilityScope(pagerState, index) {
                    page(index, contentTop)
                }
            }
        }

        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                ) {
                    if (firstRow == null) {
                        val railActive = LocalVerticalRailActive.current
                        PublishVerticalRailTopButtons(
                            ownerKey = "secondary_pager_$title",
                            topButtons = listOf(backRailButton(onClick = onBack)),
                        )
                        TwoRowSegmentTopAppBar(
                            title = title,
                            tabs = tabs,
                            selectedTabIndex = selectedIndex,
                            onTabSelected = onTabSelected,
                            modifier = Modifier.fillMaxWidth(),
                            navigationIcon = { if (!railActive) BackIconButton(onClick = onBack) },
                            actions = actions,
                            containerColor = pageColor,
                            backdrop = if (BlurEffectsEnabled) backdrop else null,
                            scrollFraction = scrollFraction,
                            platformRenderer = false,
                            onTabReselected = onTabReselected,
                            tabContent = tabContent,
                        )
                    } else {
                        TwoRowTopAppBar(
                            modifier = Modifier.fillMaxWidth(),
                            firstRowHeight = TwoRowTopAppBarDefaults.FirstRowHeight,
                            secondRowHeight = TabRowDefaults.TabRowWithContourHeight,
                            containerColor = pageColor,
                            backdrop = if (BlurEffectsEnabled) backdrop else null,
                            scrollFraction = scrollFraction,
                            platformRenderer = false,
                            secondRow = {
                                BiliSegmentTabRow(
                                    tabs = tabs,
                                    selectedTabIndex = selectedIndex,
                                    onTabSelected = onTabSelected,
                                    onTabReselected = onTabReselected,
                                    tabContent = tabContent,
                                )
                            },
                            firstRow = firstRow,
                        )
                    }
                }
            }
        }
    }
}
