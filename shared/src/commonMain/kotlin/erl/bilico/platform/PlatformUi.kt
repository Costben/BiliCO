package erl.bilico.platform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.utils.CouiSystemBarsApplier
import kotlinx.coroutines.delay
import kotlin.math.abs

data class ScreenConfig(
    val screenWidthDp: Int = 390,
    val screenHeightDp: Int = 844,
    val isLandscape: Boolean = false,
    /** 屏幕最大宽度（自然方向短边，dp）：折叠屏折叠时为外屏宽度，展开时为内屏宽度。 */
    val maxScreenWidthDp: Int = 390,
)

/** 宽屏判定阈值：短边达到该宽度即视为平板或折叠屏展开态。 */
internal const val WideScreenMinWidthDp = 600

@Immutable
data class DuoSafeAreaInsets(
    val left: Dp = 0.dp,
    val top: Dp = 0.dp,
    val right: Dp = 0.dp,
    val bottom: Dp = 0.dp,
)

enum class DuoVerticalBarEdge { None, Leading, Trailing }

@Immutable
data class DuoReservedRect(
    val left: Dp,
    val top: Dp,
    val right: Dp,
    val bottom: Dp,
    val active: Boolean = true,
)

@Immutable
data class DuoWindowGeometry(
    val safeArea: DuoSafeAreaInsets = DuoSafeAreaInsets(),
    val verticalBarEdge: DuoVerticalBarEdge = DuoVerticalBarEdge.None,
    val occlusions: List<DuoReservedRect> = emptyList(),
    val divisions: List<DuoReservedRect> = emptyList(),
)

@Immutable
data class DuoExpandedInlineHeaderSpec(
    val topPadding: Dp,
    val rowHeight: Dp,
    val leftClearance: Dp,
    val rightClearance: Dp,
) {
    val totalHeight: Dp get() = topPadding + rowHeight
}

/** 根节点已替子树扣除的左右安全区（如折叠态垂直系统栏），防止子页面重复避让。 */
val LocalConsumedSideSafePadding = staticCompositionLocalOf { DuoSafeAreaInsets() }

internal fun parseDuoReservedRects(encoded: String): List<DuoReservedRect> {
    if (encoded.isBlank()) return emptyList()
    return encoded.split(';').mapNotNull { entry ->
        val parts = entry.split(',')
        if (parts.size < 4) return@mapNotNull null
        val left = parts[0].toFloatOrNull() ?: return@mapNotNull null
        val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
        val right = parts[2].toFloatOrNull() ?: return@mapNotNull null
        val bottom = parts[3].toFloatOrNull() ?: return@mapNotNull null
        if (right <= left || bottom <= top) return@mapNotNull null
        DuoReservedRect(left.dp, top.dp, right.dp, bottom.dp, parts.getOrNull(4) != "0")
    }
}

internal fun resolvePortraitSideBarSafePadding(
    isLandscape: Boolean,
    safeLeftDp: Float,
    safeRightDp: Float,
): Pair<Float, Float> {
    if (isLandscape) return 0f to 0f
    val maxSide = maxOf(safeLeftDp, safeRightDp)
    val diff = abs(safeLeftDp - safeRightDp)
    if (maxSide < 24f || diff < 16f) return 0f to 0f
    return safeLeftDp.coerceAtLeast(0f) to safeRightDp.coerceAtLeast(0f)
}

internal fun resolveDuoVerticalBarEdge(
    isLandscape: Boolean,
    geometry: DuoWindowGeometry,
): DuoVerticalBarEdge {
    val left = geometry.safeArea.left.value
    val right = geometry.safeArea.right.value
    if (maxOf(left, right) < 24f || abs(left - right) < 16f) return DuoVerticalBarEdge.None
    if (isLandscape) {
        return when (geometry.verticalBarEdge) {
            DuoVerticalBarEdge.Leading, DuoVerticalBarEdge.Trailing -> geometry.verticalBarEdge
            DuoVerticalBarEdge.None -> DuoVerticalBarEdge.None
        }
    }
    return when (geometry.verticalBarEdge) {
        DuoVerticalBarEdge.Leading, DuoVerticalBarEdge.Trailing -> geometry.verticalBarEdge
        DuoVerticalBarEdge.None -> if (right >= left) DuoVerticalBarEdge.Trailing else DuoVerticalBarEdge.Leading
    }
}

