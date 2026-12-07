@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.me

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.model.BangumiCard
import erl.bilico.data.model.DownloadTask
import erl.bilico.data.model.FollowingUser
import erl.bilico.data.model.HistoryBusiness
import erl.bilico.data.model.HistoryItem
import erl.bilico.data.model.LibraryVideo
import erl.bilico.data.settings.MeLandscapeSection
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.feature.favorite.FavoriteFoldersViewModel
import erl.bilico.feature.favorite.FolderRow
import erl.bilico.feature.following.FollowingViewModel
import erl.bilico.feature.history.HistoryRow
import erl.bilico.feature.history.HistoryTab
import erl.bilico.feature.history.HistoryViewModel
import erl.bilico.feature.pgc.BangumiFollowViewModel
import erl.bilico.feature.watchlater.WatchLaterViewModel
import erl.bilico.ui.AppBarSurface
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.MeTopBarMoreButton
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.TitleRowHeight
import erl.bilico.ui.components.Avatar
import erl.bilico.ui.components.CouiMenuItem
import erl.bilico.ui.components.CoverImage
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LibraryVideoBody
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.MenuTopBarSettingsIcon
import erl.bilico.ui.components.MenuViewAllIcon
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.ShortListOverscrollHost
import erl.bilico.ui.components.menuIcon
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.anim.COUIMoveEase
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.ProvideAppBarMaterialRecorder
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlin.math.roundToInt

private const val MAX_DEFAULT_SECTION_ITEMS = 6
private const val MAX_FOCUSED_SECTION_ITEMS = 20
private const val DEFAULT_ME_PANE_KEY = "__me_default__"

internal val ME_LANDSCAPE_MENU_ORDER = listOf(
    MeLandscapeSection.HISTORY,
    MeLandscapeSection.MESSAGES,
    MeLandscapeSection.FAVORITES,
    MeLandscapeSection.WATCH_LATER,
    MeLandscapeSection.DOWNLOADS,
    MeLandscapeSection.BANGUMI,
    MeLandscapeSection.FOLLOWING,
)

internal fun meSectionOrder(section: MeLandscapeSection?): Int =
    section?.let { ME_LANDSCAPE_MENU_ORDER.indexOf(it) } ?: -1

private data class MeRightPaneTarget(
    val key: String,
    val section: MeLandscapeSection?,
    val order: Int,
    val listState: LazyListState,
)

private data class MeRightTitleTarget(
    val title: String,
    val order: Int,
)

private fun meSectionForItemKey(key: Any): MeLandscapeSection? {
    val k = key as? String ?: return null
    if (k.startsWith("sec-header-")) {
        return MeLandscapeSection.fromId(k.removePrefix("sec-header-"))
    }
    return when {
        k.startsWith("wl-") -> MeLandscapeSection.WATCH_LATER
        k.startsWith("fav-") -> MeLandscapeSection.FAVORITES
        k.startsWith("his-") -> MeLandscapeSection.HISTORY
        k.startsWith("dl-") -> MeLandscapeSection.DOWNLOADS
        k.startsWith("bgm-") -> MeLandscapeSection.BANGUMI
        k.startsWith("flw-") -> MeLandscapeSection.FOLLOWING
        k == "sec-messages" -> MeLandscapeSection.MESSAGES
        else -> null
    }
}

