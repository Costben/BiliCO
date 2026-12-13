package erl.bilico.feature.video

import erl.bilico.platform.copyToClipboard
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.uptimeMillis
import erl.bilico.platform.showToast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import erl.bilico.platform.LocalPlatformContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.model.VideoDetail
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.model.VideoPart
import erl.bilico.data.util.Formatters
import erl.bilico.feature.feed.MoreMenu
import erl.bilico.feature.feed.rememberVideoCardMenuItems
import erl.bilico.feature.feed.shareVideo
import erl.bilico.ui.components.CoverImage
import erl.bilico.ui.components.DanmakuStatIcon
import erl.bilico.ui.components.DownloadFilledIcon
import erl.bilico.ui.components.LoadingImage
import erl.bilico.ui.nestedBlockColor
import erl.bilico.ui.components.StatLabel
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Copy
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.theme.COUITheme

internal const val TITLE_COLLAPSED_LINES = 2
internal const val DESC_COLLAPSED_LINES = 2
internal val DESC_ICON_SIZE = 14.dp
internal val DESC_ICON_GAP = 5.dp

/** 量「…展开」时在右侧留出的余量，避免它正好顶到内容边缘。 */
internal val DESC_END_RESERVE = 8.dp

/** UP 主行：头像、名字与粉丝数，右侧是关注按钮。 */
@Composable
internal fun UpRow(
    detail: VideoDetail,
    followers: Long?,
    officialType: Int = -1,
    officialDesc: String = "",
    following: Boolean,
    avatarPx: Int,
    onOpenUser: (Long) -> Unit,
    onFollow: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        erl.bilico.ui.components.Avatar(
            url = Formatters.sizedImageUrl(detail.upFace, avatarPx, avatarPx),
            size = 44.dp,
            officialType = officialType,
            modifier = Modifier.clickable(enabled = detail.upMid > 0L) { onOpenUser(detail.upMid) },
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = detail.upName.ifBlank { "未知 UP" },
                style = COUITheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                color = COUITheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = upMetaText(followers, detail.pubdate),
                style = COUITheme.textStyles.footnote2,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                maxLines = 1,
            )
            if (officialDesc.isNotBlank()) {
                Text(
                    text = officialDesc,
                    style = COUITheme.textStyles.footnote2,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        erl.bilico.ui.components.FollowCapsuleButton(following = following, onClick = onFollow)
    }
}

private fun upMetaText(followers: Long?, pubdate: Long): String = buildList {
    if (followers != null && followers > 0L) add("${Formatters.formatStat(followers)}粉丝")
    Formatters.formatTimeAgo(pubdate).takeIf { it.isNotBlank() }?.let(::add)
}.joinToString("  ")

/** 视频标题与右上角更多操作按钮（从 UP 主行下移至此，避免挤压长 UP 主名字）。 */
@Composable
internal fun VideoTitleRow(
    detail: VideoDetail,
    expanded: Boolean,
    promotedBadge: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        if (promotedBadge) {
            erl.bilico.ui.components.PromotionBadge(fontSize = 11.sp)
            Spacer(Modifier.width(4.dp))
        }
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = detail.title,
                style = COUITheme.textStyles.title3,
                fontWeight = FontWeight.Bold,
                maxLines = if (expanded) Int.MAX_VALUE else TITLE_COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (detail.upMid > 0L) {
            Spacer(Modifier.width(6.dp))
            erl.bilico.ui.components.UserMoreMenu(
                mid = detail.upMid,
                name = detail.upName,
                face = detail.upFace,
                videoAid = detail.aid,
                videoBvid = detail.bvid,
                videoTitle = detail.title,
                videoDesc = detail.desc,
            )
        }
    }
}

/** 播放量行与简介之间的 BV 号行，点击直接复制 BV 号；商单标记挂在 BV 号右侧。 */
@Composable
internal fun VideoBvidRow(bvid: String, sponsorLabel: String? = null) {
    val context = LocalPlatformContext.current
    val metaColor = COUITheme.colorScheme.onSurfaceSecondary
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(SquircleShape(4.dp))
                .clickable {
                    copyToClipboard(context, bvid, "bvid")
                    showToast(context, "已复制 $bvid")
                }
                .padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = bvid,
                style = COUITheme.textStyles.footnote2,
                color = metaColor,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = COUIIcons.Copy,
                contentDescription = "复制 $bvid",
                modifier = Modifier.size(12.dp),
                tint = metaColor,
            )
        }
        if (sponsorLabel != null) {
            Spacer(Modifier.width(8.dp))
            erl.bilico.ui.components.SponsorBadge(fontSize = 11.sp, text = sponsorLabel)
        }
    }
}

/**
 * 收起态简介裁剪：整段塞得进两行返回 null（可直接走完整富文本展示，无需「…展开」），
 * 塞不下时返回恰好放得下「…展开」的前缀文本。
 */
