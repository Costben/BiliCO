package erl.bilico.feature.video

import erl.bilico.platform.copyToClipboard
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.uptimeMillis
import erl.bilico.platform.showToast
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.ui.components.PortraitVideoCoverBadge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.Stable
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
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
import erl.bilico.data.settings.TripleLikeStyle
import erl.bilico.data.util.Formatters
import erl.bilico.feature.comment.LikeFilledIcon
import erl.bilico.feature.comment.LikeOutlineIcon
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
            PortraitVideoCoverBadge(
                isPortrait = VideoAspectCache.isPortrait(video.bvid, video.aspect),
                edgePadding = 5.dp,
                iconSize = 11.dp,
                cornerRadius = 4.dp,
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

internal enum class TripleActionRole {
    NONE,
    LIKE,
    COIN,
    FAVORITE,
}

@Stable
internal class TripleActionAnimState(
    var style: TripleLikeStyle,
) {
    val holdProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val pressProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val likeBurst: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val coinBurst: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val favBurst: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val flyArcProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)

    var rowOriginInRoot: Offset = Offset.Zero
    var likeCenterInRoot: Offset = Offset.Zero
    var coinCenterInRoot: Offset = Offset.Zero
    var favCenterInRoot: Offset = Offset.Zero

    private var burstJob: Job? = null

    fun triggerBurst(scope: CoroutineScope) {
        burstJob?.cancel()
        burstJob = scope.launch {
            likeBurst.snapTo(0f)
            coinBurst.snapTo(0f)
            favBurst.snapTo(0f)
            flyArcProgress.snapTo(0f)

            when (style) {
                TripleLikeStyle.RING_PULSE -> {
                    launch { runBurst(likeBurst, delayMs = 0L, durationMs = 460) }
                    launch { runBurst(coinBurst, delayMs = 75L, durationMs = 460) }
                    launch { runBurst(favBurst, delayMs = 150L, durationMs = 460) }
                }

                TripleLikeStyle.LIQUID_STAR -> {
                    launch { runBurst(likeBurst, delayMs = 0L, durationMs = 440) }
                    launch {
                        flyArcProgress.animateTo(
                            1f,
                            tween(durationMillis = 260, easing = LinearOutSlowInEasing),
                        )
                        flyArcProgress.snapTo(0f)
                    }
                    launch { runBurst(coinBurst, delayMs = 160L, durationMs = 440) }
                    launch { runBurst(favBurst, delayMs = 240L, durationMs = 440) }
                }

                TripleLikeStyle.SYNC_TRIPLE -> {
                    launch { runBurst(likeBurst, delayMs = 0L, durationMs = 500) }
                    launch { runBurst(coinBurst, delayMs = 0L, durationMs = 500) }
                    launch { runBurst(favBurst, delayMs = 0L, durationMs = 500) }
                }
            }
        }
    }

    private suspend fun runBurst(
        target: Animatable<Float, AnimationVector1D>,
        delayMs: Long,
        durationMs: Int,
    ) {
        if (delayMs > 0L) delay(delayMs)
        target.animateTo(1f, tween(durationMillis = durationMs, easing = LinearOutSlowInEasing))
        target.snapTo(0f)
    }
}

@Composable
internal fun rememberTripleActionAnimState(style: TripleLikeStyle): TripleActionAnimState {
    val state = remember { TripleActionAnimState(style) }
    state.style = style
    return state
}

internal fun Modifier.tripleActionRowEffects(
    tripleState: TripleActionAnimState,
    accentColor: Color,
): Modifier = this
    .onGloballyPositioned { coords ->
        if (coords.isAttached) {
            tripleState.rowOriginInRoot = coords.positionInRoot()
        }
    }
    .drawWithContent {
        drawContent()
        if (tripleState.style != TripleLikeStyle.LIQUID_STAR) return@drawWithContent
        val progress = tripleState.flyArcProgress.value
        if (progress <= 0f || progress >= 1f) return@drawWithContent

        val origin = tripleState.rowOriginInRoot
        val from = tripleState.likeCenterInRoot
        val toCoin = tripleState.coinCenterInRoot
        val toFav = tripleState.favCenterInRoot
        if (from == Offset.Zero) return@drawWithContent

        val likeLocal = from - origin
        if (toCoin != Offset.Zero && progress <= 0.72f) {
            val u = (progress / 0.68f).coerceIn(0f, 1f)
            drawFlyingArc(likeLocal, toCoin - origin, u, accentColor)
        }
        if (toFav != Offset.Zero) {
            drawFlyingArc(likeLocal, toFav - origin, progress.coerceIn(0f, 1f), accentColor)
        }
    }

