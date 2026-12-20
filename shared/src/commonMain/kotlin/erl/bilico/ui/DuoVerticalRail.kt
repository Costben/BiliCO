package erl.bilico.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import erl.bilico.platform.DuoExpandedInlineHeaderSpec
import erl.bilico.platform.DuoVerticalBarEdge
import io.github.suqi8.coui.kmp.basic.HighlightedIconButtonDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.NavigationPopupMenuDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.SpotLightDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.couiTouchMotion
import io.github.suqi8.coui.kmp.basic.rememberCOUITouchMotionState
import io.github.suqi8.coui.kmp.blur.isBlurEnabled
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.theme.COUITheme

val LocalVerticalRailActive = staticCompositionLocalOf { false }

val LocalVerticalRailCameraCenterY = staticCompositionLocalOf<Dp?> { null }

val LocalVerticalRailTopOffset = staticCompositionLocalOf { 0.dp }

val LocalExpandedInlineHeader = staticCompositionLocalOf<DuoExpandedInlineHeaderSpec?> { null }

val LocalActiveDivisionGap = staticCompositionLocalOf<Pair<Float, Float>?> { null }

val LocalVerticalRailController = staticCompositionLocalOf<VerticalRailController?> { null }

val LocalVerticalRailBleedSlot = staticCompositionLocalOf<MutableState<(@Composable () -> Unit)?>?> { null }

@Immutable
data class VerticalRailButton(
    val icon: ImageVector,
    val contentDescription: String,
    val label: String = "",
    val textLabel: String = "",
    val badgeCount: Int = 0,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val tint: Color = Color.Unspecified,
    val slotKey: String = "",
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val onBoundsChanged: ((IntRect) -> Unit)? = null,
    val customContent: (@Composable () -> Unit)? = null,
)

@Immutable
data class VerticalRailContent(
    val ownerKey: String,
    val topButtons: List<VerticalRailButton> = emptyList(),
    val navTabs: List<VerticalRailButton> = emptyList(),
    val actionPill: List<VerticalRailButton> = emptyList(),
    val bottomButtons: List<VerticalRailButton> = emptyList(),
    val bottomButton: VerticalRailButton? = null,
)

@Stable
class VerticalRailController {
    private val activeOrder = mutableStateListOf<Any>()
    private val activeContents = mutableStateMapOf<Any, VerticalRailContent>()
    private var overlayOwnerToken: Any? = null
    private var popupOwnerToken: Any? = null

    val content: VerticalRailContent?
        get() = activeOrder.lastOrNull()?.let { activeContents[it] }

    var overlayOwnerKey by mutableStateOf<String?>(null)
        private set
    var overlayContent by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    var popupOwnerKey by mutableStateOf<String?>(null)
        private set
    var popupContent by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    private fun tokenMatches(currentToken: Any?, currentKey: String?, ownerKey: String, ownerToken: Any): Boolean =
        if (ownerToken === ownerKey) currentKey == ownerKey else currentToken === ownerToken

    fun publish(next: VerticalRailContent, ownerToken: Any = next.ownerKey) {
        val prev = activeContents[ownerToken]
        activeContents[ownerToken] = next
        if (activeOrder.lastOrNull() !== ownerToken) {
            activeOrder.remove(ownerToken)
            activeOrder.add(ownerToken)
        } else if (prev == next) {
            return
        }
    }

    fun clear(ownerKey: String, ownerToken: Any = ownerKey) {
        if (ownerToken === ownerKey) {
            val matched = activeOrder.filter { activeContents[it]?.ownerKey == ownerKey }
            matched.forEach {
                activeOrder.remove(it)
                activeContents.remove(it)
            }
        } else {
            activeOrder.remove(ownerToken)
            activeContents.remove(ownerToken)
        }
    }

    fun publishOverlay(ownerKey: String, ownerToken: Any = ownerKey, slot: (@Composable () -> Unit)?) {
        if (slot != null) {
            overlayOwnerToken = ownerToken
            overlayOwnerKey = ownerKey
            overlayContent = slot
        } else {
            clearOverlay(ownerKey, ownerToken)
        }
    }

    fun clearOverlay(ownerKey: String, ownerToken: Any = ownerKey) {
        if (tokenMatches(overlayOwnerToken, overlayOwnerKey, ownerKey, ownerToken)) {
            overlayOwnerToken = null
            overlayOwnerKey = null
            overlayContent = null
        }
    }