internal fun resolveVerticalRailTopOffset(
    edge: DuoVerticalBarEdge,
    windowWidthDp: Float,
    geometry: DuoWindowGeometry,
): Dp {
    fun onRailSide(occ: DuoReservedRect): Boolean = if (edge == DuoVerticalBarEdge.Trailing) {
        occ.right.value >= windowWidthDp - 96f && occ.top.value < 220f
    } else {
        occ.left.value <= 96f && occ.top.value < 220f
    }
    val activeSideOcclusions = geometry.occlusions.filter { occ -> occ.active && onRailSide(occ) }
    val fallbackBottom = if (windowWidthDp >= 600f) 118f else 174f
    val maxBottom = activeSideOcclusions.maxOfOrNull { it.bottom.value } ?: fallbackBottom
    return if (windowWidthDp >= 600f) {
        (maxBottom - 15.6f).coerceIn(96f, 220f).dp
    } else {
        (maxBottom - 13f).coerceIn(96f, 220f).dp
    }
}

internal fun resolveVerticalRailCenterOffsetX(
    edge: DuoVerticalBarEdge,
    windowWidthDp: Float,
    railWidthDp: Float,
    geometry: DuoWindowGeometry,
): Dp {
    if (edge == DuoVerticalBarEdge.None || railWidthDp <= 0f) return 0.dp
    val innerOcclusions = geometry.occlusions.filter { occ ->
        if (!occ.active) return@filter false
        val width = occ.right.value - occ.left.value
        val inTopBand = occ.top.value < 220f
        val onRailSide = if (edge == DuoVerticalBarEdge.Trailing) {
            occ.left.value >= windowWidthDp - railWidthDp - 4f
        } else {
            occ.right.value <= railWidthDp + 4f
        }
        inTopBand && onRailSide && width in 8f..(railWidthDp - 8f)
    }
    val anchor = innerOcclusions.minByOrNull { it.right.value - it.left.value }
    if (anchor == null) {
        return if (railWidthDp >= 72f) {
            (if (edge == DuoVerticalBarEdge.Trailing) -6f else 6f).dp
        } else {
            0.dp
        }
    }
    val targetCenter = (anchor.left.value + anchor.right.value) / 2f
    val railCenter = if (edge == DuoVerticalBarEdge.Trailing) {
        windowWidthDp - railWidthDp / 2f
    } else {
        railWidthDp / 2f
    }
    return (targetCenter - railCenter).coerceIn(-16f, 16f).dp
}

internal fun resolveVerticalRailCameraCenterY(
    edge: DuoVerticalBarEdge,
    windowWidthDp: Float,
    railWidthDp: Float,
    geometry: DuoWindowGeometry,
): Dp? {
    if (edge == DuoVerticalBarEdge.None || railWidthDp <= 0f) return null
    val innerOcclusions = geometry.occlusions.filter { occ ->
        if (!occ.active) return@filter false
        val width = occ.right.value - occ.left.value
        val inTopBand = occ.top.value < 120f
        val onRailSide = if (edge == DuoVerticalBarEdge.Trailing) {
            occ.left.value >= windowWidthDp - railWidthDp - 4f
        } else {
            occ.right.value <= railWidthDp + 4f
        }
        inTopBand && onRailSide && width in 8f..(railWidthDp - 8f)
    }
    val anchor = innerOcclusions.minByOrNull { it.right.value - it.left.value } ?: return null
    return ((anchor.top.value + anchor.bottom.value) / 2f).dp
}

