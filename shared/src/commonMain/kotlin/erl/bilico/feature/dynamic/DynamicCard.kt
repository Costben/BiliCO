package erl.bilico.feature.dynamic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.quantizeCoverWidthPx
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.model.DynamicHotReply
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.model.DynamicItemUi
import erl.bilico.data.model.DynamicKind
import erl.bilico.data.model.DynamicVideoCard
import erl.bilico.data.settings.DynamicCardDisplaySettings
import erl.bilico.data.util.Formatters
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.di.LocalAppContainer
import erl.bilico.player.InlinePreviewSurface
import erl.bilico.ui.components.PortraitVideoCoverBadge
import erl.bilico.ui.components.VolumeIcon
import kotlinx.coroutines.flow.MutableStateFlow
import erl.bilico.feature.comment.LikeFilledIcon
import erl.bilico.feature.comment.LikeOutlineIcon
import erl.bilico.ui.ExpandOrigin
import erl.bilico.ui.LocalTopBarBounds
import erl.bilico.ui.RowScrollState
import erl.bilico.ui.attachToRow
import erl.bilico.ui.components.ConfirmDialog
import erl.bilico.ui.components.CouiPopupMenu
import erl.bilico.ui.components.LoadingImage
import erl.bilico.ui.components.RichDynamicText
import erl.bilico.ui.expandOrigin
import erl.bilico.ui.hyperlinkColor
import erl.bilico.ui.rememberExpandOrigin
import io.github.suqi8.coui.kmp.basic.CapsuleOutlineShape
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor
import io.github.suqi8.coui.kmp.basic.rememberPreciseClickState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Share
import io.github.suqi8.coui.kmp.icon.line.Comment
import io.github.suqi8.coui.kmp.theme.COUITheme

private val ForwardCardShape = SquircleShape(10.dp)
private val DefaultDynamicCardSettingsFlow = MutableStateFlow(DynamicCardDisplaySettings())

