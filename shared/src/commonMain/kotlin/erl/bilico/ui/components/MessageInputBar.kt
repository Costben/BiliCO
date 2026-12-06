package erl.bilico.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.platform.chipTabCausticLight
import erl.bilico.ui.BlurEffectsEnabled
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LocalTransitionFastGlass
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.BlendColorEntry
import io.github.suqi8.coui.kmp.blur.BlurBlendMode
import io.github.suqi8.coui.kmp.blur.BlurDefaults
import io.github.suqi8.coui.kmp.blur.DelegatingBackdrop
import io.github.suqi8.coui.kmp.blur.InternalCouiBlurApi
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.isBlurEnabled
import io.github.suqi8.coui.kmp.blur.textureBlur
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt

@Immutable
internal data class CouiMessageInputAction(
    val icon: Painter,
    val contentDescription: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val tint: Color? = null,
)

@Immutable
internal data class CouiMessageInputBarColors(
    val content: Color,
    val hint: Color,
    val cursor: Color,
    val pressedIcon: Color,
)

private val HeaderExpandEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

internal object CouiMessageInputBarDefaults {
    val cornerRadius = 24.dp
    val minHeight = 50.dp
    private val maxSingleLineCapsuleHeight = 54.dp

    @Composable
    fun shape(): Shape {
        val squircleEnabled = isSquircleEnabled()
        return remember(squircleEnabled) {
            ComposerCapsuleShape(
                maxCapsuleHeight = maxSingleLineCapsuleHeight,
                multiLineRadius = cornerRadius,
                squircleEnabled = squircleEnabled,
            )
        }
    }
    val surfacePadding = PaddingValues(start = 16.dp, top = 28.dp, end = 16.dp, bottom = 16.dp)
    internal val surfaceGradientTop = 6.dp
    internal val leadingActionSize = 40.dp
    internal val actionSize = 48.dp
    internal val iconSize = 24.dp
    internal val textStartWithLeadingAction = 46.dp
    internal val textStart = 16.dp
    internal val textEnd = 16.dp
    internal val textActionSpacing = 8.dp
    internal val leadingActionStart = 6.dp
    internal val leadingActionBottom = 5.dp
    internal val actionsEnd = 2.dp
    internal val actionsBottom = 1.dp
    internal val headerEditorMinHeight = 44.dp
    internal val headerTextPadding = 10.dp
    internal val actionSpacing = (-10).dp
    internal val textPadding = 14.dp
    internal val placeholderOffsetY = (-0.5).dp
    internal const val actionDurationMillis = 280
    internal const val hiddenIconScale = 0.8f
    internal const val blurRadius = 25f

    internal fun backgroundColor(dark: Boolean, blurEnabled: Boolean = true): Color = when {
        !blurEnabled && dark -> Color(0xFF1E1E1E)
        !blurEnabled -> Color(0xFFFAFAFAFA.toInt())
        dark -> Color(0xFA1E1E1E)
        else -> Color(0xFAFAFAFA)
    }

    @Composable
    internal fun surfaceColors(
        dark: Boolean,
        blurEnabled: Boolean,
        surfaceColor: Color = COUITheme.colorScheme.surface,
    ): List<Color> {
        val background = COUITheme.colorScheme.background
        return remember(dark, blurEnabled, surfaceColor, background) {
            when {
                !blurEnabled -> listOf(surfaceColor, surfaceColor)
                dark -> listOf(Color.Transparent, surfaceColor.copy(alpha = 0.8f))
                else -> listOf(surfaceColor.copy(alpha = 0f), surfaceColor)
            }
        }
    }

    @Composable
    fun colors(dark: Boolean = COUITheme.colorScheme.background.luminance() < 0.5f): CouiMessageInputBarColors {
        val scheme = COUITheme.colorScheme
        return CouiMessageInputBarColors(
            content = scheme.onSurface,
            hint = scheme.onSurface.copy(alpha = if (dark) 0.3f else 0.26f),
            cursor = scheme.primary,
            pressedIcon = scheme.onSurface.copy(alpha = 138f / 255f),
        )
    }