internal fun resolveExpandedInlineHeader(
    isLandscape: Boolean,
    windowWidthDp: Float,
    geometry: DuoWindowGeometry,
): DuoExpandedInlineHeaderSpec? {
    if (isLandscape) return null
    if (resolveDuoVerticalBarEdge(isLandscape, geometry) != DuoVerticalBarEdge.None) return null
    val safeTop = geometry.safeArea.top.value
    if (safeTop < 68f) return null
    val cornerOcc = geometry.occlusions.firstOrNull { occ ->
        if (!occ.active) return@firstOrNull false
        val inTopBand = occ.top.value < 56f && occ.bottom.value <= safeTop + 12f && occ.bottom.value > 20f
        val strictlyRight = occ.left.value >= windowWidthDp * 0.55f
        val strictlyLeft = occ.right.value <= windowWidthDp * 0.45f
        inTopBand && (strictlyRight || strictlyLeft)
    } ?: return null
    val rowHeight = 44f
    val topPad = (cornerOcc.top.value + (cornerOcc.bottom.value - cornerOcc.top.value - rowHeight) / 2f)
        .coerceIn(14f, (safeTop - 16f).coerceAtLeast(14f))
    val isRight = cornerOcc.left.value >= windowWidthDp * 0.55f
    val leftClear = if (!isRight) (cornerOcc.right.value + 12f) else 0f
    val rightClear = if (isRight) (windowWidthDp - cornerOcc.left.value + 12f) else 0f
    if (windowWidthDp - leftClear - rightClear < 260f) return null
    return DuoExpandedInlineHeaderSpec(
        topPadding = topPad.dp,
        rowHeight = rowHeight.dp,
        leftClearance = leftClear.dp,
        rightClearance = rightClear.dp,
    )
}

internal fun resolveActiveDivisionGap(
    windowWidthDp: Float,
    geometry: DuoWindowGeometry,
): Pair<Float, Float>? {
    val div = geometry.divisions.firstOrNull { r ->
        r.active &&
            r.left.value > 120f &&
            r.right.value < windowWidthDp - 120f &&
            (r.bottom.value - r.top.value) > (r.right.value - r.left.value) * 2f
    } ?: return null
    return div.left.value to div.right.value
}

/** 根据当前屏幕尺寸计算网格列数：竖屏保持 [portraitColumns]，横屏按卡片最小宽度自适应并封顶到 [maxColumns]，不强制额外增列。 */
internal fun adaptiveGridColumns(
    screenConfig: ScreenConfig,
    portraitColumns: Int = 2,
    minCardWidthDp: Int = 220,
    maxColumns: Int = 4,
): Int = if (!screenConfig.isLandscape) {
    portraitColumns
} else {
    val ceiling = maxOf(portraitColumns, maxColumns)
    (screenConfig.screenWidthDp / minCardWidthDp).coerceIn(portraitColumns, ceiling)
}

/** 将封面向后端请求的像素宽量化到固定档位，避免横竖屏切换仅差几十像素就重新请求与缓存雪崩。 */
internal fun quantizeCoverWidthPx(rawPx: Int): Int = when {
    rawPx <= 320 -> 320
    rawPx <= 640 -> 640
    rawPx <= 960 -> 960
    else -> 1080
}

/** 计算横屏模式下左右安全区（刘海/挖孔与侧边导航栏）的横向内边距，竖屏为 0.dp。 */
@Composable
internal fun rememberHorizontalSafePadding(): PaddingValues {
    val direction = LocalLayoutDirection.current
    val duoSafe = rememberDuoWindowGeometry().safeArea
    val consumed = LocalConsumedSideSafePadding.current
    val insets = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
        .only(WindowInsetsSides.Horizontal)
        .asPaddingValues()
    val rawLeft = maxOf(insets.calculateLeftPadding(direction), duoSafe.left)
    val rawRight = maxOf(insets.calculateRightPadding(direction), duoSafe.right)
    val remainingLeft = (rawLeft - consumed.left).coerceAtLeast(0.dp)
    val remainingRight = (rawRight - consumed.right).coerceAtLeast(0.dp)
    return if (direction == LayoutDirection.Rtl) {
        PaddingValues(start = remainingRight, end = remainingLeft)
    } else {
        PaddingValues(start = remainingLeft, end = remainingRight)
    }
}

