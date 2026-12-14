package erl.bilico.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.LibraryVideo
import erl.bilico.data.util.Formatters
import erl.bilico.data.util.VideoAspectCache
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor
import io.github.suqi8.coui.kmp.basic.rememberPreciseClickState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.theme.COUITheme

private val RowCoverWidth = 132.dp
private val RowCoverHeight = RowCoverWidth * 9f / 16f

/** 封面圆角按外轮廓半径减去内边距收进去，两条弧才同心；间距不小于外圆角时退回直角。 */
private fun coverCorner(outer: Dp, inset: Dp): Dp = (outer - inset).coerceAtLeast(0.dp)

/** 空间投稿、收藏夹内容、稍后再看共用的横排视频卡：左侧封面，右侧标题与副标题。 */
@Composable
internal fun LibraryVideoRow(
    video: LibraryVideo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    longPressItems: List<CouiMenuItem> = emptyList(),
    longPressItemsProvider: (@Composable () -> List<CouiMenuItem>)? = null,
) {
    val inset = 8.dp
    // 长按菜单按手指位置弹出，和推荐流卡片用同一套锚点；启用 provider 时仅在真正弹出才构造菜单条目。
    val pressState = rememberPreciseClickState()
    var menuActivated by remember(video.bvid) { mutableStateOf(false) }
    var menuExpanded by remember(video.bvid) { mutableStateOf(false) }
    val resolvedMenuItems = when {
        longPressItemsProvider != null -> if (menuActivated) longPressItemsProvider() else null
        longPressItems.isNotEmpty() -> longPressItems
        else -> null
    }
    val hasMenu = longPressItemsProvider != null || longPressItems.isNotEmpty()
    val onLongPress: (() -> Unit)? = if (!hasMenu) {
        null
    } else {
        { menuActivated = true; menuExpanded = true }
    }
    Box(modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .preciseClickAnchor(pressState),
            insideMargin = PaddingValues(inset),
            onClick = onClick,
            onLongPress = onLongPress,
        ) {
            LibraryVideoBody(
                video = video,
                coverInset = inset,
                trailing = trailing,
                statTrailing = if (hasMenu) {
                    {
                        var moreExpanded by remember(video.bvid) { mutableStateOf(false) }
                        val moreItems = when {
                            longPressItemsProvider != null -> if (moreExpanded) longPressItemsProvider() else emptyList()
                            else -> longPressItems
                        }
                        LibraryMoreMenuButton(
                            items = moreItems,
                            expanded = moreExpanded,
                            onExpandedChange = { moreExpanded = it },
                        )
                    }
                } else {
                    null
                },
            )
        }
        if (resolvedMenuItems != null && resolvedMenuItems.isNotEmpty()) {
            CouiPopupMenu(
                show = menuExpanded,
                onDismiss = { menuExpanded = false },
                items = resolvedMenuItems,
                preciseClickState = pressState,
            )
        }
    }
}

/**
 * 卡片里的内容本身，不带 Card 和点击：稍后再看、收藏夹等页面在外面套 COUI 融合左滑卡片
 * （`SwipeRevealBox`），卡片材质与内边距由外面那层负责。
 */