@Composable
internal fun DynamicCard(
    item: DynamicItemUi,
    onOpenUser: (Long) -> Unit,
    onOpenVideo: (String, ExpandOrigin?) -> Unit,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    onOpenDynamic: (DynamicItemUi, ExpandOrigin?) -> Unit,
    modifier: Modifier = Modifier,
    isDetail: Boolean = false,
    onWatchLater: ((DynamicVideoCard) -> Unit)? = null,
    onOpenLive: (Long) -> Unit = {},
    currentMid: Long = 0L,
    onDelete: ((DynamicItemUi) -> Unit)? = null,
    onLike: ((DynamicItemUi) -> Unit)? = null,
    onOpenHotReply: ((DynamicItemUi, DynamicHotReply, ExpandOrigin?) -> Unit)? = null,
    rowScrollState: RowScrollState? = null,
    rowKey: Any? = null,
) {
    val isDark = COUITheme.colorScheme.background.luminance() < 0.5f
    val linkBlue = hyperlinkColor()
    val dynamicCardSettings by (LocalAppContainer.current?.settings?.dynamicCards?.state ?: DefaultDynamicCardSettingsFlow)
        .collectAsStateWithLifecycle()
    val visibleCommonCard = item.commonCard?.takeIf { dynamicCardSettings.shouldShow(it.kind) }
    val video = item.video
    val live = item.live
    val cardCornerRadius = COUITheme.dimens.card.cornerRadius
    val topBar = LocalTopBarBounds.current
    val canExpandCard = !isDetail && live == null && (
        video != null || ((item.article?.articleId ?: 0L) <= 0L && item.dynamicId.isNotBlank())
    )

    val cardOrigin = if (canExpandCard) {
        rememberExpandOrigin(cornerRadius = cardCornerRadius).also { origin ->
            SideEffect {
                origin.attachToRow(rowScrollState, rowKey, topBar)
            }
        }
    } else {
        null
    }

    // 视频动态整张卡片都进播放页，开播动态整张卡片都进直播间：只有头像、点赞这类显式控件才拦下点击。
    val onCardClick: () -> Unit = {
        when {
            live != null -> onOpenLive(live.roomId)
            video != null -> onOpenVideo(video.bvid, cardOrigin)
            else -> onOpenDynamic(item, cardOrigin)
        }
    }

    val canDelete = currentMid > 0L && item.authorMid == currentMid && item.dynamicId.isNotBlank() && onDelete != null
    val pressAnchor = rememberPreciseClickState()
    var menuActivated by remember(item.id) { mutableStateOf(false) }
    var moreMenuExpanded by remember(item.id) { mutableStateOf(false) }
    var longPressMenuExpanded by remember(item.id) { mutableStateOf(false) }
    var confirmDelete by remember(item.id) { mutableStateOf(false) }
    val menuItems = if (menuActivated) {
        rememberDynamicMenuItems(item, onWatchLater, if (canDelete) ({ confirmDelete = true }) else null)
    } else null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (canDelete) Modifier.preciseClickAnchor(pressAnchor) else Modifier),
    ) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (cardOrigin != null) Modifier.expandOrigin(cardOrigin) else Modifier),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = if (!isDetail) onCardClick else null,
        onLongPress = if (canDelete) ({ menuActivated = true; longPressMenuExpanded = true }) else null,
    ) {
        DynamicHeader(
            item = item,
            avatarSize = 40.dp,
            onClick = { if (item.authorMid > 0L) onOpenUser(item.authorMid) else onCardClick() },
            menuItems = menuItems,
            menuExpanded = moreMenuExpanded,
            onOpenMenu = { menuActivated = true; moreMenuExpanded = true },
            onDismissMenu = { moreMenuExpanded = false },
        )

        if (item.title.isNotBlank() && item.title != item.content) {
            Text(
                text = item.title,
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 16.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.SemiBold,
                color = COUITheme.colorScheme.onSurface,
                maxLines = if (isDetail) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 充电专属：正文被锁时顶在正文位置；视频等自带主体的动态只有拿到真实锁定面板才展示，避免封面顶出空白占位。
        val locked = item.locked
        if (locked != null) {
            ChargeLockedPanel(locked = locked, modifier = Modifier.padding(top = 8.dp))
        } else if (item.pendingLocked && item.isEmptyLockedShell()) {
            ChargeLockedPlaceholder(modifier = Modifier.padding(top = 8.dp))
        }

        // 正文图还在取的时候不画那串「[图片]」，直接把位置让给下面的占位块。
        val pendingImages = item.pendingImages
        val content = if (pendingImages) item.content.withoutImagePlaceholders() else item.content

        if (content.isNotBlank() || item.richNodes.isNotEmpty() || item.emotes.isNotEmpty()) {
            RichDynamicText(
                richNodes = item.richNodes,
                fallbackContent = content,
                emotes = item.emotes,
                modifier = Modifier.padding(top = 8.dp),
                style = COUITheme.textStyles.body1.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                ),
                color = COUITheme.colorScheme.onSurface,
                linkColor = linkBlue,
                maxLines = if (isDetail) Int.MAX_VALUE else 8,
                onOpenUser = onOpenUser,
                stripImagePlaceholders = pendingImages,
            )
        }

        item.vote?.let { vote ->
            DynamicVoteCard(
                vote = vote,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (visibleCommonCard != null && item.images.isEmpty()) {
            DynamicCommonCardView(
                card = visibleCommonCard,
                dynamicId = item.dynamicId,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        val forward = item.forward
        when {
            live != null -> DynamicLiveCardView(
                live = live,
                onOpenLive = onOpenLive,
                focusKey = if (!isDetail && live.living && live.roomId > 0L) "${item.id}:live:${live.roomId}" else null,
                modifier = Modifier.padding(top = 8.dp),
            )

            video != null -> DynamicVideoCardView(
                video = video,
                onOpenVideo = onOpenVideo,
                modifier = Modifier.padding(top = 8.dp),
                showTitle = !isDuplicateVideoTitle(item.title, video.title) &&
                    !isDuplicateVideoTitle(content, video.title),
                externalOrigin = cardOrigin,
                rowScrollState = rowScrollState,
                rowKey = rowKey,
                focusKey = if (!isDetail && locked == null) "${item.id}:${video.bvid}" else null,
            )

            forward != null -> ForwardBox(
                item = forward,
                isDark = isDark,
                linkBlue = linkBlue,
                isDetail = isDetail,
                dynamicCardSettings = dynamicCardSettings,
                onOpenUser = onOpenUser,
                onOpenVideo = onOpenVideo,
                onOpenImage = onOpenImage,
                onOpenDynamic = onOpenDynamic,
                rowScrollState = rowScrollState,
                rowKey = rowKey,
                focusKeyPrefix = if (!isDetail) "${item.id}:fwd" else null,
                modifier = Modifier.padding(top = 8.dp),
            )

            pendingImages -> OpusImagePlaceholder(modifier = Modifier.padding(top = 8.dp))

            item.images.isNotEmpty() -> Column {
                DynamicImageGrid(
                    images = item.images,
                    onOpenImage = onOpenImage,
                    modifier = Modifier.padding(top = 8.dp),
                )
                visibleCommonCard?.let { commonCard ->
                    DynamicCommonCardView(
                        card = commonCard,
                        dynamicId = item.dynamicId,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            item.kind == DynamicKind.UNSUPPORTED -> Text(
                text = "暂不支持的动态类型",
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 12.sp,
                color = COUITheme.colorScheme.onSurfaceSecondary,
            )
        }

        if (!isDetail) {
            DynamicHotReplies(
                replies = item.hotReplies,
                modifier = Modifier.padding(top = 8.dp),
                onClickReply = onOpenHotReply?.let { handler -> { reply -> handler(item, reply, cardOrigin) } },
            )
        }

        // 点赞、评论、转发：左右各贴到正文边，中间那组真正居中。时间已经挪到昵称下面，这里不再重复。
        val context = LocalPlatformContext.current
        val likedColor = COUITheme.colorScheme.primary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                DynamicStatAction(
                    icon = if (item.liked) LikeFilledIcon else LikeOutlineIcon,
                    label = if (item.liked) "已赞" else "赞",
                    count = item.likeCount,
                    tint = if (item.liked) likedColor else null,
                    onClick = { onLike?.invoke(item) },
                )
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                DynamicStatAction(
                    icon = COUIIcons.Line.Comment,
                    label = "评论",
                    count = item.commentCount,
                    onClick = { onOpenDynamic(item, cardOrigin) },
                )
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                DynamicStatAction(
                    icon = COUIIcons.Share,
                    label = "转发",
                    count = item.forwardCount,
                    onClick = { shareDynamic(context, item) },
                )
            }
        }
    }

    if (canDelete && menuItems != null) {
        CouiPopupMenu(
            show = longPressMenuExpanded,
            onDismiss = { longPressMenuExpanded = false },
            items = menuItems,
            preciseClickState = pressAnchor,
        )
    }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除动态",
            message = "确定删除这条动态吗？删除后无法恢复。",
            confirmText = "删除",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDelete?.invoke(item)
            },
        )
    }
}

/** 卡片底部的单个统计按钮：图标 17dp、计数 14sp（与视频动态标题/转发正文一致），整块可点，按下是一颗胶囊。 */
@Composable
private fun DynamicStatAction(
    icon: ImageVector,
    label: String,
    count: Int,
    onClick: () -> Unit,
    tint: Color? = null,
) {
    val resolvedTint = tint ?: COUITheme.colorScheme.onSurfaceSecondary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 438.65f),
        label = "statPress",
    )
    // 浅色压一层黑，深色压一层白，和 COUI 按钮按下的浓度一致。
    val isDark = COUITheme.colorScheme.background.luminance() < 0.5f
    val pressColor = if (isDark) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.12f)
    val capsule = remember { CapsuleOutlineShape() }
    Row(
        modifier = Modifier
            .clip(capsule)
            .drawBehind {
                if (pressAlpha > 0f) {
                    drawRect(color = pressColor, alpha = pressAlpha)
                }
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            // 横向不留内边距：左边那组的图标正好压在正文左边缘上，右边那组贴到右边缘。
            .padding(vertical = 6.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = resolvedTint,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = Formatters.formatStat(count.toLong()),
            fontSize = 14.sp,
            color = resolvedTint,
            maxLines = 1,
        )
    }
}