@Composable
internal fun MeLandscapeRightPane(
    container: AppContainer,
    nav: NavState,
    loggedInMid: Long?,
    topInset: Dp,
    rightSafePadding: Dp,
    rightListState: LazyListState,
    focusedSection: MeLandscapeSection?,
    expandedSectionIds: List<String>,
    onOpenCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultSections = remember(expandedSectionIds) {
        expandedSectionIds.mapNotNull(MeLandscapeSection::fromId)
    }
    val neededSections = remember(focusedSection, defaultSections) {
        buildSet {
            addAll(defaultSections)
            if (focusedSection != null) add(focusedSection)
        }
    }
    val loggedIn = loggedInMid != null && loggedInMid > 0L

    val watchLaterVm: WatchLaterViewModel? = if (MeLandscapeSection.WATCH_LATER in neededSections) {
        viewModel(key = "me-wl-$loggedInMid") { WatchLaterViewModel(container.watchLater) }
    } else null
    val favoritesVm: FavoriteFoldersViewModel? = if (MeLandscapeSection.FAVORITES in neededSections) {
        viewModel(key = "me-fav-$loggedInMid") { FavoriteFoldersViewModel(container.favorites, container.session) }
    } else null
    val historyVm: HistoryViewModel? = if (MeLandscapeSection.HISTORY in neededSections) {
        viewModel(key = "me-his-$loggedInMid") { HistoryViewModel(container.history) }
    } else null
    val bangumiVm: BangumiFollowViewModel? = if (MeLandscapeSection.BANGUMI in neededSections) {
        viewModel(key = "me-bgm-$loggedInMid") { BangumiFollowViewModel(container.pgc, container.session) }
    } else null
    val followingVm: FollowingViewModel? = if (MeLandscapeSection.FOLLOWING in neededSections) {
        viewModel(key = "me-flw-$loggedInMid") { FollowingViewModel(container.relations, container.session) }
    } else null

    LaunchedEffect(historyVm, loggedInMid) {
        if (historyVm != null) {
            historyVm.syncAccount(loggedInMid)
            if (loggedInMid != null) historyVm.ensureTabLoaded(HistoryTab.VIDEO)
        }
    }

    val watchLaterState = watchLaterVm?.state?.collectAsStateWithLifecycle()?.value
    val favoritesState = favoritesVm?.state?.collectAsStateWithLifecycle()?.value
    val historyState = historyVm?.state?.collectAsStateWithLifecycle()?.value
    val bangumiState = bangumiVm?.state?.collectAsStateWithLifecycle()?.value
    val followingState = followingVm?.state?.collectAsStateWithLifecycle()?.value
    val downloadTasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val unread by container.messages.unread.collectAsStateWithLifecycle()

    val scheme = COUITheme.colorScheme
    val contentTop = glassBarContentTop(topInset, 10.dp)
    val bottomPadding = 112.dp + navBottomPadding()
    val paneTarget = remember(focusedSection, rightListState) {
        MeRightPaneTarget(
            key = focusedSection?.id ?: DEFAULT_ME_PANE_KEY,
            section = focusedSection,
            order = meSectionOrder(focusedSection),
            listState = rightListState,
        )
    }

    AnimatedContent(
        targetState = paneTarget,
        contentKey = { it.key },
        transitionSpec = {
            val movingDown = targetState.order >= initialState.order
            val enterOffset: (Int) -> Int = { height ->
                val delta = (height * 0.03f).roundToInt().coerceIn(14, 34)
                if (movingDown) delta else -delta
            }
            val exitOffset: (Int) -> Int = { height ->
                val delta = (height * 0.02f).roundToInt().coerceIn(8, 22)
                if (movingDown) -delta else delta
            }
            (fadeIn(
                animationSpec = tween(durationMillis = 240, easing = COUIMoveEase),
            ) + slideInVertically(
                animationSpec = tween(durationMillis = 300, easing = COUIMoveEase),
                initialOffsetY = enterOffset,
            )) togetherWith (fadeOut(
                animationSpec = tween(durationMillis = 150, easing = COUIMoveEase),
            ) + slideOutVertically(
                animationSpec = tween(durationMillis = 200, easing = COUIMoveEase),
                targetOffsetY = exitOffset,
            )) using SizeTransform(clip = true)
        },
        label = "me_landscape_detail_switch",
        modifier = modifier.fillMaxSize(),
    ) { target ->
        val activeSections = if (target.section != null) listOf(target.section) else defaultSections
        val itemLimit = if (target.section != null) MAX_FOCUSED_SECTION_ITEMS else MAX_DEFAULT_SECTION_ITEMS

        ShortListOverscrollHost(
            listState = target.listState,
            modifier = Modifier.fillMaxSize(),
        ) { listScrollEnabled ->
            LazyColumn(
                state = target.listState,
                userScrollEnabled = listScrollEnabled,
                overscrollEffect = null,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .testTag("me_landscape_right_pane"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = contentTop,
                    end = 16.dp + rightSafePadding,
                    bottom = bottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (activeSections.isEmpty()) {
                    item(key = "right-empty") {
                        Card(modifier = Modifier.fillMaxWidth(), onClick = onOpenCustomize) {
                            EmptyState(text = "未选择默认展开项，点击「自定义展开」勾选想要展示的内容")
                        }
                    }
                    return@LazyColumn
                }

                activeSections.forEachIndexed { index, section ->
                    // 方案 A：当前组名已在右栏独立顶栏显示，第 1 组直接起卡与左栏首卡顶部齐平，第 2 组起展示小标题。
                    if (target.section == null && index > 0) {
                        item(key = "sec-header-${section.id}") {
                            SectionTitle(
                                text = section.label,
                                topPadding = 12.dp,
                            )
                        }
                    }

                    when (section) {
                        MeLandscapeSection.WATCH_LATER -> watchLaterSectionItems(
                            loggedIn = loggedIn,
                            state = watchLaterState,
                            limit = itemLimit,
                            onRetry = { watchLaterVm?.retry() },
                            onOpenVideo = { video ->
                                val finished = video.durationSec > 0 && video.progressSec >= video.durationSec - 5
                                val startSec = if (finished) 0L else video.progressSec.toLong()
                                nav.push(Route.Video(bvid = video.bvid, startSec = startSec))
                            },
                        )

                        MeLandscapeSection.FAVORITES -> favoritesSectionItems(
                            loggedIn = loggedIn,
                            state = favoritesState,
                            limit = itemLimit,
                            onRetry = { favoritesVm?.refresh() },
                            onOpenFolder = { folder -> nav.push(Route.FavoriteFolder(folder.mediaId, folder.title)) },
                        )

                        MeLandscapeSection.HISTORY -> historySectionItems(
                            loggedIn = loggedIn,
                            state = historyState?.tabs?.get(HistoryTab.VIDEO),
                            stats = historyState?.stats.orEmpty(),
                            limit = itemLimit,
                            onRetry = { historyVm?.refresh(HistoryTab.VIDEO) },
                            onOpenItem = { item -> openHistoryEntry(nav, item) },
                        )

                        MeLandscapeSection.DOWNLOADS -> downloadsSectionItems(
                            tasks = downloadTasks,
                            limit = itemLimit,
                            onOpenTask = { task ->
                                if (task.isCompleted) {
                                    if (task.isPgc && task.seasonId > 0L) {
                                        nav.push(Route.Pgc(task.seasonId, task.epId, offline = true))
                                    } else {
                                        nav.push(Route.Video(task.bvid, cid = task.cid, offline = true))
                                    }
                                } else {
                                    nav.push(Route.Downloads)
                                }
                            },
                        )

                        MeLandscapeSection.BANGUMI -> bangumiSectionItems(
                            loggedIn = loggedIn,
                            state = bangumiState,
                            limit = itemLimit,
                            onRetry = { bangumiVm?.refresh() },
                            onOpenCard = { card -> nav.push(Route.Pgc(card.seasonId, 0L)) },
                        )

                        MeLandscapeSection.FOLLOWING -> followingSectionItems(
                            loggedIn = loggedIn,
                            state = followingState,
                            limit = itemLimit,
                            onRetry = { followingVm?.refresh() },
                            onOpenUser = { user -> nav.push(Route.Space(user.mid)) },
                        )

                        MeLandscapeSection.MESSAGES -> item(key = "sec-messages") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(14.dp),
                                onClick = { nav.push(Route.Messages) },
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (!loggedIn) "登录后查看消息" else if (unread.total > 0) "共 ${unread.total} 条未读消息" else "暂无未读消息",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = scheme.onSurface,
                                    )
                                    if (loggedIn) {
                                        Text(
                                            text = "回复 ${unread.reply} · @我 ${unread.at} · 点赞 ${unread.like} · 私信 ${unread.session}",
                                            fontSize = 12.sp,
                                            color = scheme.onSurfaceSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MeLandscapeDetailTopBar(
    focusedSection: MeLandscapeSection?,
    defaultSections: List<MeLandscapeSection>,
    listState: LazyListState,
    trailingInset: Dp,
    nav: NavState,
    onClearFocus: () -> Unit,
    onOpenCustomize: () -> Unit,
    onEditProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageColor = pageContainerColor()
    PinnedBarDensity {
        val density = LocalDensity.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val barRowHeight = TitleRowHeight
        val pageBarHeight = statusBarTop + barRowHeight
        val triggerPx = remember(density) { with(density) { 12.dp.roundToPx() } }
        val scrolledDefaultSection by remember(listState, defaultSections, triggerPx) {
            derivedStateOf {
                if (defaultSections.isEmpty()) return@derivedStateOf null
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) return@derivedStateOf defaultSections.firstOrNull()
                val anchorItem = visible.lastOrNull { it.offset <= triggerPx } ?: visible.first()
                meSectionForItemKey(anchorItem.key) ?: defaultSections.firstOrNull()
            }
        }
        val currentSection = focusedSection ?: scrolledDefaultSection ?: defaultSections.firstOrNull()
        val titleText = currentSection?.label ?: "常用内容"
        val titleOrder = if (focusedSection != null) {
            meSectionOrder(focusedSection)
        } else {
            currentSection?.let { defaultSections.indexOf(it) } ?: -1
        }
        val titleTarget = remember(titleText, titleOrder) {
            MeRightTitleTarget(
                title = titleText,
                order = titleOrder,
            )
        }
        val barBlurEnabled = BlurEffectsEnabled
        val barScrollFraction: () -> Float = {
            if (barBlurEnabled) {
                AppBarBlurOverlayDefaults.scrollAlpha(listState.topBarScrollPx(), density)
            } else {
                1f
            }
        }
        val upstream = LocalBackdrop.current
        val upstreamLayer = upstream as? LayerBackdrop
        val barLayer = if (barBlurEnabled && upstream != null) {
            if (upstreamLayer != null) rememberLayerBackdrop(upstream = upstreamLayer) else rememberLayerBackdrop()
        } else {
            null
        }
        val moreExtraItems = remember(currentSection, nav, onOpenCustomize) {
            buildList {
                if (currentSection != null) {
                    add(
                        CouiMenuItem(
                            label = "查看全部（${currentSection.label}）",
                            icon = menuIcon(MenuViewAllIcon),
                            onClick = { nav.push(routeForSection(currentSection)) },
                        ),
                    )
                }
                add(
                    CouiMenuItem(
                        label = "自定义展开",
                        icon = menuIcon(MenuTopBarSettingsIcon),
                        onClick = onOpenCustomize,
                    ),
                )
            }
        }

        Box(modifier.fillMaxWidth()) {
            ProvideAppBarMaterialRecorder(barLayer) {
                AppBarSurface(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = pageColor,
                    scrollFraction = barScrollFraction,
                ) {
                    Box(Modifier.fillMaxWidth().height(pageBarHeight))
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 20.dp,
                        top = statusBarTop,
                        end = TopAppBarDefaults.ActionIconPadding + trailingInset,
                    )
                    .height(barRowHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedContent(
                    targetState = titleTarget,
                    contentKey = { it.title },
                    transitionSpec = {
                        val movingDown = targetState.order >= initialState.order
                        val shiftPx = with(density) { 8.dp.roundToPx() }
                        (fadeIn(
                            animationSpec = tween(durationMillis = 220, easing = COUIMoveEase),
                        ) + slideInVertically(
                            animationSpec = tween(durationMillis = 260, easing = COUIMoveEase),
                            initialOffsetY = { if (movingDown) shiftPx else -shiftPx },
                        )) togetherWith (fadeOut(
                            animationSpec = tween(durationMillis = 130, easing = COUIMoveEase),
                        ) + slideOutVertically(
                            animationSpec = tween(durationMillis = 180, easing = COUIMoveEase),
                            targetOffsetY = { if (movingDown) -shiftPx else shiftPx },
                        )) using SizeTransform(clip = false)
                    },
                    label = "me_landscape_detail_title",
                    modifier = Modifier.weight(1f),
                ) { current ->
                    Text(
                        text = current.title,
                        fontSize = with(density) { TopAppBarDefaults.ToolbarTitleTextSize.toSp() },
                        fontWeight = FontWeight(550),
                        color = COUITheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                }

                AnimatedVisibility(
                    visible = focusedSection != null,
                    enter = fadeIn(tween(200, easing = COUIMoveEase)),
                    exit = fadeOut(tween(140, easing = COUIMoveEase)),
                ) {
                    MePillButton(text = "默认展开", onClick = onClearFocus)
                }

                MeTopBarMoreButton(
                    nav = nav,
                    onEditProfile = onEditProfile,
                    extraItems = moreExtraItems,
                )
            }
        }
    }
}

private fun LazyListScope.watchLaterSectionItems(
    loggedIn: Boolean,
    state: erl.bilico.feature.watchlater.WatchLaterUiState?,
    limit: Int,
    onRetry: () -> Unit,
    onOpenVideo: (LibraryVideo) -> Unit,
) {
    when {
        !loggedIn -> item(key = "wl-login") { EmptyCard("登录后查看稍后再看") }
        state == null || (state.isLoading && state.items.isEmpty()) -> item(key = "wl-loading") { LoadingState() }
        state.error != null && state.items.isEmpty() -> item(key = "wl-error") { ErrorState(state.error, onRetry = onRetry) }
        state.items.isEmpty() -> item(key = "wl-empty") { EmptyCard("暂无稍后再看视频") }
        else -> items(state.items.take(limit), key = { "wl-${it.bvid}" }) { video ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(8.dp),
                onClick = { onOpenVideo(video) },
            ) {
                LibraryVideoBody(video = video)
            }
        }
    }
}

private fun LazyListScope.favoritesSectionItems(
    loggedIn: Boolean,
    state: erl.bilico.feature.favorite.FavoriteFoldersUiState?,
    limit: Int,
    onRetry: () -> Unit,
    onOpenFolder: (erl.bilico.data.model.FavoriteFolder) -> Unit,
) {
    when {
        !loggedIn -> item(key = "fav-login") { EmptyCard("登录后查看收藏夹") }
        state == null || (state.isLoading && state.items.isEmpty()) -> item(key = "fav-loading") { LoadingState() }
        state.error != null && state.items.isEmpty() -> item(key = "fav-error") { ErrorState(state.error, onRetry = onRetry) }
        state.items.isEmpty() -> item(key = "fav-empty") { EmptyCard("还没有收藏夹") }
        else -> items(state.items.take(limit), key = { "fav-${it.mediaId}" }) { folder ->
            FolderRow(folder = folder, onClick = { onOpenFolder(folder) })
        }
    }
}

private fun LazyListScope.historySectionItems(
    loggedIn: Boolean,
    state: erl.bilico.feature.history.HistoryTabState?,
    stats: Map<String, erl.bilico.data.model.HistoryStat>,
    limit: Int,
    onRetry: () -> Unit,
    onOpenItem: (HistoryItem) -> Unit,
) {
    when {
        !loggedIn -> item(key = "his-login") { EmptyCard("登录后查看历史记录") }
        state == null || (state.isInitialLoading && state.items.isEmpty()) -> item(key = "his-loading") { LoadingState() }
        state.error != null && state.items.isEmpty() -> item(key = "his-error") { ErrorState(state.error, onRetry = onRetry) }
        state.items.isEmpty() -> item(key = "his-empty") { EmptyCard("还没有历史记录") }
        else -> items(state.items.take(limit), key = { "his-${it.key}" }) { item ->
            HistoryRow(item = item, stat = stats[item.key], onClick = { onOpenItem(item) })
        }
    }
}

private fun LazyListScope.downloadsSectionItems(
    tasks: List<DownloadTask>,
    limit: Int,
    onOpenTask: (DownloadTask) -> Unit,
) {
    if (tasks.isEmpty()) {
        item(key = "dl-empty") { EmptyCard("暂无离线缓存") }
        return
    }
    items(tasks.take(limit), key = { "dl-${it.id}" }) { task ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(12.dp),
            onClick = { onOpenTask(task) },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = task.displayTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = COUITheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (task.isCompleted) "${task.qualityLabel} · 已缓存" else "${(task.progress * 100).toInt()}% · 下载中",
                        fontSize = 12.sp,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.bangumiSectionItems(
    loggedIn: Boolean,
    state: erl.bilico.feature.pgc.BangumiFollowUiState?,
    limit: Int,
    onRetry: () -> Unit,
    onOpenCard: (BangumiCard) -> Unit,
) {
    when {
        !loggedIn -> item(key = "bgm-login") { EmptyCard("登录后查看追番") }
        state == null || (state.isLoading && state.items.isEmpty()) -> item(key = "bgm-loading") { LoadingState() }
        state.error != null && state.items.isEmpty() -> item(key = "bgm-error") { ErrorState(state.error, onRetry = onRetry) }
        state.items.isEmpty() -> item(key = "bgm-empty") { EmptyCard("还没有追番") }
        else -> items(state.items.take(limit), key = { "bgm-${it.seasonId}" }) { card ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(8.dp),
                onClick = { onOpenCard(card) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val density = LocalDensity.current
                    val wPx = remember(density) { with(density) { 54.dp.roundToPx() } }
                    val coverUrl = remember(card.cover, wPx) { Formatters.sizedImageUrl(card.cover, wPx, wPx * 4 / 3) }
                    Box(Modifier.width(54.dp).aspectRatio(3f / 4f).clip(SquircleShape(8.dp))) {
                        CoverImage(url = coverUrl, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = card.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = COUITheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (card.subtitle.isNotBlank()) {
                            Text(
                                text = card.subtitle,
                                fontSize = 12.sp,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.followingSectionItems(
    loggedIn: Boolean,
    state: erl.bilico.feature.following.FollowingUiState?,
    limit: Int,
    onRetry: () -> Unit,
    onOpenUser: (FollowingUser) -> Unit,
) {
    when {
        !loggedIn -> item(key = "flw-login") { EmptyCard("登录后查看关注") }
        state == null || (state.isLoading && state.items.isEmpty()) -> item(key = "flw-loading") { LoadingState() }
        state.error != null && state.items.isEmpty() -> item(key = "flw-error") { ErrorState(state.error, onRetry = onRetry) }
        state.items.isEmpty() -> item(key = "flw-empty") { EmptyCard("还没有关注 UP 主") }
        else -> items(state.items.take(limit), key = { "flw-${it.mid}" }) { user ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(10.dp),
                onClick = { onOpenUser(user) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val faceUrl = remember(user.face) { Formatters.sizedImageUrl(user.face, 132, 132) }
                    Avatar(url = faceUrl, size = 40.dp, officialType = user.officialType)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = user.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = COUITheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (user.sign.isNotBlank()) {
                            Text(
                                text = user.sign,
                                fontSize = 12.sp,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCard(text: String) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Text(text = text, fontSize = 13.sp, color = COUITheme.colorScheme.onSurfaceSecondary)
    }
}

@Composable
private fun MePillButton(text: String, onClick: () -> Unit) {
    val scheme = COUITheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "me_pill_press_scale",
    )
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = scheme.primary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(SquircleShape(14.dp))
            .background(scheme.primary.copy(alpha = if (pressed) 0.18f else 0.12f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
internal fun MeLandscapeDefaultExpandDialog(
    enabledIds: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }

    OverlayDialog(
        show = show,
        title = "横屏「我的」默认展开",
        outsideMargin = DpSize(16.dp, 8.dp),
        onDismissRequest = { show = false },
        onDismissFinished = {
            if (!dismissed) {
                dismissed = true
                onDismiss()
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .scrollEndHaptic(),
        ) {
            MeLandscapeSection.entries.forEachIndexed { index, sec ->
                val pos = when (index) {
                    0 -> CardListPosition.Head
                    MeLandscapeSection.entries.lastIndex -> CardListPosition.Tail
                    else -> CardListPosition.Middle
                }
                SwitchPreference(
                    checked = sec.id in enabledIds,
                    onCheckedChange = { onToggle(sec.id) },
                    title = sec.label,
                    cardListPosition = pos,
                )
            }
        }
    }
}

private fun routeForSection(section: MeLandscapeSection): Route = when (section) {
    MeLandscapeSection.WATCH_LATER -> Route.WatchLater
    MeLandscapeSection.FAVORITES -> Route.Favorites
    MeLandscapeSection.HISTORY -> Route.History
    MeLandscapeSection.DOWNLOADS -> Route.Downloads
    MeLandscapeSection.BANGUMI -> Route.BangumiFollow
    MeLandscapeSection.FOLLOWING -> Route.Following
    MeLandscapeSection.MESSAGES -> Route.Messages
}

private fun openHistoryEntry(nav: NavState, item: HistoryItem) {
    val startSec = if (item.durationSec > 0 && item.progressSec >= item.durationSec - 5) 0L else item.progressSec.toLong()
    when {
        item.isPgc && item.seasonId > 0L -> nav.push(Route.Pgc(item.seasonId, item.epId, startSec))
        item.businessType == HistoryBusiness.LIVE && item.targetId > 0L -> nav.push(Route.LiveRoom(item.targetId))
        item.businessType == HistoryBusiness.ARTICLE && item.targetId > 0L -> nav.push(Route.Article(item.targetId, item.title))
        item.bvid.isNotBlank() -> nav.push(Route.Video(item.bvid, startSec = startSec))
    }
}