@Composable
fun LibraryVideoBody(
    video: LibraryVideo,
    modifier: Modifier = Modifier,
    coverInset: Dp = 8.dp,
    coverCornerRadius: Dp = CardDefaults.CornerRadius,
    coverCornerWeight: Float = CardDefaults.Weight,
    trailing: (@Composable () -> Unit)? = null,
    statTrailing: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val coverWidthPx = remember(density) { with(density) { RowCoverWidth.roundToPx() } }
    val coverHeightPx = remember(coverWidthPx) { coverWidthPx * 9 / 16 }
    val coverUrl = remember(video.cover, coverWidthPx) {
        Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx)
    }
    val progressFraction = remember(video.progressSec, video.durationSec) {
        if (video.durationSec > 0 && video.progressSec > 0) {
            (video.progressSec.toFloat() / video.durationSec).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    // 有弹幕数或投稿时间的条目把播放量、弹幕数单独放一行；其余页面保持「UP · xx播放」。
    val hasStatRow = video.danmakuText.isNotBlank() || video.pubTimeText.isNotBlank()

    Row(modifier) {
        Box(
            modifier = Modifier
                .width(RowCoverWidth)
                .aspectRatio(16f / 9f)
                .clip(
                    SquircleShape(
                        coverCorner(coverCornerRadius, coverInset),
                        weight = coverCornerWeight,
                    ),
                ),
        ) {
            CoverImage(url = coverUrl, modifier = Modifier.fillMaxSize())
            PortraitVideoCoverBadge(
                isPortrait = VideoAspectCache.isPortrait(video.bvid, video.aspect),
                edgePadding = 4.dp,
                iconSize = 11.dp,
                cornerRadius = 4.dp,
            )
            if (video.durationText.isNotBlank()) {
                Text(
                    text = video.durationText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(SquircleShape(4.dp))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    fontSize = 10.sp,
                    color = Color.White,
                )
            }
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(progressFraction)
                        .height(3.dp)
                        .background(COUITheme.colorScheme.primary),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
                .heightIn(min = RowCoverHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = video.title,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = COUITheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LibraryMetaLine(
                    upName = video.upName,
                    pubTimeText = video.pubTimeText,
                    playText = video.playText,
                    hasStatRow = hasStatRow,
                )
                if (hasStatRow || statTrailing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(16.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        if (hasStatRow) {
                            if (video.playText.isNotBlank()) {
                                CompactStatLabel(COUIIcons.Play, video.playText)
                            }
                            if (video.danmakuText.isNotBlank()) {
                                if (video.playText.isNotBlank()) Spacer(Modifier.width(8.dp))
                                CompactStatLabel(DanmakuStatIcon, video.danmakuText)
                            }
                        }
                        if (statTrailing != null) {
                            Spacer(Modifier.weight(1f))
                            statTrailing()
                        }
                    }
                }
            }
        }

        if (trailing != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Bottom)
                    .padding(start = 6.dp, bottom = 2.dp),
            ) {
                trailing()
            }
        }
    }
}

@Composable
private fun LibraryMetaLine(
    upName: String,
    pubTimeText: String,
    playText: String,
    hasStatRow: Boolean,
) {
    val color = COUITheme.colorScheme.onSurfaceSecondary
    if (hasStatRow) {
        if (upName.isBlank() && pubTimeText.isBlank()) return
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (upName.isNotBlank()) {
                Text(
                    text = upName,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (pubTimeText.isNotBlank()) {
                Text(
                    text = if (upName.isNotBlank()) " · $pubTimeText" else pubTimeText,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = color,
                    maxLines = 1,
                )
            }
        }
    } else {
        val subtitle = buildString {
            if (upName.isNotBlank()) append(upName)
            if (playText.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(playText).append("播放")
            }
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CompactStatLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val color = COUITheme.colorScheme.onSurfaceSecondary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(11.dp), tint = color)
        Spacer(Modifier.width(2.dp))
        Text(text = text, fontSize = 10.sp, lineHeight = 12.sp, color = color, maxLines = 1)
    }
}

@Composable
internal fun LibraryMoreMenuButton(
    items: List<CouiMenuItem>,
    expanded: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    val scheme = COUITheme.colorScheme
    var localExpanded by remember { mutableStateOf(false) }
    val isExpanded = expanded ?: localExpanded
    val setExpanded: (Boolean) -> Unit = { next ->
        if (onExpandedChange != null) onExpandedChange(next) else localExpanded = next
    }

    Box {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { setExpanded(true) },
                )
                .semantics { contentDescription = "更多" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = COUIIcons.More,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = scheme.onSurfaceSecondary,
            )
        }

        CouiPopupMenu(
            show = isExpanded,
            onDismiss = { setExpanded(false) },
            items = items,
            alignment = PopupPositionProvider.Align.End,
        )
    }
}