private fun DrawScope.drawFlyingArc(
    from: Offset,
    to: Offset,
    progress: Float,
    color: Color,
) {
    val ease = 1f - (1f - progress) * (1f - progress)
    val ctrl = Offset(
        x = (from.x + to.x) * 0.5f,
        y = min(from.y, to.y) - max(18.dp.toPx(), (to.x - from.x) * 0.24f),
    )
    val tStart = (ease - 0.38f).coerceAtLeast(0f)
    val path = Path()
    val steps = 12
    for (i in 0..steps) {
        val t = lerpFloat(tStart, ease, i / steps.toFloat())
        val pt = quadBezierPoint(from, ctrl, to, t)
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    val trailAlpha = (0.9f * (1f - progress * 0.45f)).coerceIn(0f, 1f)
    drawPath(
        path = path,
        color = color.copy(alpha = trailAlpha),
        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
    )
    val head = quadBezierPoint(from, ctrl, to, ease)
    drawCircle(
        color = color.copy(alpha = trailAlpha * 0.32f),
        radius = 6.dp.toPx(),
        center = head,
    )
    drawCircle(
        color = color.copy(alpha = trailAlpha),
        radius = 3.2.dp.toPx(),
        center = head,
    )
}

private fun quadBezierPoint(p0: Offset, c: Offset, p1: Offset, t: Float): Offset {
    val u = 1f - t
    val uu = u * u
    val tt = t * t
    val twoUt = 2f * u * t
    return Offset(
        x = uu * p0.x + twoUt * c.x + tt * p1.x,
        y = uu * p0.y + twoUt * c.y + tt * p1.y,
    )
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
    tripleState: TripleActionAnimState? = null,
    tripleRole: TripleActionRole = TripleActionRole.NONE,
) {
    val scheme = COUITheme.colorScheme
    val baseTint = if (active) scheme.primary else scheme.onSurfaceSecondary
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val localPressed by interactionSource.collectIsPressedAsState()
    val fallbackHold = remember { Animatable(0f) }
    val holdProgress = if (tripleRole == TripleActionRole.LIKE && tripleState != null) {
        tripleState.holdProgress
    } else {
        fallbackHold
    }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentTripleState by rememberUpdatedState(tripleState)

    val clickModifier = if (onLongClick != null) {
        Modifier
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
                    val pressJob = scope.launch {
                        currentTripleState?.pressProgress?.animateTo(1f, tween(90))
                    }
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
                        currentTripleState?.triggerBurst(scope)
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
                    pressJob.cancel()
                    scope.launch {
                        currentTripleState?.pressProgress?.animateTo(0f, tween(140))
                        if (tripleFired) {
                            holdProgress.snapTo(0f)
                        } else if (holdProgress.value > 0f) {
                            holdProgress.animateTo(0f, tween(160))
                        }
                    }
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
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    }

    val tapPressScale by animateFloatAsState(
        targetValue = if (onLongClick == null && localPressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = 100),
    )

    val ringColor = scheme.primary
    val activeStyle = tripleState?.style ?: TripleLikeStyle.RING_PULSE
    val holdVal = tripleState?.holdProgress?.value ?: holdProgress.value
    val burstVal = when (tripleRole) {
        TripleActionRole.LIKE -> tripleState?.likeBurst?.value ?: 0f
        TripleActionRole.COIN -> tripleState?.coinBurst?.value ?: 0f
        TripleActionRole.FAVORITE -> tripleState?.favBurst?.value ?: 0f
        TripleActionRole.NONE -> 0f
    }

    // 长按蓄力阶段将相关图标平滑切向主题粉色，提升三连预期。
    val effectiveTint = when {
        tripleRole == TripleActionRole.LIKE && holdVal > 0f && activeStyle != TripleLikeStyle.LIQUID_STAR ->
            lerp(baseTint, ringColor, (holdVal / 0.2f).coerceIn(0f, 1f))
        (tripleRole == TripleActionRole.COIN || tripleRole == TripleActionRole.FAVORITE) &&
            holdVal > 0f && activeStyle == TripleLikeStyle.SYNC_TRIPLE ->
            lerp(baseTint, ringColor, (holdVal / 0.25f).coerceIn(0f, 1f))
        else -> baseTint
    }

    val boxPositionModifier = if (tripleState != null && tripleRole != TripleActionRole.NONE) {
        Modifier.onGloballyPositioned { coords ->
            if (!coords.isAttached) return@onGloballyPositioned
            val center = coords.positionInRoot() + Offset(
                coords.size.width * 0.5f,
                coords.size.height * 0.5f,
            )
            when (tripleRole) {
                TripleActionRole.LIKE -> tripleState.likeCenterInRoot = center
                TripleActionRole.COIN -> tripleState.coinCenterInRoot = center
                TripleActionRole.FAVORITE -> tripleState.favCenterInRoot = center
                TripleActionRole.NONE -> Unit
            }
        }
    } else {
        Modifier
    }

    val liquidFillActive = tripleRole == TripleActionRole.LIKE &&
        activeStyle == TripleLikeStyle.LIQUID_STAR &&
        holdVal > 0f

    Column(
        modifier = modifier
            .then(clickModifier)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .then(boxPositionModifier)
                .drawBehind {
                    drawTripleHoldBehind(
                        role = tripleRole,
                        style = activeStyle,
                        holdProgress = holdVal,
                        color = ringColor,
                    )
                    if (burstVal > 0f && burstVal < 1f) {
                        val isStar = activeStyle == TripleLikeStyle.SYNC_TRIPLE
                        val sparks = when (activeStyle) {
                            TripleLikeStyle.RING_PULSE -> 5
                            TripleLikeStyle.LIQUID_STAR -> if (tripleRole == TripleActionRole.LIKE) 4 else 5
                            TripleLikeStyle.SYNC_TRIPLE -> 6
                        }
                        drawTripleBurstOverlay(
                            burst = burstVal,
                            color = ringColor,
                            sparkCount = sparks,
                            includeStars = isStar,
                        )
                    }
                }
                .graphicsLayer {
                    var sx = tapPressScale
                    var rot = 0f
                    if (tripleRole == TripleActionRole.LIKE && tripleState != null) {
                        val pressP = tripleState.pressProgress.value
                        if (holdVal <= 0f && pressP > 0f) {
                            sx *= (1f - 0.08f * pressP)
                        }
                    }
                    if (holdVal > 0f) {
                        when (activeStyle) {
                            TripleLikeStyle.RING_PULSE -> if (tripleRole == TripleActionRole.LIKE) {
                                sx = 0.94f + 0.14f * holdVal
                                if (holdVal > 0.65f) {
                                    rot = sin(holdVal * 44f) * 3.5f * ((holdVal - 0.65f) / 0.35f)
                                }
                            }
                            TripleLikeStyle.LIQUID_STAR -> when (tripleRole) {
                                TripleActionRole.LIKE -> {
                                    sx = 0.94f + 0.20f * holdVal
                                    if (holdVal > 0.3f) {
                                        rot = sin(holdVal * 36f) * 5.2f * holdVal
                                    }
                                }
                                TripleActionRole.COIN, TripleActionRole.FAVORITE -> {
                                    sx = 1f - 0.06f * holdVal
                                }
                                TripleActionRole.NONE -> Unit
                            }
                            TripleLikeStyle.SYNC_TRIPLE -> if (
                                tripleRole == TripleActionRole.LIKE ||
                                tripleRole == TripleActionRole.COIN ||
                                tripleRole == TripleActionRole.FAVORITE
                            ) {
                                sx = 0.94f + 0.14f * holdVal
                                if (holdVal > 0.6f) {
                                    rot = sin(holdVal * 48f) * 3.2f
                                }
                            }
                        }
                    } else if (burstVal > 0f && burstVal < 1f) {
                        val (popScale, popRot) = popBounceTransform(burstVal)
                        sx *= popScale
                        rot = popRot
                    }
                    scaleX = sx
                    scaleY = sx
                    rotationZ = rot
                },
            contentAlignment = Alignment.Center,
        ) {
            if (liquidFillActive) {
                Icon(
                    imageVector = LikeOutlineIcon,
                    contentDescription = label,
                    modifier = Modifier.size(22.dp),
                    tint = if (active) ringColor.copy(alpha = 0.28f) else baseTint,
                )
                Icon(
                    imageVector = LikeFilledIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(22.dp)
                        .drawWithContent {
                            val w = size.width
                            val h = size.height
                            val waterY = h * (1f - holdVal)
                            val amp = 1.6.dp.toPx() * sin(holdVal * PI.toFloat())
                            val wavePhase = holdVal * 22f
                            val clipP = Path().apply {
                                moveTo(0f, h)
                                lineTo(0f, waterY + sin(wavePhase) * amp)
                                val segs = 12
                                for (i in 1..segs) {
                                    val x = w * (i / segs.toFloat())
                                    val y = waterY + sin(wavePhase + i * 0.65f) * amp
                                    lineTo(x, y)
                                }
                                lineTo(w, h)
                                close()
                            }
                            clipPath(clipP) {
                                this@drawWithContent.drawContent()
                            }
                        },
                    tint = ringColor,
                )
            } else {
                Icon(icon, label, Modifier.size(22.dp), tint = effectiveTint)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(text, fontSize = 11.sp, color = effectiveTint, maxLines = 1)
    }
}

private fun DrawScope.drawTripleHoldBehind(
    role: TripleActionRole,
    style: TripleLikeStyle,
    holdProgress: Float,
    color: Color,
) {
    if (holdProgress <= 0f) return
    when (style) {
        TripleLikeStyle.RING_PULSE -> {
            if (role == TripleActionRole.LIKE) {
                drawProgressRing(
                    ringSizePx = 33.dp.toPx(),
                    strokeWidthPx = 2.3.dp.toPx(),
                    progress = holdProgress,
                    color = color,
                    trackAlpha = 0.16f,
                )
            } else if ((role == TripleActionRole.COIN || role == TripleActionRole.FAVORITE) && holdProgress > 0.2f) {
                val subAlpha = ((holdProgress - 0.2f) / 0.8f).coerceIn(0f, 1f) * 0.55f
                drawProgressRing(
                    ringSizePx = 29.dp.toPx(),
                    strokeWidthPx = 1.4.dp.toPx(),
                    progress = holdProgress,
                    color = color.copy(alpha = subAlpha),
                    trackAlpha = 0f,
                )
            }
        }

        TripleLikeStyle.LIQUID_STAR -> Unit

        TripleLikeStyle.SYNC_TRIPLE -> {
            if (role == TripleActionRole.LIKE || role == TripleActionRole.COIN || role == TripleActionRole.FAVORITE) {
                drawProgressRing(
                    ringSizePx = 31.dp.toPx(),
                    strokeWidthPx = if (role == TripleActionRole.LIKE) 2.2.dp.toPx() else 2.0.dp.toPx(),
                    progress = holdProgress,
                    color = color,
                    trackAlpha = 0.16f,
                )
            }
        }
    }
}

private fun DrawScope.drawProgressRing(
    ringSizePx: Float,
    strokeWidthPx: Float,
    progress: Float,
    color: Color,
    trackAlpha: Float,
) {
    val pad = (ringSizePx - size.width) * 0.5f
    val topLeft = Offset(-pad, -pad)
    val arcSize = Size(ringSizePx, ringSizePx)
    if (trackAlpha > 0f) {
        drawArc(
            color = color.copy(alpha = trackAlpha),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidthPx),
        )
    }
    drawArc(
        color = color,
        startAngle = -90f,
        sweepAngle = 360f * progress,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawTripleBurstOverlay(
    burst: Float,
    color: Color,
    sparkCount: Int,
    includeStars: Boolean,
) {
    val ringRadius = lerpFloat(11.dp.toPx(), 23.dp.toPx(), burst)
    val ringAlpha = ((1f - burst) * 0.72f).coerceIn(0f, 1f)
    val ringStroke = (2.dp.toPx() * (1f - burst * 0.55f)).coerceAtLeast(0.5f)
    drawCircle(
        color = color.copy(alpha = ringAlpha),
        radius = ringRadius,
        style = Stroke(width = ringStroke),
    )

    val distEase = 1f - (1f - burst) * (1f - burst)
    val dist = lerpFloat(7.dp.toPx(), 21.dp.toPx(), distEase)
    val sparkAlpha = (1f - burst).coerceIn(0f, 1f)
    val sparkScale = 1f - burst * 0.7f
    val angles = when (sparkCount) {
        4 -> floatArrayOf(-150f, -105f, -55f, -15f)
        5 -> floatArrayOf(-165f, -120f, -72f, -24f, 16f)
        else -> floatArrayOf(-170f, -132f, -90f, -48f, -12f, 20f)
    }
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    angles.forEachIndexed { idx, deg ->
        val rad = deg * (PI.toFloat() / 180f)
        val px = cx + cos(rad) * dist
        val py = cy + sin(rad) * dist
        if (includeStars && idx % 2 == 0) {
            val r = 3.6.dp.toPx() * sparkScale
            val inner = r * 0.36f
            val star = Path().apply {
                moveTo(px, py - r)
                lineTo(px + inner, py - inner)
                lineTo(px + r, py)
                lineTo(px + inner, py + inner)
                lineTo(px, py + r)
                lineTo(px - inner, py + inner)
                lineTo(px - r, py)
                lineTo(px - inner, py - inner)
                close()
            }
            drawPath(star, color = color.copy(alpha = sparkAlpha))
        } else {
            drawCircle(
                color = color.copy(alpha = sparkAlpha),
                radius = 2.2.dp.toPx() * sparkScale,
                center = Offset(px, py),
            )
        }
    }
}

private fun popBounceTransform(t: Float): Pair<Float, Float> = when {
    t < 0.35f -> {
        val k = t / 0.35f
        lerpFloat(1f, 1.32f, k) to lerpFloat(0f, -6f, k)
    }
    t < 0.65f -> {
        val k = (t - 0.35f) / 0.30f
        lerpFloat(1.32f, 0.92f, k) to lerpFloat(-6f, 3f, k)
    }
    t < 0.85f -> {
        val k = (t - 0.65f) / 0.20f
        lerpFloat(0.92f, 1.08f, k) to lerpFloat(3f, 0f, k)
    }
    else -> {
        val k = (t - 0.85f) / 0.15f
        lerpFloat(1.08f, 1.00f, k) to 0f
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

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
