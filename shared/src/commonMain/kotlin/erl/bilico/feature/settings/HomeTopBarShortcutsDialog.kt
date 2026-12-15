package erl.bilico.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.settings.HomeTopBarShortcut
import erl.bilico.data.settings.HomeTopBarShortcutsLayout
import erl.bilico.data.settings.HomeTopBarSlotTarget
import erl.bilico.ui.iconVector
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.layout.SheetActionButton
import io.github.suqi8.coui.kmp.layout.SheetCloseCapsule
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.PressFeedbackType
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TwoRowPreviewTabs = listOf("推荐", "关注", "热门", "排行榜")
private val SingleRowPreviewTabs = listOf("推荐", "关注", "热门")
private val UnreadDotRed = Color(0xFFFB4B5A)

private sealed interface TileHoverAction {
    data class Left(val centerInRoot: Offset, val replacing: Boolean) : TileHoverAction
    data class InsertRight(val insertIndex: Int, val centerInRoot: Offset, val visualShiftNeeded: Boolean) : TileHoverAction
    data class ReplaceRight(val index: Int, val centerInRoot: Offset) : TileHoverAction
}

private data class ActiveSlotDrag(
    val from: HomeTopBarSlotTarget,
    val shortcut: HomeTopBarShortcut,
    val startCenterInRoot: Offset,
    val centerInRoot: Offset,
    val baseCenters: Map<HomeTopBarSlotTarget, Offset>,
    val pitchPx: Float,
    val liveRightOrder: List<Int>,
    val hoverLeft: Boolean = false,
    val hoverRightFromLeft: Int? = null,
    val removeActive: Boolean = false,
)

private data class SettlingSlotDrag(
    val shortcut: HomeTopBarShortcut,
    val fromCenterInRoot: Offset,
    val toCenterInRoot: Offset,
    val remove: Boolean,
    val nextLayout: HomeTopBarShortcutsLayout?,
    val nextSelected: HomeTopBarSlotTarget?,
)

private data class ActiveTileDrag(
    val shortcut: HomeTopBarShortcut,
    val originTileCenterInRoot: Offset,
    val pointerInRoot: Offset,
    val baseLeftRect: Rect?,
    val baseRightRects: List<Rect>,
    val pitchPx: Float,
    val hoverAction: TileHoverAction? = null,
)

private data class SettlingTileDrag(
    val shortcut: HomeTopBarShortcut,
    val fromCenterInRoot: Offset,
    val toCenterInRoot: Offset,
    val initialPillWidthPx: Float,
    val commitToBar: Boolean,
    val fadingOutSlot: HomeTopBarSlotTarget?,
    val hoverAction: TileHoverAction?,
    val nextLayout: HomeTopBarShortcutsLayout?,
    val nextSelected: HomeTopBarSlotTarget?,
)

/**
 * 首页顶栏快捷入口自定义面板（方案 A）：
 * - 全链路同心超椭圆圆角 + 真实 COUI 轮廓分段胶囊顶栏预览；
 * - 顶栏支持点击选槽、左右实时挤开换位、往下拖出或点 × 移除；
 * - 备选宫格支持轻点快填，或长按拖入顶栏（实时左右让位 / 微沉替换 + 吸附缩球无痕落位）。
 */