    @Composable
    fun textStyle(): TextStyle {
        val density = LocalDensity.current
        val base = COUITheme.textStyles.body1
        return remember(density, base) {
            val baseLineHeightPx = with(density) {
                if (base.lineHeight.isSp) base.lineHeight.toPx() else 16.sp.toPx() * 1.158f
            }
            base.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = with(density) { (baseLineHeightPx + 3.dp.toPx()).toSp() },
            )
        }
    }

    @Composable
    fun placeholderStyle(): TextStyle {
        val base = COUITheme.textStyles.body1
        return remember(base) {
            base.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    internal fun blendColors(dark: Boolean): List<BlendColorEntry> = if (dark) {
        listOf(
            BlendColorEntry(Color(0x80666666), BlurBlendMode.Overlay),
            BlendColorEntry(Color(0xB3262626), BlurBlendMode.Luminosity),
        )
    } else {
        listOf(
            BlendColorEntry(Color(0xB3666666), BlurBlendMode.ColorDodge),
            BlendColorEntry(Color(0x99F5F5F5), BlurBlendMode.Luminosity),
        )
    }
}

@Composable
internal fun MessageInputBar(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dark: Boolean = COUITheme.colorScheme.background.luminance() < 0.5f,
    backdrop: Backdrop? = LocalBackdrop.current,
    colors: CouiMessageInputBarColors = CouiMessageInputBarDefaults.colors(dark),
    shape: Shape = CouiMessageInputBarDefaults.shape(),
    surfaceColor: Color = COUITheme.colorScheme.surface,
    surfacePadding: PaddingValues = CouiMessageInputBarDefaults.surfacePadding,
    textStyle: TextStyle = TextStyle.Default,
    placeholder: String = "",
    placeholderStyle: TextStyle = TextStyle.Default,
    placeholderMaxLines: Int = 1,
    placeholderOverflow: TextOverflow = TextOverflow.Ellipsis,
    maxLines: Int = 3,
    header: (@Composable () -> Unit)? = null,
    leadingAction: CouiMessageInputAction? = null,
    trailingActions: List<CouiMessageInputAction> = emptyList(),
    primaryAction: CouiMessageInputAction? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    visualTransformation: VisualTransformation = VisualTransformation.None,
    offsetMapping: OffsetMapping = OffsetMapping.Identity,
    textOverlay: (@Composable BoxScope.(TextLayoutResult?) -> Unit)? = null,
) {
    require(placeholderMaxLines > 0) { "placeholderMaxLines must be > 0" }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val materialBlurOn = BlurEffectsEnabled && isBlurEnabled()
    val blurEnabled = materialBlurOn && backdrop != null && !LocalTransitionFastGlass.current
    val hasHeader = header != null
    var retainedHeader by remember { mutableStateOf(header) }
    val headerProgress by animateFloatAsState(
        targetValue = if (hasHeader) 1f else 0f,
        animationSpec = tween(240, easing = HeaderExpandEasing),
        label = "MessageHeaderProgress",
    )
    SideEffect {
        if (header != null) {
            retainedHeader = header
        } else if (headerProgress == 0f) {
            retainedHeader = null
        }
    }
    val headerSpecEasing = HeaderExpandEasing
    val editorMinHeight by animateDpAsState(
        targetValue = if (hasHeader) {
            CouiMessageInputBarDefaults.headerEditorMinHeight
        } else {
            CouiMessageInputBarDefaults.minHeight
        },
        animationSpec = tween(240, easing = headerSpecEasing),
        label = "MessageEditorMinHeight",
    )
    val actionsRowHeight = editorMinHeight
    val actionsBottom by animateDpAsState(
        targetValue = if (hasHeader) 0.dp else CouiMessageInputBarDefaults.actionsBottom,
        animationSpec = tween(240, easing = headerSpecEasing),
        label = "MessageActionsBottom",
    )
    val baseTextPaddingDp by animateDpAsState(
        targetValue = if (hasHeader) {
            CouiMessageInputBarDefaults.headerTextPadding
        } else {
            CouiMessageInputBarDefaults.textPadding
        },
        animationSpec = tween(240, easing = headerSpecEasing),
        label = "MessageBaseTextPadding",
    )
    val fontScale = density.fontScale
    var multiline by remember { mutableStateOf(false) }
    val textPadding = with(density) {
        val base = baseTextPaddingDp.roundToPx()
        when {
            fontScale <= 1f -> base
            multiline -> (base * fontScale).toInt()
            else -> 0
        }.toDp()
    }
    var ownsFocus by remember { mutableStateOf(false) }
    val leadingVisible = leadingAction != null
    val primaryVisible = primaryAction != null
    val leadingPresence by animateFloatAsState(
        targetValue = if (leadingVisible) 1f else 0f,
        animationSpec = tween(CouiMessageInputBarDefaults.actionDurationMillis, easing = FastOutSlowInEasing),
        label = "MessageLeadingAction",
    )
    val primaryPresence by animateFloatAsState(
        targetValue = if (primaryVisible) 1f else 0f,
        animationSpec = tween(CouiMessageInputBarDefaults.actionDurationMillis, easing = FastOutSlowInEasing),
        label = "MessagePrimaryAction",
    )
    val textStart = CouiMessageInputBarDefaults.textStart +
        (CouiMessageInputBarDefaults.textStartWithLeadingAction - CouiMessageInputBarDefaults.textStart) * leadingPresence
    val actionCount = trailingActions.size + (if (primaryVisible) 1 else 0)
    val textEnd by animateDpAsState(
        targetValue = if (actionCount == 0) {
            CouiMessageInputBarDefaults.textEnd
        } else {
            CouiMessageInputBarDefaults.actionsEnd +
                CouiMessageInputBarDefaults.actionSize * actionCount +
                CouiMessageInputBarDefaults.actionSpacing * (actionCount - 1) +
                CouiMessageInputBarDefaults.textActionSpacing
        },
        animationSpec = tween(CouiMessageInputBarDefaults.actionDurationMillis, easing = FastOutSlowInEasing),
        label = "MessageTextEnd",
    )

    LaunchedEffect(enabled) {
        if (!enabled && ownsFocus) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }

    val contentColor = if (enabled) colors.content else colors.content.copy(alpha = colors.content.alpha * 0.38f)
    val resolvedTextStyle = CouiMessageInputBarDefaults.textStyle().merge(textStyle).copy(color = contentColor)
    val resolvedPlaceholderStyle = CouiMessageInputBarDefaults.placeholderStyle().merge(placeholderStyle).copy(color = colors.hint)
    val lineHeightDp = with(density) {
        if (resolvedTextStyle.lineHeight.isSp) resolvedTextStyle.lineHeight.toDp() else 22.dp
    }
    val maxEditorHeight = (lineHeightDp * maxLines + textPadding * 2).coerceAtLeast(editorMinHeight)
    val scrollState = rememberScrollState()
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(value.selection, textLayout, viewportHeightPx) {
        val layout = textLayout ?: return@LaunchedEffect
        if (viewportHeightPx <= 0) return@LaunchedEffect
        val transLen = layout.layoutInput.text.length
        val transCursor = offsetMapping.originalToTransformed(value.selection.end).coerceIn(0, transLen)
        val cursorRect = layout.getCursorRect(transCursor)
        val padPx = with(density) { textPadding.roundToPx() }
        val visibleTop = scrollState.value
        val visibleBottom = visibleTop + viewportHeightPx
        val targetTop = (cursorRect.top + padPx - 4).toInt()
        val targetBottom = (cursorRect.bottom + padPx * 2 + 4).toInt()
        when {
            targetTop < visibleTop -> scrollState.scrollTo(targetTop.coerceAtLeast(0))
            targetBottom > visibleBottom -> scrollState.scrollTo((targetBottom - viewportHeightPx).coerceAtLeast(0))
        }
    }

    MessageInputBarSurface(
        modifier = modifier,
        backdrop = if (materialBlurOn) backdrop else null,
        colors = CouiMessageInputBarDefaults.surfaceColors(dark, materialBlurOn && blurEnabled, surfaceColor),
    ) { surfaceBackdrop ->
        val capsuleModifier = Modifier
            .padding(surfacePadding)
            .fillMaxWidth()
            .heightIn(min = CouiMessageInputBarDefaults.minHeight)
            .dropShadow(shape) {
                radius = 20.dp.toPx()
                color = Color.Black
                offset = Offset(0f, 4.9.dp.toPx())
                alpha = if (dark) 0.36f else 0.12f
            }
            .then(if (dark && materialBlurOn) Modifier.chipTabCausticLight() else Modifier)
            .then(
                if (blurEnabled && surfaceBackdrop != null) {
                    Modifier.textureBlur(
                        backdrop = surfaceBackdrop,
                        shape = shape,
                        blurRadius = CouiMessageInputBarDefaults.blurRadius,
                        colors = BlurDefaults.blurColors(blendColors = CouiMessageInputBarDefaults.blendColors(dark)),
                        highlight = null,
                    )
                } else {
                    Modifier.background(CouiMessageInputBarDefaults.backgroundColor(dark, materialBlurOn), shape)
                },
            )
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this@drawWithCache)
                val silhouette = Path().apply { addOutline(outline) }
                onDrawWithContent {
                    clipPath(silhouette) {
                        if (materialBlurOn) {
                            drawChipTabCheckedRim(silhouette = silhouette, isDark = dark)
                        }
                        this@onDrawWithContent.drawContent()
                    }
                }
            }
            .clip(shape)

        Column(modifier = capsuleModifier) {
            val currentHeader = retainedHeader
            if (currentHeader != null) {
                AnimatedHeaderLane(progress = headerProgress) {
                    currentHeader()
                }
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = textStart, end = textEnd)
                        .heightIn(min = editorMinHeight, max = maxEditorHeight)
                        .onSizeChanged { viewportHeightPx = it.height }
                        .verticalScroll(scrollState),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { ownsFocus = it.hasFocus },
                        enabled = enabled,
                        textStyle = resolvedTextStyle,
                        interactionSource = interactionSource,
                        cursorBrush = SolidColor(colors.cursor),
                        minLines = 1,
                        maxLines = Int.MAX_VALUE,
                        visualTransformation = visualTransformation,
                        onTextLayout = { result ->
                            textLayout = result
                            multiline = result.lineCount > 1
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (enabled) onSubmit() }),
                        decorationBox = { field ->
                            Box(
                                modifier = Modifier.heightIn(min = editorMinHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = textPadding),
                                ) {
                                    field()
                                    textOverlay?.invoke(this, textLayout)
                                }
                                if (value.text.isEmpty() && placeholder.isNotEmpty()) {
                                    BasicText(
                                        text = placeholder,
                                        modifier = Modifier.graphicsLayer {
                                            translationY = CouiMessageInputBarDefaults.placeholderOffsetY.toPx()
                                        },
                                        style = resolvedPlaceholderStyle,
                                        maxLines = placeholderMaxLines,
                                        overflow = placeholderOverflow,
                                    )
                                }
                            }
                        },
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .width(textStart)
                        .height(actionsRowHeight)
                        .clipToBounds(),
                ) {
                    MessageAction(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .wrapContentSize(Alignment.BottomStart, unbounded = true)
                            .padding(
                                start = CouiMessageInputBarDefaults.leadingActionStart,
                                bottom = if (hasHeader) 2.dp else CouiMessageInputBarDefaults.leadingActionBottom,
                            )
                            .size(CouiMessageInputBarDefaults.leadingActionSize),
                        action = leadingAction,
                        color = colors.content,
                        enabled = enabled,
                        visible = leadingVisible,
                        presence = leadingPresence,
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(textEnd)
                        .height(actionsRowHeight)
                        .clipToBounds(),
                ) {
                    val slotStep = CouiMessageInputBarDefaults.actionSize + CouiMessageInputBarDefaults.actionSpacing
                    trailingActions.forEachIndexed { index, action ->
                        val reverseIndex = trailingActions.lastIndex - index
                        val shift = -slotStep * (reverseIndex + primaryPresence)
                        MessageAction(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                                .padding(
                                    end = CouiMessageInputBarDefaults.actionsEnd,
                                    bottom = actionsBottom,
                                )
                                .offset(x = shift)
                                .size(CouiMessageInputBarDefaults.actionSize),
                            action = action,
                            color = action.tint ?: colors.content,
                            enabled = enabled,
                            visible = true,
                            presence = 1f,
                        )
                    }
                    MessageAction(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                            .padding(
                                end = CouiMessageInputBarDefaults.actionsEnd,
                                bottom = actionsBottom,
                            )
                            .size(CouiMessageInputBarDefaults.actionSize),
                        action = primaryAction,
                        color = primaryAction?.tint ?: colors.content,
                        enabled = enabled,
                        visible = primaryVisible,
                        presence = primaryPresence,
                        pressedColor = colors.pressedIcon,
                    )
                }
            }
        }
    }
}

