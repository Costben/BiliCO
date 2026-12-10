@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.space

import erl.bilico.platform.showToast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import erl.bilico.platform.LocalPlatformContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.SearchClearButton
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.UserMoreMenu
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.ProvideAppBarMaterialRecorder
import io.github.suqi8.coui.kmp.basic.StickySegmentTabBarOverlay
import io.github.suqi8.coui.kmp.basic.StickyTwoRowBarUnderlay
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TwoStageHeaderCollapseMath
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayeredBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Sort
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.rememberGalleryDensity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 资料卡与分段胶囊之间的间距。 */
private val SpaceTabBandTop = 8.dp

/** 资料卡顶在顶栏下沿再留一点呼吸。 */
private val SpaceHeaderTopGap = 8.dp

@Composable
fun SpaceScreen(
    nav: NavState,
    container: AppContainer,
    mid: Long,
) {
    val viewModel: SpaceViewModel = viewModel(key = "space-$mid") {
        SpaceViewModel(container.space, container.dynamic, container.interactions, container.session, mid)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val account by container.session.account.collectAsStateWithLifecycle()
    val preferredOpusColumns by container.settings.feed.columns.collectAsStateWithLifecycle()
    val opusColumns = erl.bilico.platform.adaptiveGridColumns(
        screenConfig = erl.bilico.platform.LocalScreenConfig.current,
        portraitColumns = preferredOpusColumns,
        minCardWidthDp = if (preferredOpusColumns <= 1) 420 else 280,
        maxColumns = 4,
    )
    val currentMid = account?.mid ?: container.session.mid()
    val context = LocalPlatformContext.current
    val density = LocalDensity.current
    val galleryDensity = rememberGalleryDensity()
    val scope = rememberCoroutineScope()
    var sortMenuVisible by remember { mutableStateOf(false) }

    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val firstRowHeight = TwoRowTopAppBarDefaults.FirstRowHeight
    val topBarHeight = pinnedHeight(firstRowHeight)
    val statusBarPx = WindowInsets.statusBars.getTop(density).toFloat()
    val tabDockedTopPx = statusBarPx + with(galleryDensity) {
        (firstRowHeight + TwoRowTopAppBarDefaults.SecondRowGap).toPx()
    }
    val tabDockedBottomPx = tabDockedTopPx + with(galleryDensity) {
        (TabRowDefaults.TabRowWithContourHeight + TwoRowTopAppBarDefaults.SecondRowBottom).toPx()
    }
    val gridSpacing = spaceOpusGridSpacing(opusColumns)
    val opusColWidthPx = rememberOpusColWidthPx(opusColumns, gridSpacing)

    val visibleTabs = state.visibleTabs
    val selectedIndex = visibleTabs.indexOf(state.selectedTab).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = selectedIndex) { visibleTabs.size }

    val videosListState = rememberLazyListState()
    val collectionsListState = rememberLazyListState()
    val dynamicsListState = rememberLazyListState()
    val opusGridState = rememberLazyStaggeredGridState()
    val likesListState = rememberLazyListState()

    val headerTopPad = topBarHeight + SpaceHeaderTopGap
    val headerTopPadPx = with(density) { headerTopPad.toPx() }
    val tabBandTopPx = with(density) { SpaceTabBandTop.toPx() }
    val rampPx = with(galleryDensity) { TwoRowTopAppBarDefaults.ScrollAlphaRampDistance.toPx() }

    var profileContentHeightPx by remember { mutableIntStateOf(0) }
    var headerCollapsePx by remember { mutableFloatStateOf(0f) }
    var headerTailOffsetPx by remember { mutableFloatStateOf(0f) }
    val baseHeaderHeightPx = if (profileContentHeightPx > 0) headerTopPadPx + profileContentHeightPx else 0f
    val dockCollapsePx = (baseHeaderHeightPx + tabBandTopPx - tabDockedTopPx).coerceAtLeast(0f)
    val tailCollapsePx = (baseHeaderHeightPx - dockCollapsePx).coerceAtLeast(0f)
    val listContentTop = with(density) { tabDockedBottomPx.toDp() } + 4.dp

    fun scrollPxForTab(tab: SpaceTab?): Float = when (tab) {
        SpaceTab.VIDEOS -> videosListState.topBarScrollPx()
        SpaceTab.SEASONS -> collectionsListState.topBarScrollPx()
        SpaceTab.DYNAMICS -> dynamicsListState.topBarScrollPx()
        SpaceTab.OPUS -> opusGridState.topBarScrollPx()
        SpaceTab.LIKES -> likesListState.topBarScrollPx()
        null -> 0f
    }

    fun isTabScrolling(tab: SpaceTab?): Boolean = when (tab) {
        SpaceTab.VIDEOS -> videosListState.isScrollInProgress
        SpaceTab.SEASONS -> collectionsListState.isScrollInProgress
        SpaceTab.DYNAMICS -> dynamicsListState.isScrollInProgress
        SpaceTab.OPUS -> opusGridState.isScrollInProgress
        SpaceTab.LIKES -> likesListState.isScrollInProgress
        null -> false
    }

    val barBlurEnabled = BlurEffectsEnabled
    val activeTab = visibleTabs.getOrNull(pagerState.currentPage)
    val scrollAlpha: () -> Float = {
        if (barBlurEnabled) {
            val listScroll = scrollPxForTab(activeTab)
            val scrolled = maxOf(headerCollapsePx + headerTailOffsetPx, headerCollapsePx + listScroll)
            AppBarBlurOverlayDefaults.scrollAlpha(scrolled, density)
        } else {
            1f
        }
    }
    val dockFraction: () -> Float = {
        TwoStageHeaderCollapseMath.dockFraction(
            headerCollapsePx = headerCollapsePx,
            dockCollapsePx = dockCollapsePx,
            rampPx = rampPx,
        )
    }
    val row2Alpha: () -> Float = {
        if (barBlurEnabled) {
            (scrollAlpha() * dockFraction()).coerceIn(0f, 1f)
        } else if (dockFraction() > 0.01f) {
            1f
        } else {
            0f
        }
    }

    LaunchedEffect(dockCollapsePx, tailCollapsePx) {
        if (headerCollapsePx > dockCollapsePx) headerCollapsePx = dockCollapsePx
        if (headerTailOffsetPx > tailCollapsePx) headerTailOffsetPx = tailCollapsePx
    }

    // 吸顶之后继续上滑：把资料卡剩余一截彻底推出屏幕顶部（bottom <= 0）。
    LaunchedEffect(activeTab, dockCollapsePx, tailCollapsePx) {
        var prevScrollPx: Float? = null
        snapshotFlow { scrollPxForTab(activeTab) }.collect { scrollPx ->
            val prev = prevScrollPx
            prevScrollPx = scrollPx
            if (prev == null || scrollPx == prev) return@collect
            if (headerCollapsePx < dockCollapsePx - 1f || tailCollapsePx <= 0f) return@collect
            if (scrollPx > prev) {
                headerTailOffsetPx = maxOf(headerTailOffsetPx, scrollPx).coerceIn(0f, tailCollapsePx)
            } else if (isTabScrolling(activeTab)) {
                headerTailOffsetPx = minOf(headerTailOffsetPx, scrollPx).coerceIn(0f, tailCollapsePx)
            }
        }
    }

    val nestedScrollConnection = remember(dockCollapsePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f) return Offset.Zero
                val (next, consumed) = TwoStageHeaderCollapseMath.collapseDelta(
                    currentCollapsePx = headerCollapsePx,
                    maxCollapsePx = dockCollapsePx,
                    deltaY = available.y,
                )
                headerCollapsePx = next
                return Offset(0f, consumed)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y <= 0f) return Offset.Zero
                val (nextCollapse, nextTail, consumedY) = TwoStageHeaderCollapseMath.expandTwoStage(
                    currentCollapsePx = headerCollapsePx,
                    currentTailOffsetPx = headerTailOffsetPx,
                    deltaY = available.y,
                )
                headerCollapsePx = nextCollapse
                headerTailOffsetPx = nextTail
                return Offset(0f, consumedY)
            }
        }
    }

    // 列表本身滑不动时（内容不足一屏），拖动资料卡也能把它收起来。
    val onHeaderDrag: (Float) -> Unit = { deltaY ->
        when {
            deltaY < 0f -> {
                val (next, _) = TwoStageHeaderCollapseMath.collapseDelta(
                    currentCollapsePx = headerCollapsePx,
                    maxCollapsePx = dockCollapsePx,
                    deltaY = deltaY,
                )
                headerCollapsePx = next
            }
            deltaY > 0f -> {
                val (nextCollapse, nextTail, _) = TwoStageHeaderCollapseMath.expandTwoStage(
                    currentCollapsePx = headerCollapsePx,
                    currentTailOffsetPx = headerTailOffsetPx,
                    deltaY = deltaY,
                )
                headerCollapsePx = nextCollapse
                headerTailOffsetPx = nextTail
            }
        }
    }

    // 点标签翻页；滑完一页再把选中态写回去，避免动画中途回写打断翻页。
    LaunchedEffect(selectedIndex, visibleTabs.size) {
        val target = selectedIndex.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0))
        if (pagerState.settledPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState, visibleTabs) {
        snapshotFlow { pagerState.targetPage.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0)) }
            .distinctUntilChanged()
            .collect { index -> visibleTabs.getOrNull(index)?.let(viewModel::ensureTabLoaded) }
    }
    LaunchedEffect(pagerState, visibleTabs) {
        snapshotFlow { pagerState.settledPage.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0)) }
            .distinctUntilChanged()
            .collect { index -> visibleTabs.getOrNull(index)?.let(viewModel::selectTab) }
    }
    LaunchedEffect(state.sortOrder) {
        if (videosListState.firstVisibleItemIndex > 0) videosListState.scrollToItem(0)
    }

    // 在 offset 阶段读取折叠量，避免拖动过程中每帧重组整页。
    val tabCurrentTopPx: () -> Float = {
        (baseHeaderHeightPx + tabBandTopPx - headerCollapsePx).coerceAtLeast(tabDockedTopPx)
    }
    val labels = remember(visibleTabs) { visibleTabs.map { it.title } }

    Box(Modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, backdrop)
                .background(pageColor),
        ) {
            CompositionLocalProvider(LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(0, (dockCollapsePx - headerCollapsePx).roundToInt()) }
                        .nestedScroll(nestedScrollConnection),
                    beyondViewportPageCount = 1,
                    key = { visibleTabs[it].name },
                ) { page ->
                    val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                    SpaceTabPage(
                        tab = tab,
                        active = pagerState.settledPage == page,
                        mid = mid,
                        currentMid = currentMid,
                        state = state,
                        profile = state.profile,
                        opusColumns = opusColumns,
                        gridSpacing = gridSpacing,
                        opusColWidthPx = opusColWidthPx,
                        contentTop = listContentTop,
                        videosListState = videosListState,
                        collectionsListState = collectionsListState,
                        dynamicsListState = dynamicsListState,
                        opusGridState = opusGridState,
                        likesListState = likesListState,
                        onHeaderDrag = onHeaderDrag,
                        viewModel = viewModel,
                        nav = nav,
                        container = container,
                    )
                }

                // 资料卡整块随折叠位移，吸顶后继续上滑即彻底离开屏幕顶部，不再靠 alpha 淡出。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, -(headerCollapsePx + headerTailOffsetPx).roundToInt()) }
                        .background(pageColor)
                        .padding(top = headerTopPad, start = 12.dp, end = 12.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            enabled = profileContentHeightPx > 0,
                            state = rememberDraggableState(onHeaderDrag),
                        ),
                ) {
                    val isSelfProfile = mid > 0L && mid == currentMid
                    SkeletonRevealContainer(
                        showSkeleton = state.profile == null && state.error == null,
                        resetKey = mid,
                        fillMaxSize = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { profileContentHeightPx = it.height }
                            .animateContentSize(
                                animationSpec = tween(durationMillis = 220, easing = LinearOutSlowInEasing),
                            ),
                        skeleton = {
                            SpaceProfileCardSkeleton(showFollow = !isSelfProfile)
                        },
                    ) {
                        val profile = state.profile
                        if (profile == null) {
                            ErrorState(state.error.orEmpty(), onRetry = viewModel::retry)
                        } else {
                            val isSelf = profile.mid > 0L && profile.mid == currentMid
                            ProfileCard(
                                profile = profile,
                                showFollow = !isSelf,
                                following = state.following,
                                followBusy = state.isFollowBusy,
                                onFollow = {
                                    viewModel.toggleFollow { _, msg -> showToast(context, msg) }
                                },
                                onOpenLiveRoom = if (profile.liveRoomId > 0L) {
                                    { nav.push(Route.LiveRoom(profile.liveRoomId)) }
                                } else null,
                            )
                        }
                    }
                }
            }
        }

        // 双行连续玻璃材质与吸顶胶囊都挂在 layerBackdrop 之外，避免自采样递归。
        val spaceBarLayer = rememberLayerBackdrop(upstream = backdrop)
        val spaceBarBackdrop = rememberLayeredBackdrop(parent = backdrop, overlay = spaceBarLayer)
        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                ProvideAppBarMaterialRecorder(if (BlurEffectsEnabled) spaceBarLayer else null) {
                    StickyTwoRowBarUnderlay(
                        row1Alpha = scrollAlpha,
                        row2Alpha = row2Alpha,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        firstRowHeight = firstRowHeight,
                        secondRowHeight = TwoRowTopAppBarDefaults.SegmentSecondRowHeight,
                        containerColor = pageColor,
                        backdrop = if (BlurEffectsEnabled) backdrop else null,
                        platformRenderer = false,
                    )
                }
                StickySegmentTabBarOverlay(
                    tabs = labels,
                    selectedTabIndex = pagerState.currentPage.coerceIn(0, (labels.size - 1).coerceAtLeast(0)),
                    onTabSelected = { index ->
                        visibleTabs.getOrNull(index)?.let { tab ->
                            viewModel.selectTab(tab)
                            scope.launch { pagerState.animateScrollToPage(index) }
                        }
                    },
                    offsetYPx = tabCurrentTopPx,
                    modifier = Modifier.align(Alignment.TopCenter),
                    row2Alpha = row2Alpha,
                    containerColor = pageColor,
                    backdrop = if (BlurEffectsEnabled) spaceBarBackdrop else null,
                    tabTestTag = "space_tabs",
                )
            }
        }

        // 第一行（返回 / 标题 / 排序 / 更多）叠在双行材质之上，按钮采同一块已录制顶栏成品层。
        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) spaceBarBackdrop else null,
            LocalEdgeToEdge provides true,
        ) {
            PinnedBarDensity {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(firstRowHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        TopAppBarSearchBar(
                            query = state.searchKeyword,
                            onQueryChange = viewModel::updateKeyword,
                            expanded = state.isSearchActive,
                            onExpandedChange = { viewModel.toggleSearch(it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = when (state.selectedTab) {
                                SpaceTab.VIDEOS -> "搜索他的投稿"
                                SpaceTab.SEASONS -> "搜索他的合集"
                                SpaceTab.DYNAMICS -> "搜索他的动态"
                                SpaceTab.OPUS -> "搜索他的图文"
                                SpaceTab.LIKES -> "搜索最近点赞"
                            },
                            cancelText = "取消",
                            onSearch = { viewModel.submitSearch(it) },
                            onCancel = { viewModel.toggleSearch(false) },
                            gradientColor = Color.Transparent,
                            titleContent = {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    BackIconButton(onClick = nav::pop)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = state.profile?.name?.ifBlank { "个人空间" } ?: "个人空间",
                                        fontSize = with(LocalDensity.current) { TopAppBarDefaults.ToolbarTitleTextSize.toSp() },
                                        fontWeight = FontWeight(550),
                                        color = COUITheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            },
                            trailingIcon = {
                                if (state.searchKeyword.isNotEmpty()) {
                                    SearchClearButton(onClick = { viewModel.updateKeyword(""); viewModel.submitSearch("") })
                                }
                            },
                            extraActions = {
                                Box {
                                    HighlightedIconButton(
                                        onClick = { sortMenuVisible = true },
                                        modifier = Modifier.couiTopAppBarActionItem().testTag("space_sort"),
                                    ) {
                                        Icon(COUIIcons.Sort, "排序方式", Modifier.size(24.dp))
                                    }
                                    CouiPopupMenu(
                                        show = sortMenuVisible,
                                        onDismiss = { sortMenuVisible = false },
                                        alignment = PopupPositionProvider.Align.End,
                                        items = SpaceSort.entries.map { option ->
                                            CouiMenuItem(
                                                label = option.label,
                                                onClick = { viewModel.setSortOrder(option) },
                                                selected = option == state.sortOrder,
                                            )
                                        },
                                    )
                                }
                                val profile = state.profile
                                if (profile != null && profile.mid > 0L && profile.mid != currentMid) {
                                    UserMoreMenu(mid = profile.mid, name = profile.name, face = profile.face, highlighted = true)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
