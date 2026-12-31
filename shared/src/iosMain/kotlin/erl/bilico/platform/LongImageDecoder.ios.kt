package erl.bilico.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import coil3.PlatformContext as CoilPlatformContext
import coil3.SingletonImageLoader
import erl.bilico.data.network.BiliClient
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.SamplingMode
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

private const val LONG_IMAGE_CACHE_MAX_BYTES = 64L * 1024L * 1024L
private val TrilinearSampling: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

internal actual class LongImageSource(
    private val image: Image,
) {
    actual val width: Int = image.width
    actual val height: Int = image.height

    private val mutex = Mutex()
    @kotlin.concurrent.Volatile
    private var closed = false
    private var imageReleased = false

    actual suspend fun decodeTile(
        srcTop: Int,
        srcBottom: Int,
        outWidth: Int,
        outHeight: Int,
    ): ImageBitmap? = withContext(ioDispatcher) {
        mutex.withLock {
            if (closed || srcBottom <= srcTop || outWidth <= 0 || outHeight <= 0) {
                releaseIfClosedLocked()
                return@withLock null
            }
            val srcHeight = srcBottom - srcTop
            val samplingMode = when {
                outWidth == width && outHeight == srcHeight -> SamplingMode.DEFAULT
                outWidth < width || outHeight < srcHeight -> TrilinearSampling
                else -> SamplingMode.LINEAR
            }
            val bitmap = Bitmap()
            bitmap.allocN32Pixels(outWidth, outHeight)
            try {
                val canvas = Canvas(bitmap)
                try {
                    canvas.drawImageRect(
                        image = image,
                        srcLeft = 0f,
                        srcTop = srcTop.toFloat(),
                        srcRight = width.toFloat(),
                        srcBottom = srcBottom.toFloat(),
                        dstLeft = 0f,
                        dstTop = 0f,
                        dstRight = outWidth.toFloat(),
                        dstBottom = outHeight.toFloat(),
                        samplingMode = samplingMode,
                        paint = null,
                        strict = true,
                    )
                } finally {
                    canvas.close()
                }
                bitmap.setImmutable()
                bitmap.asComposeImageBitmap()
            } catch (_: Throwable) {
                bitmap.close()
                null
            } finally {
                releaseIfClosedLocked()
            }
        }
    }

    private fun releaseIfClosedLocked() {
        if (!closed || imageReleased) return
        imageReleased = true
        runCatching { image.close() }
    }

    actual fun close() {
        if (closed) return
        closed = true
        if (mutex.tryLock()) {
            try {
                releaseIfClosedLocked()
            } finally {
                mutex.unlock()
            }
        }
    }
}

internal actual suspend fun openLongImageSource(
    url: String,
    platformContext: PlatformContext,
    coilContext: CoilPlatformContext,
    biliClient: BiliClient?,
): LongImageSource? = withContext(ioDispatcher) {
    if (!url.startsWith("https://") && !url.startsWith("http://")) return@withContext null

    val diskCache = runCatching { SingletonImageLoader.get(coilContext).diskCache }.getOrNull()
    val snapshotBytes = runCatching {
        diskCache?.openSnapshot(url)?.use { snapshot ->
            diskCache.fileSystem.read(snapshot.data) { readByteArray() }
        }
    }.getOrNull()

    val bytes = snapshotBytes
        ?: readCachedBytes(url)
        ?: runCatching { biliClient?.fetchBytes(url) }.getOrNull()?.also { fetched ->
            if (fetched.isNotEmpty()) writeCachedBytes(url, fetched)
        }
        ?: return@withContext null

    if (bytes.isEmpty() || isGifBytes(bytes)) return@withContext null

    val image = runCatching { Image.makeFromEncoded(bytes) }.getOrNull() ?: return@withContext null
    if (!shouldUseLongImageTiles(image.width, image.height)) {
        image.close()
        return@withContext null
    }
    LongImageSource(image)
}

@OptIn(ExperimentalForeignApi::class)
private fun longImageCacheDirPath(): String {
    val path = "${imageCacheDirectoryPath()}_long_tiles"
    NSFileManager.defaultManager.createDirectoryAtPath(
        path = path,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    return path
}

private fun urlCacheFileName(url: String): String {
    var h1 = -3750763034362895579L
    var h2 = 0x100000001b3L
    for (ch in url) {
        h1 = (h1 xor ch.code.toLong()) * 1099511628211L
        h2 = (h2 * 31L) + ch.code.toLong()
    }
    return "${h1.toULong().toString(16)}_${h2.toULong().toString(16)}_${url.length}"
}

@OptIn(ExperimentalForeignApi::class)
private fun readCachedBytes(url: String): ByteArray? = runCatching {
    val path = "${longImageCacheDirPath()}/${urlCacheFileName(url)}"
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(path)) return@runCatching null
    val data = NSData.dataWithContentsOfFile(path) ?: return@runCatching null
    val length = data.length.toInt()
    if (length <= 0) return@runCatching null
    fm.setAttributes(
        attributes = mapOf<Any?, Any?>(NSFileModificationDate to NSDate()),
        ofItemAtPath = path,
        error = null,
    )
    val dataBytes = data.bytes ?: return@runCatching null
    val bytes = ByteArray(length)
    bytes.usePinned { pinned ->
        platform.posix.memcpy(pinned.addressOf(0), dataBytes, data.length)
    }
    bytes
}.getOrNull()

@OptIn(ExperimentalForeignApi::class)
private fun writeCachedBytes(url: String, bytes: ByteArray) {
    runCatching {
        val dir = longImageCacheDirPath()
        val target = "$dir/${urlCacheFileName(url)}"
        val data = bytes.usePinned { pinned ->
            NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong())
        }
        data.writeToFile(target, atomically = true)
        trimLongImageCache(dir, keepName = urlCacheFileName(url))
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun trimLongImageCache(dir: String, keepName: String) {
    val fm = NSFileManager.defaultManager
    val names = fm.contentsOfDirectoryAtPath(dir, error = null)
        ?.mapNotNull { it as? String }
        ?: return
    data class Entry(val name: String, val path: String, val size: Long, val mtime: Double)
    val entries = names.mapNotNull { name ->
        val path = "$dir/$name"
        val attrs = fm.attributesOfItemAtPath(path, error = null) ?: return@mapNotNull null
        val size = (attrs[platform.Foundation.NSFileSize] as? Number)?.toLong() ?: 0L
        val mtime = (attrs[NSFileModificationDate] as? NSDate)?.timeIntervalSince1970 ?: 0.0
        Entry(name, path, size, mtime)
    }
    var total = entries.sumOf { it.size }
    if (total <= LONG_IMAGE_CACHE_MAX_BYTES) return
    entries.filter { it.name != keepName }
        .sortedBy { it.mtime }
        .forEach { entry ->
            if (total <= LONG_IMAGE_CACHE_MAX_BYTES) return
            if (fm.removeItemAtPath(entry.path, error = null)) {
                total -= entry.size
            }
        }
}

private fun isGifBytes(bytes: ByteArray): Boolean =
    bytes.size >= 6 &&
        bytes[0] == 'G'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() &&
        bytes[3] == '8'.code.toByte() &&
        (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
        bytes[5] == 'a'.code.toByte()
