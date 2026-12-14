@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.download

import erl.bilico.platform.PlatformBackHandler
import erl.bilico.platform.rememberHorizontalSafePadding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import erl.bilico.data.model.DownloadTask
import erl.bilico.di.AppContainer
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.Route
import erl.bilico.ui.components.ConfirmDialog
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.MultiSelectSlideRow
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.compactNavBarBottomPadding
import io.github.suqi8.coui.kmp.basic.BottomFloatingToolbar
import io.github.suqi8.coui.kmp.basic.BottomFloatingToolbarDefaults
import io.github.suqi8.coui.kmp.basic.BottomFloatingToolbarGroup
import io.github.suqi8.coui.kmp.basic.BottomFloatingToolbarItem
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.SwipeRevealAction
import io.github.suqi8.coui.kmp.basic.SwipeRevealBox
import io.github.suqi8.coui.kmp.basic.SwipeRevealDefaults
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.basic.rememberSwipeRevealState
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.icon.extended.Delete
import io.github.suqi8.coui.kmp.icon.extended.FileDownloads
import io.github.suqi8.coui.kmp.icon.extended.Pause
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.icon.extended.SelectAll
import io.github.suqi8.coui.kmp.icon.extended.Share
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.math.roundToInt

@Composable
fun DownloadsScreen(
    container: AppContainer,
    nav: NavState,
) {
    val viewModel: DownloadsViewModel = viewModel {
        DownloadsViewModel(container.downloads)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var openKey by remember { mutableStateOf<String?>(null) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var exportTargets by remember { mutableStateOf<List<DownloadTask>?>(null) }
    val selectedCompleted = remember(state.completedTasks, state.selectedIds) {
        state.completedTasks.filter { it.id in state.selectedIds }
    }
    val backdrop = rememberLayerBackdrop()

    PlatformBackHandler(enabled = state.selectionMode) { viewModel.exitSelection() }

    val barTitle = when {
        state.selectionMode && state.selectedIds.isNotEmpty() -> "已选 ${state.selectedIds.size} 项"
        state.selectionMode -> "选择缓存"
        else -> "离线缓存"
    }

    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        SecondaryPage(
            title = barTitle,
            onBack = { if (state.selectionMode) viewModel.exitSelection() else nav.pop() },
            listState = listState,
            platformBarMaterial = false,
            backdrop = backdrop,
            contentBottomPadding = if (state.selectionMode) 96.dp + compactNavBarBottomPadding() else null,
            actions = {
                if (state.selectionMode) {
                    val allSelected = state.selectedIds.containsAll(state.allIds) && state.allIds.isNotEmpty()
                    HighlightedIconButton(
                        onClick = viewModel::toggleSelectAll,
                        modifier = Modifier
                            .couiTopAppBarActionItem()
                            .testTag("downloads_select_all"),
                    ) {
                        Icon(
                            imageVector = COUIIcons.SelectAll,
                            contentDescription = if (allSelected) "全不选" else "全选",
                            modifier = Modifier.size(24.dp),
                            tint = if (allSelected) {
                                COUITheme.colorScheme.primary
                            } else {
                                COUITheme.colorScheme.onSurface
                            },
                        )
                    }
                    HighlightedIconButton(
                        onClick = viewModel::exitSelection,
                        modifier = Modifier
                            .couiTopAppBarActionItem()
                            .testTag("downloads_cancel_select"),
                    ) {
                        Icon(
                            imageVector = COUIIcons.Close,
                            contentDescription = "取消",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                } else if (state.hasAnyTask) {
                if (state.hasRunning) {
                    HighlightedIconButton(
                        onClick = viewModel::pauseAll,
                        modifier = Modifier.couiTopAppBarActionItem(),
                    ) {
                        Icon(COUIIcons.Pause, "全部暂停", Modifier.size(24.dp))
                    }
                } else if (state.hasPausedOrFailed) {
                    HighlightedIconButton(
                        onClick = viewModel::resumeAll,
                        modifier = Modifier.couiTopAppBarActionItem(),
                    ) {
                        Icon(COUIIcons.Play, "全部继续", Modifier.size(24.dp))
                    }
                }
                HighlightedIconButton(
                    onClick = {
                        openKey = null
                        viewModel.enterSelection()
                    },
                    modifier = Modifier
                        .couiTopAppBarActionItem()
                        .testTag("downloads_multi_select"),
                ) {
                    Icon(COUIIcons.SelectAll, "多选", Modifier.size(24.dp))
                }
            }
        },
    ) {
        if (!state.hasAnyTask) {
            item(key = "empty") {
                EmptyState(
                    text = "还没有离线缓存的视频\n在视频或番剧详情页点击「缓存」即可离线观看",
                    icon = COUIIcons.FileDownloads,
                )
            }
            return@SecondaryPage
        }

        item(key = "summary") {
            StorageSummaryCard(
                completedCount = state.completedTasks.size,
                activeCount = state.activeTasks.size,
                totalBytes = state.totalCachedBytes,
            )
        }

        if (state.activeTasks.isNotEmpty()) {
            item(key = "active-title") {
                SectionTitle(
                    text = "正在下载（${state.activeTasks.size}）",
                    topPadding = 8.dp,
                )
            }
            items(
                items = state.activeTasks,
                key = { "active-${it.id}" },
                contentType = { "active-download" },
            ) { task ->
                MultiSelectSlideRow(
                    selectionMode = state.selectionMode,
                    selected = task.id in state.selectedIds,
                    onToggleSelect = { viewModel.toggleSelect(task.id) },
                    checkboxTag = "download_check_${task.id}",
                ) {
                    ActiveDownloadCard(
                        task = task,
                        coverUrl = container.downloads.localCoverUri(task) ?: task.coverUrl,
                        onClick = {
                            if (state.selectionMode) {
                                viewModel.toggleSelect(task.id)
                            } else if (task.isActive) {
                                viewModel.pause(task.id)
                            } else {
                                viewModel.resume(task.id)
                            }
                        },
                        onLongClick = {
                            if (!state.selectionMode) {
                                openKey = null
                                viewModel.enterSelection(task.id)
                            }
                        },
                        onTogglePauseResume = {
                            if (task.isActive) viewModel.pause(task.id) else viewModel.resume(task.id)
                        },
                        onDelete = { viewModel.deleteTask(task.id) },
                    )
                }
            }
        }

        if (state.completedTasks.isNotEmpty()) {
            item(key = "completed-title") {
                SectionTitle(
                    text = "已缓存（${state.completedTasks.size}）",
                    topPadding = if (state.activeTasks.isNotEmpty()) 12.dp else 8.dp,
                )
            }
            items(
                items = state.completedTasks,
                key = { "done-${it.id}" },
                contentType = { "completed-download" },
            ) { task ->
                val swipe = rememberSwipeRevealState()
                val cardCornerRadius = COUITheme.dimens.card.cornerRadius
                val swipeStyle = SwipeRevealDefaults.largeActionStyle(
                    cornerRadius = cardCornerRadius,
                    cornerWeight = CardDefaults.Weight,
                    containerColor = CardDefaults.defaultColors().color,
                )
                LaunchedEffect(swipe.isRevealed) {
                    if (swipe.isRevealed) openKey = task.id
                }
                LaunchedEffect(openKey) {
                    if (openKey != task.id && swipe.isRevealed) swipe.close()
                }
                LaunchedEffect(state.selectionMode) {
                    if (state.selectionMode && swipe.isRevealed) swipe.close()
                }
                MultiSelectSlideRow(
                    selectionMode = state.selectionMode,
                    selected = task.id in state.selectedIds,
                    onToggleSelect = { viewModel.toggleSelect(task.id) },
                    checkboxTag = "download_check_${task.id}",
                    modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                ) {
                    SwipeRevealBox(
                        actions = listOf(
                            SwipeRevealAction(
                                icon = COUIIcons.Share,
                                description = "导出",
                                onClick = {
                                    openKey = null
                                    scope.launch { swipe.close() }
                                    exportTargets = listOf(task)
                                },
                            ),
                            SwipeRevealAction(
                                description = "删除",
                                onClick = { viewModel.deleteTask(task.id) },
                            ),
                        ),
                        state = swipe,
                        enabled = !state.selectionMode,
                        style = swipeStyle,
                        dismissOnFullSwipe = true,
                    ) {
                        CompletedDownloadRow(
                            task = task,
                            coverUrl = container.downloads.localCoverUri(task) ?: task.coverUrl,
                            coverCornerRadius = cardCornerRadius,
                            coverCornerWeight = CardDefaults.Weight,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        when {
                                            state.selectionMode -> viewModel.toggleSelect(task.id)
                                            swipe.isRevealed -> scope.launch { swipe.close() }
                                            task.isPgc -> nav.push(
                                                Route.Pgc(
                                                    seasonId = task.seasonId,
                                                    epId = task.epId,
                                                    offline = true,
                                                ),
                                            )
                                            else -> nav.push(
                                                Route.Video(
                                                    bvid = task.bvid,
                                                    cid = task.cid,
                                                    offline = true,
                                                    initialAspect = task.aspect,
                                                ),
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        if (!state.selectionMode) {
                                            openKey = null
                                            viewModel.enterSelection(task.id)
                                        }
                                    },
                                )
                                .padding(8.dp),
                        )
                    }
                }
            }
        }
        }

        var keepToolbarMounted by remember { mutableStateOf(state.selectionMode) }
        var toolbarVisible by remember { mutableStateOf(state.selectionMode) }
        LaunchedEffect(state.selectionMode) {
            if (state.selectionMode) {
                keepToolbarMounted = true
                toolbarVisible = false
                yield()
                toolbarVisible = true
            } else {
                toolbarVisible = false
                delay(450)
                keepToolbarMounted = false
            }
        }
        val extraHidePx = with(LocalDensity.current) { (compactNavBarBottomPadding() + 24.dp).roundToPx() }
        val extraHideFraction by animateFloatAsState(
            targetValue = if (toolbarVisible) 0f else 1f,
            animationSpec = BottomFloatingToolbarDefaults.TranslationYSpring,
        )

        if (keepToolbarMounted) {
            CompositionLocalProvider(LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null) {
                PinnedBarDensity {
                    BottomFloatingToolbar(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(rememberHorizontalSafePadding())
                            .padding(bottom = compactNavBarBottomPadding())
                            .offset { IntOffset(0, (extraHideFraction * extraHidePx).roundToInt()) },
                        backdrop = if (BlurEffectsEnabled) backdrop else null,
                        visible = toolbarVisible,
                    ) {
                        BottomFloatingToolbarGroup {
                            BottomFloatingToolbarItem(
                                label = "导出",
                                icon = COUIIcons.Share,
                                enabled = state.selectionMode && selectedCompleted.isNotEmpty(),
                                onClick = { exportTargets = selectedCompleted },
                            )
                            BottomFloatingToolbarItem(
                                label = "删除",
                                icon = COUIIcons.Delete,
                                enabled = state.selectionMode && state.selectedIds.isNotEmpty(),
                                onClick = { confirmBatchDelete = true },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmBatchDelete) {
        ConfirmDialog(
            title = "删除离线缓存",
            message = "确定要删除选中的 ${state.selectedIds.size} 个缓存视频吗？本地文件将被永久清理。",
            confirmText = "删除",
            onDismiss = { confirmBatchDelete = false },
            onConfirm = {
                confirmBatchDelete = false
                viewModel.deleteSelected()
            },
        )
    }

    val targets = exportTargets
    if (!targets.isNullOrEmpty()) {
        DownloadExportDialog(
            tasks = targets,
            viewModel = viewModel,
            onDismiss = { exportTargets = null },
            onExportFinished = {
                if (state.selectionMode) viewModel.exitSelection()
            },
        )
    }
}
