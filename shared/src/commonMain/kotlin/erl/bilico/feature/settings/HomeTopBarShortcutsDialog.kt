package erl.bilico.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import erl.bilico.data.settings.HomeTopBarShortcut
import erl.bilico.data.settings.HomeTopBarShortcutsLayout
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.iconVector
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.layout.SheetActionButton
import io.github.suqi8.coui.kmp.layout.SheetCloseCapsule
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * 首页顶栏快捷入口自定义面板：左侧最多 1 个图标，右侧最多 3 个图标，支持从备选列表自选并拖动调整右侧顺序。
 */
@Composable
internal fun HomeTopBarShortcutsDialog(
    layout: HomeTopBarShortcutsLayout,
    onSetLeft: (HomeTopBarShortcut?) -> Unit,
    onAddRight: (HomeTopBarShortcut) -> Unit,
    onRemoveRight: (HomeTopBarShortcut) -> Unit,
    onMoveRight: (Int, Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }
    val available = layout.availableShortcuts()
    val rightCanAdd = layout.right.size < HomeTopBarShortcutsLayout.MAX_RIGHT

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
                onClick = onReset,
                modifier = Modifier.testTag("home_top_bar_shortcuts_reset"),
            ) {
                Icon(COUIIcons.Refresh, "恢复默认", Modifier.size(24.dp))
            }
        },
        onDismissRequest = { show = false },
        onDismissFinished = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier
                .scrollEndHaptic()
                .testTag("home_top_bar_shortcuts_sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "preview") {
                HomeTopBarPreviewCard(layout = layout)
            }
            item(key = "hint") {
                Text(
                    text = "左侧最多 1 个图标，右侧最多 3 个图标；按住右侧已选入口上下拖动可调整顺序",
                    style = COUITheme.textStyles.footnote1,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            item(key = "left_title") {
                SectionTitle(
                    text = "左侧（${if (layout.left != null) 1 else 0}/${HomeTopBarShortcutsLayout.MAX_LEFT}）",
                    topPadding = 2.dp,
                )
            }
            item(key = "left_card") {
                LeftShortcutCard(
                    left = layout.left,
                    canMoveRight = rightCanAdd,
                    onMoveRight = { shortcut -> onAddRight(shortcut) },
                    onRemove = { onSetLeft(null) },
                )
            }
            item(key = "right_title") {
                SectionTitle(
                    text = "右侧（${layout.right.size}/${HomeTopBarShortcutsLayout.MAX_RIGHT}）",
                    topPadding = 6.dp,
                )
            }
            item(key = "right_card") {
                RightShortcutsCard(
                    items = layout.right,
                    onMoveToLeft = { shortcut -> onSetLeft(shortcut) },
                    onRemove = onRemoveRight,
                    onMove = onMoveRight,
                )
            }
            if (available.isNotEmpty()) {
                item(key = "available_title") {
                    SectionTitle(
                        text = "备选入口（${available.size}）",
                        topPadding = 6.dp,
                    )
                }
                item(key = "available_card") {
                    AvailableShortcutsCard(
                        items = available,
                        rightCanAdd = rightCanAdd,
                        onSetLeft = { shortcut -> onSetLeft(shortcut) },
                        onAddRight = onAddRight,
                    )
                }
            }
            item(key = "bottom_space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HomeTopBarPreviewCard(layout: HomeTopBarShortcutsLayout) {
    val scheme = COUITheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(SquircleShape(16.dp))
                .background(scheme.surfaceContainer)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (layout.left != null) {
                PreviewShortcutIcon(shortcut = layout.left)
            } else {
                Text(
                    text = "左侧空",
                    style = COUITheme.textStyles.footnote1,
                    color = scheme.onSurfaceSecondary,
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "首页顶栏预览",
                    style = COUITheme.textStyles.footnote1,
                    color = scheme.onSurfaceSecondary,
                )
            }
            if (layout.right.isEmpty()) {
                Text(
                    text = "右侧空",
                    style = COUITheme.textStyles.footnote1,
                    color = scheme.onSurfaceSecondary,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    layout.right.forEach { shortcut ->
                        PreviewShortcutIcon(shortcut = shortcut)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewShortcutIcon(shortcut: HomeTopBarShortcut) {
    val scheme = COUITheme.colorScheme
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(
                if (shortcut == HomeTopBarShortcut.AVATAR) {
                    scheme.primaryContainer
                } else {
                    scheme.surfaceContainerHigh
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = shortcut.iconVector(),
            contentDescription = shortcut.label,
            modifier = Modifier.size(17.dp),
            tint = if (shortcut == HomeTopBarShortcut.AVATAR) {
                scheme.primary
            } else {
                scheme.onSurface
            },
        )
    }
}

@Composable
private fun LeftShortcutCard(
    left: HomeTopBarShortcut?,
    canMoveRight: Boolean,
    onMoveRight: (HomeTopBarShortcut) -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(0.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        if (left == null) {
            BasicComponent(
                title = "左侧未放置图标",
                summary = "可在下方备选入口点击「放左侧」添加（最多 1 个）",
                cardListPosition = CardListPosition.Full,
            )
        } else {
            BasicComponent(
                title = left.label,
                summary = left.summary,
                startAction = { ShortcutLeadingIcon(left) },
                endActions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (canMoveRight) {
                            ShortcutActionPill(
                                label = "移到右侧",
                                onClick = { onMoveRight(left) },
                            )
                        }
                        ShortcutActionPill(
                            label = "移除",
                            destructive = true,
                            onClick = onRemove,
                        )
                    }
                },
                cardListPosition = CardListPosition.Full,
                modifier = Modifier.testTag("top_bar_left_${left.id}"),
            )
        }
    }
}

@Composable
private fun RightShortcutsCard(
    items: List<HomeTopBarShortcut>,
    onMoveToLeft: (HomeTopBarShortcut) -> Unit,
    onRemove: (HomeTopBarShortcut) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(0.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        if (items.isEmpty()) {
            BasicComponent(
                title = "右侧未放置图标",
                summary = "可在下方备选入口点击「放右侧」添加（最多 3 个）",
                cardListPosition = CardListPosition.Full,
            )
            return@Card
        }

        val latestItems = rememberUpdatedState(items)
        val rowHeights = remember { mutableStateMapOf<String, Int>() }
        val haptics = LocalHapticFeedback.current
        var draggingId by remember { mutableStateOf<String?>(null) }
        var dragOffset by remember { mutableFloatStateOf(0f) }
        var workingOrder by remember { mutableStateOf(items) }

        items.forEachIndexed { index, shortcut ->
            val dragging = draggingId == shortcut.id
            val position = when {
                items.size == 1 -> CardListPosition.Full
                index == 0 -> CardListPosition.Head
                index == items.lastIndex -> CardListPosition.Tail
                else -> CardListPosition.Middle
            }
            key(shortcut.id) {
                Box(
                    modifier = Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                            if (dragging) {
                                scaleX = 1.02f
                                scaleY = 1.02f
                            }
                        }
                        .onGloballyPositioned { rowHeights[shortcut.id] = it.size.height }
                        .pointerInput(shortcut.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = shortcut.id
                                    dragOffset = 0f
                                    workingOrder = latestItems.value
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    var currentIndex = workingOrder.indexOfFirst { it.id == shortcut.id }
                                    while (currentIndex >= 0 && dragOffset > 0f) {
                                        val next = workingOrder.getOrNull(currentIndex + 1) ?: break
                                        val height = rowHeights[next.id]?.toFloat() ?: break
                                        if (height <= 0f || dragOffset < height / 2f) break
                                        workingOrder = workingOrder.toMutableList().apply {
                                            add(currentIndex + 1, removeAt(currentIndex))
                                        }
                                        onMove(currentIndex, currentIndex + 1)
                                        dragOffset -= height
                                        currentIndex++
                                    }
                                    while (currentIndex > 0 && dragOffset < 0f) {
                                        val prev = workingOrder.getOrNull(currentIndex - 1) ?: break
                                        val height = rowHeights[prev.id]?.toFloat() ?: break
                                        if (height <= 0f || -dragOffset < height / 2f) break
                                        workingOrder = workingOrder.toMutableList().apply {
                                            add(currentIndex - 1, removeAt(currentIndex))
                                        }
                                        onMove(currentIndex, currentIndex - 1)
                                        dragOffset += height
                                        currentIndex--
                                    }
                                },
                                onDragEnd = {
                                    draggingId = null
                                    dragOffset = 0f
                                    workingOrder = latestItems.value
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffset = 0f
                                    workingOrder = latestItems.value
                                },
                            )
                        },
                ) {
                    BasicComponent(
                        title = "${index + 1}. ${shortcut.label}",
                        summary = shortcut.summary,
                        startAction = { ShortcutLeadingIcon(shortcut) },
                        endActions = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ShortcutActionPill(
                                    label = "放左侧",
                                    onClick = { onMoveToLeft(shortcut) },
                                )
                                ShortcutActionPill(
                                    label = "移除",
                                    destructive = true,
                                    onClick = { onRemove(shortcut) },
                                )
                            }
                        },
                        cardListPosition = position,
                        modifier = Modifier.testTag("top_bar_right_${shortcut.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun AvailableShortcutsCard(
    items: List<HomeTopBarShortcut>,
    rightCanAdd: Boolean,
    onSetLeft: (HomeTopBarShortcut) -> Unit,
    onAddRight: (HomeTopBarShortcut) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(0.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        items.forEachIndexed { index, shortcut ->
            val position = when {
                items.size == 1 -> CardListPosition.Full
                index == 0 -> CardListPosition.Head
                index == items.lastIndex -> CardListPosition.Tail
                else -> CardListPosition.Middle
            }
            BasicComponent(
                title = shortcut.label,
                summary = shortcut.summary,
                startAction = { ShortcutLeadingIcon(shortcut) },
                endActions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShortcutActionPill(
                            label = "放左侧",
                            onClick = { onSetLeft(shortcut) },
                        )
                        ShortcutActionPill(
                            label = if (rightCanAdd) "放右侧" else "右侧已满",
                            enabled = rightCanAdd,
                            onClick = { onAddRight(shortcut) },
                        )
                    }
                },
                cardListPosition = position,
                modifier = Modifier.testTag("top_bar_available_${shortcut.id}"),
            )
        }
    }
}

@Composable
private fun ShortcutLeadingIcon(shortcut: HomeTopBarShortcut) {
    Icon(
        imageVector = shortcut.iconVector(),
        contentDescription = shortcut.label,
        modifier = Modifier.size(22.dp),
        tint = COUITheme.colorScheme.onSurface,
    )
}

@Composable
private fun ShortcutActionPill(
    label: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val bgColor = when {
        !enabled -> scheme.surfaceContainerHigh
        destructive -> scheme.error.copy(alpha = 0.12f)
        else -> scheme.primaryContainer
    }
    val textColor = when {
        !enabled -> scheme.disabledOnSecondaryVariant
        destructive -> scheme.error
        else -> scheme.primary
    }
    Box(
        modifier = Modifier
            .clip(SquircleShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
        )
    }
}