/**
 * 标题行随胶囊一起从输入行上沿「长出来」：行高按进度展开，内容贴住行底，
 * 因此文字只在上沿被逐帧揭开，不会从输入行里滑过来。
 */
@Composable
private fun AnimatedHeaderLane(
    progress: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(modifier = Modifier.graphicsLayer { alpha = progress }) {
                content()
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(
            constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity),
        )
        val laneHeight = (placeable.height * progress.coerceIn(0f, 1f)).roundToInt()
        layout(constraints.maxWidth, laneHeight) {
            placeable.placeRelative(0, laneHeight - placeable.height)
        }
    }
}

@Composable
private fun MessageAction(
    modifier: Modifier,
    action: CouiMessageInputAction?,
    color: Color,
    enabled: Boolean,
    visible: Boolean,
    presence: Float,
    pressedColor: Color = color,
) {
    var retainedAction by remember { mutableStateOf(action) }
    val displayedAction = action ?: retainedAction
    SideEffect { retainedAction = if (visible || presence > 0f) displayedAction else null }
    if (displayedAction == null || (!visible && presence == 0f)) return
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val actionEnabled = enabled && displayedAction.enabled
    val interactionModifier = if (visible) {
        Modifier
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = actionEnabled,
                role = Role.Button,
                onClick = displayedAction.onClick,
            )
            .semantics { contentDescription = displayedAction.contentDescription }
    } else {
        Modifier.clearAndSetSemantics {}
    }
    val resolvedColor = displayedAction.tint ?: color
    val resolvedPressed = displayedAction.tint?.copy(alpha = 138f / 255f) ?: pressedColor
    val tint = if (!actionEnabled) {
        resolvedColor.copy(alpha = resolvedColor.alpha * 0.38f)
    } else if (pressed) {
        resolvedPressed
    } else {
        resolvedColor
    }
    Box(modifier = modifier.then(interactionModifier), contentAlignment = Alignment.Center) {
        Icon(
            painter = displayedAction.icon,
            contentDescription = null,
            modifier = Modifier
                .size(CouiMessageInputBarDefaults.iconSize)
                .graphicsLayer {
                    alpha = presence
                    scaleX = CouiMessageInputBarDefaults.hiddenIconScale +
                        (1f - CouiMessageInputBarDefaults.hiddenIconScale) * presence
                    scaleY = scaleX
                },
            tint = tint,
        )
    }
}