@Composable
private fun DynamicVideoCardView(
    video: DynamicVideoCard,
    onOpenVideo: (String, ExpandOrigin?) -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    externalOrigin: ExpandOrigin? = null,
    rowScrollState: RowScrollState? = null,
    rowKey: Any? = null,
    focusKey: String? = null,
) {
    val autoPlay = LocalDynamicInlineAutoPlay.current
    val trackAutoPlay = autoPlay != null && !focusKey.isNullOrBlank()
    val isFocusedVideo = trackAutoPlay && autoPlay.activeKey == focusKey
    val showInlineVideo = isFocusedVideo && autoPlay.firstFrameReady
    val inlinePlayer = if (isFocusedVideo) autoPlay.player else null
    val videoAlpha by animateFloatAsState(
        targetValue = if (showInlineVideo) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "inlineVideoAlpha",
    )
    if (trackAutoPlay) {
        DisposableEffect(autoPlay, focusKey) {
            onDispose { autoPlay.unregisterCandidate(focusKey) }
        }
    }
    val density = LocalDensity.current
    val contentWidth = cardContentWidthDp()
    val widthPx = remember(density, contentWidth) {
        quantizeCoverWidthPx(with(density) { contentWidth.roundToPx() }.coerceIn(1, 1080))
    }
    val coverUrl = remember(video.cover, widthPx) {
        Formatters.sizedImageUrl(video.cover, widthPx, widthPx * 9 / 16)
    }
    val topBar = LocalTopBarBounds.current
    val ownOrigin = if (externalOrigin == null) {
        rememberExpandOrigin(cornerRadius = 10.dp).also { origin ->
            SideEffect {
                origin.attachToRow(rowScrollState, rowKey, topBar)
            }
        }
    } else {
        null
    }
    val activeOrigin = externalOrigin ?: ownOrigin
    val onClick = remember(video.bvid, activeOrigin, onOpenVideo) {
        { onOpenVideo(video.bvid, activeOrigin) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (ownOrigin != null) Modifier.expandOrigin(ownOrigin) else Modifier)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(
                    if (trackAutoPlay) {
                        Modifier.onGloballyPositioned { coords ->
                            autoPlay.registerVideoCandidate(focusKey, video.bvid, coords.boundsInRoot())
                        }
                    } else {
                        Modifier
                    },
                )
                .clip(SquircleShape(10.dp)),
        ) {
            LoadingImage(
                url = coverUrl,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (inlinePlayer != null) {
                InlinePreviewSurface(
                    player = inlinePlayer,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha },
                )
            }
            PortraitVideoCoverBadge(
                isPortrait = VideoAspectCache.isPortrait(video.bvid, video.aspect),
                edgePadding = 6.dp,
                iconSize = 13.dp,
                cornerRadius = 5.dp,
            )
            if (showInlineVideo) {
                val muted = autoPlay.muted
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .clickable(onClick = autoPlay::toggleMute)
                        .semantics { contentDescription = if (muted) "取消静音" else "静音" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (muted) InlineVolumeMuteIcon else VolumeIcon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color.White,
                    )
                }
            }
            val durationLabel = if (showInlineVideo && autoPlay.remainingText.isNotBlank()) {
                autoPlay.remainingText
            } else {
                video.durationText
            }
            if (durationLabel.isNotBlank()) {
                Text(
                    text = durationLabel,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(SquircleShape(4.dp))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    fontSize = 11.sp,
                    color = Color.White,
                )
            }
            if (showInlineVideo) {
                val fraction = autoPlay.progress.coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color(0x40FFFFFF)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(2.dp)
                            .background(Color.White),
                    )
                }
            }
        }
        if (showTitle && video.title.isNotBlank()) {
            Text(
                text = video.title,
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ForwardBox(
    item: DynamicItemUi,
    isDark: Boolean,
    linkBlue: Color,
    isDetail: Boolean,
    dynamicCardSettings: DynamicCardDisplaySettings,
    onOpenUser: (Long) -> Unit,
    onOpenVideo: (String, ExpandOrigin?) -> Unit,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    onOpenDynamic: (DynamicItemUi, ExpandOrigin?) -> Unit,
    rowScrollState: RowScrollState? = null,
    rowKey: Any? = null,
    focusKeyPrefix: String? = null,
    modifier: Modifier = Modifier,
) {
    val visibleCommonCard = item.commonCard?.takeIf { dynamicCardSettings.shouldShow(it.kind) }
    val bgColor = if (isDark) Color(0xFF2B2D31) else Color(0xFFF2F3F5)
    val borderColor = if (isDark) Color(0xFF3A3D42) else Color(0x14000000)
    val topBar = LocalTopBarBounds.current
    val canExpandForward = item.video != null || ((item.article?.articleId ?: 0L) <= 0L && item.dynamicId.isNotBlank())
    val forwardOrigin = if (canExpandForward) {
        rememberExpandOrigin(cornerRadius = 10.dp).also { origin ->
            SideEffect {
                origin.attachToRow(rowScrollState, rowKey, topBar)
            }
        }
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (forwardOrigin != null) Modifier.expandOrigin(forwardOrigin) else Modifier)
            .clip(ForwardCardShape)
            .background(bgColor)
            .border(width = 0.5.dp, color = borderColor, shape = ForwardCardShape)
            .clickable { onOpenDynamic(item, forwardOrigin) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (item.authorName.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "@${item.authorName}",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = linkBlue,
                    modifier = Modifier.clickable {
                        if (item.authorMid > 0L) onOpenUser(item.authorMid) else onOpenDynamic(item, forwardOrigin)
                    },
                )
                val time = item.displayTime()
                if (time.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = time,
                        fontSize = 11.5.sp,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (item.title.isNotBlank() && item.title != item.content) {
            Text(
                text = item.title,
                modifier = Modifier.padding(top = 6.dp),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = COUITheme.colorScheme.onSurface,
                maxLines = if (isDetail) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.content.isNotBlank() || item.richNodes.isNotEmpty() || item.emotes.isNotEmpty()) {
            RichDynamicText(
                richNodes = item.richNodes,
                fallbackContent = item.content,
                emotes = item.emotes,
                modifier = Modifier.padding(top = 6.dp),
                style = COUITheme.textStyles.body2.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.5.sp,
                ),
                color = COUITheme.colorScheme.onSurface,
                linkColor = linkBlue,
                maxLines = if (isDetail) Int.MAX_VALUE else 6,
                onOpenUser = onOpenUser,
            )
        }
        item.vote?.let { vote ->
            DynamicVoteCard(
                vote = vote,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (visibleCommonCard != null && item.images.isEmpty()) {
            DynamicCommonCardView(
                card = visibleCommonCard,
                dynamicId = item.dynamicId,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val video = item.video
        when {
            video != null -> DynamicVideoCardView(
                video = video,
                onOpenVideo = onOpenVideo,
                modifier = Modifier.padding(top = 8.dp),
                showTitle = !isDuplicateVideoTitle(item.title, video.title) &&
                    !isDuplicateVideoTitle(item.content, video.title),
                rowScrollState = rowScrollState,
                rowKey = rowKey,
                focusKey = focusKeyPrefix?.let { "$it:${video.bvid}" },
            )

            item.images.isNotEmpty() -> Column {
                val images = item.images.take(9)
                DynamicImageGrid(
                    images = images,
                    onOpenImage = onOpenImage,
                    modifier = Modifier.padding(top = 8.dp),
                )
                visibleCommonCard?.let { commonCard ->
                    DynamicCommonCardView(
                        card = commonCard,
                        dynamicId = item.dynamicId,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** 转发或正文已写出完整标题（常见「原标题 | 作者名」仅尾部多了作者后缀）时，不再在封面下方重复打印视频标题。 */
private fun isDuplicateVideoTitle(text: String, videoTitle: String): Boolean {
    val a = text.trim()
    val b = videoTitle.trim()
    if (a.isEmpty() || b.isEmpty()) return false
    if (a.equals(b, ignoreCase = true)) return true
    if (a.length >= 6 && b.startsWith(a, ignoreCase = true)) return true
    if (b.length >= 6 && a.startsWith(b, ignoreCase = true)) return true
    val baseTitle = b.substringBeforeLast('|').trim()
    if (baseTitle != b && baseTitle.length >= 6) {
        if (a.equals(baseTitle, ignoreCase = true) ||
            baseTitle.startsWith(a, ignoreCase = true) ||
            a.startsWith(baseTitle, ignoreCase = true)
        ) {
            return true
        }
    }
    return (a.length >= 8 && b.contains(a, ignoreCase = true)) ||
        (b.length >= 8 && a.contains(b, ignoreCase = true))
}

internal fun DynamicItemUi.displayTime(): String {
    if (timeSec > 0L) return Formatters.formatTimeAgo(timeSec)
    return pubTimeText
}
