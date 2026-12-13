package erl.bilico.feature.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.util.Formatters
import erl.bilico.ui.components.CoverImage
import erl.bilico.ui.components.DownloadFilledIcon
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.LocalDismissState
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlin.math.roundToInt

internal fun activeChapterIndex(chapters: List<VideoChapter>, positionMs: Long): Int {
    if (chapters.isEmpty() || positionMs < chapters.first().fromMs) return -1
    val inside = chapters.indexOfFirst { positionMs >= it.fromMs && positionMs < it.toMs }
    if (inside >= 0) return inside
    return chapters.indexOfLast { positionMs >= it.fromMs }
}

/**
 * 播放器内对齐进度条的分段条：
 * - 不显示时间点，不横向滚动，严格按各分段在总时长中的起止比例与进度条对齐；
 * - 所有分段标题保持统一字号，不随分段长度压缩字体。
 */
@Composable
internal fun PlayerChapterStrip(
    chapters: List<VideoChapter>,
    positionMs: Long,
    durationMs: Long,
    onSelectChapter: (VideoChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalMs = durationMs.takeIf { it > 0L }
        ?: chapters.maxOfOrNull { it.toMs }?.takeIf { it > 0L }
        ?: return
    if (chapters.isEmpty()) return
    val activeIndex = activeChapterIndex(chapters, positionMs)
    val density = LocalDensity.current
    val gapPx = with(density) { 1.5.dp.roundToPx() }
    val barHeightPx = with(density) { 24.dp.roundToPx() }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clip(SquircleShape(4.dp)),
        content = {
            chapters.forEachIndexed { index, chapter ->
                val active = index == activeIndex
                val bg = if (active) {
                    Color.White.copy(alpha = 0.28f)
                } else {
                    Color.White.copy(alpha = 0.14f)
                }
                Box(
                    modifier = Modifier
                        .background(bg)
                        .clickable { onSelectChapter(chapter) }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = chapter.title,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        color = Color.White.copy(alpha = if (active) 1f else 0.9f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val totalW = constraints.maxWidth.coerceAtLeast(1)
        val halfLeft = gapPx / 2
        val halfRight = gapPx - halfLeft
        val ranges = chapters.mapIndexed { index, chapter ->
            val startRatio = (chapter.fromMs.toFloat() / totalMs).coerceIn(0f, 1f)
            val endRatio = (chapter.toMs.toFloat() / totalMs).coerceIn(startRatio, 1f)
            val rawLeft = (startRatio * totalW).roundToInt()
            val rawRight = (endRatio * totalW).roundToInt()
            val left = if (index > 0 && rawLeft > 0) (rawLeft + halfLeft).coerceAtMost(totalW) else rawLeft
            val right = if (index < chapters.lastIndex && rawRight < totalW) {
                (rawRight - halfRight).coerceAtLeast(left)
            } else {
                rawRight.coerceAtLeast(left)
            }
            left to (right - left).coerceAtLeast(0)
        }
        val placeables = measurables.mapIndexed { index, measurable ->
            val w = ranges[index].second
            measurable.measure(Constraints.fixed(width = w, height = barHeightPx))
        }
        layout(totalW, barHeightPx) {
            placeables.forEachIndexed { index, placeable ->
                placeable.placeRelative(x = ranges[index].first, y = 0)
            }
        }
    }
}

/**
 * 三柱声波图标，用于 PiliPlus 风格的当前播放选集/分段项与合集条。
 */
@Composable
internal fun SelectionWaveIcon(
    color: Color = COUITheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(11.dp)) {
        val barWidth = 2.dp.toPx()
        val gap = ((size.width - barWidth * 3f) / 2f).coerceAtLeast(1.dp.toPx())
        val heights = floatArrayOf(0.45f, 1.0f, 0.58f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        for (i in 0 until 3) {
            val h = size.height * heights[i]
            val x = i * (barWidth + gap)
            val y = size.height - h
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * 横滑条表头：左侧标题 + 「正在播放：xxx」+ 右侧可点击总数操作。
 */
@Composable
internal fun SelectionStripHeader(
    title: String,
    nowPlaying: String?,
    actionText: String?,
    onActionClick: (() -> Unit)?,
    horizontalPadding: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
        )
        Text(
            text = if (!nowPlaying.isNullOrBlank()) "正在播放：$nowPlaying" else "",
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = scheme.onSurfaceSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!actionText.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = scheme.primary,
                modifier = Modifier
                    .clip(SquircleShape(6.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * PiliPlus 风格紧凑横滑卡片（150×45，右下角角标，当前项主题色 + 声波图标）。
 */
@Composable
internal fun HorizontalSelectionCard(
    title: String,
    badgeText: String,
    selected: Boolean,
    onClick: () -> Unit,
    downloaded: Boolean = false,
    containerColor: Color = COUITheme.colorScheme.surfaceContainer,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val cardShape = SquircleShape(6.dp)
    val badgeShape = RoundedCornerShape(topStart = 4.dp, bottomEnd = 6.dp)
    Box(
        modifier = modifier
            .width(150.dp)
            .height(45.dp)
            .clip(cardShape)
            .background(containerColor)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                SelectionWaveIcon(color = scheme.primary)
                Spacer(Modifier.width(6.dp))
            } else if (downloaded) {
                Icon(
                    imageVector = DownloadFilledIcon,
                    contentDescription = "已缓存",
                    modifier = Modifier.size(13.dp),
                    tint = scheme.primary.copy(alpha = 0.78f),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = title,
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) scheme.primary else scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .clip(badgeShape)
                .background(
                    if (selected) scheme.primary.copy(alpha = 0.85f)
                    else scheme.onSurface.copy(alpha = 0.12f),
                )
                .padding(horizontal = 5.dp, vertical = 1.dp),
        ) {
            Text(
                text = badgeText,
                style = COUITheme.textStyles.footnote2.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = if (selected) scheme.onPrimary else scheme.onSurfaceSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 竖屏/分栏简介页的视频分段横向卡片列表：紧贴操作栏下方，支持切换是否显示预览图。
 */
@Composable
internal fun VideoChaptersSection(
    chapters: List<VideoChapter>,
    positionMs: () -> Long,
    showThumbnails: Boolean,
    onSelectChapter: (VideoChapter) -> Unit,
    onOpenAll: () -> Unit,
    horizontalPadding: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    if (chapters.isEmpty()) return
    // 进度每 500ms 变一次：只有真要画分段条时才读，别让外层跟着重排。
    val activeIndex = activeChapterIndex(chapters, positionMs())
    val activeChapter = chapters.getOrNull(activeIndex)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (activeIndex - 1).coerceAtLeast(0),
    )
    val hasThumbnails = remember(chapters) { chapters.any { it.imgUrl.isNotBlank() } }
    val renderThumbnails = showThumbnails && hasThumbnails
    val density = LocalDensity.current
    val thumbW = with(density) { 150.dp.roundToPx() }
    val thumbH = with(density) { 68.dp.roundToPx() }

    LaunchedEffect(activeIndex, chapters.size) {
        if (activeIndex in chapters.indices) {
            val visible = listState.layoutInfo.visibleItemsInfo
            val fullyVisible = visible.any { item ->
                item.index == activeIndex &&
                    item.offset >= 0 &&
                    item.offset + item.size <= listState.layoutInfo.viewportEndOffset
            }
            if (!fullyVisible) {
                listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SelectionStripHeader(
            title = "视频分段",
            nowPlaying = activeChapter?.title,
            actionText = "共${chapters.size}段",
            onActionClick = onOpenAll,
            horizontalPadding = horizontalPadding,
        )

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(
                items = chapters,
                key = { _, item -> "info-${item.fromMs}-${item.title}" },
            ) { index, chapter ->
                val active = index == activeIndex
                val timeLabel = Formatters.formatDuration(chapter.fromMs / 1000)
                if (!renderThumbnails) {
                    HorizontalSelectionCard(
                        title = chapter.title,
                        badgeText = timeLabel,
                        selected = active,
                        onClick = { if (!active) onSelectChapter(chapter) },
                    )
                } else {
                    val scheme = COUITheme.colorScheme
                    val cardShape = SquircleShape(6.dp)
                    Column(
                        modifier = Modifier
                            .width(150.dp)
                            .clip(cardShape)
                            .background(scheme.surfaceContainer)
                            .clickable { if (!active) onSelectChapter(chapter) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp),
                        ) {
                            CoverImage(
                                url = Formatters.sizedImageUrl(chapter.imgUrl, thumbW, thumbH),
                                contentDescription = chapter.title,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .clip(RoundedCornerShape(topStart = 4.dp))
                                    .background(
                                        if (active) scheme.primary.copy(alpha = 0.88f)
                                        else Color.Black.copy(alpha = 0.68f),
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = timeLabel,
                                    style = COUITheme.textStyles.footnote2.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (active) scheme.onPrimary else Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (active) {
                                SelectionWaveIcon(color = scheme.primary)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = chapter.title,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                color = if (active) scheme.primary else scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.heightIn(min = 32.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 完整章节选择弹窗（竖屏/全屏通用）：统一字号完整展示超长章节标题。
 */
@Composable
internal fun ChapterDialog(
    chapters: List<VideoChapter>,
    positionMs: Long,
    onSelectChapter: (VideoChapter) -> Unit,
    onDismiss: () -> Unit,
    showThumbnails: Boolean = true,
    inlineInStage: Boolean = false,
) {
    val activeIndex = activeChapterIndex(chapters, positionMs)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = activeIndex.coerceAtLeast(0),
    )
    val density = LocalDensity.current
    val thumbW = with(density) { 72.dp.roundToPx() }
    val thumbH = with(density) { 40.dp.roundToPx() }

    var pendingChapter by remember { mutableStateOf<VideoChapter?>(null) }

    PlayerModalHost(
        inlineInStage = inlineInStage,
        onDismiss = {
            val picked = pendingChapter
            pendingChapter = null
            if (picked != null) onSelectChapter(picked) else onDismiss()
        },
    ) {
        val dismiss = LocalDismissState.current ?: onDismiss
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = "视频分段（${chapters.size}）",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = COUITheme.textStyles.footnote1,
                color = COUITheme.colorScheme.onSurfaceSecondary,
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .scrollEndHaptic(),
            ) {
                itemsIndexed(
                    items = chapters,
                    key = { _, item -> "dialog-${item.fromMs}-${item.title}" },
                ) { index, chapter ->
                    val active = index == activeIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (active) COUITheme.colorScheme.pressBackground else Color.Transparent,
                            )
                            .clickable {
                                pendingChapter = chapter
                                dismiss()
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showThumbnails && chapter.imgUrl.isNotBlank()) {
                            CoverImage(
                                url = Formatters.sizedImageUrl(chapter.imgUrl, thumbW, thumbH),
                                contentDescription = chapter.title,
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(40.dp)
                                    .clip(SquircleShape(6.dp)),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = chapter.title,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                color = if (active) {
                                    COUITheme.colorScheme.primary
                                } else {
                                    COUITheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                text = "${Formatters.formatDuration(chapter.fromMs / 1000)} - ${
                                    Formatters.formatDuration(chapter.toMs / 1000)
                                }",
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = if (active) {
                                    COUITheme.colorScheme.primary
                                } else {
                                    COUITheme.colorScheme.onSurfaceSecondary
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
