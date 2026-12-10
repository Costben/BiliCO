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
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.objcPtr
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import platform.Metal.MTLCreateSystemDefaultDevice
import platform.Metal.MTLDeviceProtocol
import platform.Metal.MTLPixelFormatBGRA8Unorm
import platform.Metal.MTLRegionMake2D
import platform.Metal.MTLStorageModeShared
import platform.Metal.MTLTextureDescriptor
import platform.Metal.MTLTextureProtocol
import platform.Metal.MTLTextureUsageRenderTarget
import platform.Metal.MTLTextureUsageShaderRead

internal actual val platformReduceExitRouteBlur: Boolean = false

internal actual val platformUseVeiledAppBarBackdrop: Boolean = true

@OptIn(ExperimentalForeignApi::class)
private object IosMetalSnapshotter {
    private class CachedTarget(
        val surface: Surface,
        val sharedTexture: MTLTextureProtocol?,
        val backendRT: BackendRenderTarget?,
    ) {
        fun close() {
            surface.close()
            backendRT?.close()
        }
    }

    private val device: MTLDeviceProtocol? by lazy(LazyThreadSafetyMode.NONE) {
        MTLCreateSystemDefaultDevice()
    }

    private val context: DirectContext? by lazy(LazyThreadSafetyMode.NONE) {
        val dev = device ?: return@lazy null
        val queue = dev.newCommandQueue() ?: return@lazy null
        runCatching { DirectContext.makeMetal(dev.objcPtr(), queue.objcPtr()) }.getOrNull()
    }

    private val drawScope = CanvasDrawScope()
    private val cachedTargets = LinkedHashMap<Long, CachedTarget>(6)

    private const val MAX_LONG_EDGE_PX = 3072

    fun warmup() {
        val ctx = context ?: return
        val target = createTarget(ctx, 64, 64) ?: return
        val paint = Paint()
        var sampleImg: Image? = null
        try {
            val canvas = target.surface.canvas
            canvas.clear(Color.TRANSPARENT)
            paint.color = Color.WHITE
            canvas.drawRect(Rect.makeXYWH(8f, 8f, 48f, 48f), paint)
            canvas.drawRRect(RRect.makeXYWH(10f, 10f, 44f, 44f, 12f), paint)
            val sampleInfo = ImageInfo(ColorInfo(ColorType.BGRA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB), 16, 16)
            val sampleBytes = ByteArray(16 * 16 * 4) { 0xFF.toByte() }
            sampleImg = Image.makeRaster(sampleInfo, sampleBytes, 16 * 4)
            canvas.drawImageRect(
                image = sampleImg,
                src = Rect.makeXYWH(0f, 0f, 16f, 16f),
                dst = Rect.makeXYWH(6f, 6f, 36f, 36f),
                samplingMode = SamplingMode.LINEAR,
                paint = paint,
                strict = false,
            )
            paint.imageFilter = ImageFilter.makeBlur(4f, 4f, FilterTileMode.CLAMP, null, null)
            canvas.drawRect(Rect.makeXYWH(12f, 12f, 40f, 40f), paint)
            target.surface.flushAndSubmit(syncCpu = false)
        } finally {
            sampleImg?.close()
            paint.close()
            target.close()
        }
    }

    private fun createTarget(ctx: DirectContext, w: Int, h: Int): CachedTarget? {
        val dev = device
        if (dev != null) {
            val shared = runCatching {
                val desc = MTLTextureDescriptor.texture2DDescriptorWithPixelFormat(
                    pixelFormat = MTLPixelFormatBGRA8Unorm,
                    width = w.toULong(),
                    height = h.toULong(),
                    mipmapped = false,
                )
                desc.storageMode = MTLStorageModeShared
                desc.usage = MTLTextureUsageRenderTarget or MTLTextureUsageShaderRead
                val tex = dev.newTextureWithDescriptor(desc) ?: return@runCatching null
                val rt = BackendRenderTarget.makeMetal(w, h, tex.objcPtr())
                val surf = Surface.makeFromBackendRenderTarget(
                    context = ctx,
                    rt = rt,
                    origin = SurfaceOrigin.TOP_LEFT,
                    colorFormat = SurfaceColorFormat.BGRA_8888,
                    colorSpace = ColorSpace.sRGB,
                    surfaceProps = null,
                )
                if (surf == null) {
                    rt.close()
                    null
                } else {
                    CachedTarget(surface = surf, sharedTexture = tex, backendRT = rt)
                }
            }.getOrNull()
            if (shared != null) return shared
        }
        val fallbackInfo = ImageInfo(ColorInfo(ColorType.N32, ColorAlphaType.PREMUL, ColorSpace.sRGB), w, h)
        val fallbackSurface = runCatching {
            Surface.makeRenderTarget(ctx, budgeted = true, imageInfo = fallbackInfo)
        }.getOrNull() ?: return null
        return CachedTarget(surface = fallbackSurface, sharedTexture = null, backendRT = null)
    }

    private fun obtainTarget(ctx: DirectContext, w: Int, h: Int): CachedTarget? {
        val key = (w.toLong() shl 32) or (h.toLong() and 0xFFFFFFFFL)
        cachedTargets[key]?.let { return it }
        if (cachedTargets.size >= 6) {
            val oldestKey = cachedTargets.keys.first()
            cachedTargets.remove(oldestKey)?.close()
        }
        val created = createTarget(ctx, w, h) ?: return null
        cachedTargets[key] = created
        return created
    }

    private fun evictTarget(w: Int, h: Int) {
        val key = (w.toLong() shl 32) or (h.toLong() and 0xFFFFFFFFL)
        cachedTargets.remove(key)?.close()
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
        val target = obtainTarget(ctx, w, h) ?: return null
        val surface = target.surface
        val sharedTexture = target.sharedTexture
        val colorType = if (sharedTexture != null) ColorType.BGRA_8888 else ColorType.N32
        val imageInfo = ImageInfo(ColorInfo(colorType, ColorAlphaType.PREMUL, ColorSpace.sRGB), w, h)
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
            if (!bitmap.allocPixelsFlags(imageInfo, zeroPixels = false)) {
                bitmap.close()
                return null
            }
            val copied = if (sharedTexture != null) {
                val pixmap = bitmap.peekPixels()
                val dstPtr = pixmap?.let { interpretCPointer<ByteVar>(it.addr) }
                if (pixmap != null && dstPtr != null) {
                    sharedTexture.getBytes(
                        pixelBytes = dstPtr,
                        bytesPerRow = pixmap.rowBytes.toULong(),
                        fromRegion = MTLRegionMake2D(0uL, 0uL, w.toULong(), h.toULong()),
                        mipmapLevel = 0uL,
                    )
                    true
                } else {
                    surface.readPixels(bitmap, 0, 0)
                }
            } else {
                surface.readPixels(bitmap, 0, 0)
            }
            if (!copied) {
                bitmap.close()
                return null
            }
            bitmap.setImmutable()
            bitmap.asComposeImageBitmap()
        } catch (_: Throwable) {
            evictTarget(w, h)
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