internal fun collapsedDescPrefix(
    measurer: TextMeasurer,
    preview: String,
    style: TextStyle,
    accent: Color,
    widthPx: Int,
    maxLines: Int = DESC_COLLAPSED_LINES,
): String? {
    val maxWidth = widthPx.coerceAtLeast(1)
    val plain = AnnotatedString(preview)
    val baseLayout = measurer.measure(
        text = plain,
        style = style,
        maxLines = maxLines,
        constraints = Constraints(maxWidth = maxWidth),
    )
    if (!baseLayout.hasVisualOverflow) return null

    fun fits(text: AnnotatedString): Boolean = !measurer.measure(
        text = text,
        style = style,
        maxLines = maxLines,
        constraints = Constraints(maxWidth = maxWidth),
    ).hasVisualOverflow

    fun withSuffix(count: Int) = buildAnnotatedString {
        append(preview.take(count))
        append("…")
        withStyle(SpanStyle(color = accent)) { append("展开") }
    }

    val lastLine = (maxLines - 1)
        .coerceAtMost((baseLayout.lineCount - 1).coerceAtLeast(0))
    val lineEnd = baseLayout.getLineEnd(lastLine, visibleEnd = true).coerceIn(0, preview.length)
    val probe = (lineEnd - 8).coerceAtLeast(0)
    var low: Int
    var high: Int
    if (probe > 0 && fits(withSuffix(probe))) {
        low = probe
        high = lineEnd
    } else {
        low = 0
        high = (probe - 1).coerceAtLeast(0)
    }
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (fits(withSuffix(mid))) low = mid else high = mid - 1
    }
    val end = if (low in 1 until preview.length && preview[low].isLowSurrogate()) low - 1 else low
    return preview.take(end)
}

/** 简介下面那一栏：左边缩略图，右边标题、UP 行与播放弹幕数（三点菜单在右下角）。 */
@Composable
internal fun RelatedVideoRow(
    video: FeedVideo,
    onWatchLater: () -> Unit,
    onOpen: (coverUrl: String) -> Unit,
    modifier: Modifier = Modifier,
    showCardFrame: Boolean = true,
) {
    val density = LocalDensity.current
    val coverWidth = if (showCardFrame) 144.dp else 152.dp
    val coverWidthPx = with(density) { coverWidth.roundToPx() }
    val coverHeightPx = coverWidthPx * 9 / 16
    val coverUrl = remember(video.cover, coverWidthPx) {
        Formatters.sizedImageUrl(video.cover, coverWidthPx, coverHeightPx)
    }
    if (showCardFrame) {
        val coverShape = SquircleShape(
            (CardDefaults.CornerRadius - 8.dp).coerceAtLeast(0.dp),
            weight = CardDefaults.Weight,
        )
        Card(
            modifier = modifier.fillMaxWidth(),
            insideMargin = PaddingValues(8.dp),
            onClick = { onOpen(coverUrl) },
        ) {
            RelatedVideoRowBody(
                video = video,
                coverUrl = coverUrl,
                coverWidth = coverWidth,
                coverShape = coverShape,
                onWatchLater = onWatchLater,
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(SquircleShape(10.dp))
                .clickable { onOpen(coverUrl) }
                .padding(vertical = 4.dp),
        ) {
            RelatedVideoRowBody(
                video = video,
                coverUrl = coverUrl,
                coverWidth = coverWidth,
                coverShape = SquircleShape(8.dp),
                onWatchLater = onWatchLater,
            )
        }
    }
}

@Composable
private fun RelatedVideoRowBody(
    video: FeedVideo,
    coverUrl: String,
    coverWidth: androidx.compose.ui.unit.Dp,
    coverShape: androidx.compose.ui.graphics.Shape,
    onWatchLater: () -> Unit,
) {
    val context = LocalPlatformContext.current
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .width(coverWidth)
                .aspectRatio(16f / 9f)
                .clip(coverShape),
        ) {
            LoadingImage(
                url = coverUrl,
                modifier = Modifier.fillMaxSize(),
                showSpinner = false,
            )
            if (video.durationText.isNotBlank()) {
                Text(
                    text = video.durationText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(SquircleShape(4.dp))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    fontSize = 10.sp,
                    color = Color.White,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = coverWidth * 9f / 16f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = video.title,
                style = COUITheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = video.upName.ifBlank { "未知 UP" },
                        modifier = Modifier.weight(1f),
                        style = COUITheme.textStyles.footnote2,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatLabel(COUIIcons.Play, video.playCountText)
                    if (video.danmakuText.isNotBlank()) {
                        Spacer(Modifier.width(10.dp))
                        StatLabel(DanmakuStatIcon, video.danmakuText)
                    }
                    Spacer(Modifier.weight(1f))
                    val relatedMenuItems = rememberVideoCardMenuItems(
                        video = video,
                        onWatchLater = onWatchLater,
                    )
                    MoreMenu(
                        onWatchLater = onWatchLater,
                        onShare = { shareVideo(context, video) },
                        items = relatedMenuItems,
                    )
                }
            }
        }
    }
}