/** 宽屏下为单列卡片列表居中添加额外左右留白，同时保留安全区边距。 */
@Composable
internal fun rememberSingleColumnHorizontalPadding(
    basePadding: Dp = 12.dp,
    maxContentWidth: Dp = 720.dp,
): PaddingValues {
    val safe = rememberHorizontalSafePadding()
    val direction = LocalLayoutDirection.current
    val config = LocalScreenConfig.current
    val extra = if (config.isLandscape && config.screenWidthDp.dp > maxContentWidth) {
        (config.screenWidthDp.dp - maxContentWidth) / 2f
    } else {
        0.dp
    }
    return PaddingValues(
        start = maxOf(basePadding + safe.calculateLeftPadding(direction), extra),
        end = maxOf(basePadding + safe.calculateRightPadding(direction), extra),
    )
}

val LocalPlatformContext = staticCompositionLocalOf<PlatformContext> { PlatformContext() }

val LocalScreenConfig = staticCompositionLocalOf { ScreenConfig() }

class BackDispatcher {
    private val handlers = mutableStateListOf<() -> Boolean>()

    fun register(handler: () -> Boolean): () -> Unit {
        handlers += handler
        return { handlers.remove(handler) }
    }

    fun dispatch(): Boolean {
        for (i in handlers.lastIndex downTo 0) {
            if (handlers[i]()) return true
        }
        return false
    }
}

val LocalBackDispatcher = staticCompositionLocalOf<BackDispatcher?> { null }

@Composable
fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    if (!useEdgeSwipeBackOverlay) {
        PlatformBackActionHandler(enabled = enabled, onBack = onBack)
        return
    }
    val dispatcher = LocalBackDispatcher.current ?: return
    val currentEnabled = remember { mutableStateOf(enabled) }.apply { value = enabled }
    val currentOnBack = remember { mutableStateOf(onBack) }.apply { value = onBack }
    DisposableEffect(dispatcher) {
        val unregister = dispatcher.register {
            if (currentEnabled.value) {
                currentOnBack.value()
                true
            } else {
                false
            }
        }
        onDispose { unregister() }
    }
}

object PlatformToastBus {
    var currentMessage by mutableStateOf<String?>(null)
        internal set
    internal var sequence by mutableStateOf(0)

    fun show(message: String) {
        if (message.isBlank()) return
        currentMessage = message
        sequence++
    }
}

@Composable
fun PlatformToastHost(modifier: Modifier = Modifier) {
    val msg = PlatformToastBus.currentMessage
    val seq = PlatformToastBus.sequence
    LaunchedEffect(seq) {
        if (seq > 0) {
            delay(2200)
            if (PlatformToastBus.sequence == seq) {
                PlatformToastBus.currentMessage = null
            }
        }
    }
    Box(
        modifier = modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = !msg.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xD91E1E1E))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text(
                    text = msg.orEmpty(),
                    color = Color.White,
                    fontSize = 13.5.sp,
                )
            }
        }
    }
}

fun showToast(context: PlatformContext, message: String) {
    PlatformToastBus.show(message)
}

fun showToast(message: String) {
    PlatformToastBus.show(message)
}

enum class PlatformOrientation {
    Portrait,
    Landscape,
    LandscapeLeft,
    LandscapeRight,
    Unspecified,
}

expect fun uptimeMillis(): Long

expect fun copyToClipboard(context: PlatformContext, text: String, label: String = "")

