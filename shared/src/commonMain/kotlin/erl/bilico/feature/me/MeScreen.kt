package erl.bilico.feature.me

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.data.settings.MeLandscapeSection
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.platform.rememberSingleColumnHorizontalPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.di.AppContainer
import erl.bilico.feature.login.LoginContent
import erl.bilico.feature.login.LoginViewModel
import erl.bilico.ui.MeIconPalette
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.meEntryIconColor
import erl.bilico.ui.components.ConfirmDialog
import erl.bilico.ui.components.MeBangumiIcon
import erl.bilico.ui.components.MeDownloadsIcon
import erl.bilico.ui.components.MeFavoritesIcon
import erl.bilico.ui.components.MeFollowIcon
import erl.bilico.ui.components.MeHistoryIcon
import erl.bilico.ui.components.MeLogoutIcon
import erl.bilico.ui.components.MeMessageIcon
import erl.bilico.ui.components.MeSettingsIcon
import erl.bilico.ui.components.MeSwitchAccountIcon
import erl.bilico.ui.components.MeWatchLaterIcon
import erl.bilico.ui.components.navBottomPadding
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

@Composable
fun MeScreen(
    container: AppContainer,
    nav: NavState,
    topInset: Dp,
    listState: LazyListState = rememberLazyListState(),
) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val sessions by container.session.sessions.collectAsStateWithLifecycle()
    val unread by container.messages.unread.collectAsStateWithLifecycle()
    val downloadTasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val activeDownloadCount = remember(downloadTasks) { downloadTasks.count { it.isActive } }
    val completedDownloadCount = remember(downloadTasks) { downloadTasks.count { it.isCompleted } }
    val activeDownloadProgress = remember(downloadTasks) {
        val active = downloadTasks.filter { it.isActive }
        when {
            active.isEmpty() -> 0f
            active.all { it.totalBytes > 0L } -> {
                val total = active.sumOf { it.totalBytes }.coerceAtLeast(1L)
                (active.sumOf { it.downloadedBytes }.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            }

            else -> {
                (active.sumOf { it.progress.toDouble() } / active.size).toFloat().coerceIn(0f, 1f)
            }
        }
    }
    val current = account
    val scope = rememberCoroutineScope()
    var confirmLogout by remember { mutableStateOf(false) }
    var switchAccounts by remember { mutableStateOf(false) }
    var customizeExpandedOpen by remember { mutableStateOf(false) }
    var focusedSectionId by rememberSaveable { mutableStateOf<String?>(null) }
    val expandedSectionIds by container.settings.meLandscapeSections.collectAsStateWithLifecycle()
    val isLandscape = LocalScreenConfig.current.isLandscape
    val focusedSection = remember(focusedSectionId) { focusedSectionId?.let(MeLandscapeSection::fromId) }
    val rightListState = rememberLazyListState()
    LaunchedEffect(focusedSectionId) {
        if (isLandscape) rightListState.scrollToItem(0)
    }

    val fallbackOverscroll = rememberOverscrollEffect()
    val fallbackScrollState = rememberScrollableState { 0f }
    val fitsInViewport = !listState.canScrollForward && !listState.canScrollBackward
    BindScrollToTop(listState)

    LaunchedEffect(current?.mid) {
        if (current != null) {
            container.session.refreshProfile()
            container.memberProfile.fetchEditableProfile()
        }
    }

    fun selectOrOpen(section: MeLandscapeSection, fallbackRoute: Route) {
        if (!isLandscape) {
            nav.push(fallbackRoute)
            return
        }
        focusedSectionId = if (focusedSectionId == section.id) null else section.id
    }

    fun LazyListScope.meMenuItems() {
        if (current == null) {
            if (sessions.isNotEmpty()) {
                item(key = "account-switch") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = CardDefaults.GroupCornerRadius,
                        insideMargin = PaddingValues(0.dp),
                        weight = CardDefaults.GroupWeight,
                    ) {
                        EntryRow(
                            title = "切换账号",
                            icon = MeSwitchAccountIcon,
                            palette = MeIconPalette.Blue,
                            position = CardListPosition.None,
                            onClick = { switchAccounts = true },
                        )
                    }
                }
            }
            item(key = "login") {
                LoginSection(
                    container = container,
                    onWebLogin = { nav.push(Route.WebLogin) },
                )
            }
        } else {
            item(key = "profile") {
                ProfileCard(
                    account = current,
                    onOpenSpace = { nav.push(Route.Space(current.mid)) },
                    onOpenFollowing = { nav.push(Route.Following) },
                )
            }
        }

        item(key = "entries") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.GroupCornerRadius,
                insideMargin = PaddingValues(0.dp),
                weight = CardDefaults.GroupWeight,
            ) {
                EntryRow(
                    title = "历史记录",
                    icon = MeHistoryIcon,
                    palette = MeIconPalette.Blue,
                    position = CardListPosition.Head,
                    statusText = if (isLandscape && focusedSection == MeLandscapeSection.HISTORY) "当前" else null,
                    onClick = { selectOrOpen(MeLandscapeSection.HISTORY, Route.History) },
                )
                EntryRow(
                    title = "消息",
                    icon = MeMessageIcon,
                    palette = MeIconPalette.Green,
                    position = CardListPosition.Middle,
                    statusText = unread.total.takeIf { it > 0 }?.toString()
                        ?: if (isLandscape && focusedSection == MeLandscapeSection.MESSAGES) "当前" else null,
                    showRedDot = unread.total > 0,
                    onClick = { selectOrOpen(MeLandscapeSection.MESSAGES, Route.Messages) },
                )
                EntryRow(
                    title = "收藏夹",
                    icon = MeFavoritesIcon,
                    palette = MeIconPalette.Yellow,
                    position = CardListPosition.Middle,
                    statusText = if (isLandscape && focusedSection == MeLandscapeSection.FAVORITES) "当前" else null,
                    onClick = { selectOrOpen(MeLandscapeSection.FAVORITES, Route.Favorites) },
                )
                EntryRow(
                    title = "稍后再看",
                    icon = MeWatchLaterIcon,
                    palette = MeIconPalette.Orange,
                    position = CardListPosition.Middle,
                    statusText = if (isLandscape && focusedSection == MeLandscapeSection.WATCH_LATER) "当前" else null,
                    onClick = { selectOrOpen(MeLandscapeSection.WATCH_LATER, Route.WatchLater) },
                )
                EntryRow(
                    title = "离线缓存",
                    icon = MeDownloadsIcon,
                    palette = MeIconPalette.Blue,
                    position = CardListPosition.Middle,
                    endActionReplacement = {
                        OfflineCacheEndAction(
                            activeCount = activeDownloadCount,
                            completedCount = completedDownloadCount,
                            progress = activeDownloadProgress,
                        )
                    },
                    onClick = { selectOrOpen(MeLandscapeSection.DOWNLOADS, Route.Downloads) },
                )
                EntryRow(
                    title = "追番",
                    icon = MeBangumiIcon,
                    palette = MeIconPalette.Yellow,
                    position = CardListPosition.Middle,
                    statusText = if (isLandscape && focusedSection == MeLandscapeSection.BANGUMI) "当前" else null,
                    onClick = { selectOrOpen(MeLandscapeSection.BANGUMI, Route.BangumiFollow) },
                )
                EntryRow(
                    title = "关注",
                    icon = MeFollowIcon,
                    palette = MeIconPalette.Blue,
                    position = CardListPosition.Middle,
                    statusText = if (isLandscape && focusedSection == MeLandscapeSection.FOLLOWING) "当前" else null,
                    onClick = { selectOrOpen(MeLandscapeSection.FOLLOWING, Route.Following) },
                )
                EntryRow(
                    title = "设置",
                    icon = MeSettingsIcon,
                    palette = MeIconPalette.Neutral,
                    position = CardListPosition.Tail,
                    onClick = { nav.push(Route.Settings) },
                )
            }
        }

        if (current != null) {
            item(key = "logout") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    EntryRow(
                        title = "切换账号",
                        icon = MeSwitchAccountIcon,
                        palette = MeIconPalette.Blue,
                        position = CardListPosition.Head,
                        onClick = { switchAccounts = true },
                    )
                    EntryRow(
                        title = "退出登录",
                        icon = MeLogoutIcon,
                        palette = MeIconPalette.Red,
                        position = CardListPosition.Tail,
                        onClick = { confirmLogout = true },
                    )
                }
            }
        }
    }

    if (isLandscape) {
        val safePadding = rememberHorizontalSafePadding()
        val layoutDirection = LocalLayoutDirection.current
        Row(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(0.36f)
                    .fillMaxHeight()
                    .scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
                    top = topInset + 12.dp,
                    end = 6.dp,
                    bottom = 112.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                meMenuItems()
            }
            MeLandscapeRightPane(
                container = container,
                nav = nav,
                loggedInMid = current?.mid,
                topInset = topInset,
                rightListState = rightListState,
                focusedSection = focusedSection,
                expandedSectionIds = expandedSectionIds,
                onClearFocus = { focusedSectionId = null },
                onOpenCustomize = { customizeExpandedOpen = true },
                modifier = Modifier.weight(0.64f),
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .overscroll(fallbackOverscroll)
                .scrollable(
                    state = fallbackScrollState,
                    orientation = Orientation.Vertical,
                    enabled = fitsInViewport,
                    overscrollEffect = fallbackOverscroll,
                ),
        ) {
            val horizontalPadding = rememberSingleColumnHorizontalPadding()
            val layoutDirection = LocalLayoutDirection.current
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = horizontalPadding.calculateLeftPadding(layoutDirection),
                    top = topInset + 12.dp,
                    end = horizontalPadding.calculateRightPadding(layoutDirection),
                    bottom = 112.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                meMenuItems()
            }
        }
    }

    if (customizeExpandedOpen) {
        MeLandscapeDefaultExpandDialog(
            enabledIds = expandedSectionIds,
            onToggle = container.settings::toggleMeLandscapeSection,
            onDismiss = { customizeExpandedOpen = false },
        )
    }

    if (switchAccounts) {
        AccountSwitchDialog(
            sessions = sessions,
            activeMid = current?.mid,
            onDismiss = { switchAccounts = false },
            onSwitch = { mid ->
                switchAccounts = false
                scope.launch { container.session.switchAccount(mid) }
            },
            onRemove = { mid ->
                scope.launch { container.session.removeAccount(mid) }
            },
            onAdd = {
                switchAccounts = false
                nav.push(Route.Login)
            },
        )
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "退出登录",
            message = "只退出当前账号。还有别的已保存账号时会自动换过去，没有的话需要重新扫码或网页登录。",
            confirmText = "退出",
            onDismiss = { confirmLogout = false },
            onConfirm = {
                confirmLogout = false
                container.scope.launch { container.session.logout() }
            },
        )
    }
}

