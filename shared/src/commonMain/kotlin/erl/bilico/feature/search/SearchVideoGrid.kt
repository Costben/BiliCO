package erl.bilico.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.SearchVideo
import erl.bilico.data.settings.CoverAspect
import erl.bilico.data.util.Formatters
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.ui.components.PortraitVideoCoverBadge
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.RowScrollState
import erl.bilico.ui.TopBarBounds
import erl.bilico.ui.attachToRow
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.CoverImage
import erl.bilico.ui.components.rememberRailAwarePopupPositionProvider
import erl.bilico.ui.expandOrigin
import erl.bilico.ui.rememberExpandOrigin
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.DropdownImpl
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.ListPopupColumn
import io.github.suqi8.coui.kmp.basic.ListPopupDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor
import io.github.suqi8.coui.kmp.basic.rememberPreciseClickState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.ExpandMore
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.icon.line.SearchGridLayout
import io.github.suqi8.coui.kmp.icon.line.SearchListLayout
import io.github.suqi8.coui.kmp.overlay.OverlayListPopup
import io.github.suqi8.coui.kmp.theme.COUITheme

private val SearchGridCoverShape = RoundedCornerShape(8.dp)

/** 搜索框下方的热搜词条单元格（支持双列等宽网格与单列自适应宽度）。 */
@Composable
internal fun HotKeywordGridCell(
    rank: Int,
    keyword: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = true,
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(COUITheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = remember(keyword, onPick) { { onPick(keyword) } })
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "$rank",
            fontSize = 12.sp,
            fontWeight = if (rank <= 3) FontWeight.Bold else FontWeight.Normal,
            color = when (rank) {
                1 -> Color(0xFFFF3B30)
                2 -> Color(0xFFFF9500)
                3 -> Color(0xFFFFCC00)
                else -> COUITheme.colorScheme.onSurfaceSecondary
            },
            maxLines = 1,
        )
        Text(
            text = keyword,
            fontSize = 13.sp,
            color = COUITheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fullWidth) Modifier.weight(1f) else Modifier,
        )
    }
}