@Composable
internal fun VideoAction(
    icon: ImageVector,
    label: String,
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = COUITheme.colorScheme
    val tint = if (active) scheme.primary else scheme.onSurfaceSecondary
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val holdProgress = remember { Animatable(0f) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    val clickModifier = if (onLongClick != null) {
        Modifier
            .indication(interactionSource, LocalIndication.current)
            .semantics {
                role = Role.Button
                semanticsOnClick(label = label) {
                    currentOnClick()
                    true
                }
            }
            .pointerInput(interactionSource) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)
                    val startMs = uptimeMillis()
                    var tripleFired = false
                    val holdJob = scope.launch {
                        delay(TRIPLE_HOLD_DELAY_MS)
                        holdProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = TRIPLE_HOLD_FILL_MS, easing = LinearEasing),
                        )
                        tripleFired = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnLongClick?.invoke()
                    }
                    var movedTooFar = false
                    var released = false
                    while (!released && !movedTooFar) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            released = change != null && change.changedToUpIgnoreConsumed()
                            break
                        }
                        if ((change.position - down.position).getDistance() > touchSlop) {
                            movedTooFar = true
                        }
                    }
                    holdJob.cancel()
                    scope.launch { holdProgress.snapTo(0f) }
                    interactionSource.tryEmit(
                        if (released && !movedTooFar) PressInteraction.Release(press)
                        else PressInteraction.Cancel(press),
                    )
                    if (released && !movedTooFar && !tripleFired &&
                        uptimeMillis() - startMs < TAP_MAX_MS
                    ) {
                        currentOnClick()
                    }
                }
            }
    } else {
        Modifier.clickable(onClick = onClick)
    }

    Column(
        modifier = modifier
            .clip(SquircleShape(8.dp))
            .then(clickModifier)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (onLongClick != null && holdProgress.value > 0f) {
                val ringColor = scheme.primary
                Canvas(Modifier.size(30.dp)) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * holdProgress.value,
                        useCenter = false,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            Icon(icon, label, Modifier.size(22.dp), tint = tint)
        }
        Spacer(Modifier.height(3.dp))
        Text(text, fontSize = 11.sp, color = tint, maxLines = 1)
    }
}

@Composable
internal fun CollectionRow(
    index: Int,
    episode: VideoEpisode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SelectableEpisodeRow(
        prefix = index.toString(),
        prefixWidth = 28.dp,
        title = episode.title.ifBlank { "第 $index 集" },
        durationSec = episode.durationSec,
        maxLines = 2,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
internal fun PartRow(
    part: VideoPart,
    selected: Boolean,
    onClick: () -> Unit,
    downloaded: Boolean = false,
) {
    SelectableEpisodeRow(
        prefix = "P${part.index}",
        prefixWidth = 36.dp,
        title = part.title.ifBlank { "第 ${part.index} P" },
        durationSec = part.durationSec,
        maxLines = 1,
        selected = selected,
        downloaded = downloaded,
        onClick = onClick,
    )
}

/** 合集与分P 共用选项行，配色与投票卡片选项行保持一致。 */
@Composable
private fun SelectableEpisodeRow(
    prefix: String,
    prefixWidth: androidx.compose.ui.unit.Dp,
    title: String,
    durationSec: Long,
    maxLines: Int,
    selected: Boolean,
    downloaded: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val rowShape = SquircleShape(10.dp)
    val rowBg = if (selected) scheme.primary.copy(alpha = 0.12f) else nestedBlockColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg)
            .then(
                if (selected) Modifier.border(1.dp, scheme.primary.copy(alpha = 0.55f), rowShape)
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = prefix,
            modifier = Modifier.width(prefixWidth),
            style = COUITheme.textStyles.footnote1,
            color = if (selected) scheme.primary else scheme.onSurfaceSecondary,
        )
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = COUITheme.textStyles.body2,
            color = if (selected) scheme.primary else scheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (downloaded && !selected) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = DownloadFilledIcon,
                contentDescription = "已缓存",
                modifier = Modifier.size(13.dp),
                tint = scheme.primary.copy(alpha = 0.78f),
            )
        }
        if (durationSec > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = Formatters.formatDuration(durationSec),
                style = COUITheme.textStyles.footnote2,
                color = if (selected) scheme.primary else scheme.onSurfaceSecondary,
            )
        }
    }
}

private const val TRIPLE_HOLD_DELAY_MS = 180L
private const val TRIPLE_HOLD_FILL_MS = 1320
private const val TAP_MAX_MS = 450L
