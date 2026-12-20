package erl.bilico.feature.message

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import erl.bilico.data.model.MessageKind
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.LikeOutlineIcon
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.LocalRouteIsTop
import erl.bilico.ui.LocalRouteTransition
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.PublishVerticalRailTopButtons
import erl.bilico.ui.Route
import erl.bilico.ui.VerticalRailButton
import erl.bilico.ui.backRailButton
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.AtSignIcon
import erl.bilico.ui.components.BellOutlineIcon
import erl.bilico.ui.components.BiliFullPagePullToRefresh
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.FullPageRefreshTexts
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.MailOutlineIcon
import erl.bilico.ui.components.SkeletonRevealContainer
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.topBarScrollPx
import erl.bilico.ui.twoRowPagerScrollAlpha
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.ChipTabData
import io.github.suqi8.coui.kmp.basic.ChipTabDefaults
import io.github.suqi8.coui.kmp.basic.ChipTabGroup
import io.github.suqi8.coui.kmp.basic.FullPageRefreshState
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.LocalPlatformAppBarMaterialEnabled
import io.github.suqi8.coui.kmp.basic.LocalTransitionFastGlass
import io.github.suqi8.coui.kmp.basic.ScrollToTopPage
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TwoRowTitleBarRow
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBar
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.fullPagePullToRefreshColors
import io.github.suqi8.coui.kmp.basic.rememberFullPagePullToRefreshState
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.Reply
import io.github.suqi8.coui.kmp.icon.line.WebRefresh
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun MessageScreen(
    container: AppContainer,
    nav: NavState,
) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val viewModel: MessageViewModel = viewModel {
        MessageViewModel(container.messages, container.im, container.session, container.appContext)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val initialPageIndex = remember {
        MESSAGE_TABS.indexOfFirst { it.kind == viewModel.initialKind }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPageIndex) { MESSAGE_TABS.size }
    val tabListStates = List(MESSAGE_TABS.size) { rememberLazyListState() }
    val tabPullStates = List(MESSAGE_TABS.size) { rememberFullPagePullToRefreshState() }
    val scope = rememberCoroutineScope()
    val pageColor = pageContainerColor()
    val layerBackdrop = rememberLayerBackdrop()
    val isTop = LocalRouteIsTop.current
    // 初值给 false：消息页被重新压到栈顶时也要刷新一次，否则复用旧 ViewModel 会一直显示旧会话列表。
    var wasOnTop by remember { mutableStateOf(false) }
    LaunchedEffect(isTop) {
        if (isTop && !wasOnTop) {
            viewModel.refreshOnReturn(MESSAGE_TABS[pagerState.settledPage].kind)
        }
        wasOnTop = isTop
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2200L)
            notice = null
        }
    }

    val chipTabItems = remember(state.unread) {
        MESSAGE_TABS.map { tab ->
            val unreadCount = state.unread.countOf(tab.kind)
            ChipTabData(
                label = tab.label,
                icon = tab.iconVector,
                showRedDot = unreadCount > 0,
                count = unreadCount.takeIf { it > 0 },
            )
        }
    }

    // 滑停一页就补拉这一类；点标签走的是同一个入口。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { viewModel.ensureLoaded(MESSAGE_TABS[it].kind) }
    }
    LaunchedEffect(account) {
        if (account != null) viewModel.ensureLoaded(MESSAGE_TABS[pagerState.settledPage].kind)
    }

    val settledKind = MESSAGE_TABS[pagerState.settledPage].kind
    val activePullState = tabPullStates[pagerState.settledPage]
    val refreshing = if (settledKind == MessageKind.SESSION) {
        state.isSessionsRefreshing || state.isSessionsLoading
    } else {
        state.of(settledKind).let { it.isRefreshing || it.isLoading }
    }
    // 下拉刷新正在转圈时，不再让右上角刷新按钮同时旋转。
    val pullSpinnerActive = activePullState.refreshState == FullPageRefreshState.Refreshing ||
        activePullState.refreshState == FullPageRefreshState.RefreshComplete ||
        (refreshing && activePullState.pullProgress > 0f)

    val density = LocalDensity.current
    // 顶栏加分类栏的总高度；列表从它下面起排，静止时第一条不会被分类栏压住。
    var headerHeight by remember { mutableStateOf(HEADER_HEIGHT_FALLBACK) }

    val routeTransition = LocalRouteTransition.current
    var pageSettled by remember {
        mutableStateOf(routeTransition == null || routeTransition.progress() >= 0.999f)
    }
    LaunchedEffect(routeTransition) {
        if (!pageSettled && routeTransition != null) {
            snapshotFlow { routeTransition.progress() >= 0.999f }.first { it }
            pageSettled = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageColor),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, layerBackdrop)
                .background(pageColor),
            beyondViewportPageCount = if (pageSettled && !LocalTransitionFastGlass.current) 1 else 0,
        ) { index ->
            ScrollToTopPage(active = index == pagerState.settledPage) {
                val kind = MESSAGE_TABS[index].kind
                val tabListState = tabListStates[index]
                val tabPullState = tabPullStates[index]
                val tabPullRefreshing = if (kind == MessageKind.SESSION) {
                    state.isSessionsPullRefreshing
                } else {
                    state.of(kind).isPullRefreshing
                }
                val pageBody: @Composable () -> Unit = {
                    if (kind == MessageKind.SESSION) {
                        SessionList(
                            state = state,
                            loggedIn = account != null,
                            accountMid = account?.mid ?: 0L,
                            contentTop = headerHeight + 8.dp,
                            viewModel = viewModel,
                            nav = nav,
                            listState = tabListState,
                        )
                    } else {
                        MessageList(
                            kind = kind,
                            state = state.of(kind),
                            cacheRestored = state.cacheRestored,
                            loggedIn = account != null,
                            accountMid = account?.mid ?: 0L,
                            contentTop = headerHeight + 8.dp,
                            viewModel = viewModel,
                            nav = nav,
                            onNotice = { notice = it },
                            listState = tabListState,
                        )
                    }
                }
                if (account != null) {
                    BiliFullPagePullToRefresh(
                        isRefreshing = tabPullRefreshing,
                        onRefreshWithBarrier = { minSpin, postBarrier, barrier ->
                            viewModel.pullRefresh(
                                kind = kind,
                                minimumSpinMillis = minSpin,
                                minAfterBarrierMillis = postBarrier,
                                waitBeforeCommit = barrier,
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                        state = tabPullState,
                        contentPadding = PaddingValues(top = headerHeight),
                        colors = fullPagePullToRefreshColors(backgroundColor = pageColor),
                        refreshTexts = FullPageRefreshTexts,
                        content = pageBody,
                    )
                } else {
                    pageBody()
                }
            }
        }

        if (notice != null) {
            Text(
                text = notice.orEmpty(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp + navBottomPadding())
                    .clip(SquircleShape(8.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = COUITheme.textStyles.footnote1,
                color = Color.White,
            )
        }

        // 顶栏通过 bottomContent 承载分类页签栏，整块区域在同一个渐变毛玻璃材质下，
        // 从状态栏一直连贯模糊覆盖到分类栏下方，消除顶栏与分类栏之间的断层。
        CompositionLocalProvider(
            LocalBackdrop provides if (BlurEffectsEnabled) layerBackdrop else null,
            LocalEdgeToEdge provides true,
            // 窗口级材质在本页会掉帧：分类菜单、弹层开关都会让本页的 backdrop 录制启停，
            // 系统随即丢几帧模糊（Shell 底栏当年就是同一个毛病）。改走 COUI 的引擎，
            // 采样上面那块 layerBackdrop，录制是由我们掌控的图层，不会被合成器掐掉。
            LocalPlatformAppBarMaterialEnabled provides false,
        ) {
            PinnedBarDensity {
                val barDensity = LocalDensity.current
                TwoRowTopAppBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .onSizeChanged { size ->
                            with(density) { headerHeight = size.height.toDp() }
                        },
                    firstRowHeight = TwoRowTopAppBarDefaults.FirstRowHeight,
                    secondRowHeight = ChipTabDefaults.Height,
                    containerColor = pageColor,
                    backdrop = if (BlurEffectsEnabled) layerBackdrop else null,
                    scrollFraction = {
                        twoRowPagerScrollAlpha(
                            pagerState = pagerState,
                            pageCount = MESSAGE_TABS.size,
                            density = barDensity,
                            contentGap = AppBarBlurOverlayDefaults.ExtraHeight + 4.dp,
                        ) { idx ->
                            tabListStates.getOrNull(idx)?.topBarScrollPx() ?: 0f
                        }
                    },
                    platformRenderer = false,
                    secondRow = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ChipTabDefaults.Height),
                        ) {
                            ChipTabGroup(
                                tabs = chipTabItems,
                                selectedIndex = pagerState.currentPage,
                                onSelectedChange = { index ->
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = COUIIcons.GridView,
                                onLeadingIconClick = { menuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                // 双行顶栏已把同源蒙层 backdrop 放进来，胶囊采到的是同一块玻璃。
                                backdrop = LocalBackdrop.current,
                            )
                            // 菜单按这个盒子的位置定位：盒子正好盖在库画的那颗网格胶囊上。
                            Box(
                                Modifier
                                    .padding(start = 16.dp)
                                    .size(ChipTabDefaults.Height),
                            ) {
                                CouiPopupMenu(
                                    show = menuExpanded,
                                    onDismiss = { menuExpanded = false },
                                    items = MESSAGE_TABS.mapIndexed { index, tab ->
                                        CouiMenuItem(
                                            label = tab.label,
                                            selected = pagerState.currentPage == index,
                                            icon = tab.iconVector?.let { vector ->
                                                { modifier ->
                                                    Icon(
                                                        imageVector = vector,
                                                        contentDescription = null,
                                                        modifier = modifier,
                                                    )
                                                }
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                scope.launch { pagerState.animateScrollToPage(index) }
                                            },
                                        )
                                    },
                                )
                            }
                        }
                    },
                ) {
                    val railActive = LocalVerticalRailActive.current
                    PublishVerticalRailTopButtons(
                        ownerKey = "messages",
                        topButtons = listOf(
                            backRailButton(onClick = nav::pop),
                            VerticalRailButton(
                                icon = COUIIcons.Line.WebRefresh,
                                contentDescription = "刷新",
                                slotKey = "refresh",
                                onClick = { viewModel.manualRefresh(settledKind) },
                            ),
                        ),
                    )
                    TwoRowTitleBarRow(
                        title = "消息",
                        height = TwoRowTopAppBarDefaults.FirstRowHeight,
                        navigationIcon = { if (!railActive) BackIconButton(onClick = nav::pop) },
                        actions = {
                            if (!railActive) {
                                SpinningRefreshButton(
                                    spinning = refreshing && isTop && !pullSpinnerActive,
                                    onClick = { viewModel.manualRefresh(settledKind) },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 静默刷新后，旧条目被新条目推开时的位移动画。 */
internal val FreshPlacementSpec = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset(1, 1),
)

/** 首次测量前的内容起点估算：状态栏 + 标题行 + 分类栏。 */
private val HEADER_HEIGHT_FALLBACK = 116.dp

@Composable
private fun MessageList(
    kind: MessageKind,
    state: MessageKindState,
    cacheRestored: Boolean,
    loggedIn: Boolean,
    accountMid: Long,
    contentTop: Dp,
    viewModel: MessageViewModel,
    nav: NavState,
    onNotice: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
) {
    BindScrollToTop(listState)
    val itemCount by rememberUpdatedState(state.items.size)
    KeepTopOnInsert(listState, state.items.firstOrNull()?.key)
    // C10: 仅在无缓存可展示且正在等待加载时显示骨架图，有缓存直接渲染内容。
    val showSkeleton = loggedIn &&
        state.items.isEmpty() &&
        state.error == null &&
        (state.isLoading || (cacheRestored && !state.loaded))

    LaunchedEffect(kind, listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (lastVisible >= 0 && itemCount > 0 && lastVisible >= itemCount - 3) {
                    viewModel.loadMore(kind)
                }
            }
    }

    SkeletonRevealContainer(
        showSkeleton = showSkeleton,
        resetKey = "${kind.name}-$accountMid",
        modifier = Modifier.fillMaxSize(),
        skeleton = { MessageListSkeleton(contentTop = contentTop) },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().scrollEndHaptic(),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = contentTop,
                end = 12.dp,
                bottom = 24.dp + navBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!loggedIn) {
                item(key = "login") {
                    EmptyState(
                        text = "登录后查看",
                        action = { TextButton(text = "去登录", onClick = nav::popToMe) },
                    )
                }
                return@LazyColumn
            }

            when {
                state.error != null -> item(key = "state") {
                    ErrorState(state.error.orEmpty(), onRetry = { viewModel.reload(kind) })
                }
                state.loaded && state.items.isEmpty() -> item(key = "state") {
                    EmptyState("暂时没有新消息")
                }
            }

            items(
                count = state.items.size,
                key = { state.items[it].key },
                contentType = { "message" },
            ) { index ->
                val entry = state.items[index]
                val canOpen = entry.target != null || entry.senderMid > 0L
                MessageRow(
                    entry = entry,
                    modifier = Modifier
                        .animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = FreshPlacementSpec)
                        .freshDropIn(entry.key, state.freshKeys.indexOf(entry.key), viewModel.playedFreshKeys),
                    highlighted = entry.key in state.highlightedKeys,
                    onClick = if (canOpen) {
                        {
                            viewModel.openEntry(
                                entry = entry,
                                onNavigate = { nav.push(it) },
                                onError = onNotice,
                            )
                        }
                    } else {
                        null
                    },
                    onOpenUser = entry.senderMid.takeIf { it > 0L }?.let { mid ->
                        { nav.push(Route.Space(mid)) }
                    },
                )
            }

            if (state.isLoadingMore) {
                item(key = "loading-more") { LoadingState() }
            }
        }
    }
}

private data class MessageTabItem(
    val kind: MessageKind,
    val label: String,
    val iconVector: ImageVector? = null,
)

private val MESSAGE_TABS = listOf(
    MessageTabItem(MessageKind.SESSION, "我的私信", MailOutlineIcon),
    MessageTabItem(MessageKind.REPLY, "回复我的", COUIIcons.Reply),
    MessageTabItem(MessageKind.AT, "提及我的", AtSignIcon),
    MessageTabItem(MessageKind.LIKE, "收到的赞", LikeOutlineIcon),
    MessageTabItem(MessageKind.SYSTEM, "系统消息", BellOutlineIcon),
)