@Composable
internal fun HomeTopBarShortcutsDialog(
    layout: HomeTopBarShortcutsLayout,
    initialSingleRow: Boolean = false,
    onUpdateLayout: (HomeTopBarShortcutsLayout) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }

    var previewSingleRow by remember { mutableStateOf(initialSingleRow) }
    var previewTabIndex by remember { mutableIntStateOf(0) }
    var selectedTarget by remember {
        mutableStateOf<HomeTopBarSlotTarget>(
            HomeTopBarSlotTarget.Right(
                layout.right.size.coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT - 1),
            ),
        )
    }

    LaunchedEffect(layout.right.size) {
        val current = selectedTarget
        if (current is HomeTopBarSlotTarget.Right && current.index > layout.right.size) {
            selectedTarget = HomeTopBarSlotTarget.Right(
                layout.right.size.coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT - 1),
            )
        }
    }

    var committedOverrideLayout by remember { mutableStateOf<HomeTopBarShortcutsLayout?>(null) }
    val displayLayout = committedOverrideLayout ?: layout
    LaunchedEffect(layout) {
        if (committedOverrideLayout == layout) {
            committedOverrideLayout = null
        }
    }

    var badgeBloomGeneration by remember { mutableIntStateOf(0) }
    var badgeBloomSlot by remember { mutableStateOf<Pair<HomeTopBarSlotTarget, HomeTopBarShortcut>?>(null) }
    LaunchedEffect(badgeBloomGeneration) {
        if (badgeBloomGeneration == 0) return@LaunchedEffect
        delay(260L)
        badgeBloomSlot = null
    }

    val latestLayout by rememberUpdatedState(displayLayout)
    val latestOnUpdate by rememberUpdatedState(onUpdateLayout)
    val coroutineScope = rememberCoroutineScope()

    val slotRectsInRoot = remember { mutableStateMapOf<HomeTopBarSlotTarget, Rect>() }
    val tileRectsInRoot = remember { mutableStateMapOf<HomeTopBarShortcut, Rect>() }
    var topBarRectInRoot by remember { mutableStateOf<Rect?>(null) }
    var containerRootOffset by remember { mutableStateOf(Offset.Zero) }
    var activeGhostSizePx by remember { mutableStateOf(IntSize.Zero) }

    var activeSlotDrag by remember { mutableStateOf<ActiveSlotDrag?>(null) }
    var settlingSlotDrag by remember { mutableStateOf<SettlingSlotDrag?>(null) }
    var activeTileDrag by remember { mutableStateOf<ActiveTileDrag?>(null) }
    var settlingTileDrag by remember { mutableStateOf<SettlingTileDrag?>(null) }
    var slotSettleJob by remember { mutableStateOf<Job?>(null) }
    var tileSettleJob by remember { mutableStateOf<Job?>(null) }
    var transientlyFullMessage by remember { mutableStateOf(false) }

    LaunchedEffect(transientlyFullMessage) {
        if (!transientlyFullMessage) return@LaunchedEffect
        delay(1800L)
        transientlyFullMessage = false
    }

    val density = LocalDensity.current
    val slotPitchDefaultPx = with(density) { 40.dp.toPx() }
    val slotVisualSizePx = with(density) { 34.dp.toPx() }
    val removeDropBelowBarPx = with(density) { 14.dp.toPx() }
    val removeMinDyPx = with(density) { 34.dp.toPx() }
    val touchLiftPx = with(density) { 24.dp.toPx() }

    val slotSettleAnim = remember { Animatable(0f) }
    val tileSettleAnim = remember { Animatable(0f) }

    fun beginSlotSettle(settling: SettlingSlotDrag) {
        slotSettleJob?.cancel()
        slotSettleJob = coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            slotSettleAnim.snapTo(0f)
            settlingSlotDrag = settling
            try {
                slotSettleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                )
                settling.nextLayout?.let { next ->
                    val normalized = next.normalized()
                    committedOverrideLayout = normalized
                    latestOnUpdate(normalized)
                }
                settling.nextSelected?.let { sel ->
                    selectedTarget = sel
                    if (!settling.remove) {
                        badgeBloomSlot = sel to settling.shortcut
                        badgeBloomGeneration++
                    }
                }
            } finally {
                settlingSlotDrag = null
                activeSlotDrag = null
            }
        }
    }

    fun beginTileSettle(settling: SettlingTileDrag) {
        tileSettleJob?.cancel()
        tileSettleJob = coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            tileSettleAnim.snapTo(0f)
            settlingTileDrag = settling
            try {
                tileSettleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                )
                settling.nextLayout?.let { next ->
                    val normalized = next.normalized()
                    committedOverrideLayout = normalized
                    latestOnUpdate(normalized)
                }
                settling.nextSelected?.let { sel ->
                    selectedTarget = sel
                    badgeBloomSlot = sel to settling.shortcut
                    badgeBloomGeneration++
                }
            } finally {
                settlingTileDrag = null
                activeTileDrag = null
            }
        }
    }

    fun resolveTileHoverAction(
        pointerInRoot: Offset,
        drag: ActiveTileDrag,
    ): TileHoverAction? {
        val checkPos = Offset(pointerInRoot.x, pointerInRoot.y - touchLiftPx * 0.75f)
        val barRect = topBarRectInRoot ?: return null
        val inVerticalBar = checkPos.y in (barRect.top - 52f)..(barRect.bottom + 52f)
        if (!inVerticalBar) return null

        val leftRect = drag.baseLeftRect
        if (leftRect != null) {
            val onLeft = (abs(checkPos.x - leftRect.center.x) <= 72f && abs(checkPos.y - leftRect.center.y) <= 84f) ||
                (checkPos.x in (barRect.left - 24f)..(leftRect.right + 56f))
            if (onLeft) {
                return TileHoverAction.Left(
                    centerInRoot = leftRect.center,
                    replacing = latestLayout.left != null && latestLayout.left != drag.shortcut,
                )
            }
        }

        val rightRects = drag.baseRightRects
        if (rightRects.isEmpty()) return null
        val rightZoneLeft = rightRects.first().left - 72f
        if (checkPos.x !in rightZoneLeft..(barRect.right + 28f)) return null

        val rightList = latestLayout.right
        val rightCount = rightList.size
        val existingIdx = rightList.indexOf(drag.shortcut)
        val pitch = drag.pitchPx

        if (existingIdx == -1 && rightCount < HomeTopBarShortcutsLayout.MAX_RIGHT) {
            var insertIdx = 0
            for (i in 0 until rightCount) {
                if (checkPos.x > rightRects[i].center.x) insertIdx = i + 1
            }
            val needsExtraLeftSlot = rightCount < 2
            val baseX = if (needsExtraLeftSlot) rightRects[0].center.x - pitch else rightRects[0].center.x
            val center = Offset(baseX + insertIdx * pitch, rightRects[0].center.y)
            return TileHoverAction.InsertRight(
                insertIndex = insertIdx,
                centerInRoot = center,
                visualShiftNeeded = needsExtraLeftSlot,
            )
        }

        if (existingIdx != -1 && rightCount > 0) {
            var targetIdx = 0
            var bestDist = Float.MAX_VALUE
            for (i in 0 until rightCount) {
                val dist = abs(checkPos.x - rightRects[i].center.x)
                if (dist < bestDist) {
                    bestDist = dist
                    targetIdx = i
                }
            }
            return TileHoverAction.InsertRight(
                insertIndex = targetIdx,
                centerInRoot = rightRects[targetIdx].center,
                visualShiftNeeded = false,
            )
        }

        // 右侧已满 3 个且拖入的是新入口 -> 替换最近槽位
        var replaceIdx = 0
        var bestDist = Float.MAX_VALUE
        for (i in 0 until rightCount) {
            val dist = abs(checkPos.x - rightRects[i].center.x)
            if (dist < bestDist) {
                bestDist = dist
                replaceIdx = i
            }
        }
        return TileHoverAction.ReplaceRight(
            index = replaceIdx,
            centerInRoot = rightRects[replaceIdx].center,
        )
    }

    fun removeSlot(target: HomeTopBarSlotTarget) {
        committedOverrideLayout = null
        val next = latestLayout.removeSlot(target)
        latestOnUpdate(next)
        if (target is HomeTopBarSlotTarget.Right) {
            selectedTarget = HomeTopBarSlotTarget.Right(
                target.index.coerceAtMost(next.right.size).coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT - 1),
            )
        }
    }

    fun handleGridTileTap(shortcut: HomeTopBarShortcut) {
        if (activeTileDrag != null || settlingTileDrag != null || activeSlotDrag != null || settlingSlotDrag != null) return
        committedOverrideLayout = null
        val cur = latestLayout
        when (val target = selectedTarget) {
            HomeTopBarSlotTarget.Left -> {
                if (cur.left == shortcut) {
                    latestOnUpdate(cur.withLeft(null))
                } else {
                    badgeBloomSlot = HomeTopBarSlotTarget.Left to shortcut
                    badgeBloomGeneration++
                    latestOnUpdate(cur.withLeft(shortcut))
                }
            }
            is HomeTopBarSlotTarget.Right -> {
                val atTarget = cur.right.getOrNull(target.index)
                if (atTarget == shortcut) {
                    removeSlot(target)
                } else if (target.index >= cur.right.size &&
                    cur.right.size >= HomeTopBarShortcutsLayout.MAX_RIGHT &&
                    shortcut !in cur.right
                ) {
                    transientlyFullMessage = true
                } else {
                    val next = cur.placeShortcutAt(shortcut, target)
                    val landedIdx = next.right.indexOf(shortcut).takeIf { it >= 0 } ?: target.index
                    badgeBloomSlot = HomeTopBarSlotTarget.Right(landedIdx) to shortcut
                    badgeBloomGeneration++
                    latestOnUpdate(next)
                    if (target.index >= cur.right.size && next.right.size < HomeTopBarShortcutsLayout.MAX_RIGHT) {
                        selectedTarget = HomeTopBarSlotTarget.Right(next.right.size)
                    }
                }
            }
        }
    }

    val tileRows = remember { HomeTopBarShortcut.entries.chunked(3) }

    OverlayBottomSheet(
        show = show,
        title = null,
        insideMargin = DpSize(12.dp, 0.dp),
        startAction = {
            Box(Modifier.fillMaxWidth()) {
                SheetCloseCapsule(
                    onClick = { show = false },
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                Text(
                    text = "首页顶栏快捷入口",
                    style = COUITheme.textStyles.main.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = COUITheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        },
        endAction = {
            SheetActionButton(
                onClick = {
                    committedOverrideLayout = null
                    badgeBloomSlot = null
                    onReset()
                    selectedTarget = HomeTopBarSlotTarget.Right(
                        HomeTopBarShortcutsLayout.DEFAULT_RIGHT.size.coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT - 1),
                    )
                },
                modifier = Modifier.testTag("home_top_bar_shortcuts_reset"),
            ) {
                Icon(COUIIcons.Refresh, "恢复默认", Modifier.size(24.dp))
            }
        },
        onDismissRequest = { show = false },
        onDismissFinished = onDismiss,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { containerRootOffset = it.positionInRoot() }
                .testTag("home_top_bar_shortcuts_sheet"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HomeTopBarPreviewCard(
                    layout = displayLayout,
                    singleRow = previewSingleRow,
                    onSingleRowChange = { previewSingleRow = it },
                    selectedTabIndex = previewTabIndex,
                    onTabSelect = { previewTabIndex = it },
                    selectedTarget = selectedTarget,
                    activeSlotDrag = activeSlotDrag,
                    settlingSlotDrag = settlingSlotDrag,
                    activeTileDrag = activeTileDrag,
                    settlingTileDrag = settlingTileDrag,
                    badgeBloomSlot = badgeBloomSlot,
                    rightFullWarning = transientlyFullMessage,
                    onTopBarPositioned = { topBarRectInRoot = it },
                    onSlotPositioned = { target, rect -> slotRectsInRoot[target] = rect },
                    onSlotTap = { target -> selectedTarget = target },
                    onSlotRemove = { target -> removeSlot(target) },
                    onSlotDragStart = { target, shortcut, centerInRoot ->
                        selectedTarget = target
                        val base = slotRectsInRoot.mapValues { it.value.center }
                        val r0 = slotRectsInRoot[HomeTopBarSlotTarget.Right(0)]
                        val r1 = slotRectsInRoot[HomeTopBarSlotTarget.Right(1)]
                        val pitch = if (r0 != null && r1 != null) (r1.left - r0.left) else slotPitchDefaultPx
                        activeSlotDrag = ActiveSlotDrag(
                            from = target,
                            shortcut = shortcut,
                            startCenterInRoot = centerInRoot,
                            centerInRoot = centerInRoot,
                            baseCenters = base,
                            pitchPx = pitch,
                            liveRightOrder = List(latestLayout.right.size) { it },
                        )
                    },
                    onSlotDragMove = { rootCenter ->
                        val drag = activeSlotDrag ?: return@HomeTopBarPreviewCard
                        val bar = topBarRectInRoot
                        val dy = rootCenter.y - drag.startCenterInRoot.y
                        val removeActive = if (bar != null) {
                            rootCenter.y > bar.bottom + removeDropBelowBarPx && dy > removeMinDyPx
                        } else {
                            dy > removeMinDyPx
                        }
                        if (removeActive) {
                            activeSlotDrag = drag.copy(
                                centerInRoot = rootCenter,
                                removeActive = true,
                                hoverLeft = false,
                                hoverRightFromLeft = null,
                                liveRightOrder = List(latestLayout.right.size) { it },
                            )
                            return@HomeTopBarPreviewCard
                        }

                        if (drag.from == HomeTopBarSlotTarget.Left) {
                            var bestIdx: Int? = null
                            var bestDist = Float.MAX_VALUE
                            val slotCount = (latestLayout.right.size + 1).coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT)
                            for (i in 0 until slotCount) {
                                val c = drag.baseCenters[HomeTopBarSlotTarget.Right(i)] ?: continue
                                val dist = abs(rootCenter.x - c.x)
                                if (dist <= drag.pitchPx * 0.9f && abs(rootCenter.y - c.y) <= 92f && dist < bestDist) {
                                    bestDist = dist
                                    bestIdx = i
                                }
                            }
                            activeSlotDrag = drag.copy(
                                centerInRoot = rootCenter,
                                removeActive = false,
                                hoverRightFromLeft = bestIdx,
                            )
                            return@HomeTopBarPreviewCard
                        }

                        val fromRightIdx = (drag.from as HomeTopBarSlotTarget.Right).index
                        val leftCenter = drag.baseCenters[HomeTopBarSlotTarget.Left]
                        if (leftCenter != null &&
                            abs(rootCenter.x - leftCenter.x) <= 72f &&
                            abs(rootCenter.y - leftCenter.y) <= 90f
                        ) {
                            activeSlotDrag = drag.copy(
                                centerInRoot = rootCenter,
                                removeActive = false,
                                hoverLeft = true,
                                liveRightOrder = List(latestLayout.right.size) { it },
                            )
                            return@HomeTopBarPreviewCard
                        }

                        val nextOrder = drag.liveRightOrder.toMutableList()
                        val rightCount = nextOrder.size
                        if (rightCount > 1) {
                            val curVisual = nextOrder.indexOf(fromRightIdx)
                            var newVisual = curVisual
                            for (i in 0 until rightCount) {
                                val c = drag.baseCenters[HomeTopBarSlotTarget.Right(i)] ?: continue
                                if (i < curVisual && rootCenter.x < c.x + 8f) {
                                    newVisual = i
                                    break
                                }
                                if (i > curVisual && rootCenter.x > c.x - 8f) {
                                    newVisual = i
                                }
                            }
                            if (curVisual >= 0 && newVisual != curVisual) {
                                val moved = nextOrder.removeAt(curVisual)
                                nextOrder.add(newVisual, moved)
                            }
                        }
                        activeSlotDrag = drag.copy(
                            centerInRoot = rootCenter,
                            removeActive = false,
                            hoverLeft = false,
                            liveRightOrder = nextOrder,
                        )
                    },
                    onSlotDragEnd = {
                        val drag = activeSlotDrag ?: return@HomeTopBarPreviewCard
                        when {
                            drag.removeActive -> {
                                val next = latestLayout.removeSlot(drag.from)
                                val nextSel = if (drag.from is HomeTopBarSlotTarget.Right) {
                                    HomeTopBarSlotTarget.Right(
                                        drag.from.index.coerceAtMost(next.right.size)
                                            .coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT - 1),
                                    )
                                } else {
                                    selectedTarget
                                }
                                beginSlotSettle(
                                    SettlingSlotDrag(
                                        shortcut = drag.shortcut,
                                        fromCenterInRoot = drag.centerInRoot,
                                        toCenterInRoot = drag.centerInRoot + Offset(0f, 18f),
                                        remove = true,
                                        nextLayout = next,
                                        nextSelected = nextSel,
                                    ),
                                )
                            }
                            drag.from == HomeTopBarSlotTarget.Left && drag.hoverRightFromLeft != null -> {
                                val idx = drag.hoverRightFromLeft
                                val dest = HomeTopBarSlotTarget.Right(idx)
                                val destCenter = drag.baseCenters[dest] ?: drag.startCenterInRoot
                                val next = latestLayout.swapSlots(drag.from, dest)
                                val landedIdx = next.right.indexOf(drag.shortcut).takeIf { it >= 0 } ?: idx
                                beginSlotSettle(
                                    SettlingSlotDrag(
                                        shortcut = drag.shortcut,
                                        fromCenterInRoot = drag.centerInRoot,
                                        toCenterInRoot = destCenter,
                                        remove = false,
                                        nextLayout = next,
                                        nextSelected = HomeTopBarSlotTarget.Right(landedIdx),
                                    ),
                                )
                            }
                            drag.from is HomeTopBarSlotTarget.Right && drag.hoverLeft -> {
                                val destCenter = drag.baseCenters[HomeTopBarSlotTarget.Left] ?: drag.startCenterInRoot
                                val next = latestLayout.swapSlots(drag.from, HomeTopBarSlotTarget.Left)
                                beginSlotSettle(
                                    SettlingSlotDrag(
                                        shortcut = drag.shortcut,
                                        fromCenterInRoot = drag.centerInRoot,
                                        toCenterInRoot = destCenter,
                                        remove = false,
                                        nextLayout = next,
                                        nextSelected = HomeTopBarSlotTarget.Left,
                                    ),
                                )
                            }
                            drag.from is HomeTopBarSlotTarget.Right -> {
                                val finalVisualIdx = drag.liveRightOrder.indexOf(drag.from.index)
                                    .coerceAtLeast(0)
                                val dest = HomeTopBarSlotTarget.Right(finalVisualIdx)
                                val destCenter = drag.baseCenters[dest] ?: drag.startCenterInRoot
                                val reordered = drag.liveRightOrder.mapNotNull { latestLayout.right.getOrNull(it) }
                                val changed = drag.liveRightOrder.indices.any { drag.liveRightOrder[it] != it }
                                beginSlotSettle(
                                    SettlingSlotDrag(
                                        shortcut = drag.shortcut,
                                        fromCenterInRoot = drag.centerInRoot,
                                        toCenterInRoot = destCenter,
                                        remove = false,
                                        nextLayout = if (changed) latestLayout.copy(right = reordered).normalized() else null,
                                        nextSelected = dest,
                                    ),
                                )
                            }
                            else -> {
                                beginSlotSettle(
                                    SettlingSlotDrag(
                                        shortcut = drag.shortcut,
                                        fromCenterInRoot = drag.centerInRoot,
                                        toCenterInRoot = drag.startCenterInRoot,
                                        remove = false,
                                        nextLayout = null,
                                        nextSelected = drag.from,
                                    ),
                                )
                            }
                        }
                    },
                    onSlotDragCancel = {
                        activeSlotDrag = null
                    },
                )

                Spacer(Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .scrollEndHaptic(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "grid_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "备选入口（共 ${HomeTopBarShortcut.entries.size} 项）",
                                style = COUITheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                            Text(
                                text = "轻点填入 / 长按拖入顶栏",
                                style = COUITheme.textStyles.footnote1,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                    }

                    items(
                        items = tileRows,
                        key = { row -> row.joinToString(",") { it.id } },
                    ) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { shortcut ->
                                val inLeft = displayLayout.left == shortcut
                                val rightIdx = displayLayout.right.indexOf(shortcut)
                                val inRight = rightIdx != -1
                                val isTargetCurrent = when (val t = selectedTarget) {
                                    HomeTopBarSlotTarget.Left -> inLeft
                                    is HomeTopBarSlotTarget.Right -> rightIdx == t.index
                                }
                                val isUsedElsewhere = (inLeft || inRight) && !isTargetCurrent
                                val badgeText = when {
                                    inLeft -> "左侧"
                                    inRight -> "右 ${rightIdx + 1}"
                                    else -> null
                                }
                                ShortcutGridTile(
                                    shortcut = shortcut,
                                    badgeText = badgeText,
                                    isTargetCurrent = isTargetCurrent,
                                    isUsedElsewhere = isUsedElsewhere,
                                    isLifting = activeTileDrag?.shortcut == shortcut || settlingTileDrag?.shortcut == shortcut,
                                    modifier = Modifier
                                        .weight(1f)
                                        .onGloballyPositioned { tileRectsInRoot[shortcut] = it.boundsInRoot() },
                                    onTap = { handleGridTileTap(shortcut) },
                                    onDragStart = { startRoot ->
                                        if (settlingTileDrag != null || activeSlotDrag != null || settlingSlotDrag != null) return@ShortcutGridTile
                                        val leftRect = slotRectsInRoot[HomeTopBarSlotTarget.Left]
                                        val rightRects = buildList {
                                            val count = (latestLayout.right.size + 1).coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT)
                                            for (i in 0 until count) {
                                                slotRectsInRoot[HomeTopBarSlotTarget.Right(i)]?.let(::add)
                                            }
                                        }
                                        val pitch = if (rightRects.size >= 2) {
                                            rightRects[1].left - rightRects[0].left
                                        } else {
                                            slotPitchDefaultPx
                                        }
                                        val tileCenter = tileRectsInRoot[shortcut]?.center ?: startRoot
                                        val initial = ActiveTileDrag(
                                            shortcut = shortcut,
                                            originTileCenterInRoot = tileCenter,
                                            pointerInRoot = startRoot,
                                            baseLeftRect = leftRect,
                                            baseRightRects = rightRects,
                                            pitchPx = pitch,
                                        )
                                        activeTileDrag = initial.copy(
                                            hoverAction = resolveTileHoverAction(startRoot, initial),
                                        )
                                    },
                                    onDragBy = { delta ->
                                        val drag = activeTileDrag ?: return@ShortcutGridTile
                                        val nextPos = drag.pointerInRoot + delta
                                        activeTileDrag = drag.copy(
                                            pointerInRoot = nextPos,
                                            hoverAction = resolveTileHoverAction(nextPos, drag),
                                        )
                                    },
                                    onDragEnd = {
                                        val drag = activeTileDrag ?: return@ShortcutGridTile
                                        val action = drag.hoverAction
                                        val ghostStartCenter = drag.pointerInRoot - Offset(0f, touchLiftPx)
                                        val pillW = if (activeGhostSizePx.width > 0) {
                                            activeGhostSizePx.width.toFloat()
                                        } else {
                                            with(density) { 86.dp.toPx() }
                                        }

                                        if (action != null) {
                                            val cur = latestLayout
                                            val (toCenter, fadeSlot, nextLayout, nextSel) = when (action) {
                                                is TileHoverAction.Left -> {
                                                    Quad(
                                                        action.centerInRoot,
                                                        if (action.replacing) HomeTopBarSlotTarget.Left else null,
                                                        cur.withLeft(drag.shortcut),
                                                        HomeTopBarSlotTarget.Left,
                                                    )
                                                }
                                                is TileHoverAction.InsertRight -> {
                                                    val next = cur.insertRightAt(drag.shortcut, action.insertIndex)
                                                    val landedIdx = next.right.indexOf(drag.shortcut)
                                                        .coerceAtLeast(0)
                                                    Quad(
                                                        action.centerInRoot,
                                                        null,
                                                        next,
                                                        HomeTopBarSlotTarget.Right(landedIdx),
                                                    )
                                                }
                                                is TileHoverAction.ReplaceRight -> {
                                                    val next = cur.placeShortcutAt(
                                                        drag.shortcut,
                                                        HomeTopBarSlotTarget.Right(action.index),
                                                    )
                                                    val landedIdx = next.right.indexOf(drag.shortcut)
                                                        .coerceAtLeast(action.index)
                                                    Quad(
                                                        action.centerInRoot,
                                                        HomeTopBarSlotTarget.Right(action.index),
                                                        next,
                                                        HomeTopBarSlotTarget.Right(landedIdx),
                                                    )
                                                }
                                            }
                                            beginTileSettle(
                                                SettlingTileDrag(
                                                    shortcut = drag.shortcut,
                                                    fromCenterInRoot = ghostStartCenter,
                                                    toCenterInRoot = toCenter,
                                                    initialPillWidthPx = pillW,
                                                    commitToBar = true,
                                                    fadingOutSlot = fadeSlot,
                                                    hoverAction = action,
                                                    nextLayout = nextLayout,
                                                    nextSelected = nextSel,
                                                ),
                                            )
                                        } else {
                                            beginTileSettle(
                                                SettlingTileDrag(
                                                    shortcut = drag.shortcut,
                                                    fromCenterInRoot = ghostStartCenter,
                                                    toCenterInRoot = drag.originTileCenterInRoot,
                                                    initialPillWidthPx = pillW,
                                                    commitToBar = false,
                                                    fadingOutSlot = null,
                                                    hoverAction = null,
                                                    nextLayout = null,
                                                    nextSelected = null,
                                                ),
                                            )
                                        }
                                    },
                                    onDragCancel = {
                                        if (settlingTileDrag == null) {
                                            activeTileDrag = null
                                        }
                                    },
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    item(key = "bottom_space") { Spacer(Modifier.height(14.dp)) }
                }
            }

            // 1) 顶栏自身图标拖动 / 松手滑落浮层
            val slotOverlay = settlingSlotDrag ?: activeSlotDrag?.let {
                SettlingSlotDrag(
                    shortcut = it.shortcut,
                    fromCenterInRoot = it.centerInRoot,
                    toCenterInRoot = it.centerInRoot,
                    remove = it.removeActive,
                    nextLayout = null,
                    nextSelected = null,
                )
            }
            slotOverlay?.let { overlay ->
                val isSettling = settlingSlotDrag != null
                val t = if (isSettling) slotSettleAnim.value else 0f
                val scheme = COUITheme.colorScheme
                val isDark = scheme.background.luminance() < 0.5f
                val curCenter = lerp(overlay.fromCenterInRoot, overlay.toCenterInRoot, t)
                val localOffset = curCenter - containerRootOffset
                val circleSizePx = slotVisualSizePx
                val scale = when {
                    overlay.remove && isSettling -> lerpFloat(1.14f, 0.45f, t)
                    isSettling -> lerpFloat(1.14f, 1f, t)
                    else -> 1.14f
                }
                val alpha = if (overlay.remove && isSettling) (1f - t).coerceIn(0f, 1f) else 1f
                val bgColor = when {
                    overlay.remove -> scheme.error.copy(alpha = if (isDark) 0.24f else 0.14f)
                    overlay.shortcut == HomeTopBarShortcut.AVATAR -> scheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f)
                    else -> scheme.surface
                }
                val tintColor = when {
                    overlay.remove -> scheme.error
                    overlay.shortcut == HomeTopBarShortcut.AVATAR -> scheme.primary
                    else -> scheme.onSurface
                }
                val ringColor = if (overlay.remove) scheme.error else scheme.primary

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (localOffset.x - circleSizePx / 2f).roundToInt(),
                                (localOffset.y - circleSizePx / 2f).roundToInt(),
                            )
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                        .size(34.dp)
                        .shadow(if (isSettling) 2.dp else 8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(bgColor)
                        .border(1.5.dp, ringColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = overlay.shortcut.iconVector(),
                        contentDescription = overlay.shortcut.label,
                        modifier = Modifier.size(17.dp),
                        tint = tintColor,
                    )
                }
            }

            // 2) 备选宫格长按拖起 / 松手吸附横向缩球接管浮层
            val tileSettling = settlingTileDrag
            val tileActive = activeTileDrag
            if (tileSettling != null) {
                val t = tileSettleAnim.value
                val scheme = COUITheme.colorScheme
                val isDark = scheme.background.luminance() < 0.5f
                val primarySoft = scheme.primary.copy(alpha = if (isDark) 0.20f else 0.13f)
                val isAvatar = tileSettling.shortcut == HomeTopBarShortcut.AVATAR
                val curCenter = lerp(tileSettling.fromCenterInRoot, tileSettling.toCenterInRoot, t) - containerRootOffset

                if (tileSettling.commitToBar) {
                    val curWidthPx = lerpFloat(tileSettling.initialPillWidthPx, slotVisualSizePx, t)
                    val curHeightPx = slotVisualSizePx
                    val labelFade = (1f - t * 1.45f).coerceIn(0f, 1f)
                    val pillBg = lerp(
                        scheme.surface,
                        if (isAvatar) primarySoft else scheme.surface,
                        t,
                    )
                    val innerCircleBg = lerp(primarySoft, Color.Transparent, t)
                    val iconTint = lerp(
                        scheme.primary,
                        if (isAvatar) scheme.primary else scheme.onSurface,
                        t,
                    )
                    val haloWidth = with(density) { (t * 2.5f).dp }

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (curCenter.x - curWidthPx / 2f).roundToInt(),
                                    (curCenter.y - curHeightPx / 2f).roundToInt(),
                                )
                            }
                            .graphicsLayer {
                                val settleScale = lerpFloat(1.06f, 1f, t)
                                scaleX = settleScale
                                scaleY = settleScale
                            }
                            .size(
                                width = with(density) { curWidthPx.toDp() },
                                height = 34.dp,
                            )
                            .border(haloWidth, scheme.primary.copy(alpha = 0.20f * t), CircleShape)
                            .shadow(with(density) { lerpFloat(10f, 1f, t).dp }, CircleShape)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(1.5.dp, scheme.primary, CircleShape),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(innerCircleBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tileSettling.shortcut.iconVector(),
                                    contentDescription = tileSettling.shortcut.label,
                                    modifier = Modifier.size(17.dp),
                                    tint = iconTint,
                                )
                            }
                            if (labelFade > 0.01f) {
                                Text(
                                    text = tileSettling.shortcut.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface.copy(alpha = labelFade),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(end = 11.dp),
                                )
                            }
                        }
                    }
                } else {
                    // 取消松手：平滑飞回原磁贴
                    val alpha = (1f - ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                    val scale = lerpFloat(1.04f, 0.82f, t)
                    val halfW = (if (activeGhostSizePx.width > 0) activeGhostSizePx.width / 2f else with(density) { 43.dp.toPx() })
                    val halfH = slotVisualSizePx / 2f
                    TileDragPill(
                        shortcut = tileSettling.shortcut,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (curCenter.x - halfW).roundToInt(),
                                    (curCenter.y - halfH).roundToInt(),
                                )
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                            },
                    )
                }
            } else if (tileActive != null) {
                val localCenter = tileActive.pointerInRoot - containerRootOffset - Offset(0f, touchLiftPx)
                val halfW = if (activeGhostSizePx.width > 0) activeGhostSizePx.width / 2f else with(density) { 43.dp.toPx() }
                val halfH = slotVisualSizePx / 2f
                TileDragPill(
                    shortcut = tileActive.shortcut,
                    modifier = Modifier
                        .onSizeChanged { activeGhostSizePx = it }
                        .offset {
                            IntOffset(
                                (localCenter.x - halfW).roundToInt(),
                                (localCenter.y - halfH).roundToInt(),
                            )
                        }
                        .graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                        },
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
private fun TileDragPill(
    shortcut: HomeTopBarShortcut,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    Row(
        modifier = modifier
            .height(34.dp)
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(scheme.surface)
            .border(1.5.dp, scheme.primary, CircleShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(scheme.primary.copy(alpha = if (isDark) 0.20f else 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = shortcut.iconVector(),
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = scheme.primary,
            )
        }
        Text(
            text = shortcut.label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(start = 5.dp, end = 12.dp),
        )
    }
}

@Composable
private fun HomeTopBarPreviewCard(
    layout: HomeTopBarShortcutsLayout,
    singleRow: Boolean,
    onSingleRowChange: (Boolean) -> Unit,
    selectedTabIndex: Int,
    onTabSelect: (Int) -> Unit,
    selectedTarget: HomeTopBarSlotTarget,
    activeSlotDrag: ActiveSlotDrag?,
    settlingSlotDrag: SettlingSlotDrag?,
    activeTileDrag: ActiveTileDrag?,
    settlingTileDrag: SettlingTileDrag?,
    badgeBloomSlot: Pair<HomeTopBarSlotTarget, HomeTopBarShortcut>?,
    rightFullWarning: Boolean,
    onTopBarPositioned: (Rect) -> Unit,
    onSlotPositioned: (HomeTopBarSlotTarget, Rect) -> Unit,
    onSlotTap: (HomeTopBarSlotTarget) -> Unit,
    onSlotRemove: (HomeTopBarSlotTarget) -> Unit,
    onSlotDragStart: (HomeTopBarSlotTarget, HomeTopBarShortcut, Offset) -> Unit,
    onSlotDragMove: (Offset) -> Unit,
    onSlotDragEnd: () -> Unit,
    onSlotDragCancel: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val density = LocalDensity.current
    val pitchPx = with(density) { 40.dp.toPx() }
    val slotSizePx = with(density) { 38.dp.toPx() }

    val effectiveTileDragAction = settlingTileDrag?.hoverAction ?: activeTileDrag?.hoverAction
    val effectiveTileShortcut = settlingTileDrag?.shortcut ?: activeTileDrag?.shortcut
    val dropArmed = activeSlotDrag != null || activeTileDrag != null || settlingTileDrag?.commitToBar == true

    val selectedShortcut = layout.shortcutAt(selectedTarget)
    val selectedLabel = when (selectedTarget) {
        HomeTopBarSlotTarget.Left -> "左侧"
        is HomeTopBarSlotTarget.Right -> "右${selectedTarget.index + 1}"
    }

    val hintText: String
    val hintColor: Color
    val hintWeight: FontWeight
    when {
        rightFullWarning -> {
            hintText = "右侧最多放置 3 个图标"
            hintColor = scheme.error
            hintWeight = FontWeight.SemiBold
        }
        activeSlotDrag != null -> {
            when {
                activeSlotDrag.removeActive -> {
                    hintText = "↓ 松手从顶栏移除"
                    hintColor = scheme.error
                    hintWeight = FontWeight.SemiBold
                }
                activeSlotDrag.from == HomeTopBarSlotTarget.Left && activeSlotDrag.hoverRightFromLeft != null -> {
                    val idx = activeSlotDrag.hoverRightFromLeft
                    val existing = layout.right.getOrNull(idx)
                    hintText = if (existing != null) "松手与右${idx + 1}「${existing.label}」互换" else "松手移至右侧"
                    hintColor = scheme.primary
                    hintWeight = FontWeight.SemiBold
                }
                activeSlotDrag.hoverLeft -> {
                    hintText = if (layout.left != null) "松手与左侧「${layout.left.label}」互换" else "松手移至左侧槽位"
                    hintColor = scheme.primary
                    hintWeight = FontWeight.SemiBold
                }
                activeSlotDrag.from is HomeTopBarSlotTarget.Right -> {
                    val curPos = activeSlotDrag.liveRightOrder.indexOf(activeSlotDrag.from.index)
                    hintText = if (curPos >= 0 && curPos != activeSlotDrag.from.index) {
                        "将移至右${curPos + 1} · 松手落位"
                    } else {
                        "左右拖动实时挤开换位 · 往下拖移除"
                    }
                    hintColor = scheme.primary
                    hintWeight = FontWeight.SemiBold
                }
                else -> {
                    hintText = "拖到右侧互换 · 往下拖移除"
                    hintColor = scheme.primary
                    hintWeight = FontWeight.SemiBold
                }
            }
        }
        activeTileDrag != null -> {
            hintColor = scheme.primary
            hintWeight = FontWeight.SemiBold
            hintText = when (val a = activeTileDrag.hoverAction) {
                is TileHoverAction.Left ->
                    if (layout.left != null && layout.left != activeTileDrag.shortcut) {
                        "松手替换左侧「${layout.left.label}」"
                    } else {
                        "松手放入左侧槽位"
                    }
                is TileHoverAction.InsertRight -> {
                    if (activeTileDrag.shortcut in layout.right) {
                        "松手调至右${a.insertIndex + 1}"
                    } else if (a.insertIndex < layout.right.size) {
                        "松手挤入右${a.insertIndex + 1}"
                    } else {
                        "松手添加到右侧"
                    }
                }
                is TileHoverAction.ReplaceRight -> {
                    val existing = layout.right.getOrNull(a.index)
                    if (existing != null) "松手替换右${a.index + 1}「${existing.label}」" else "松手添加到右侧"
                }
                null -> "拖「${activeTileDrag.shortcut.label}」到上方任意槽位"
            }
        }
        selectedShortcut != null -> {
            hintText = "${selectedLabel}：${selectedShortcut.label} · 可拖动换位"
            hintColor = scheme.onSurfaceSecondary
            hintWeight = FontWeight.Medium
        }
        else -> {
            hintText = "点击槽位选中，或长按下方图标拖入"
            hintColor = scheme.onSurfaceSecondary
            hintWeight = FontWeight.Medium
        }
    }

    val extraRightSpacerDp by animateDpAsState(
        targetValue = if (effectiveTileDragAction is TileHoverAction.InsertRight && effectiveTileDragAction.visualShiftNeeded) {
            40.dp
        } else {
            0.dp
        },
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
    )

    val borderColor by animateColorAsState(
        targetValue = if (dropArmed) scheme.primary.copy(alpha = 0.45f) else Color.Transparent,
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .squircleBorder(
                width = 1.5.dp,
                color = borderColor,
                cornerRadius = CardDefaults.GroupCornerRadius,
                weight = CardDefaults.GroupWeight,
            ),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(10.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = hintText,
                    fontSize = 11.5.sp,
                    fontWeight = hintWeight,
                    color = hintColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                PreviewRowModeSwitch(
                    singleRow = singleRow,
                    onSingleRowChange = onSingleRowChange,
                )
            }

            // 内栏圆角严格遵循同心原则：24dp - 10dp = 14dp，与外卡完全平行。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SquircleShape(cornerRadius = 14.dp, weight = CardDefaults.GroupWeight))
                    .background(scheme.surfaceContainer)
                    .onGloballyPositioned { onTopBarPositioned(it.boundsInRoot()) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val leftReplacing =
                        (effectiveTileDragAction is TileHoverAction.Left && layout.left != null) ||
                            (activeSlotDrag?.hoverLeft == true && layout.left != null)
                    val leftDropEmpty =
                        (effectiveTileDragAction is TileHoverAction.Left && layout.left == null) ||
                            (activeSlotDrag?.hoverLeft == true && layout.left == null)
                    val leftHidden = activeSlotDrag?.from == HomeTopBarSlotTarget.Left
                    val leftFadeOut = settlingTileDrag?.fadingOutSlot == HomeTopBarSlotTarget.Left

                    key(HomeTopBarSlotTarget.Left, layout.left) {
                        PreviewSlotChip(
                            target = HomeTopBarSlotTarget.Left,
                            shortcut = layout.left,
                            selected = selectedTarget == HomeTopBarSlotTarget.Left,
                            isReplacing = leftReplacing,
                            isDropTarget = leftDropEmpty,
                            isFadingOutIcon = leftFadeOut,
                            animateBadgeEntry = layout.left != null && badgeBloomSlot == (HomeTopBarSlotTarget.Left to layout.left),
                            hiddenWhileDragging = leftHidden,
                            horizontalShiftPx = 0f,
                            onPositioned = onSlotPositioned,
                            onTap = onSlotTap,
                            onRemove = onSlotRemove,
                            onDragStart = onSlotDragStart,
                            onDragMove = onSlotDragMove,
                            onDragEnd = onSlotDragEnd,
                            onDragCancel = onSlotDragCancel,
                        )
                    }

                    if (singleRow) {
                        PreviewContourTabRow(
                            tabs = SingleRowPreviewTabs,
                            selectedIndex = selectedTabIndex.coerceIn(0, SingleRowPreviewTabs.lastIndex),
                            onSelect = onTabSelect,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    Box(contentAlignment = Alignment.CenterStart) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (extraRightSpacerDp > 0.dp) {
                                Spacer(Modifier.width(extraRightSpacerDp))
                            }
                            val slotCount = (layout.right.size + 1).coerceAtMost(HomeTopBarShortcutsLayout.MAX_RIGHT)
                            for (idx in 0 until slotCount) {
                                val target = HomeTopBarSlotTarget.Right(idx)
                                val shortcut = layout.right.getOrNull(idx)

                                val shiftPx = computeRightSlotShiftPx(
                                    idx = idx,
                                    rightCount = layout.right.size,
                                    pitchPx = pitchPx,
                                    activeSlotDrag = activeSlotDrag,
                                    effectiveTileAction = effectiveTileDragAction,
                                    effectiveTileShortcut = effectiveTileShortcut,
                                    existingIndex = effectiveTileShortcut?.let { layout.right.indexOf(it) } ?: -1,
                                )

                                val fadeTrailingPlus = shortcut == null &&
                                    layout.right.size == 2 &&
                                    effectiveTileDragAction is TileHoverAction.InsertRight &&
                                    effectiveTileShortcut != null &&
                                    effectiveTileShortcut !in layout.right

                                val isHiddenDraggedSlot = activeSlotDrag?.from == target
                                val isSlotReplacing =
                                    (effectiveTileDragAction is TileHoverAction.ReplaceRight && effectiveTileDragAction.index == idx && shortcut != null) ||
                                        (activeSlotDrag?.from == HomeTopBarSlotTarget.Left && activeSlotDrag.hoverRightFromLeft == idx && shortcut != null)
                                val isSlotDropEmpty =
                                    (activeSlotDrag?.from == HomeTopBarSlotTarget.Left && activeSlotDrag.hoverRightFromLeft == idx && shortcut == null)
                                val isTileReorderingSelf =
                                    effectiveTileDragAction is TileHoverAction.InsertRight &&
                                        shortcut != null &&
                                        shortcut == effectiveTileShortcut
                                val isSlotFadingOut = settlingTileDrag?.fadingOutSlot == target

                                key(target, shortcut) {
                                    PreviewSlotChip(
                                        target = target,
                                        shortcut = shortcut,
                                        selected = selectedTarget == target,
                                        isReplacing = isSlotReplacing,
                                        isDropTarget = isSlotDropEmpty,
                                        isFadingOutIcon = isSlotFadingOut,
                                        isTrailingGhostHidden = fadeTrailingPlus,
                                        isTileSourceDimmed = isTileReorderingSelf,
                                        animateBadgeEntry = shortcut != null && badgeBloomSlot == (target to shortcut),
                                        hiddenWhileDragging = isHiddenDraggedSlot,
                                        horizontalShiftPx = shiftPx,
                                        onPositioned = onSlotPositioned,
                                        onTap = onSlotTap,
                                        onRemove = onSlotRemove,
                                        onDragStart = onSlotDragStart,
                                        onDragMove = onSlotDragMove,
                                        onDragEnd = onSlotDragEnd,
                                        onDragCancel = onSlotDragCancel,
                                    )
                                }
                            }
                        }

                        // 插入右侧空白让位时滑出的虚线落位指示环
                        if (effectiveTileDragAction is TileHoverAction.InsertRight) {
                            val needsExtraLeftSlot = layout.right.size < 2 &&
                                (effectiveTileShortcut == null || effectiveTileShortcut !in layout.right)
                            val phantomIndex = effectiveTileDragAction.insertIndex
                            val targetOffsetPx = if (needsExtraLeftSlot) {
                                val extraPx = with(density) { (40.dp - extraRightSpacerDp).toPx() }
                                phantomIndex * pitchPx - extraPx
                            } else {
                                phantomIndex * pitchPx
                            }
                            val animPhantomX by animateFloatAsState(
                                targetValue = targetOffsetPx,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                            )
                            val phantomScale by animateFloatAsState(
                                targetValue = if (settlingTileDrag != null) 1f else 1.04f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                            )
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationX = animPhantomX + with(density) { ((slotSizePx - 34.dp.toPx()) / 2f) }
                                        scaleX = phantomScale
                                        scaleY = phantomScale
                                    }
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(scheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(Modifier.matchParentSize()) {
                                    drawCircle(
                                        color = scheme.primary,
                                        radius = size.minDimension / 2f - 1.dp.toPx(),
                                        style = Stroke(
                                            width = 1.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                if (!singleRow) {
                    PreviewContourTabRow(
                        tabs = TwoRowPreviewTabs,
                        selectedIndex = selectedTabIndex.coerceIn(0, TwoRowPreviewTabs.lastIndex),
                        onSelect = onTabSelect,
                        compact = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun computeRightSlotShiftPx(
    idx: Int,
    rightCount: Int,
    pitchPx: Float,
    activeSlotDrag: ActiveSlotDrag?,
    effectiveTileAction: TileHoverAction?,
    effectiveTileShortcut: HomeTopBarShortcut?,
    existingIndex: Int,
): Float {
    if (activeSlotDrag != null && activeSlotDrag.from is HomeTopBarSlotTarget.Right) {
        val fromIdx = activeSlotDrag.from.index
        if (idx == fromIdx) return 0f
        if (activeSlotDrag.removeActive) {
            return if (idx > fromIdx) -pitchPx else 0f
        }
        val visualIdx = activeSlotDrag.liveRightOrder.indexOf(idx)
        return if (visualIdx >= 0) (visualIdx - idx) * pitchPx else 0f
    }

    if (effectiveTileAction is TileHoverAction.InsertRight && effectiveTileShortcut != null) {
        val insertIdx = effectiveTileAction.insertIndex
        if (existingIndex == -1) {
            if (idx >= rightCount) return 0f
            return if (rightCount < 2) {
                if (idx < insertIdx) -pitchPx else 0f
            } else {
                if (idx >= insertIdx) pitchPx else 0f
            }
        } else {
            if (idx >= rightCount || idx == existingIndex) return 0f
            return when {
                existingIndex < insertIdx && idx in (existingIndex + 1)..insertIdx -> -pitchPx
                existingIndex > insertIdx && idx in insertIdx until existingIndex -> pitchPx
                else -> 0f
            }
        }
    }

    return 0f
}

/** 还原 ColorOS 17「与电脑互联」同款轮廓分段胶囊（TabRowWithContour）的紧凑预览条。 */
@Composable
private fun PreviewContourTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val outerCorner = if (compact) 999.dp else 11.dp
    val thumbCorner = if (compact) 999.dp else 8.dp
    val outerShape = if (compact) CircleShape else SquircleShape(cornerRadius = outerCorner, weight = CardDefaults.GroupWeight)
    val thumbShape = if (compact) CircleShape else SquircleShape(cornerRadius = thumbCorner, weight = CardDefaults.GroupWeight)
    val rowHeight = if (compact) 34.dp else 36.dp

    BoxWithConstraints(
        modifier = modifier
            .height(rowHeight)
            .clip(outerShape)
            .background(scheme.surfaceContainerHigh)
            .padding(3.dp),
    ) {
        val count = tabs.size.coerceAtLeast(1)
        val segmentWidth = maxWidth / count
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(1.5.dp, thumbShape)
                .clip(thumbShape)
                .background(scheme.surface),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            tabs.forEachIndexed { index, label ->
                val active = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = if (compact) 11.sp else 11.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) scheme.onSurface else scheme.onSurfaceSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewRowModeSwitch(
    singleRow: Boolean,
    onSingleRowChange: (Boolean) -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainer)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PreviewModeTab(
            label = "双行",
            selected = !singleRow,
            onClick = { onSingleRowChange(false) },
        )
        PreviewModeTab(
            label = "单行",
            selected = singleRow,
            onClick = { onSingleRowChange(true) },
        )
    }
}

@Composable
private fun PreviewModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) scheme.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) scheme.onSurface else scheme.onSurfaceSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun PreviewSlotChip(
    target: HomeTopBarSlotTarget,
    shortcut: HomeTopBarShortcut?,
    selected: Boolean,
    isReplacing: Boolean,
    isDropTarget: Boolean,
    isFadingOutIcon: Boolean = false,
    isTrailingGhostHidden: Boolean = false,
    isTileSourceDimmed: Boolean = false,
    animateBadgeEntry: Boolean = false,
    hiddenWhileDragging: Boolean,
    horizontalShiftPx: Float,
    onPositioned: (HomeTopBarSlotTarget, Rect) -> Unit,
    onTap: (HomeTopBarSlotTarget) -> Unit,
    onRemove: (HomeTopBarSlotTarget) -> Unit,
    onDragStart: (HomeTopBarSlotTarget, HomeTopBarShortcut, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop

    var latestRect by remember { mutableStateOf(Rect.Zero) }
    val latestShortcut by rememberUpdatedState(shortcut)

    val animShiftX by animateFloatAsState(
        targetValue = horizontalShiftPx,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
    )

    val outerScale by animateFloatAsState(
        targetValue = when {
            isDropTarget -> 1.12f
            isReplacing -> 1.04f
            isTrailingGhostHidden -> 0.65f
            isTileSourceDimmed -> 0.78f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
    )

    val softFadeAlpha by animateFloatAsState(
        targetValue = when {
            isTrailingGhostHidden -> 0f
            isTileSourceDimmed -> 0.25f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150),
    )
    // 松手归位时浮层立即交接给原槽位，不能从 0f 慢淡入，否则会出现一帧到多帧的图标消失闪烁。
    val outerAlpha = if (hiddenWhileDragging) 0f else softFadeAlpha

    // 微沉被按压反馈：悬停替换时内层图标轻缩至 0.90、微沉 1.5dp
    val pressOffsetPx = with(density) { 1.5.dp.toPx() }
    val innerScale by animateFloatAsState(
        targetValue = when {
            isFadingOutIcon -> 0.82f
            isReplacing -> 0.90f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
    )
    val innerTranslateY by animateFloatAsState(
        targetValue = if (isReplacing) pressOffsetPx else 0f,
        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
    )
    val innerAlpha by animateFloatAsState(
        targetValue = when {
            isFadingOutIcon -> 0f
            isReplacing -> 0.72f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 170),
    )

    val dashedStrokeColor = scheme.onSurfaceSecondary.copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .size(38.dp)
            .onGloballyPositioned { coords ->
                val rect = coords.boundsInRoot()
                latestRect = rect
                onPositioned(target, rect)
            }
            .graphicsLayer {
                translationX = animShiftX
                scaleX = outerScale
                scaleY = outerScale
                alpha = outerAlpha
            },
        contentAlignment = Alignment.Center,
    ) {
        val circleModifier = Modifier
            .size(34.dp)
            .pointerInput(target) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val centerStart = latestRect.center
                    var totalDelta = Offset.Zero
                    var dragging = false
                    var canceled = false

                    val holdJob = coroutineScope.launch {
                        delay(140L)
                        val activeShortcut = latestShortcut
                        if (!canceled && !dragging && activeShortcut != null) {
                            dragging = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDragStart(target, activeShortcut, centerStart + totalDelta)
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    dragging = false
                                    change.consume()
                                    onDragEnd()
                                } else if (!canceled) {
                                    onTap(target)
                                }
                                break
                            }
                            val delta = change.positionChange()
                            totalDelta += delta
                            if (!dragging) {
                                if (totalDelta.getDistance() > touchSlop) {
                                    holdJob.cancel()
                                    val activeShortcut = latestShortcut
                                    if (activeShortcut != null) {
                                        dragging = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onDragStart(target, activeShortcut, centerStart + totalDelta)
                                    } else {
                                        canceled = true
                                    }
                                }
                            } else {
                                change.consume()
                                onDragMove(centerStart + totalDelta)
                            }
                        }
                    } finally {
                        holdJob.cancel()
                        if (dragging) {
                            onDragCancel()
                        }
                    }
                }
            }

        if (shortcut == null) {
            Box(
                modifier = circleModifier
                    .clip(CircleShape)
                    .then(
                        if (isDropTarget || selected) {
                            Modifier
                                .background(scheme.primary.copy(alpha = if (isDark) 0.18f else 0.12f))
                                .border(1.5.dp, scheme.primary, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!isDropTarget && !selected) {
                    Canvas(Modifier.matchParentSize()) {
                        drawCircle(
                            color = dashedStrokeColor,
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                            ),
                        )
                    }
                }
                Text(
                    text = "+",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDropTarget || selected) scheme.primary else scheme.onSurfaceSecondary,
                )
            }
        } else {
            val isAvatar = shortcut == HomeTopBarShortcut.AVATAR
            val primarySoft = scheme.primary.copy(alpha = if (isDark) 0.20f else 0.13f)
            val fillBg = when {
                isDropTarget -> primarySoft
                isReplacing -> lerp(scheme.surface, primarySoft, 0.55f)
                isAvatar -> primarySoft
                else -> scheme.surface
            }
            val iconTint = when {
                isDropTarget || isAvatar -> scheme.primary
                else -> scheme.onSurface
            }

            var badgeBloomReady by remember(target, shortcut) { mutableStateOf(!animateBadgeEntry) }
            LaunchedEffect(target, shortcut) {
                if (!badgeBloomReady) badgeBloomReady = true
            }
            val wantBadgesVisible =
                !hiddenWhileDragging && !isReplacing && !isFadingOutIcon && !isTileSourceDimmed && badgeBloomReady
            val removeBadgeProgress by animateFloatAsState(
                targetValue = if (wantBadgesVisible) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
            )
            val unreadDotProgress by animateFloatAsState(
                targetValue = if (shortcut == HomeTopBarShortcut.MESSAGES && wantBadgesVisible) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
            )

            Box(modifier = circleModifier) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .then(
                            if (selected || isDropTarget || isReplacing) {
                                Modifier.border(
                                    width = if (isDropTarget) 3.dp else 2.5.dp,
                                    color = scheme.primary.copy(alpha = 0.20f),
                                    shape = CircleShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(fillBg)
                        .then(
                            if (selected || isDropTarget || isReplacing) {
                                Modifier.border(1.5.dp, scheme.primary, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = shortcut.iconVector(),
                        contentDescription = shortcut.label,
                        modifier = Modifier
                            .size(17.dp)
                            .graphicsLayer {
                                scaleX = innerScale
                                scaleY = innerScale
                                translationY = innerTranslateY
                                alpha = innerAlpha
                            },
                        tint = iconTint,
                    )
                }

                if (unreadDotProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .graphicsLayer {
                                val s = lerpFloat(0.45f, 1f, unreadDotProgress)
                                scaleX = s
                                scaleY = s
                                alpha = unreadDotProgress
                            }
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(UnreadDotRed)
                            .border(1.2.dp, scheme.surfaceContainer, CircleShape),
                    )
                }
            }

            if (removeBadgeProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            val s = lerpFloat(0.45f, 1f, removeBadgeProgress)
                            scaleX = s
                            scaleY = s
                            alpha = removeBadgeProgress
                        }
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(scheme.onSurfaceSecondary)
                        .border(1.3.dp, scheme.surfaceContainer, CircleShape)
                        .clickable(enabled = wantBadgesVisible) { onRemove(target) }
                        .testTag("top_bar_remove_${shortcut.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = COUIIcons.Close,
                        contentDescription = "移除${shortcut.label}",
                        modifier = Modifier.size(8.5.dp),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutGridTile(
    shortcut: HomeTopBarShortcut,
    badgeText: String?,
    isTargetCurrent: Boolean,
    isUsedElsewhere: Boolean,
    isLifting: Boolean,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragBy: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    var latestBounds by remember { mutableStateOf<Rect?>(null) }

    val tileTintAlpha = if (isTargetCurrent) (if (isDark) 0.16f else 0.08f) else 0f
    val tileOverlayColor by animateColorAsState(
        targetValue = scheme.primary.copy(alpha = tileTintAlpha),
    )

    val tileBorderColor by animateColorAsState(
        targetValue = if (isTargetCurrent) scheme.primary else Color.Transparent,
    )

    val circleBg = if (isTargetCurrent) {
        scheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f)
    } else {
        scheme.surfaceContainer
    }
    val iconTint = if (isTargetCurrent) scheme.primary else scheme.onSurface

    val liftScale by animateFloatAsState(
        targetValue = if (isLifting) 0.95f else 1f,
        animationSpec = tween(durationMillis = 160),
    )
    val liftAlpha by animateFloatAsState(
        targetValue = when {
            isLifting -> 0.42f
            isUsedElsewhere -> 0.78f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 160),
    )

    // C11: 点击态必须走 Card 内置 onClick（在 BasicCard squircleSurface 裁剪内叠色，并关闭外层 COUIIndication），避免按下露直角灰色边角。
    Card(
        modifier = modifier
            .graphicsLayer {
                scaleX = liftScale
                scaleY = liftScale
                alpha = liftAlpha
            }
            .onGloballyPositioned { latestBounds = it.boundsInRoot() }
            .squircleBorder(
                width = 1.5.dp,
                color = tileBorderColor,
                cornerRadius = 18.dp,
                weight = CardDefaults.GroupWeight,
            )
            .pointerInput(shortcut) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localPos ->
                        val topLeft = latestBounds?.topLeft ?: return@detectDragGesturesAfterLongPress
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDragStart(topLeft + localPos)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragBy(dragAmount)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragCancel() },
                )
            }
            .testTag("top_bar_tile_${shortcut.id}"),
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.Tint,
        onClick = onTap,
        weight = CardDefaults.GroupWeight,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(tileOverlayColor)
                .padding(horizontal = 6.dp, vertical = 10.dp),
        ) {
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(
                            if (isTargetCurrent) {
                                scheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f)
                            } else {
                                scheme.surfaceContainer
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isTargetCurrent) scheme.primary else scheme.onSurfaceSecondary,
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(circleBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = shortcut.iconVector(),
                        contentDescription = shortcut.label,
                        modifier = Modifier.size(19.dp),
                        tint = iconTint,
                    )
                }
                Text(
                    text = shortcut.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isTargetCurrent) scheme.primary else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