/** 带图标的一行设置项：默认用 COUI 箭头行，传入 [endActionReplacement] 时替换右侧箭头。 */
@Composable
private fun EntryRow(
    title: String,
    icon: ImageVector,
    palette: MeIconPalette,
    position: CardListPosition,
    statusText: String? = null,
    showRedDot: Boolean = false,
    endActionReplacement: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val startIcon: @Composable () -> Unit = {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = meEntryIconColor(palette),
            modifier = Modifier.size(24.dp),
        )
    }
    if (endActionReplacement != null) {
        BasicComponent(
            title = title,
            cardListPosition = position,
            startAction = startIcon,
            endActions = endActionReplacement,
            onClick = onClick,
        )
    } else {
        ArrowPreference(
            title = title,
            statusText = statusText,
            showRedDot = showRedDot,
            cardListPosition = position,
            startAction = startIcon,
            onClick = onClick,
        )
    }
}

@Composable
private fun LoginSection(
    container: AppContainer,
    onWebLogin: () -> Unit,
) {
    val loginViewModel: LoginViewModel = viewModel {
        LoginViewModel(container.session)
    }
    val loginState by loginViewModel.state.collectAsStateWithLifecycle()
    DisposableEffect(loginViewModel) {
        onDispose { loginViewModel.stop() }
    }
    LoginContent(
        state = loginState,
        onRefresh = loginViewModel::refreshQr,
        onWebLogin = onWebLogin,
    )
}