    fun publishPopup(ownerKey: String, ownerToken: Any = ownerKey, slot: (@Composable () -> Unit)?) {
        if (slot != null) {
            popupOwnerToken = ownerToken
            popupOwnerKey = ownerKey
            popupContent = slot
        } else {
            clearPopup(ownerKey, ownerToken)
        }
    }

    fun clearPopup(ownerKey: String, ownerToken: Any = ownerKey) {
        if (tokenMatches(popupOwnerToken, popupOwnerKey, ownerKey, ownerToken)) {
            popupOwnerToken = null
            popupOwnerKey = null
            popupContent = null
        }
    }
}

private val RailControlWidth = 46.dp

@Composable
fun BiliVerticalSystemRail(
    edge: DuoVerticalBarEdge,
    railWidth: Dp,
    topOffset: Dp,
    bottomPadding: Dp,
    content: VerticalRailContent?,
    modifier: Modifier = Modifier,
    centerOffsetX: Dp = 0.dp,
) {
    if (edge == DuoVerticalBarEdge.None || content == null) return
    val scheme = COUITheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val glassOn = BlurEffectsEnabled && isBlurEnabled()
    val glassBg = when {
        !glassOn -> if (dark) scheme.surfaceContainerHigh else scheme.surface
        dark -> Color(0xCC2C2C30)
        else -> Color(0xD6FFFFFF)
    }
    val glassBorder = when {
        !glassOn -> scheme.dividerLine
        dark -> Color(0x28FFFFFF)
        else -> Color(0xD8FFFFFF)
    }
    val activePillBg = when {
        !glassOn -> scheme.surfaceContainerHigh
        dark -> Color(0x33FFFFFF)
        else -> Color.White
    }

    Column(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .absoluteOffset(x = centerOffsetX)
            .padding(
                top = topOffset,
                bottom = maxOf(bottomPadding, 16.dp),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val topKey = content.topButtons.joinToString("|") { it.slotKey.ifEmpty { it.contentDescription } }
        AnimatedContent(
            targetState = content.topButtons,
            contentKey = { list -> list.joinToString("|") { it.slotKey.ifEmpty { it.contentDescription } } },
            transitionSpec = {
                (fadeIn(tween(190)) + scaleIn(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium), initialScale = 0.55f))
                    .togetherWith(
                        fadeOut(tween(140)) + scaleOut(tween(150), targetScale = 0.55f),
                    )
            },
            label = "duoRailTopButtons_$topKey",
        ) { buttons ->
            if (buttons.isNotEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    buttons.forEach { btn ->
                        RailCircleButton(
                            button = btn,
                            glassBg = if (btn.active) scheme.onSurface else glassBg,
                            glassBorder = if (btn.active) scheme.onSurface else glassBorder,
                            defaultTint = if (btn.active) scheme.surface else scheme.onSurface,
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(RailControlWidth))
            }
        }

        val endBtn = content.bottomButtons.firstOrNull { it.slotKey == "end" }
            ?: content.bottomButtons.getOrNull(0).takeIf { content.bottomButtons.none { b -> b.slotKey.isNotEmpty() } }
        val fusionBtn = content.bottomButtons.firstOrNull { it.slotKey == "fusion" }
            ?: content.bottomButtons.getOrNull(1).takeIf { content.bottomButtons.none { b -> b.slotKey.isNotEmpty() } }
        var lastEndBtn by remember { mutableStateOf(endBtn) }
        var lastFusionBtn by remember { mutableStateOf(fusionBtn) }
        if (endBtn != null) lastEndBtn = endBtn
        if (fusionBtn != null) lastFusionBtn = fusionBtn

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(
                visible = endBtn != null,
                enter = fadeIn(tween(190)) +
                    scaleIn(spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium), initialScale = 0.35f) +
                    expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(150)) +
                    scaleOut(tween(180), targetScale = 0.35f) +
                    shrinkVertically(spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium), shrinkTowards = Alignment.Bottom),
            ) {
                val target = endBtn ?: lastEndBtn
                if (target != null) {
                    Column {
                        RailCircleButton(
                            button = target,
                            glassBg = glassBg,
                            glassBorder = glassBorder,
                            defaultTint = scheme.onSurface,
                            size = RailControlWidth,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
            AnimatedVisibility(
                visible = fusionBtn != null,
                enter = fadeIn(tween(190)) +
                    scaleIn(spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium), initialScale = 0.35f) +
                    expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(150)) +
                    scaleOut(tween(180), targetScale = 0.35f) +
                    shrinkVertically(spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium), shrinkTowards = Alignment.Bottom),
            ) {
                val target = fusionBtn ?: lastFusionBtn
                if (target != null) {
                    Column {
                        RailCircleButton(
                            button = target,
                            glassBg = glassBg,
                            glassBorder = glassBorder,
                            defaultTint = scheme.onSurface,
                            size = RailControlWidth,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
            if (content.navTabs.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(RailControlWidth)
                        .shadow(
                            elevation = if (glassOn) 10.dp else 4.dp,
                            shape = RoundedCornerShape(RailControlWidth / 2),
                            ambientColor = Color.Black.copy(alpha = 0.08f),
                            spotColor = Color.Black.copy(alpha = 0.12f),
                        )
                        .clip(RoundedCornerShape(RailControlWidth / 2))
                        .background(glassBg)
                        .border(0.8.dp, glassBorder, RoundedCornerShape(RailControlWidth / 2))
                        .padding(vertical = 3.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    content.navTabs.forEach { tab ->
                        RailTabItem(
                            button = tab,
                            activeBg = activePillBg,
                            activeTint = scheme.onSurface,
                            inactiveTint = scheme.onSurfaceSecondary,
                            badgeColor = scheme.error,
                        )
                    }
                }
            }
            if (content.actionPill.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(RailControlWidth)
                        .shadow(
                            elevation = if (glassOn) 10.dp else 4.dp,
                            shape = RoundedCornerShape(RailControlWidth / 2),
                            ambientColor = Color.Black.copy(alpha = 0.08f),
                            spotColor = Color.Black.copy(alpha = 0.12f),
                        )
                        .clip(RoundedCornerShape(RailControlWidth / 2))
                        .background(glassBg)
                        .border(0.8.dp, glassBorder, RoundedCornerShape(RailControlWidth / 2))
                        .padding(vertical = 6.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    content.actionPill.forEach { act ->
                        RailActionItem(
                            button = act,
                            defaultTint = scheme.onSurface,
                            activeTint = scheme.primary,
                        )
                    }
                }
            }
            content.bottomButton?.let { btn ->
                Spacer(Modifier.height(10.dp))
                RailCircleButton(
                    button = btn,
                    glassBg = glassBg,
                    glassBorder = glassBorder,
                    defaultTint = scheme.onSurface,
                    size = RailControlWidth,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailCircleButton(
    button: VerticalRailButton,
    glassBg: Color,
    glassBorder: Color,
    defaultTint: Color,
    size: Dp = RailControlWidth,
) {
    val scheme = COUITheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val blurEnabled = BlurEffectsEnabled && isBlurEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val touchMotion = rememberCOUITouchMotionState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (button.enabled && isPressed) 1f else 0f,
        animationSpec = HighlightedIconButtonDefaults.PressSpring,
        label = "railCircleButtonPress",
    )
    val scale = 1f - (1f - HighlightedIconButtonDefaults.PressedScale) * pressProgress
    val tint = if (button.tint != Color.Unspecified) button.tint else defaultTint
    val resolvedBg = if (button.active) {
        glassBg
    } else {
        lerp(glassBg, Color.White, (if (dark) 0.14f else 0.28f) * pressProgress)
    }
    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { coords ->
                button.onBoundsChanged?.invoke(coords.boundsInRoot().roundToIntRect())
            }
            .couiTouchMotion(
                enabled = button.enabled,
                motionState = touchMotion,
                pressScaleEnabled = false,
                shape = CircleShape,
                lightParams = SpotLightDefaults.circleParams1(dark),
                lightEnabled = blurEnabled,
                extraTransform = {
                    scaleX += scale - 1f
                    scaleY += scale - 1f
                },
            )
            .shadow(
                elevation = ((if (blurEnabled) 8f else 3f) * (1f - 0.5f * pressProgress)).dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.10f),
            )
            .clip(CircleShape)
            .background(resolvedBg)
            .border(0.8.dp, glassBorder, CircleShape)
            .semantics { contentDescription = button.contentDescription }
            .combinedClickable(
                enabled = button.enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = button.onClick,
                onLongClick = button.onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val custom = button.customContent
        if (custom != null) {
            custom()
        } else if (button.textLabel.isNotEmpty()) {
            Text(
                text = button.textLabel,
                color = if (button.enabled) tint else tint.copy(alpha = 0.38f),
                fontSize = if (button.textLabel.length <= 2) 12.sp else 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        } else {
            Box {
                Icon(
                    imageVector = button.icon,
                    contentDescription = null,
                    tint = if (button.enabled) tint else tint.copy(alpha = 0.38f),
                    modifier = Modifier.size(21.dp),
                )
                if (button.badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(scheme.error),
                    )
                }
            }
        }
    }
}

@Composable
fun PublishVerticalRailTopButtons(
    ownerKey: String,
    topButtons: List<VerticalRailButton>,
    bottomButtons: List<VerticalRailButton> = emptyList(),
    actionPill: List<VerticalRailButton> = emptyList(),
) {
    val verticalRailActive = LocalVerticalRailActive.current
    val controller = LocalVerticalRailController.current
    val isTop = LocalRouteIsTop.current
    if (!verticalRailActive || controller == null || !isTop) return
    val latestTop by rememberUpdatedState(topButtons)
    val latestBottom by rememberUpdatedState(bottomButtons)
    val latestActionPill by rememberUpdatedState(actionPill)
    val ownerToken = remember(ownerKey) { Any() }
    val content = VerticalRailContent(
        ownerKey = ownerKey,
        topButtons = latestTop.mapIndexed { idx, btn ->
            btn.copy(
                onClick = { latestTop.getOrNull(idx)?.onClick?.invoke() },
                onLongClick = btn.onLongClick?.let { { latestTop.getOrNull(idx)?.onLongClick?.invoke() } },
            )
        },
        actionPill = latestActionPill.mapIndexed { idx, btn ->
            btn.copy(
                onClick = { latestActionPill.getOrNull(idx)?.onClick?.invoke() },
                onLongClick = btn.onLongClick?.let { { latestActionPill.getOrNull(idx)?.onLongClick?.invoke() } },
            )
        },
        bottomButtons = latestBottom.mapIndexed { idx, btn ->
            btn.copy(
                onClick = { latestBottom.getOrNull(idx)?.onClick?.invoke() },
                onLongClick = btn.onLongClick?.let { { latestBottom.getOrNull(idx)?.onLongClick?.invoke() } },
            )
        },
    )
    SideEffect { controller.publish(content, ownerToken) }
    DisposableEffect(controller, ownerKey, ownerToken) {
        onDispose { controller.clear(ownerKey, ownerToken) }
    }
}

@Composable
fun PublishRailAnchoredPopup(
    ownerKey: String,
    buttonBounds: IntRect,
    active: Boolean,
    content: @Composable () -> Unit,
) {
    val controller = LocalVerticalRailController.current ?: return
    val latestBounds by rememberUpdatedState(buttonBounds)
    val latestContent by rememberUpdatedState(content)
    val ownerToken = remember(ownerKey) { Any() }
    SideEffect {
        if (active && latestBounds.width > 0 && latestBounds.height > 0) {
            controller.publishPopup(ownerKey, ownerToken) {
                val density = LocalDensity.current
                val b = latestBounds
                Box(
                    modifier = Modifier
                        .offset { IntOffset(b.left, b.top) }
                        .size(
                            width = with(density) { b.width.toDp() },
                            height = with(density) { b.height.toDp() },
                        ),
                ) {
                    latestContent()
                }
            }
        } else {
            controller.clearPopup(ownerKey, ownerToken)
        }
    }
    DisposableEffect(controller, ownerKey, ownerToken) {
        onDispose { controller.clearPopup(ownerKey, ownerToken) }
    }
}

internal fun backRailButton(slotKey: String = "back", onClick: () -> Unit): VerticalRailButton =
    VerticalRailButton(
        icon = COUIIcons.Back,
        contentDescription = "返回",
        slotKey = slotKey,
        onClick = onClick,
    )

@Composable
private fun RailTabItem(
    button: VerticalRailButton,
    activeBg: Color,
    activeTint: Color,
    inactiveTint: Color,
    badgeColor: Color,
) {
    val tint = if (button.active) activeTint else inactiveTint
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (button.active) activeBg else Color.Transparent)
            .semantics { contentDescription = button.contentDescription }
            .clickable(
                enabled = button.enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = button.onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box {
                Icon(
                    imageVector = button.icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp),
                )
                if (button.badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeColor),
                    )
                }
            }
            if (button.label.isNotEmpty()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = button.label,
                    fontSize = 9.sp,
                    fontWeight = if (button.active) FontWeight.SemiBold else FontWeight.Medium,
                    color = tint,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RailActionItem(
    button: VerticalRailButton,
    defaultTint: Color,
    activeTint: Color,
) {
    val baseTint = when {
        button.tint != Color.Unspecified -> button.tint
        button.active -> activeTint
        else -> defaultTint
    }
    val tint = if (button.enabled) baseTint else baseTint.copy(alpha = 0.38f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .onGloballyPositioned { coords ->
                button.onBoundsChanged?.invoke(coords.boundsInRoot().roundToIntRect())
            }
            .clip(RoundedCornerShape(20.dp))
            .semantics { contentDescription = button.contentDescription }
            .clickable(
                enabled = button.enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = button.onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = button.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
        if (button.label.isNotEmpty()) {
            Text(
                text = button.label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

internal fun verticalRailPopupPositionProvider(buttonBounds: () -> IntRect): PopupPositionProvider =
    object : PopupPositionProvider {
        private val margins = PaddingValues(
            horizontal = NavigationPopupMenuDefaults.HorizontalMargin,
            vertical = NavigationPopupMenuDefaults.VerticalMargin,
        )

        override fun calculatePosition(
            anchorBounds: IntRect,
            windowBounds: IntRect,
            layoutDirection: LayoutDirection,
            popupContentSize: IntSize,
            popupMargin: IntRect,
            alignment: PopupPositionProvider.Align,
        ): IntOffset {
            val target = buttonBounds().takeIf { it.width > 0 && it.height > 0 } ?: anchorBounds
            val minX = windowBounds.left + popupMargin.left
            val maxX = (windowBounds.right - popupContentSize.width - popupMargin.right)
                .coerceAtLeast(minX)
            val minY = windowBounds.top + popupMargin.top
            val maxY = (windowBounds.bottom - popupContentSize.height - popupMargin.bottom)
                .coerceAtLeast(minY)
            val isTrailing = target.center.x >= windowBounds.center.x
            val gapPx = 28
            val desiredX = if (isTrailing) {
                target.left - popupContentSize.width - gapPx
            } else {
                target.right + gapPx
            }
            val desiredY = if (target.center.y < windowBounds.center.y) {
                target.top
            } else {
                target.bottom - popupContentSize.height
            }
            return IntOffset(
                x = desiredX.coerceIn(minX, maxX),
                y = desiredY.coerceIn(minY, maxY),
            )
        }

        override fun getMargins(): PaddingValues = margins
    }

@Composable
internal fun VerticalRailInlineSearchSlot(
    expanded: Boolean,
    titleContent: @Composable () -> Unit,
    searchContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val progress = remember { Animatable(if (expanded) 1f else 0f) }
    var keepMounted by remember { mutableStateOf(expanded) }
    if (expanded) keepMounted = true
    LaunchedEffect(expanded) {
        if (!expanded) keyboard?.hide()
        progress.animateTo(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = spring(
                dampingRatio = if (expanded) 0.86f else 0.92f,
                stiffness = if (expanded) 380f else 420f,
                visibilityThreshold = 0.002f,
            ),
        )
        if (!expanded) keepMounted = false
    }
    val slideOffsetPx = with(density) { 28.dp.toPx() }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = (1f - p * 1.45f).coerceIn(0f, 1f)
                    translationX = -p * slideOffsetPx * 0.4f
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            titleContent()
        }
        if (keepMounted) {
            val shadowBleed = 16.dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val bleedPx = shadowBleed.roundToPx()
                        val maxH = if (constraints.hasBoundedHeight) {
                            constraints.maxHeight + bleedPx * 2
                        } else {
                            Constraints.Infinity
                        }
                        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = maxH))
                        layout(constraints.maxWidth, (placeable.height - bleedPx * 2).coerceAtLeast(0)) {
                            placeable.place(0, -bleedPx)
                        }
                    }
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        compositingStrategy = if (p < 0.999f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                        alpha = p
                        val s = 0.92f + 0.08f * p
                        scaleX = s
                        scaleY = s
                        translationX = (1f - p) * slideOffsetPx
                    }
                    .padding(vertical = shadowBleed),
                contentAlignment = Alignment.Center,
            ) {
                searchContent()
            }
        }
    }
}
