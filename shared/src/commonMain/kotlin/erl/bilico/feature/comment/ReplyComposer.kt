package erl.bilico.feature.comment

import erl.bilico.platform.PickedPhotoData
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentEmote
import erl.bilico.data.model.CommentEmotePackage
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.components.CouiMessageInputAction
import erl.bilico.ui.components.EmojiIcon
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.MessageInputBar
import erl.bilico.ui.components.MessageSendFilledIcon
import erl.bilico.ui.components.rememberSkeletonShimmerColors
import erl.bilico.ui.components.rememberSkeletonShimmerProgress
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LocalToolbarBackdropBlurFraction
import io.github.suqi8.coui.kmp.basic.LocalTransitionFastGlass
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.ProgressiveBlur
import io.github.suqi8.coui.kmp.blur.isBlurEnabled
import io.github.suqi8.coui.kmp.blur.progressiveTextureBlur
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.icon.extended.Photos
import io.github.suqi8.coui.kmp.theme.COUITheme

private const val TOP_BAR_ENGINE_SIGMA_SCALE = 0.45f

/** 评论详情底部的输入区：回复提示 + 配图预览 + 与私信同款的长胶囊输入框 + 表情面板。 */
@Composable
internal fun ReplyComposer(
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    emotes: Map<String, CommentEmote>,
    pictures: List<PickedPhotoData>,
    onRemovePicture: (Int) -> Unit,
    replyTarget: Comment?,
    onClearReplyTarget: () -> Unit,
    isSending: Boolean,
    isDark: Boolean,
    focusRequester: FocusRequester,
    interactionSource: MutableInteractionSource,
    focusTick: Int,
    emotePanelOpen: Boolean,
    onToggleEmote: () -> Unit,
    onPickImage: () -> Unit,
    emotePackages: List<CommentEmotePackage>,
    emotesFailed: Boolean,
    emoteManageUrl: String,
    onOpenEmoteManage: (String) -> Unit,
    onPickEmote: (String) -> Unit,
    onSend: () -> Unit,
    panelBackground: Color,
    bottomPadding: Dp = 10.dp,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalBackdrop.current,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(focusTick) {
        if (focusTick == 0) return@LaunchedEffect
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    val hasPictures = pictures.isNotEmpty()
    val emoteSlotSize = 19.sp
    val parsedEmotes = remember(draft.text, emotes, emoteSlotSize) {
        parseEmoteTransform(draft.text, emotes, emoteSlotSize)
    }
    val emoteTransformation = remember(emotes, emoteSlotSize) {
        VisualTransformation { annotated ->
            val result = parseEmoteTransform(annotated.text, emotes, emoteSlotSize)
            TransformedText(result.transformed, result.offsetMapping)
        }
    }
    val emotePainter = rememberVectorPainter(EmojiIcon)
    val photoPainter = rememberVectorPainter(COUIIcons.Photos)
    val sendPainter = rememberVectorPainter(MessageSendFilledIcon)
    val scheme = COUITheme.colorScheme
    val submitReply: () -> Unit = {
        if (draft.text.isNotBlank() && !isSending) {
            keyboard?.hide()
            onSend()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (hasPictures) 8.dp else 0.dp),
    ) {
        if (hasPictures) {
            PickedPicturesRow(
                pictures = pictures,
                onRemove = onRemovePicture,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
        }

        MessageInputBar(
            value = draft,
            onValueChange = { next ->
                onDraftChange(deleteWholeEmoteOnBackspace(draft, next, emotes))
            },
            onSubmit = submitReply,
            dark = isDark,
            backdrop = backdrop,
            surfaceColor = panelBackground,
            surfacePadding = PaddingValues(
                start = 12.dp,
                top = if (hasPictures) 6.dp else 24.dp,
                end = 12.dp,
                bottom = if (emotePanelOpen) 8.dp else bottomPadding,
            ),
            placeholder = "发一条友善的评论",
            header = replyTarget?.let { target ->
                {
                    ReplyTargetInlineHeader(
                        userName = target.userName,
                        onClear = onClearReplyTarget,
                    )
                }
            },
            trailingActions = listOf(
                CouiMessageInputAction(
                    icon = emotePainter,
                    contentDescription = "表情",
                    onClick = onToggleEmote,
                    tint = if (emotePanelOpen) scheme.primary else null,
                ),
                CouiMessageInputAction(
                    icon = photoPainter,
                    contentDescription = "图片",
                    onClick = onPickImage,
                ),
            ),
            primaryAction = if (draft.text.isNotEmpty()) {
                CouiMessageInputAction(
                    icon = sendPainter,
                    contentDescription = "发送",
                    onClick = submitReply,
                    enabled = draft.text.isNotBlank() && !isSending,
                )
            } else {
                null
            },
            focusRequester = focusRequester,
            interactionSource = interactionSource,
            visualTransformation = emoteTransformation,
            offsetMapping = parsedEmotes.offsetMapping,
            textOverlay = { layout ->
                EmoteInlineOverlay(parsed = parsedEmotes, layout = layout)
            },
        )

        InlineEmoteDrawer(
            visible = emotePanelOpen,
            panelBackground = panelBackground,
            packages = emotePackages,
            failed = emotesFailed,
            manageUrl = emoteManageUrl,
            onOpenManage = onOpenEmoteManage,
            onPick = onPickEmote,
            bottomPadding = bottomPadding,
        )
    }
}

@Composable
private fun ReplyTargetInlineHeader(
    userName: String,
    onClear: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 9.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "回复 ",
                style = COUITheme.textStyles.footnote2,
                color = scheme.onSurfaceSecondary,
                maxLines = 1,
            )
            Text(
                text = "@$userName",
                style = COUITheme.textStyles.footnote2,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClick = onClear,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = COUIIcons.Close,
                contentDescription = "取消回复",
                modifier = Modifier.size(14.dp),
                tint = scheme.onSurfaceSecondary,
            )
        }
    }
}