@Composable
private fun MessageInputBarSurface(
    modifier: Modifier,
    backdrop: Backdrop?,
    colors: List<Color>,
    content: @Composable (Backdrop?) -> Unit,
) {
    val veiledBackdrop = if (backdrop != null) {
        remember(backdrop, colors) {
            MessageInputVeiledBackdrop(upstreamBackdrop = backdrop, colors = colors)
        }
    } else {
        null
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                veiledBackdrop?.surfaceCoordinates = coords
                veiledBackdrop?.surfaceHeightPx = coords.size.height
            },
    ) {
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val top = CouiMessageInputBarDefaults.surfaceGradientTop.toPx().coerceAtMost(size.height)
                    val bottom = size.height
                    val gradient = Brush.verticalGradient(colors, startY = top, endY = bottom)
                    onDrawBehind {
                        if (bottom > top) {
                            drawRect(gradient, topLeft = Offset(0f, top), size = Size(size.width, bottom - top))
                        }
                    }
                },
        )
        content(veiledBackdrop ?: backdrop)
    }
}

@OptIn(InternalCouiBlurApi::class)
private class MessageInputVeiledBackdrop(
    override val upstreamBackdrop: Backdrop,
    private val colors: List<Color>,
) : DelegatingBackdrop {

    var surfaceCoordinates: LayoutCoordinates? = null
    var surfaceHeightPx: Int = 0

    override val isCoordinatesDependent: Boolean
        get() = upstreamBackdrop.isCoordinatesDependent

    override val offsetResidualX: Float
        get() = upstreamBackdrop.offsetResidualX

    override val offsetResidualY: Float
        get() = upstreamBackdrop.offsetResidualY

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        with(upstreamBackdrop) {
            drawBackdrop(
                density = density,
                coordinates = coordinates,
                layerBlock = layerBlock,
                downscaleFactor = downscaleFactor,
            )
        }
        val surfaceCoords = surfaceCoordinates
        val surfaceHeight = surfaceHeightPx
        if (surfaceCoords == null || !surfaceCoords.isAttached || coordinates == null || !coordinates.isAttached || surfaceHeight <= 0) {
            return
        }
        val offsetInSurfaceY = try {
            surfaceCoords.localPositionOf(coordinates, Offset.Zero).y
        } catch (_: Exception) {
            return
        }
        val inv = if (downscaleFactor > 1) 1f / downscaleFactor else 1f
        val topPx = with(density) { CouiMessageInputBarDefaults.surfaceGradientTop.toPx() }
            .coerceAtMost(surfaceHeight.toFloat())
        val startY = (topPx - offsetInSurfaceY) * inv
        val endY = (surfaceHeight.toFloat() - offsetInSurfaceY) * inv
        if (endY <= startY + 0.5f) return

        val margin = maxOf(size.width, size.height) * 2f + 256f
        val brush = Brush.verticalGradient(
            colors = colors,
            startY = startY,
            endY = endY,
            tileMode = TileMode.Clamp,
        )
        drawRect(
            brush = brush,
            topLeft = Offset(-margin, -margin),
            size = Size(size.width + margin * 2f, size.height + margin * 2f),
        )
    }
}
