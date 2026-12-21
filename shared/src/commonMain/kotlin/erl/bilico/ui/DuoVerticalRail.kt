package erl.bilico.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import io.github.suqi8.coui.kmp.basic.BottomFloatingAccessoryNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.BottomFloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.COUITouchMotionState
import io.github.suqi8.coui.kmp.basic.CapsuleOutlineShape
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.MetaBallParticle
import io.github.suqi8.coui.kmp.basic.MetaBallSurface
import io.github.suqi8.coui.kmp.basic.NavigationPopupMenuDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.basic.SpotLightDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.couiTouchMotion
import io.github.suqi8.coui.kmp.basic.rememberCOUITouchMotionState
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.isBlurEnabled
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.abs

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
    val selectedIcon: ImageVector? = null,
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

private val RailControlWidth = 41.dp
internal val RailFusionCoverSize = 31.dp
private val RailCornerRadius = RailControlWidth / 2f
private val RailSideSpacing = 10.dp
private val RailCapsuleInnerPadding = 7.dp
private val RailCapsuleItemSpacing = 4.dp
private val RailCapsuleItemHeight = 42.dp
private val RailTabIconSize = 20.dp
private val RailTabLabelSizeDp = 9f
private val RailActionIconSize = 18.dp
private val RailActionLabelSizeDp = 8.5f
private val VerticalSlideDeadZonePx = 5f
private const val RAIL_ICON_ENTER_FADE_MS = 200
private const val RAIL_ICON_EXIT_FADE_MS = 100

@Composable
fun BiliVerticalSystemRail(
    edge: DuoVerticalBarEdge,
    railWidth: Dp,
    topOffset: Dp,
    bottomPadding: Dp,
    content: VerticalRailContent?,
    modifier: Modifier = Modifier,
    centerOffsetX: Dp = 0.dp,
    fusionOrbOverride: VerticalRailButton? = null,
    onFusionSlotBounds: ((Rect) -> Unit)? = null,
) {
    if (edge == DuoVerticalBarEdge.None || (content == null && fusionOrbOverride == null)) return
    val scheme = COUITheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f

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
        val topButtons = content?.topButtons.orEmpty()
        val topKey = topButtons.joinToString("|") { it.slotKey.ifEmpty { it.contentDescription } }
        androidx.compose.animation.AnimatedContent(
            targetState = topButtons,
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
                            containerColor = if (btn.active) scheme.onSurface else scheme.bar,
                            defaultTint = if (btn.active) scheme.surface else scheme.onSurface,
                            solidActive = btn.active,
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(RailControlWidth))
            }
        }

        val bottomButtons = content?.bottomButtons.orEmpty()
        val endBtn = bottomButtons.firstOrNull { it.slotKey == "end" }
            ?: bottomButtons.getOrNull(0).takeIf { bottomButtons.none { b -> b.slotKey.isNotEmpty() } }
        val fusionBtn = fusionOrbOverride
            ?: bottomButtons.firstOrNull { it.slotKey == "fusion" }
            ?: bottomButtons.getOrNull(1).takeIf { bottomButtons.none { b -> b.slotKey.isNotEmpty() } }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            VerticalFloatingAccessoryCluster(
                endButton = endBtn,
                fusionButton = fusionBtn,
                navTabs = content?.navTabs.orEmpty(),
                actionPill = content?.actionPill.orEmpty(),
                isDark = dark,
                onFusionSlotBounds = onFusionSlotBounds,
            )
            content?.bottomButton?.let { btn ->
                Spacer(Modifier.height(RailSideSpacing))
                RailCircleButton(
                    button = btn,
                    containerColor = if (btn.active) scheme.onSurface else scheme.bar,
                    defaultTint = if (btn.active) scheme.surface else scheme.onSurface,
                    solidActive = btn.active,
                    size = RailControlWidth,
                )
            }
        }
    }
}

private data class VerticalAccessoryExpansion(
    val alpha: Float,
    val scale: Float,
    val progress: Float,
)

@Composable
private fun rememberVerticalAccessoryExpansion(visible: Boolean): VerticalAccessoryExpansion {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = BottomFloatingAccessoryNavigationBarDefaults.AlphaSpring,
        label = "verticalAccessoryAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else BottomFloatingAccessoryNavigationBarDefaults.MinScale,
        animationSpec = BottomFloatingAccessoryNavigationBarDefaults.ScaleSpring,
        label = "verticalAccessoryScale",
    )
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = BottomFloatingAccessoryNavigationBarDefaults.TranslationXSpring,
        label = "verticalAccessoryProgress",
    )
    return VerticalAccessoryExpansion(alpha = alpha, scale = scale, progress = progress)
}