/** 评论详情顶栏：静止时不模糊，向上滑动时随滚动进度渐入均匀渐变毛玻璃与顶栏底色遮罩。 */
@Composable
internal fun ReplyDetailTopBar(
    scrollFraction: () -> Float,
    containerColor: Color,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
) {
    val isDark = containerColor.luminance() < 0.5f
    val materialBlurOn = BlurEffectsEnabled && isBlurEnabled()
    val blurEnabled = materialBlurOn && backdrop != null && !LocalTransitionFastGlass.current
    val density = LocalDensity.current
    val extraHeightPx = if (materialBlurOn) with(density) { 14.dp.roundToPx() } else 0
    val engineBlurRadiusDp = remember(density) {
        with(density) { (30f * 0.57735f / TOP_BAR_ENGINE_SIGMA_SCALE).toDp().value }
    }
    val gradientBrush = remember(containerColor, isDark) {
        Brush.verticalGradient(
            0.00f to containerColor.copy(alpha = if (isDark) 0.92f else 0.96f),
            0.52f to containerColor.copy(alpha = if (isDark) 0.80f else 0.88f),
            0.82f to containerColor.copy(alpha = if (isDark) 0.36f else 0.48f),
            1.00f to containerColor.copy(alpha = 0f),
        )
    }
    val materialModifier = if (!materialBlurOn) {
        Modifier
            .layoutId("material")
            .fillMaxSize()
            .background(containerColor.copy(alpha = 1f))
    } else {
        Modifier
            .layoutId("material")
            .fillMaxSize()
            .drawWithContent {
                if (scrollFraction() > 0.001f) drawContent()
            }
            .graphicsLayer {
                alpha = scrollFraction().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Auto
            }
            .then(
                if (blurEnabled) {
                    val targetBackdrop = backdrop
                    Modifier.progressiveTextureBlur(
                        backdrop = targetBackdrop,
                        shape = RectangleShape,
                        blurRadius = engineBlurRadiusDp,
                        gradient = ProgressiveBlur(
                            angle = 90f,
                            startFraction = 0.52f,
                            endFraction = 1f,
                            curve = 2.0f,
                        ),
                    )
                } else {
                    Modifier
                },
            )
            .background(gradientBrush)
    }

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box(modifier = materialModifier)
            CompositionLocalProvider(LocalToolbarBackdropBlurFraction provides scrollFraction) {
                Row(
                    modifier = Modifier
                        .layoutId("content")
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = topInset, end = 20.dp)
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "评论详情",
                        style = COUITheme.textStyles.main.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = COUITheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val contentPlaceable = measurables
            .first { it.layoutId == "content" }
            .measure(constraints.copy(minWidth = 0, minHeight = 0))
        val width = maxOf(contentPlaceable.width, constraints.minWidth)
        val height = maxOf(contentPlaceable.height, constraints.minHeight)
        val materialPlaceable = measurables
            .firstOrNull { it.layoutId == "material" }
            ?.measure(Constraints.fixed(width = width, height = height + extraHeightPx))
        layout(width, height) {
            materialPlaceable?.placeRelative(0, 0)
            contentPlaceable.placeRelative(0, 0)
        }
    }
}

/** 子评论列表首屏加载/错误/空态占位框。 */
@Composable
internal fun SubReplyPlaceholderBox(
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
) {
    when {
        isLoading -> {
            val shimmerProgress = rememberSkeletonShimmerProgress()
            val shimmerColors = rememberSkeletonShimmerColors()
            Column(Modifier.fillMaxWidth()) {
                repeat(3) { index ->
                    CommentSkeletonCard(
                        spec = CommentTabSkeletonSpecs[index % CommentTabSkeletonSpecs.size],
                        shimmerProgress = shimmerProgress,
                        shimmerColors = shimmerColors,
                    )
                }
            }
        }
        error != null -> ErrorState(
            message = error,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            onRetry = onRetry,
        )
        else -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            EmptyState("暂时还没有相关回复")
        }
    }
}
