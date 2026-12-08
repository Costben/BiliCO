package erl.bilico.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.objcPtr
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import platform.Metal.MTLCreateSystemDefaultDevice

// 保持转场期间标签栏与胶囊的真实玻璃模糊和遮罩外观，流畅度由单管线 0.25x 底层模糊与无回读 GPU 快照保障。
internal actual val platformReduceExitRouteBlur: Boolean = false

internal actual val platformUseVeiledAppBarBackdrop: Boolean = true

@OptIn(ExperimentalForeignApi::class)
private object IosMetalSnapshotter {
    private val context: DirectContext? by lazy(LazyThreadSafetyMode.NONE) {
        val device = MTLCreateSystemDefaultDevice() ?: return@lazy null
        val queue = device.newCommandQueue() ?: return@lazy null
        runCatching { DirectContext.makeMetal(device.objcPtr(), queue.objcPtr()) }.getOrNull()
    }

    private val drawScope = CanvasDrawScope()
    private val cachedSurfaces = LinkedHashMap<Long, Surface>(4)

    private const val MAX_LONG_EDGE_PX = 3072

    fun warmup() {
        val ctx = context ?: return
        val info = ImageInfo(ColorInfo(ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB), 64, 64)
        val surface = runCatching { Surface.makeRenderTarget(ctx, budgeted = true, imageInfo = info) }.getOrNull() ?: return
        val paint = Paint()
        try {
            surface.canvas.clear(Color.TRANSPARENT)
            paint.color = Color.WHITE
            surface.canvas.drawRect(Rect.makeXYWH(8f, 8f, 48f, 48f), paint)
            paint.imageFilter = ImageFilter.makeBlur(4f, 4f, FilterTileMode.CLAMP, null, null)
            surface.canvas.drawRect(Rect.makeXYWH(12f, 12f, 40f, 40f), paint)
            surface.flushAndSubmit(syncCpu = false)
        } finally {
            paint.close()
            surface.close()
        }
    }

    private fun obtainSurface(ctx: DirectContext, imageInfo: ImageInfo, w: Int, h: Int): Surface? {
        val key = (w.toLong() shl 32) or (h.toLong() and 0xFFFFFFFFL)
        cachedSurfaces[key]?.let { return it }
        if (cachedSurfaces.size >= 4) {
            val oldestKey = cachedSurfaces.keys.first()
            cachedSurfaces.remove(oldestKey)?.close()
        }
        val created = runCatching { Surface.makeRenderTarget(ctx, budgeted = true, imageInfo = imageInfo) }.getOrNull()
            ?: return null
        cachedSurfaces[key] = created
        return created
    }

    private fun evictSurface(w: Int, h: Int) {
        val key = (w.toLong() shl 32) or (h.toLong() and 0xFFFFFFFFL)
        cachedSurfaces.remove(key)?.close()
    }

    fun capture(drawScopeHost: DrawScope, layer: GraphicsLayer, scale: Float): ImageBitmap? {
        val ctx = context ?: return null
        val srcW = layer.size.width
        val srcH = layer.size.height
        if (srcW <= 0 || srcH <= 0 || layer.isReleased) return null
        val clampedScale = scale.coerceIn(0.1f, 1f)
        val maxDim = maxOf(srcW, srcH)
        val capScale = if (maxDim > MAX_LONG_EDGE_PX) MAX_LONG_EDGE_PX.toFloat() / maxDim.toFloat() else 1f
        val effectiveScale = minOf(clampedScale, capScale)
        val w = (srcW * effectiveScale).roundToInt().coerceAtLeast(1)
        val h = (srcH * effectiveScale).roundToInt().coerceAtLeast(1)
        val sx = w.toFloat() / srcW.toFloat()
        val sy = h.toFloat() / srcH.toFloat()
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
                if (w != srcW || h != srcH) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        drawLayer(layer)
                    }
                } else {
                    drawLayer(layer)
                }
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
            evictSurface(w, h)
            bitmap.close()
            null
        } finally {
            layer.alpha = prevAlpha
        }
    }
}

internal actual fun DrawScope.rasterizeLayerToImageBitmap(layer: GraphicsLayer, scale: Float): ImageBitmap? =
    IosMetalSnapshotter.capture(this, layer, scale)

internal actual fun warmupExitSnapshotter() {
    IosMetalSnapshotter.warmup()
}
