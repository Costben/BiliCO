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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.utils.CouiSystemBarsApplier
import kotlinx.coroutines.delay

data class ScreenConfig(
    val screenWidthDp: Int = 390,
    val screenHeightDp: Int = 844,
    val isLandscape: Boolean = false,
    /** 屏幕最大宽度（自然方向短边，dp）：折叠屏折叠时为外屏宽度，展开时为内屏宽度。 */
    val maxScreenWidthDp: Int = 390,
)

/** 宽屏判定阈值：短边达到该宽度即视为平板或折叠屏展开态。 */
internal const val WideScreenMinWidthDp = 600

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
    val insets = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
        .only(WindowInsetsSides.Horizontal)
        .asPaddingValues()
    return PaddingValues(
        start = insets.calculateLeftPadding(direction),
        end = insets.calculateRightPadding(direction),
    )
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

internal expect suspend fun awaitWindowLandscapeOrientation(
    context: PlatformContext,
    target: PlatformOrientation,
    timeoutMs: Long,
    onSettledImmediately: () -> Unit = {},
): Boolean

/** 当前显示区域的最大宽度（dp，取自然方向短边）：折叠屏折叠时为外屏宽度，展开时为内屏宽度。 */
expect fun platformMaxScreenWidthDp(context: PlatformContext): Int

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