private fun verticalOverlapAlpha(accessory: Rect, anchor: Rect): Float {
    val area = accessory.width * accessory.height
    if (area <= 0f || anchor.isEmpty) return 1f
    val overlapWidth = (minOf(accessory.right, anchor.right) - maxOf(accessory.left, anchor.left)).coerceAtLeast(0f)
    val overlapHeight = (minOf(accessory.bottom, anchor.bottom) - maxOf(accessory.top, anchor.top)).coerceAtLeast(0f)
    val ratio = (overlapWidth * overlapHeight / area).coerceIn(0f, 1f)
    return if (ratio <= 0.5f) 1f else 2f * (1f - ratio)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalFloatingAccessoryCluster(
    endButton: VerticalRailButton?,
    fusionButton: VerticalRailButton?,
    navTabs: List<VerticalRailButton>,
    actionPill: List<VerticalRailButton>,
    isDark: Boolean,
    onFusionSlotBounds: ((Rect) -> Unit)? = null,
) {
    val hasNav = navTabs.isNotEmpty()
    val hasAction = !hasNav && actionPill.isNotEmpty()
    val hasCapsule = hasNav || hasAction
    if (!hasCapsule && endButton == null && fusionButton == null && onFusionSlotBounds == null) return

    val scheme = COUITheme.colorScheme
    val density = LocalDensity.current
    val backdrop = if (BlurEffectsEnabled) LocalBackdrop.current else null
    val glassOn = backdrop != null && isBlurEnabled()
    val railWidth = RailControlWidth
    val accessorySize = RailControlWidth
    val sideSpacing = RailSideSpacing
    val cornerRadius = RailCornerRadius
    val squircleEnabled = isSquircleEnabled()
    val capsuleShape = remember(cornerRadius, squircleEnabled) {
        CapsuleOutlineShape(cornerRadius = cornerRadius, squircleEnabled = squircleEnabled)
    }

    var lastEndBtn by remember { mutableStateOf(endButton) }
    var lastFusionBtn by remember { mutableStateOf(fusionButton) }
    if (endButton != null) lastEndBtn = endButton
    if (fusionButton != null) lastFusionBtn = fusionButton

    val endExp = rememberVerticalAccessoryExpansion(endButton != null)
    val fusionExp = rememberVerticalAccessoryExpansion(fusionButton != null)
    val endTouchState = rememberCOUITouchMotionState()
    val fusionTouchState = rememberCOUITouchMotionState()
    val capsuleTouchState = rememberCOUITouchMotionState()

    var capsuleHeightPx by remember { mutableIntStateOf(0) }
    var clusterRect by remember { mutableStateOf(Rect.Zero) }
    val capsuleHeight = if (hasCapsule) with(density) { capsuleHeightPx.toDp() } else 0.dp
    val endFactor = endExp.progress.coerceAtLeast(0f)
    val fusionFactor = fusionExp.progress.coerceAtLeast(0f)
    val endLayoutHeight = accessorySize * endFactor
    val endGap = if (hasCapsule) sideSpacing * endFactor else 0.dp
    val fusionLayoutHeight = accessorySize * fusionFactor
    val fusionGap = if (hasCapsule || endFactor > 0.01f) sideSpacing * fusionFactor else 0.dp
    val totalHeight = fusionLayoutHeight + fusionGap + endLayoutHeight + endGap + capsuleHeight

    val railWidthPx = with(density) { railWidth.toPx() }
    val accessorySizePx = with(density) { accessorySize.toPx() }
    val sideSpacingPx = with(density) { sideSpacing.toPx() }
    SideEffect {
        if (onFusionSlotBounds != null && fusionButton == null && !clusterRect.isEmpty) {
            val endReservePx = if (endButton != null) accessorySizePx + sideSpacingPx else 0f
            val capReservePx = if (hasCapsule) capsuleHeightPx.toFloat() + sideSpacingPx else 0f
            val left = clusterRect.left + (clusterRect.width - accessorySizePx) / 2f
            val bottom = clusterRect.bottom - capReservePx - endReservePx
            onFusionSlotBounds(Rect(Offset(left, bottom - accessorySizePx), Size(accessorySizePx, accessorySizePx)))
        }
    }
    val capsuleCenterYPx = with(density) { (totalHeight - capsuleHeight / 2).toPx() }
    val endCenterY = totalHeight - capsuleHeight - endGap - endLayoutHeight / 2
    val endCenterYPx = with(density) { endCenterY.toPx() }
    val fusionCenterY = totalHeight - capsuleHeight - endGap - endLayoutHeight - fusionGap - fusionLayoutHeight / 2
    val fusionCenterYPx = with(density) { fusionCenterY.toPx() }

    val capsuleBounds = Rect(
        left = railWidthPx / 2f + capsuleTouchState.translation.x - railWidthPx * capsuleTouchState.scaleX / 2f,
        top = capsuleCenterYPx + capsuleTouchState.translation.y - capsuleHeightPx * capsuleTouchState.scaleY / 2f,
        right = railWidthPx / 2f + capsuleTouchState.translation.x + railWidthPx * capsuleTouchState.scaleX / 2f,
        bottom = capsuleCenterYPx + capsuleTouchState.translation.y + capsuleHeightPx * capsuleTouchState.scaleY / 2f,
    )
    fun rectForAccessory(centerYPx: Float, exp: VerticalAccessoryExpansion, motion: COUITouchMotionState): Rect {
        val cx = railWidthPx / 2f + motion.translation.x
        val cy = centerYPx + motion.translation.y
        val hw = accessorySizePx * exp.scale * motion.scaleX / 2f
        val hh = accessorySizePx * exp.scale * motion.scaleY / 2f
        return Rect(cx - hw, cy - hh, cx + hw, cy + hh)
    }
    val endRect = rectForAccessory(endCenterYPx, endExp, endTouchState)
    val endAlpha = if (hasCapsule && capsuleHeightPx > 0) {
        endExp.alpha * verticalOverlapAlpha(endRect, capsuleBounds)
    } else {
        endExp.alpha
    }
    val fusionAnchorRect = when {
        endExp.alpha > 0.01f -> endRect
        hasCapsule && capsuleHeightPx > 0 -> capsuleBounds
        else -> Rect.Zero
    }
    val fusionAlpha = if (!fusionAnchorRect.isEmpty) {
        fusionExp.alpha * verticalOverlapAlpha(rectForAccessory(fusionCenterYPx, fusionExp, fusionTouchState), fusionAnchorRect)
    } else {
        fusionExp.alpha
    }

    val barShadow = BottomFloatingAccessoryNavigationBarDefaults.BarShadow
    val rimColor = if (glassOn) {
        Color.White.copy(
            alpha = if (isDark) {
                BottomFloatingNavigationBarDefaults.RIM_ALPHA_DARK
            } else {
                BottomFloatingNavigationBarDefaults.RIM_ALPHA_LIGHT
            },
        )
    } else {
        null
    }
    val bottomGlowColor = if (glassOn) BottomFloatingNavigationBarDefaults.CausticColor else null

    Box(
        modifier = Modifier
            .width(railWidth)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                clusterRect = Rect(pos, Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
            },
    ) {
        Box(modifier = Modifier.matchParentSize()) {
            if (hasCapsule && capsuleHeightPx > 0) {
                Box(
                    modifier = Modifier
                        .offset(y = totalHeight - capsuleHeight)
                        .size(railWidth, capsuleHeight)
                        .graphicsLayer {
                            translationX = capsuleTouchState.translation.x
                            translationY = capsuleTouchState.translation.y
                            scaleX = capsuleTouchState.scaleX
                            scaleY = capsuleTouchState.scaleY
                        }
                        .dropShadow(shape = capsuleShape, shadow = barShadow),
                )
            }
            if (endExp.alpha > 0.01f) {
                val diameter = accessorySize * endExp.scale
                Box(
                    modifier = Modifier
                        .offset(
                            x = (railWidth - diameter) / 2,
                            y = endCenterY - diameter / 2,
                        )
                        .size(diameter)
                        .graphicsLayer {
                            translationX = endTouchState.translation.x
                            translationY = endTouchState.translation.y
                            scaleX = endTouchState.scaleX
                            scaleY = endTouchState.scaleY
                        }
                        .dropShadow(shape = CircleShape, shadow = barShadow),
                )
            }
            if (fusionExp.alpha > 0.01f) {
                val diameter = accessorySize * fusionExp.scale
                Box(
                    modifier = Modifier
                        .offset(
                            x = (railWidth - diameter) / 2,
                            y = fusionCenterY - diameter / 2,
                        )
                        .size(diameter)
                        .graphicsLayer {
                            translationX = fusionTouchState.translation.x
                            translationY = fusionTouchState.translation.y
                            scaleX = fusionTouchState.scaleX
                            scaleY = fusionTouchState.scaleY
                        }
                        .dropShadow(shape = CircleShape, shadow = barShadow),
                )
            }
        }

        MetaBallSurface(
            particles = buildList {
                if (hasCapsule && capsuleHeightPx > 0) {
                    add(
                        MetaBallParticle(
                            centerX = railWidth / 2 + with(density) { capsuleTouchState.translation.x.toDp() },
                            centerY = (totalHeight - capsuleHeight / 2) + with(density) { capsuleTouchState.translation.y.toDp() },
                            width = railWidth,
                            height = capsuleHeight,
                            scaleX = capsuleTouchState.scaleX,
                            scaleY = capsuleTouchState.scaleY,
                            cornerRadius = cornerRadius,
                        ),
                    )
                }
                if (endExp.alpha > 0.01f) {
                    val diameter = accessorySize * endExp.scale
                    add(
                        MetaBallParticle(
                            centerX = railWidth / 2 + with(density) { endTouchState.translation.x.toDp() },
                            centerY = endCenterY + with(density) { endTouchState.translation.y.toDp() },
                            width = diameter,
                            height = diameter,
                            scaleX = endTouchState.scaleX,
                            scaleY = endTouchState.scaleY,
                            cornerRadius = diameter / 2,
                        ),
                    )
                }
                if (fusionExp.alpha > 0.01f) {
                    val diameter = accessorySize * fusionExp.scale
                    add(
                        MetaBallParticle(
                            centerX = railWidth / 2 + with(density) { fusionTouchState.translation.x.toDp() },
                            centerY = fusionCenterY + with(density) { fusionTouchState.translation.y.toDp() },
                            width = diameter,
                            height = diameter,
                            scaleX = fusionTouchState.scaleX,
                            scaleY = fusionTouchState.scaleY,
                            cornerRadius = diameter / 2,
                        ),
                    )
                }
            },
            modifier = Modifier.matchParentSize(),
            color = scheme.bar,
            backdrop = backdrop,
            blurColors = BottomFloatingNavigationBarDefaults.blurColors(isDark),
            blurRadius = BottomFloatingNavigationBarDefaults.blurRadius(),
            containerAlpha = BottomFloatingAccessoryNavigationBarDefaults.containerAlpha(isDark),
            rimColor = rimColor,
            rimBottomScale = BottomFloatingNavigationBarDefaults.rimBottomScale(isDark),
            bottomGlowColor = bottomGlowColor,
            continuousCurve = true,
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .width(railWidth)
                    .height(fusionLayoutHeight),
                contentAlignment = Alignment.Center,
            ) {
                val target = fusionButton ?: lastFusionBtn
                if (target != null && fusionExp.alpha > 0.01f) {
                    VerticalAccessoryBallSlot(
                        button = target,
                        contentAlpha = fusionAlpha,
                        scale = fusionExp.scale,
                        enabled = fusionButton != null && target.enabled,
                        isDark = isDark,
                        glassOn = glassOn,
                        size = accessorySize,
                        motionState = fusionTouchState,
                    )
                }
            }
            if (fusionGap > 0.dp) Spacer(Modifier.height(fusionGap))
            Box(
                modifier = Modifier
                    .width(railWidth)
                    .height(endLayoutHeight),
                contentAlignment = Alignment.Center,
            ) {
                val target = endButton ?: lastEndBtn
                if (target != null && endExp.alpha > 0.01f) {
                    VerticalAccessoryBallSlot(
                        button = target,
                        contentAlpha = endAlpha,
                        scale = endExp.scale,
                        enabled = endButton != null && target.enabled,
                        isDark = isDark,
                        glassOn = glassOn,
                        size = accessorySize,
                        motionState = endTouchState,
                    )
                }
            }
            if (endGap > 0.dp) Spacer(Modifier.height(endGap))
            if (hasNav) {
                VerticalFloatingCapsuleColumn(
                    tabs = navTabs,
                    shape = capsuleShape,
                    isDark = isDark,
                    glassOn = glassOn,
                    motionState = capsuleTouchState,
                    onHeightChanged = { capsuleHeightPx = it },
                )
            } else if (hasAction) {
                VerticalActionCapsuleColumn(
                    actions = actionPill,
                    shape = capsuleShape,
                    isDark = isDark,
                    glassOn = glassOn,
                    motionState = capsuleTouchState,
                    onHeightChanged = { capsuleHeightPx = it },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalAccessoryBallSlot(
    button: VerticalRailButton,
    contentAlpha: Float,
    scale: Float,
    enabled: Boolean,
    isDark: Boolean,
    glassOn: Boolean,
    size: Dp,
    motionState: COUITouchMotionState,
) {
    val scheme = COUITheme.colorScheme
    val tint = if (button.tint != Color.Unspecified) button.tint else scheme.onSurface
    Box(
        modifier = Modifier
            .requiredSize(size)
            .onGloballyPositioned { coords ->
                button.onBoundsChanged?.invoke(coords.boundsInRoot().roundToIntRect())
            }
            .couiTouchMotion(
                enabled = enabled && contentAlpha > 0.01f,
                shape = CircleShape,
                lightParams = SpotLightDefaults.opaqueMedium2(isDark),
                lightEnabled = glassOn,
                motionState = motionState,
                extraTransform = {
                    alpha = contentAlpha
                    scaleX *= scale
                    scaleY *= scale
                },
            )
            .clip(CircleShape)
            .semantics { contentDescription = button.contentDescription }
            .combinedClickable(
                enabled = enabled && contentAlpha > 0.01f,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = button.onClick,
                onLongClick = button.onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (contentAlpha > 0.01f) {
            RailCircleButtonContent(button = button, tint = tint, errorColor = scheme.error)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailCircleButton(
    button: VerticalRailButton,
    containerColor: Color,
    defaultTint: Color,
    solidActive: Boolean = false,
    size: Dp = RailControlWidth,
) {
    val scheme = COUITheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val backdrop = if (BlurEffectsEnabled && !solidActive) LocalBackdrop.current else null
    val glassOn = backdrop != null && isBlurEnabled()
    val touchMotion = rememberCOUITouchMotionState()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (button.enabled && isPressed) 1f else 0f,
        animationSpec = BottomFloatingNavigationBarDefaults.PressMaskSpring,
        label = "railCircleButtonPress",
    )
    val tint = if (button.tint != Color.Unspecified) button.tint else defaultTint
    val resolvedColor = if (solidActive || !glassOn) {
        lerp(containerColor, Color.White, (if (isDark) 0.14f else 0.28f) * pressProgress)
    } else {
        containerColor
    }
    val barShadow = BottomFloatingAccessoryNavigationBarDefaults.BarShadow
    val rimColor = if (glassOn) {
        Color.White.copy(
            alpha = if (isDark) {
                BottomFloatingNavigationBarDefaults.RIM_ALPHA_DARK
            } else {
                BottomFloatingNavigationBarDefaults.RIM_ALPHA_LIGHT
            },
        )
    } else {
        null
    }
    val bottomGlowColor = if (glassOn) BottomFloatingNavigationBarDefaults.CausticColor else null

    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { coords ->
                button.onBoundsChanged?.invoke(coords.boundsInRoot().roundToIntRect())
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = touchMotion.translation.x
                    translationY = touchMotion.translation.y
                    scaleX = touchMotion.scaleX
                    scaleY = touchMotion.scaleY
                }
                .dropShadow(shape = CircleShape, shadow = barShadow),
        )
        MetaBallSurface(
            particles = listOf(
                MetaBallParticle(
                    centerX = size / 2 + with(LocalDensity.current) { touchMotion.translation.x.toDp() },
                    centerY = size / 2 + with(LocalDensity.current) { touchMotion.translation.y.toDp() },
                    width = size,
                    height = size,
                    scaleX = touchMotion.scaleX,
                    scaleY = touchMotion.scaleY,
                    cornerRadius = size / 2,
                ),
            ),
            modifier = Modifier.matchParentSize(),
            color = resolvedColor,
            backdrop = backdrop,
            blurColors = BottomFloatingNavigationBarDefaults.blurColors(isDark),
            blurRadius = BottomFloatingNavigationBarDefaults.blurRadius(),
            containerAlpha = BottomFloatingAccessoryNavigationBarDefaults.containerAlpha(isDark),
            rimColor = rimColor,
            rimBottomScale = BottomFloatingNavigationBarDefaults.rimBottomScale(isDark),
            bottomGlowColor = bottomGlowColor,
            continuousCurve = true,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .couiTouchMotion(
                    enabled = button.enabled,
                    shape = CircleShape,
                    lightParams = SpotLightDefaults.opaqueMedium2(isDark),
                    lightEnabled = glassOn,
                    motionState = touchMotion,
                )
                .clip(CircleShape)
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
            RailCircleButtonContent(button = button, tint = tint, errorColor = scheme.error)
        }
    }
}

@Composable
private fun RailCircleButtonContent(
    button: VerticalRailButton,
    tint: Color,
    errorColor: Color,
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box {
                Icon(
                    imageVector = button.icon,
                    contentDescription = null,
                    tint = if (button.enabled) tint else tint.copy(alpha = 0.38f),
                    modifier = Modifier.size(if (button.label.isNotEmpty()) 16.dp else RailTabIconSize),
                )
                if (button.badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(BottomFloatingNavigationBarDefaults.RedDotDiameter)
                            .clip(CircleShape)
                            .background(errorColor),
                    )
                }
            }
            if (button.label.isNotEmpty()) {
                Spacer(Modifier.height(BottomFloatingNavigationBarDefaults.IconTitleGapVertical))
                Text(
                    text = button.label,
                    color = if (button.enabled) tint else tint.copy(alpha = 0.38f),
                    fontSize = with(LocalDensity.current) { RailActionLabelSizeDp.dp.toSp() },
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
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

@Stable
private class VerticalCapsuleItemHandle {
    var selected: Boolean = false
    var enabled: Boolean = true
    var longPressed: Boolean = false
    var onClick: () -> Unit = {}
}

@Stable
private class VerticalCapsuleState {
    var items: List<VerticalCapsuleItemHandle?> = emptyList()
    var itemBounds: List<Rect> = emptyList()
    var slideTarget by mutableStateOf<VerticalCapsuleItemHandle?>(null)

    fun itemAt(position: Offset): VerticalCapsuleItemHandle? {
        for (index in itemBounds.indices) {
            if (itemBounds[index].containsInclusive(position)) return items.getOrNull(index)
        }
        return null
    }

    fun isInTrackBounds(position: Offset, width: Float, height: Float): Boolean =
        position.x in 0f..width && position.y in 0f..height

    fun currentSelection(): VerticalCapsuleItemHandle? =
        slideTarget ?: items.firstOrNull { it?.selected == true }
}

private fun Rect.containsInclusive(position: Offset): Boolean =
    position.x >= left && position.x <= right && position.y >= top && position.y <= bottom

private fun Modifier.verticalCapsuleSlideToSelect(state: VerticalCapsuleState): Modifier =
    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.items.forEach { it?.longPressed = false }
            val downItem = state.itemAt(down.position)
            var slideItem: VerticalCapsuleItemHandle? = null
            var slid = false
            var upPosition: Offset? = null
            var upConsumed = false
            var cancelled = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed && change.positionChangedIgnoreConsumed()) {
                        cancelled = true
                        break
                    }
                    if (!change.pressed) {
                        upPosition = change.position
                        val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                        upConsumed = finalEvent.changes.firstOrNull { it.id == down.id }?.isConsumed == true
                        break
                    }
                    if (downItem?.longPressed == true) continue
                    if (change.position != change.previousPosition) {
                        val position = change.position
                        val dx = position.x - down.position.x
                        val dy = position.y - down.position.y
                        val movedPastDeadZone = abs(dx) >= VerticalSlideDeadZonePx || abs(dy) >= VerticalSlideDeadZonePx
                        val hit = if (state.isInTrackBounds(position, size.width.toFloat(), size.height.toFloat())) {
                            state.itemAt(position)
                        } else {
                            null
                        }
                        if (!slid && (movedPastDeadZone || (hit != null && hit !== downItem))) {
                            slid = true
                        }
                        if (slid && hit != null && hit.enabled && hit !== state.currentSelection()) {
                            state.slideTarget = hit
                            slideItem = hit
                        }
                    }
                }
                if (downItem?.longPressed != true) {
                    val target = if (cancelled) {
                        slideItem?.takeIf { it.enabled }
                    } else if (!upConsumed && slid) {
                        slideItem ?: upPosition?.let { pos ->
                            state.itemAt(pos)?.takeIf { it === downItem && it.enabled }
                        }
                    } else {
                        null
                    }
                    target?.onClick?.invoke()
                }
            } finally {
                state.slideTarget = null
            }
        }
    }

@Composable
private fun VerticalFloatingCapsuleColumn(
    tabs: List<VerticalRailButton>,
    shape: CapsuleOutlineShape,
    isDark: Boolean,
    glassOn: Boolean,
    motionState: COUITouchMotionState,
    onHeightChanged: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val innerPaddingPx = with(density) { RailCapsuleInnerPadding.roundToPx() }
    val itemSpacePx = with(density) { RailCapsuleItemSpacing.roundToPx() }
    val itemHeightPx = with(density) { RailCapsuleItemHeight.roundToPx() }
    val capsuleWidthPx = with(density) { RailControlWidth.roundToPx() }
    val columnState = remember { VerticalCapsuleState() }

    Layout(
        modifier = Modifier
            .onSizeChanged { onHeightChanged(it.height) }
            .verticalCapsuleSlideToSelect(columnState)
            .couiTouchMotion(
                shape = shape,
                lightParams = SpotLightDefaults.opaqueMedium2(isDark),
                lightEnabled = glassOn,
                motionState = motionState,
            ),
        content = {
            tabs.forEach { tab ->
                val handle = remember(tab.slotKey.ifEmpty { tab.contentDescription }) { VerticalCapsuleItemHandle() }
                val currentOnClick by rememberUpdatedState(tab.onClick)
                SideEffect {
                    handle.selected = tab.active
                    handle.enabled = tab.enabled
                    handle.onClick = currentOnClick
                }
                Box(modifier = Modifier.layoutId(handle)) {
                    RailTabItem(
                        button = tab,
                        handle = handle,
                        shownSelected = if (columnState.slideTarget != null) {
                            columnState.slideTarget === handle
                        } else {
                            tab.active
                        },
                    )
                }
            }
        },
    ) { measurables, _ ->
        val count = measurables.size
        if (count == 0) {
            columnState.items = emptyList()
            columnState.itemBounds = emptyList()
            return@Layout layout(0, 0) {}
        }
        val capsuleHeightPx = count * itemHeightPx + 2 * innerPaddingPx + (count - 1) * itemSpacePx
        val handles = measurables.map { it.layoutId as? VerticalCapsuleItemHandle }
        val placeables = measurables.map { measurable ->
            measurable.measure(
                Constraints(
                    minWidth = capsuleWidthPx,
                    maxWidth = capsuleWidthPx,
                    minHeight = itemHeightPx,
                    maxHeight = itemHeightPx,
                ),
            )
        }
        columnState.items = handles
        layout(capsuleWidthPx, capsuleHeightPx) {
            val bounds = ArrayList<Rect>(placeables.size)
            placeables.forEachIndexed { index, placeable ->
                val y = innerPaddingPx + index * (itemHeightPx + itemSpacePx)
                placeable.place(x = 0, y = y)
                bounds += Rect(0f, y.toFloat(), capsuleWidthPx.toFloat(), (y + itemHeightPx).toFloat())
            }
            columnState.itemBounds = bounds
        }
    }
}

@Composable
private fun VerticalActionCapsuleColumn(
    actions: List<VerticalRailButton>,
    shape: CapsuleOutlineShape,
    isDark: Boolean,
    glassOn: Boolean,
    motionState: COUITouchMotionState,
    onHeightChanged: (Int) -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Column(
        modifier = Modifier
            .width(RailControlWidth)
            .onSizeChanged { onHeightChanged(it.height) }
            .couiTouchMotion(
                shape = shape,
                lightParams = SpotLightDefaults.opaqueMedium2(isDark),
                lightEnabled = glassOn,
                motionState = motionState,
            )
            .padding(vertical = RailCapsuleInnerPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RailCapsuleItemSpacing),
    ) {
        actions.forEach { act ->
            RailActionItem(
                button = act,
                defaultTint = scheme.onSurface,
                activeTint = scheme.primary,
                isDark = isDark,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailTabItem(
    button: VerticalRailButton,
    handle: VerticalCapsuleItemHandle,
    shownSelected: Boolean,
) {
    val scheme = COUITheme.colorScheme
    val density = LocalDensity.current
    val unselectedTint = if (!button.enabled) scheme.onSurfaceVariantActions else scheme.labelPrimaryVariant
    val selectedTint = if (!button.enabled) scheme.onSurfaceVariantActions else scheme.onSurface
    val labelTint = if (shownSelected) selectedTint else unselectedTint
    val hasDistinctSelectedIcon = button.selectedIcon != null && button.selectedIcon != button.icon
    val selectedIconAlpha by animateFloatAsState(
        targetValue = if (shownSelected) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (shownSelected) RAIL_ICON_ENTER_FADE_MS else RAIL_ICON_EXIT_FADE_MS,
            easing = LinearEasing,
        ),
        label = "railTabSelectedIconAlpha",
    )
    val unselectedIconAlpha by animateFloatAsState(
        targetValue = if (shownSelected) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (shownSelected) RAIL_ICON_EXIT_FADE_MS else RAIL_ICON_ENTER_FADE_MS,
            easing = LinearEasing,
        ),
        label = "railTabUnselectedIconAlpha",
    )
    val iconSize = RailTabIconSize
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(RailCapsuleItemHeight)
            .clip(RoundedCornerShape(RailCornerRadius))
            .semantics {
                contentDescription = button.contentDescription
                selected = shownSelected
            }
            .combinedClickable(
                enabled = button.enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onLongClick = button.onLongClick?.let { longClick ->
                    {
                        handle.longPressed = true
                        longClick()
                    }
                },
                onClick = button.onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.defaultMinSize(minWidth = iconSize, minHeight = iconSize),
                contentAlignment = Alignment.Center,
            ) {
                if (hasDistinctSelectedIcon) {
                    Icon(
                        imageVector = button.icon,
                        contentDescription = null,
                        tint = unselectedTint,
                        modifier = Modifier
                            .size(iconSize)
                            .graphicsLayer { alpha = unselectedIconAlpha },
                    )
                    Icon(
                        imageVector = button.selectedIcon,
                        contentDescription = null,
                        tint = selectedTint,
                        modifier = Modifier
                            .size(iconSize)
                            .graphicsLayer { alpha = selectedIconAlpha },
                    )
                } else {
                    val singleTint by animateColorAsState(
                        targetValue = if (shownSelected) selectedTint else unselectedTint,
                        animationSpec = tween(
                            durationMillis = if (shownSelected) RAIL_ICON_ENTER_FADE_MS else RAIL_ICON_EXIT_FADE_MS,
                            easing = LinearEasing,
                        ),
                        label = "railTabSingleIconTint",
                    )
                    Icon(
                        imageVector = button.icon,
                        contentDescription = null,
                        tint = singleTint,
                        modifier = Modifier.size(iconSize),
                    )
                }
                if (button.badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(BottomFloatingNavigationBarDefaults.RedDotDiameter)
                            .clip(CircleShape)
                            .background(scheme.error),
                    )
                }
            }
            if (button.label.isNotEmpty()) {
                Spacer(Modifier.height(BottomFloatingNavigationBarDefaults.IconTitleGapVertical))
                Text(
                    text = button.label,
                    fontSize = with(density) { RailTabLabelSizeDp.dp.toSp() },
                    fontWeight = FontWeight.Medium,
                    color = labelTint,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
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
    isDark: Boolean,
) {
    val baseTint = when {
        button.tint != Color.Unspecified -> button.tint
        button.active -> activeTint
        else -> defaultTint
    }
    val tint = if (button.enabled) baseTint else baseTint.copy(alpha = 0.38f)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (button.enabled && pressed) 1f else 0f,
        animationSpec = BottomFloatingNavigationBarDefaults.PressMaskSpring,
        label = "railActionPressAlpha",
    )
    val pressColor = if (isDark) {
        BottomFloatingNavigationBarDefaults.PressColorDark
    } else {
        BottomFloatingNavigationBarDefaults.PressColorLight
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(RailCapsuleItemHeight)
            .onGloballyPositioned { coords ->
                button.onBoundsChanged?.invoke(coords.boundsInRoot().roundToIntRect())
            }
            .graphicsLayer {
                val s = 1f - 0.06f * pressAlpha
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(RailCornerRadius))
            .background(pressColor.copy(alpha = pressColor.alpha * pressAlpha))
            .semantics { contentDescription = button.contentDescription }
            .clickable(
                enabled = button.enabled,
                interactionSource = interactionSource,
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
            modifier = Modifier.size(RailActionIconSize),
        )
        if (button.label.isNotEmpty()) {
            Spacer(Modifier.height(BottomFloatingNavigationBarDefaults.IconTitleGapVertical))
            Text(
                text = button.label,
                fontSize = with(LocalDensity.current) { RailActionLabelSizeDp.dp.toSp() },
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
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