/** 搜索视频结果顶部的轻量控制条：左侧排序下拉胶囊 / 右侧单列与双列网格切换胶囊。 */
@Composable
internal fun SearchLayoutToggleRow(
    selectedOrder: VideoOrderOption,
    onSelectOrder: (VideoOrderOption) -> Unit,
    gridMode: Boolean,
    onToggleGrid: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val preciseClickState = rememberPreciseClickState()
    val dropdownPositionProvider = remember {
        ListPopupDefaults.dropdownPositionProvider(horizontalMargin = SearchSortMenuMargin)
    }
    val popupPositionProvider = rememberRailAwarePopupPositionProvider(dropdownPositionProvider)
    var orderMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh)
                        .preciseClickAnchor(preciseClickState)
                        .clickable(
                            role = Role.DropdownList,
                            onClick = { orderMenuExpanded = true },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("search_order_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = selectedOrder.label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = COUIIcons.ExpandMore,
                        contentDescription = "切换排序方式",
                        modifier = Modifier.size(13.dp),
                        tint = scheme.onSurface,
                    )
                }
                OverlayListPopup(
                    show = orderMenuExpanded,
                    alignment = PopupPositionProvider.Align.Start,
                    onDismissRequest = { orderMenuExpanded = false },
                    popupPositionProvider = popupPositionProvider,
                    preciseClickState = preciseClickState,
                ) {
                    val options = VideoOrderOption.entries
                    ListPopupColumn {
                        options.forEachIndexed { index, option ->
                            DropdownImpl(
                                item = DropdownItem(text = option.label),
                                optionSize = options.size,
                                isSelected = option == selectedOrder,
                                index = index,
                                isFirst = index == 0,
                                isLast = index == options.lastIndex,
                                groupKey = "search_video_order",
                                onSelectedIndexChange = { picked ->
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    orderMenuExpanded = false
                                    onSelectOrder(options[picked])
                                },
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .clickable(onClick = onToggleGrid)
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("search_layout_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (gridMode) COUIIcons.Line.SearchListLayout else COUIIcons.Line.SearchGridLayout,
                contentDescription = if (gridMode) "切换为单列" else "切换为网格",
                modifier = Modifier.size(13.dp),
                tint = scheme.onSurface,
            )
            Text(
                text = if (gridMode) "单列" else "网格",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/** 网格渲染搜索视频结果：直接铺进外层 LazyVerticalGrid，按单个卡片独立复用与预取。 */
internal fun LazyGridScope.searchVideoGridItems(
    videos: List<SearchVideo>,
    keyPrefix: String,
    nav: NavState,
    rowScrollState: RowScrollState,
    topBarBounds: TopBarBounds,
    coverAspect: CoverAspect = CoverAspect.WIDE,
    coverWidthPx: Int = 480,
    coverHeightPx: Int = 270,
) {
    items(
        items = videos,
        key = { "${keyPrefix}_grid_${it.bvid.ifBlank { it.aid.toString() }}" },
        contentType = { "search-video-grid" },
    ) { video ->
        val itemKey = "${keyPrefix}_grid_${video.bvid.ifBlank { video.aid.toString() }}"
        val origin = rememberExpandOrigin()
        SideEffect {
            origin.attachToRow(
                listState = rowScrollState,
                rowKey = itemKey,
                topBar = topBarBounds,
            )
        }
        SearchVideoGridCard(
            video = video,
            coverAspect = coverAspect,
            coverWidthPx = coverWidthPx,
            coverHeightPx = coverHeightPx,
            modifier = Modifier
                .fillMaxWidth()
                .expandOrigin(origin),
            onClick = {
                if (video.bvid.isNotBlank()) {
                    nav.push(
                        Route.Video(
                            bvid = video.bvid,
                            cover = Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx),
                            initialAspect = VideoAspectCache.resolve(video.bvid, video.aspect),
                        ),
                        origin,
                    )
                }
            },
        )
    }
}

@Composable
private fun SearchVideoGridCard(
    video: SearchVideo,
    coverAspect: CoverAspect,
    coverWidthPx: Int,
    coverHeightPx: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val coverUrl = remember(video.cover, coverWidthPx, coverHeightPx) {
        Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx)
    }

    val pressState = rememberPreciseClickState()
    var menuActivated by remember(video.bvid) { mutableStateOf(false) }
    var moreMenuExpanded by remember(video.bvid) { mutableStateOf(false) }
    var longPressMenuExpanded by remember(video.bvid) { mutableStateOf(false) }
    val menuItems = if (menuActivated) rememberSearchVideoMenuItems(video) else null

    Box(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .preciseClickAnchor(pressState),
            insideMargin = PaddingValues(0.dp),
            onClick = onClick,
            onLongPress = {
                menuActivated = true
                longPressMenuExpanded = true
            },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(coverAspect.ratio)
                        .clip(SearchGridCoverShape),
                ) {
                    CoverImage(url = coverUrl, modifier = Modifier.fillMaxSize())
                    PortraitVideoCoverBadge(
                        isPortrait = VideoAspectCache.isPortrait(video.bvid, video.aspect),
                        edgePadding = 5.dp,
                        iconSize = 12.dp,
                        cornerRadius = 5.dp,
                    )
                    SearchVideoCoverBadges(playText = video.playText, durationText = video.durationText)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 6.dp),
                ) {
                    Text(
                        text = video.title,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = COUITheme.colorScheme.onSurface,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = video.author.ifBlank { "未知 UP" },
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (video.pubdateText.isNotBlank()) {
                            Text(
                                text = video.pubdateText,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                color = COUITheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        }
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            menuActivated = true
                                            moreMenuExpanded = true
                                        },
                                    )
                                    .semantics { contentDescription = "更多" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = COUIIcons.More,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = COUITheme.colorScheme.onSurfaceSecondary,
                                )
                            }
                            if (menuItems != null) {
                                CouiPopupMenu(
                                    show = moreMenuExpanded,
                                    onDismiss = { moreMenuExpanded = false },
                                    items = menuItems,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (menuItems != null) {
            CouiPopupMenu(
                show = longPressMenuExpanded,
                onDismiss = { longPressMenuExpanded = false },
                items = menuItems,
                preciseClickState = pressState,
            )
        }
    }
}
