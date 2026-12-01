@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.Avatar
import erl.bilico.ui.components.CoverImage
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LibraryVideoBody
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.navBottomPadding
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

private const val MAX_DEFAULT_SECTION_ITEMS = 6
private const val MAX_FOCUSED_SECTION_ITEMS = 20

@Composable
internal fun MeLandscapeRightPane(
    container: AppContainer,
    nav: NavState,
    loggedInMid: Long?,
    topInset: Dp,
    rightListState: LazyListState,
    focusedSection: MeLandscapeSection?,
    expandedSectionIds: List<String>,
    onClearFocus: () -> Unit,
    onOpenCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeSections = remember(focusedSection, expandedSectionIds) {
        if (focusedSection != null) {
            listOf(focusedSection)
        } else {
            expandedSectionIds.mapNotNull(MeLandscapeSection::fromId)
        }
    }
    val itemLimit = if (focusedSection != null) MAX_FOCUSED_SECTION_ITEMS else MAX_DEFAULT_SECTION_ITEMS
    val loggedIn = loggedInMid != null && loggedInMid > 0L

    val watchLaterVm: WatchLaterViewModel? = if (MeLandscapeSection.WATCH_LATER in activeSections) {
        viewModel(key = "me-wl-$loggedInMid") { WatchLaterViewModel(container.watchLater) }
    } else null
    val favoritesVm: FavoriteFoldersViewModel? = if (MeLandscapeSection.FAVORITES in activeSections) {
        viewModel(key = "me-fav-$loggedInMid") { FavoriteFoldersViewModel(container.favorites, container.session) }
    } else null
    val historyVm: HistoryViewModel? = if (MeLandscapeSection.HISTORY in activeSections) {
        viewModel(key = "me-his-$loggedInMid") { HistoryViewModel(container.history) }
    } else null
    val bangumiVm: BangumiFollowViewModel? = if (MeLandscapeSection.BANGUMI in activeSections) {
        viewModel(key = "me-bgm-$loggedInMid") { BangumiFollowViewModel(container.pgc, container.session) }
    } else null
    val followingVm: FollowingViewModel? = if (MeLandscapeSection.FOLLOWING in activeSections) {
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

    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    val scheme = COUITheme.colorScheme

    LazyColumn(
        state = rightListState,
        modifier = modifier
            .fillMaxHeight()
            .scrollEndHaptic()
            .testTag("me_landscape_right_pane"),
        contentPadding = PaddingValues(
            start = 6.dp,
            top = topInset + 12.dp,
            end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
            bottom = 112.dp + navBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "right-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = focusedSection?.label ?: "常用内容",
                    style = COUITheme.textStyles.title4,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (focusedSection != null) {
                    MePillButton(text = "默认展开") { onClearFocus() }
                    MePillButton(text = "完整页") { nav.push(routeForSection(focusedSection)) }
                } else {
                    MePillButton(text = "自定义展开", onClick = onOpenCustomize)
                }
            }
        }

        if (activeSections.isEmpty()) {
            item(key = "right-empty") {
                Card(modifier = Modifier.fillMaxWidth(), onClick = onOpenCustomize) {
                    EmptyState(text = "未选择默认展开项，点击「自定义展开」勾选想要展示的内容")
                }
            }
            return@LazyColumn
        }

        activeSections.forEach { section ->
            if (focusedSection == null) {
                item(key = "sec-header-${section.id}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle(
                            text = section.label,
                            topPadding = 0.dp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "查看全部",
                            fontSize = 13.sp,
                            color = scheme.primary,
                            modifier = Modifier
                                .clip(SquircleShape(8.dp))
                                .clickable { nav.push(routeForSection(section)) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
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
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = scheme.primary,
        modifier = Modifier
            .clip(SquircleShape(14.dp))
            .background(scheme.primary.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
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
