package erl.bilico.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.objcPtr
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import platform.Metal.MTLCreateSystemDefaultDevice

// 使用真 GPU 离屏位图快照替代转场期间关闭模糊，确保外观值 100% 不变。
internal actual val platformReduceExitRouteBlur: Boolean = false

@OptIn(ExperimentalForeignApi::class)
private object IosMetalSnapshotter {
    private val context: DirectContext? by lazy(LazyThreadSafetyMode.NONE) {
        val device = MTLCreateSystemDefaultDevice() ?: return@lazy null
        val queue = device.newCommandQueue() ?: return@lazy null
        runCatching { DirectContext.makeMetal(device.objcPtr(), queue.objcPtr()) }.getOrNull()
    }

    private val drawScope = CanvasDrawScope()
    private var cachedSurface: Surface? = null
    private var cachedWidth = 0
    private var cachedHeight = 0

    fun warmup() {
        val ctx = context ?: return
        val info = ImageInfo(ColorInfo(ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB), 64, 64)
        val surface = runCatching { Surface.makeRenderTarget(ctx, budgeted = true, imageInfo = info) }.getOrNull() ?: return
        try {
            surface.canvas.clear(Color.TRANSPARENT)
            surface.flushAndSubmit(syncCpu = false)
        } finally {
            surface.close()
        }
    }

    private fun obtainSurface(ctx: DirectContext, imageInfo: ImageInfo, w: Int, h: Int): Surface? {
        val existing = cachedSurface
        if (existing != null && cachedWidth == w && cachedHeight == h) {
            return existing
        }
        existing?.close()
        cachedSurface = null
        cachedWidth = 0
        cachedHeight = 0
        val created = runCatching { Surface.makeRenderTarget(ctx, budgeted = true, imageInfo = imageInfo) }.getOrNull()
            ?: return null
        cachedSurface = created
        cachedWidth = w
        cachedHeight = h
        return created
    }

    fun capture(drawScopeHost: DrawScope, layer: GraphicsLayer): ImageBitmap? {
        val ctx = context ?: return null
        val w = layer.size.width
        val h = layer.size.height
        if (w <= 0 || h <= 0 || layer.isReleased) return null
        val imageInfo = ImageInfo(ColorInfo(ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB), w, h)
        val surface = obtainSurface(ctx, imageInfo, w, h) ?: return null
        val bitmap = Bitmap()
        val prevAlpha = layer.alpha
        return try {
            layer.alpha = 1f
            surface.canvas.clear(Color.TRANSPARENT)
            drawScope.draw(
                density = drawScopeHost,
                layoutDirection = drawScopeHost.layoutDirection,
                canvas = surface.canvas.asComposeCanvas(),
                size = Size(w.toFloat(), h.toFloat()),
            ) {
                drawLayer(layer)
            }
            surface.flushAndSubmit(syncCpu = true)
            if (!bitmap.allocPixels(imageInfo)) {
                bitmap.close()
                return null
            }
            if (!surface.readPixels(bitmap, 0, 0)) {
                bitmap.close()
                return null
            }
            bitmap.setImmutable()
            bitmap.asComposeImageBitmap()
        } catch (_: Throwable) {
            cachedSurface?.close()
            cachedSurface = null
            cachedWidth = 0
            cachedHeight = 0
            bitmap.close()
            null
        } finally {
            layer.alpha = prevAlpha
        }
    }
}

internal actual fun DrawScope.rasterizeLayerToImageBitmap(layer: GraphicsLayer): ImageBitmap? =
    IosMetalSnapshotter.capture(this, layer)

internal actual fun warmupExitSnapshotter() {
    IosMetalSnapshotter.warmup()
}