expect fun openExternalUrl(context: PlatformContext, url: String)

expect fun shareText(context: PlatformContext, text: String, title: String = "")

expect suspend fun saveImageBytesToPhotos(context: PlatformContext, bytes: ByteArray): Result<Unit>

expect fun generateQrCodeBitmap(content: String, sizePx: Int): ImageBitmap?

expect fun keepScreenOn(context: PlatformContext, enabled: Boolean)

expect fun readScreenBrightness(): Float

expect fun writeScreenBrightness(value: Float)

expect fun readSystemVolume(): Float

expect fun writeSystemVolume(value: Float)

expect val useNativeFullscreenRotation: Boolean

/** 全屏时保持竖屏窗口、在原位旋转播放画面（iOS 没有可供应用自绘的无缝转屏动画）。 */
expect val platformRotatesFullscreenInPlace: Boolean

expect fun setScreenOrientation(context: PlatformContext, orientation: PlatformOrientation)

internal enum class UnspecifiedExitBehavior {
    RETURN_TO_PORTRAIT,
    STAY_LANDSCAPE,
    UNKNOWN,
}

internal expect fun predictUnspecifiedExitBehavior(
    context: PlatformContext,
    deviceSide: Int,
    sensorActive: Boolean,
): UnspecifiedExitBehavior

/** 查询当前窗口实际所处的横屏方向（LandscapeRight / LandscapeLeft）；非横屏或无法获取时返回 null。 */
expect fun currentWindowLandscapeOrientation(context: PlatformContext): PlatformOrientation?

internal expect fun isPlatformWindowLandscape(context: PlatformContext): Boolean

internal expect suspend fun awaitWindowLandscapeOrientation(
    context: PlatformContext,
    target: PlatformOrientation,
    timeoutMs: Long,
    onSettledImmediately: () -> Unit = {},
): Boolean

/** 当前显示区域的最大宽度（dp，取自然方向短边）：折叠屏折叠时为外屏宽度，展开时为内屏宽度。 */
expect fun platformMaxScreenWidthDp(context: PlatformContext): Int

@Composable
expect fun rememberDuoWindowGeometry(): DuoWindowGeometry

expect fun setSystemBarsVisible(context: PlatformContext, visible: Boolean)

expect fun setStatusBarDarkIcons(context: PlatformContext, darkIcons: Boolean?)

@Composable
expect fun rememberPlatformSystemBarsApplier(context: PlatformContext): CouiSystemBarsApplier?

expect fun currentAppVersionCode(context: PlatformContext): Long

expect fun currentAppVersionName(context: PlatformContext): String

@Composable
expect fun Modifier.chipTabCausticLight(): Modifier

@Composable
expect fun BiliWebView(
    url: String,
    initialCookies: Map<String, String> = emptyMap(),
    userAgent: String,
    onCookiesChanged: (Map<String, String>) -> Unit = {},
    onUrlChanged: (String) -> Unit = {},
    onTitleChanged: (String) -> Unit = {},
    onLoadingChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
)

enum class DeviceSensorOrientation {
    PortraitUp,
    PortraitDown,
    LandscapeLeft,
    LandscapeRight,
}

data class DeviceOrientationReading(
    val orientation: DeviceSensorOrientation? = null,
    val isSystemAutoRotate: Boolean = true,
    val sequence: Long = 0L,
)

@Composable
expect fun rememberDeviceOrientationReading(
    mode: Int,
    angleDegrees: Int = 30,
    delayMs: Int = 500,
): DeviceOrientationReading

data class PickedPhotoData(
    val id: String,
    val fileName: String,
    val mime: String,
    val bytes: ByteArray,
)

@Composable
expect fun rememberPhotoPicker(
    maxSelection: Int,
    onPicked: (List<PickedPhotoData>) -> Unit,
): () -> Unit

expect fun coil3.Bitmap.toComposeImageBitmap(): ImageBitmap
