package erl.bilico.platform

import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.isOriginal
import coil3.size.pxOrElse
import erl.bilico.data.network.BiliClient
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.SamplingMode

private val DownscaleSampling: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

private class LinearSkiaImageDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {

    override suspend fun decode(): DecodeResult {
        val bytes = source.source().use { it.readByteArray() }
        val image = Image.makeFromEncoded(bytes)
        val bitmap: Bitmap
        val isSampled: Boolean
        try {
            val srcWidth = image.width
            val srcHeight = image.height
            if (srcWidth <= 0 || srcHeight <= 0) error("Invalid image dimensions: ${srcWidth}x$srcHeight")
            var dstWidth = if (options.size.isOriginal) {
                srcWidth
            } else {
                options.size.width.pxOrElse {
                    if (options.scale == Scale.FILL) Int.MIN_VALUE else Int.MAX_VALUE
                }
            }
            var dstHeight = if (options.size.isOriginal) {
                srcHeight
            } else {
                options.size.height.pxOrElse {
                    if (options.scale == Scale.FILL) Int.MIN_VALUE else Int.MAX_VALUE
                }
            }
            val maxSize = options.maxBitmapSize
            val maxW = maxSize.width
            val maxH = maxSize.height
            if (maxW is Dimension.Pixels && dstWidth != Int.MIN_VALUE && dstWidth != Int.MAX_VALUE) {
                dstWidth = dstWidth.coerceAtMost(maxW.px)
            }
            if (maxH is Dimension.Pixels && dstHeight != Int.MIN_VALUE && dstHeight != Int.MAX_VALUE) {
                dstHeight = dstHeight.coerceAtMost(maxH.px)
            }

            val widthPercent = dstWidth / srcWidth.toDouble()
            val heightPercent = dstHeight / srcHeight.toDouble()
            var multiplier = when (options.scale) {
                Scale.FILL -> maxOf(widthPercent, heightPercent)
                Scale.FIT -> minOf(widthPercent, heightPercent)
            }
            if (maxW is Dimension.Pixels) {
                multiplier = multiplier.coerceAtMost(maxW.px / srcWidth.toDouble())
            }
            if (maxH is Dimension.Pixels) {
                multiplier = multiplier.coerceAtMost(maxH.px / srcHeight.toDouble())
            }
            if (options.precision == Precision.INEXACT) {
                multiplier = multiplier.coerceAtMost(1.0)
            }

            val outWidth = (multiplier * srcWidth).toInt().coerceAtLeast(1)
            val outHeight = (multiplier * srcHeight).toInt().coerceAtLeast(1)
            val samplingMode = when {
                outWidth == srcWidth && outHeight == srcHeight -> SamplingMode.DEFAULT
                outWidth < srcWidth || outHeight < srcHeight -> DownscaleSampling
                else -> SamplingMode.LINEAR
            }

            bitmap = Bitmap()
            bitmap.allocN32Pixels(outWidth, outHeight)
            val canvas = Canvas(bitmap)
            try {
                canvas.drawImageRect(
                    image = image,
                    srcLeft = 0f,
                    srcTop = 0f,
                    srcRight = srcWidth.toFloat(),
                    srcBottom = srcHeight.toFloat(),
                    dstLeft = 0f,
                    dstTop = 0f,
                    dstRight = outWidth.toFloat(),
                    dstBottom = outHeight.toFloat(),
                    samplingMode = samplingMode,
                    paint = null,
                    strict = false,
                )
            } finally {
                canvas.close()
            }
            bitmap.setImmutable()
            isSampled = outWidth < srcWidth || outHeight < srcHeight
        } finally {
            image.close()
        }
        return DecodeResult(
            image = bitmap.asImage(),
            isSampled = isSampled,
        )
    }

    class Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder = LinearSkiaImageDecoder(result.source, options)
    }
}

@OptIn(ExperimentalCoilApi::class)
actual fun ImageLoader.Builder.configurePlatformImageLoader(client: BiliClient): ImageLoader.Builder =
    components {
        add(KtorNetworkFetcherFactory(client.http))
        add(LinearSkiaImageDecoder.Factory())
    }
