package erl.bilico.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.platform.platformUseRasterizedExitSnapshot
import erl.bilico.platform.platformUsesOffscreenExpandCompositing
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults

/**
 * 当前路由在自己的登场动画里走了多远：0 还没到，1 已就位。
 * 只给图层和绘制块读，动画进行时不会让整页重组。
 */
@Stable
class RouteTransition(val progress: () -> Float, val exiting: () -> Boolean)

val LocalRouteTransition = staticCompositionLocalOf<RouteTransition?> { null }

/** 当前路由是否在栈顶。窗口级的状态（比如状态栏图标颜色）只该由栈顶页面接管。 */
val LocalRouteIsTop = compositionLocalOf { true }

/** 当前路由是否继续持有视频播放表面：栈顶、跟手预览以及退场动画（未被另一视频页接管）期间均保持可见。 */
val LocalRouteKeepSurface = compositionLocalOf { true }

/** 当前路由是否已最小化收进底栏融合球。收起期间只保活音频与会话，跳过画布与视频纹理渲染。 */
val LocalRouteMinimized = compositionLocalOf { false }

/**
 * 详情页从哪张卡片长出来。卡片在 [expandOrigin] 里把这一帧录进图层，
 * [NavState.push] 带着它走，详情页就从卡片矩形长大，而不是从右边滑进来。
 */
@Stable
class ExpandOrigin(
    val layer: GraphicsLayer,
    val cornerRadius: Dp = 17.dp,
) {
    private var rawBounds: Rect? = null
    private var boundsSignal by mutableIntStateOf(0)

    var bounds: Rect?
        get() {
            boundsSignal
            return rawBounds
        }
        set(value) {
            val prev = rawBounds
            rawBounds = value
            if ((prev == null) != (value == null) || recording ||
                (prev != null && value != null && (prev.width != value.width || prev.height != value.height))
            ) {
                boundsSignal++
            }
        }

    /** 拍一下让卡片重画并重录 [layer]。快照取的是点击那一刻的卡片样子。 */
    var refreshKey by mutableIntStateOf(0)

    /** 仅在点击进场与退场瞬间置 true，空闲滚动时跳过每帧离屏录制。 */
    var recording by mutableStateOf(false)

    /** 卡片所在的列表。返回时用它把行挪出浮动栏，落点才不会被栏压住。 */
    var listState: RowScrollState? = null

    /** 浮在 [listState] 上方的栏，它的下沿就是卡片要让开的线。 */
    var topBar: TopBarBounds? = null

    /** 卡片在 [listState] 里的 key，用来确认它还在屏幕上。 */
    var rowKey: Any? = null

    /** 同一行内多张卡片（如搜索 UP 主卡片里的两条视频、双列网格行）的独立标识。 */
    var itemKey: Any? = null

    /** 栏自身的材质往下多画的像素。 */
    var clearancePx: Float = 0f

    internal var rasterBitmap: ImageBitmap? = null
    internal var rasterKey: Int = -1
}

@Composable
fun rememberExpandOrigin(cornerRadius: Dp = 17.dp): ExpandOrigin {
    val layer = rememberGraphicsLayer()
    val clearance = with(LocalDensity.current) { AppBarBlurOverlayDefaults.ExtraHeight.toPx() }
    return remember(layer, cornerRadius, clearance) {
        ExpandOrigin(layer, cornerRadius).apply { clearancePx = clearance }
    }
}

@Composable
fun Modifier.expandOrigin(origin: ExpandOrigin): Modifier {
    val visibility = LocalExpandOriginVisibility.current
    val currentEntry = LocalNavEntry.current
    val capturedRefreshKey = remember(origin) { intArrayOf(-1) }
    return onGloballyPositioned {
        origin.bounds = Rect(
            it.positionInRoot(),
            Size(it.size.width.toFloat(), it.size.height.toFloat()),
        )
    }
        .drawWithContent {
            val hidden = visibility?.isHidden(origin, currentEntry) == true
            if (origin.recording) {
                val key = origin.refreshKey
                val rasterizeCard = platformUseRasterizedExitSnapshot || !platformUsesOffscreenExpandCompositing
                if (capturedRefreshKey[0] != key) {
                    origin.layer.record { this@drawWithContent.drawContent() }
                    origin.rasterBitmap = if (rasterizeCard) {
                        rasterizeLayerToImageBitmap(origin.layer, scale = 1f)
                    } else {
                        null
                    }
                    origin.layer.setOffscreenCaching(origin.rasterBitmap == null)
                    origin.rasterKey = key
                    capturedRefreshKey[0] = key
                } else {
                    origin.layer.setOffscreenCaching(origin.rasterBitmap == null)
                }
                if (!hidden) {
                    val bmp = origin.rasterBitmap
                    if (bmp != null) drawImage(bmp) else drawLayer(origin.layer)
                }
            } else {
                origin.layer.setOffscreenCaching(false)
                origin.rasterBitmap = null
                origin.rasterKey = -1
                if (!hidden) drawContent()
            }
        }
}
