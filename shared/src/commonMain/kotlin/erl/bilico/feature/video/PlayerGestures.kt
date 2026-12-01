package erl.bilico.feature.video

import erl.bilico.platform.readScreenBrightness
import erl.bilico.platform.writeScreenBrightness
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.VideoChapter
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.components.BrightnessIcon
import erl.bilico.ui.components.FullscreenExitIcon
import erl.bilico.ui.components.FullscreenIcon
import erl.bilico.ui.components.VolumeIcon
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.CouiHapticEffect
import io.github.suqi8.coui.kmp.utils.rememberCouiHaptic
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragMode {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME,
    FULLSCREEN,
}

/** 滑动超过这个距离（dp）判定进入全屏意图。 */
private val FullscreenThresholdDp = 32.dp

/** 长按可调变速时每滑动这么多 dp 增减 0.25x。 */
private val LongPressSpeedStepDp = 28.dp

/** 长按倍速向下滑动超过这个距离（dp）即触发锁定。 */
private val SwipeDownLockThresholdDp = 44.dp

@Composable
internal fun PlayerGestureLayer(
    positionMs: Long,
    durationMs: Long,
    positionMsProvider: (() -> Long)? = null,
    seekEnabled: Boolean = true,
    longPressSpeed: LongPressSpeedController? = null,
    longPressSpeedMode: LongPressSpeedMode = LongPressSpeedMode.FIXED,
    zoomState: PlayerZoomState? = null,
    seekPreview: SeekPreviewController? = null,
    chapters: List<VideoChapter> = emptyList(),
    onSeekStart: () -> Unit = {},
    fullscreen: Boolean,
    hapticEnabled: Boolean,
    volumeBrightnessEnabled: Boolean,
    fullscreenHintEnabled: Boolean,
    onTap: (Offset) -> Unit,
    onDoubleTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onFullscreenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    topBadgeInset: Dp = 0.dp,
    volumeProvider: () -> Float = { 1f },
    onVolumeChange: (Float) -> Unit = {},
) {
    val density = LocalDensity.current
    val edgeGuardPx = remember(density) { with(density) { 24.dp.toPx() } }
    val haptic = rememberCouiHaptic()
    val currentVolumeProvider by rememberUpdatedState(volumeProvider)
    val currentOnVolumeChange by rememberUpdatedState(onVolumeChange)

    val currentPosition by rememberUpdatedState(positionMs)
    val currentPositionProvider by rememberUpdatedState(positionMsProvider)
    val currentDuration by rememberUpdatedState(durationMs)
    val currentSeekEnabled by rememberUpdatedState(seekEnabled)
    val currentHasLongPressSpeed by rememberUpdatedState(longPressSpeed != null)
    val currentLongPressActive by rememberUpdatedState(longPressSpeed?.active == true)
    val currentLongPressLocked by rememberUpdatedState(longPressSpeed?.locked == true)
    val currentLongPressValue by rememberUpdatedState(longPressSpeed?.speed ?: 2f)
    val currentLongPressMode by rememberUpdatedState(longPressSpeedMode)
    val currentFullscreen by rememberUpdatedState(fullscreen)
    val currentHapticEnabled by rememberUpdatedState(hapticEnabled)
    val currentVolBrightEnabled by rememberUpdatedState(volumeBrightnessEnabled)
    val currentHintEnabled by rememberUpdatedState(fullscreenHintEnabled)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnLongPress by rememberUpdatedState(longPressSpeed?.onActiveChange ?: {})
    val currentOnLongPressAdjust by rememberUpdatedState(longPressSpeed?.onAdjust ?: {})
    val currentOnLongPressLock by rememberUpdatedState(longPressSpeed?.onLockChange ?: {})
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnSeekStart by rememberUpdatedState(onSeekStart)
    val currentZoomState by rememberUpdatedState(zoomState)
    val currentOnFullscreen by rememberUpdatedState(onFullscreenChange)
    val adjustingSpeedRef = remember { booleanArrayOf(false) }
    val longPressHeldRef = remember { booleanArrayOf(false) }
    val multiTouchRef = remember { booleanArrayOf(false) }

    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekBaseMs by remember { mutableLongStateOf(0L) }
    var levelFraction by remember { mutableFloatStateOf(0f) }
    /** 全屏手势的方向：1 上滑进全屏，-1 下滑退全屏，0 还没甩够。 */
    var fullscreenIntent by remember { mutableIntStateOf(0) }
    /** 触发切换后短暂淡入淡出的提示：true = 进入全屏，false = 退出全屏，null = 不显示。 */
    var triggeredFullscreenHint by remember { mutableStateOf<Boolean?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var longPressed = false
                detectTapGestures(
                    onPress = {
                        longPressed = false
                        longPressHeldRef[0] = false
                        multiTouchRef[0] = false
                        val released = tryAwaitRelease()
                        if (currentHasLongPressSpeed && longPressed && (released || !adjustingSpeedRef[0])) {
                            longPressed = false
                            longPressHeldRef[0] = false
                            if (!currentLongPressLocked) {
                                if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                currentOnLongPress(false)
                            }
                        }
                    },
                    onTap = { offset ->
                        if (!multiTouchRef[0] && currentZoomState?.pinching != true) currentOnTap(offset)
                    },
                    onDoubleTap = {
                        if (!multiTouchRef[0] && currentZoomState?.pinching != true) currentOnDoubleTap()
                    },
                    onLongPress = {
                        if (!currentHasLongPressSpeed || multiTouchRef[0] || currentZoomState?.pinching == true) {
                            return@detectTapGestures
                        }
                        if (currentLongPressLocked) {
                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                            currentOnLongPress(false)
                        } else {
                            longPressed = true
                            longPressHeldRef[0] = true
                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                            currentOnLongPress(true)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    if (down.position.x < edgeGuardPx ||
                        down.position.x > width - edgeGuardPx ||
                        down.position.y < edgeGuardPx ||
                        down.position.y > height - edgeGuardPx
                    ) {
                        return@awaitEachGesture
                    }

                    val slop = viewConfiguration.touchSlop
                    var totalDx = 0f
                    var totalDy = 0f
                    var baseDx = 0f
                    var baseDy = 0f
                    var activeMode = DragMode.NONE
                    var startBrightness = 0.5f
                    var startVolume = 0.5f
                    var lastStep = -1
                    val maxVol = 16
                    fullscreenIntent = 0

                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        if (longPressHeldRef[0] && currentLongPressActive) {
                            if (currentLongPressMode == LongPressSpeedMode.FIXED) break
                            adjustingSpeedRef[0] = true
                            val anchorY = change.position.y
                            var didSwipeLock = false
                            try {
                                change.consume()
                                if (currentLongPressMode == LongPressSpeedMode.ADJUSTABLE) {
                                    val baseBoost = currentLongPressValue
                                    var lastTarget = baseBoost
                                    val stepPx = with(density) { LongPressSpeedStepDp.toPx() }
                                    while (true) {
                                        val nextEvent = awaitPointerEvent()
                                        val nextChange = nextEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                        if (!nextChange.pressed) break
                                        nextChange.consume()
                                        val steps = ((anchorY - nextChange.position.y) / stepPx).toInt()
                                        val target = (((baseBoost + steps * 0.25f) * 4f).roundToInt() / 4f)
                                            .coerceIn(0.25f, 4f)
                                        if (target != lastTarget) {
                                            lastTarget = target
                                            currentOnLongPressAdjust(target)
                                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                        }
                                    }
                                } else {
                                    val lockThresholdPx = with(density) { SwipeDownLockThresholdDp.toPx() }
                                    while (true) {
                                        val nextEvent = awaitPointerEvent()
                                        val nextChange = nextEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                        if (!nextChange.pressed) break
                                        nextChange.consume()
                                        if (!didSwipeLock && nextChange.position.y - anchorY >= lockThresholdPx) {
                                            didSwipeLock = true
                                            currentOnLongPressLock(true)
                                            if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                        }
                                    }
                                }
                            } finally {
                                adjustingSpeedRef[0] = false
                                longPressHeldRef[0] = false
                                if (!didSwipeLock && currentLongPressActive) {
                                    if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    currentOnLongPress(false)
                                }
                            }
                            break
                        }
                        if (event.changes.count { it.pressed } > 1) {
                            multiTouchRef[0] = true
                            activeMode = DragMode.NONE
                            dragMode = DragMode.NONE
                            currentZoomState?.let { zoom ->
                                handlePinchZoom(event, zoom, width, height)
                            }
                            break
                        }

                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y

                        if (activeMode == DragMode.NONE) {
                            val dx = abs(totalDx)
                            val dy = abs(totalDy)
                            if (dx > slop || dy > slop) {
                                val isHorizontal = dx > dy * 1.25f
                                val isVertical = dy > dx * 1.25f
                                val leftBoundary = width / 3f
                                val rightBoundary = width * 2f / 3f

                                activeMode = when {
                                    isHorizontal -> {
                                        if (currentSeekEnabled && currentDuration > 0L) {
                                            seekBaseMs = (currentPositionProvider?.invoke() ?: currentPosition).coerceIn(0L, currentDuration)
                                            seekPreviewMs = seekBaseMs
                                            currentOnSeekStart()
                                            DragMode.SEEK
                                        } else {
                                            break
                                        }
                                    }

                                    isVertical -> {
                                        when {
                                            down.position.x < leftBoundary -> {
                                                if (!currentVolBrightEnabled) {
                                                    DragMode.NONE
                                                } else {
                                                    startBrightness = readScreenBrightness().coerceIn(0.02f, 1f)
                                                    levelFraction = startBrightness
                                                    lastStep = -1
                                                    DragMode.BRIGHTNESS
                                                }
                                            }

                                            down.position.x > rightBoundary -> {
                                                if (!currentVolBrightEnabled) {
                                                    DragMode.NONE
                                                } else {
                                                    startVolume = currentVolumeProvider().coerceIn(0f, 1f)
                                                    levelFraction = startVolume
                                                    lastStep = -1
                                                    DragMode.VOLUME
                                                }
                                            }

                                            else -> {
                                                fullscreenIntent = 0
                                                DragMode.FULLSCREEN
                                            }
                                        }
                                    }

                                    else -> DragMode.NONE
                                }

                                if (activeMode != DragMode.NONE) {
                                    dragMode = activeMode
                                    // 记录基准位移，后续调节只算判定后的相对增量
                                    baseDx = totalDx
                                    baseDy = totalDy
                                    change.consume()
                                }
                            }
                        } else {
                            change.consume()
                            when (activeMode) {
                                DragMode.SEEK -> {
                                    val spanMs = minOf(currentDuration, 180_000L).coerceAtLeast(15_000L)
                                    val offsetMs = (((totalDx - baseDx) / width) * spanMs).toLong()
                                    seekPreviewMs = (seekBaseMs + offsetMs).coerceIn(0L, currentDuration)
                                }

                                DragMode.BRIGHTNESS -> {
                                    val next = (startBrightness - (totalDy - baseDy) / (height * 0.75f))
                                        .coerceIn(0.02f, 1f)
                                    levelFraction = next
                                    writeScreenBrightness(next)
                                    val step = (next * BrightnessSteps).roundToInt()
                                    if (step != lastStep) {
                                        lastStep = step
                                        if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    }
                                }

                                DragMode.VOLUME -> {
                                    val next = (startVolume - (totalDy - baseDy) / (height * 0.75f))
                                        .coerceIn(0f, 1f)
                                    levelFraction = next
                                    currentOnVolumeChange(next)
                                    val targetVol = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                    if (targetVol != lastStep) {
                                        lastStep = targetVol
                                        if (currentHapticEnabled) haptic(CouiHapticEffect.Short)
                                    }
                                }

                                DragMode.FULLSCREEN -> {
                                    val travelY = totalDy - baseDy
                                    val thresholdPx = with(density) { FullscreenThresholdDp.toPx() }
                                    val nextIntent = when {
                                        travelY < -thresholdPx -> 1   // 上滑：进全屏
                                        travelY > thresholdPx -> -1  // 下滑：退全屏
                                        else -> 0
                                    }
                                    if (nextIntent != fullscreenIntent) {
                                        fullscreenIntent = nextIntent
                                        if (nextIntent != 0 && currentHapticEnabled) {
                                            haptic(CouiHapticEffect.Short)
                                        }
                                    }
                                }

                                DragMode.NONE -> Unit
                            }
                        }
                    }

                    when (activeMode) {
                        DragMode.SEEK -> if (currentDuration > 0L) currentOnSeek(seekPreviewMs)
                        DragMode.FULLSCREEN -> when (fullscreenIntent) {
                            1 -> if (!currentFullscreen) {
                                currentOnFullscreen(true)
                                if (currentHintEnabled) triggeredFullscreenHint = true
                            }
                            -1 -> if (currentFullscreen) {
                                currentOnFullscreen(false)
                                if (currentHintEnabled) triggeredFullscreenHint = false
                            }
                            else -> Unit
                        }

                        else -> Unit
                    }
                    dragMode = DragMode.NONE
                    fullscreenIntent = 0
                }
            },
    ) {
        androidx.compose.runtime.LaunchedEffect(triggeredFullscreenHint) {
            if (triggeredFullscreenHint != null) {
                kotlinx.coroutines.delay(1200)
                triggeredFullscreenHint = null
            }
        }

        if (longPressSpeed?.active == true) {
            LongPressSpeedBadge(
                speed = longPressSpeed.speed,
                mode = longPressSpeedMode,
                locked = longPressSpeed.locked,
                onUnlock = { longPressSpeed.onActiveChange(false) },
                topInset = topBadgeInset,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        when (dragMode) {
            DragMode.SEEK -> {
                val deltaSec = (seekPreviewMs - seekBaseMs) / 1000
                val cardModifier = if (seekPreview?.shot != null) {
                    Modifier.align(Alignment.Center).width(if (currentFullscreen) 176.dp else 144.dp)
                } else {
                    Modifier.align(Alignment.Center)
                }
                SeekPreviewCard(
                    positionMs = seekPreviewMs,
                    durationMs = durationMs,
                    preview = seekPreview,
                    chapters = chapters,
                    deltaSec = deltaSec,
                    compact = !currentFullscreen,
                    modifier = cardModifier,
                )
            }

            // 亮度贴左 1/3，音量贴右 1/3，各自居中显示
            DragMode.BRIGHTNESS, DragMode.VOLUME -> {
                val isBrightness = dragMode == DragMode.BRIGHTNESS
                val isLandscapeWindow = LocalScreenConfig.current.isLandscape
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.333f)
                        .align(if (isBrightness) Alignment.CenterStart else Alignment.CenterEnd),
                    contentAlignment = Alignment.Center,
                ) {
                    LevelIndicator(
                        isBrightness = isBrightness,
                        fraction = levelFraction,
                        isFullscreen = currentFullscreen,
                        isLandscapeWindow = isLandscapeWindow,
                    )
                }
            }

            DragMode.FULLSCREEN, DragMode.NONE -> Unit
        }

        // 仅在成功触发进入/退出全屏后短暂淡入淡出，拖动过程中保持画面干净无遮挡
        // 外层和播放器一样大，用来抵消转屏动画的缩放：提示跟着视频转，但大小不变。
        Box(Modifier.fillMaxSize().stageCounterScale()) {
            AnimatedVisibility(
                visible = triggeredFullscreenHint != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                val isEnter = triggeredFullscreenHint == true
                val icon = if (isEnter) FullscreenIcon else FullscreenExitIcon
                val text = if (isEnter) "已进入全屏" else "已退出全屏"
                Column(
                    modifier = Modifier
                        .clip(SquircleShape(16.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = Color.White,
                    )
                    Text(
                        text = text,
                        style = COUITheme.textStyles.footnote1,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

/** 亮度按 5% 一档震动，音量按系统音量档震动。 */
private const val BrightnessSteps = 20

/** 竖着的电平条：上面图标、中间轨道、下面百分比，轨道用主题色填充。 */
@Composable
private fun LevelIndicator(
    isBrightness: Boolean,
    fraction: Float,
    isFullscreen: Boolean,
    isLandscapeWindow: Boolean,
    modifier: Modifier = Modifier,
) {
    val percent = (fraction * 100).roundToInt().coerceIn(0, 100)
    val screen = LocalScreenConfig.current
    val landscapeLayout = isFullscreen || isLandscapeWindow
    // 以平板短边（约 834dp）为基准：平板保持原尺寸，手机按短边等比缩小，最低 0.7。
    val scale = if (landscapeLayout) {
        (minOf(screen.screenWidthDp, screen.screenHeightDp) / 834f).coerceIn(0.7f, 1f)
    } else {
        1f
    }
    // 文字缩得比图形温和一些，避免手机上百分比过小。
    val textScale = scale.coerceAtLeast(0.85f)
    val minCardWidth = when {
        isFullscreen -> (72f * scale).dp
        landscapeLayout -> (64f * scale).dp
        else -> 54.dp
    }
    val cardPaddingH = if (landscapeLayout) (12f * scale).dp else 10.dp
    val cardPaddingV = if (isFullscreen) {
        (16f * scale).dp
    } else if (landscapeLayout) {
        (14f * scale).dp
    } else {
        10.dp
    }
    val itemSpacing = if (landscapeLayout) (10f * scale).dp else 6.dp
    val iconSize = if (isFullscreen) {
        (24f * scale).dp
    } else if (landscapeLayout) {
        (22f * scale).dp
    } else {
        17.dp
    }
    val trackWidth = if (landscapeLayout) (6f * scale).dp else 4.dp
    val trackHeight = when {
        isFullscreen -> (124f * scale).dp
        landscapeLayout -> (96f * scale).dp
        else -> 52.dp
    }
    val cornerRadius = if (isFullscreen) {
        (20f * scale).dp
    } else if (landscapeLayout) {
        (16f * scale).dp
    } else {
        13.dp
    }

    Column(
        modifier = modifier
            .widthIn(min = minCardWidth)
            .clip(SquircleShape(cornerRadius))
            .background(Color(0xCC000000))
            .padding(horizontal = cardPaddingH, vertical = cardPaddingV),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        Icon(
            imageVector = if (isBrightness) BrightnessIcon else VolumeIcon,
            contentDescription = if (isBrightness) "亮度" else "音量",
            modifier = Modifier.size(iconSize),
            tint = Color.White,
        )
        Box(
            modifier = Modifier
                .width(trackWidth)
                .height(trackHeight)
                .clip(SquircleShape(trackWidth / 2))
                .background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction.coerceIn(0f, 1f))
                    .clip(SquircleShape(trackWidth / 2))
                    .background(COUITheme.colorScheme.primary),
            )
        }
        Text(
            text = "$percent%",
            style = when {
                isFullscreen -> COUITheme.textStyles.footnote1.copy(
                    fontSize = (13f * textScale).sp,
                    lineHeight = (15.92f * textScale).sp,
                    fontFeatureSettings = "tnum",
                )
                landscapeLayout -> COUITheme.textStyles.footnote2.copy(
                    fontSize = (13f * textScale).sp,
                    lineHeight = (16f * textScale).sp,
                    fontFeatureSettings = "tnum",
                )
                else -> COUITheme.textStyles.footnote2.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontFeatureSettings = "tnum",
                )
            },
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
    }
}
