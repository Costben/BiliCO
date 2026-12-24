package erl.bilico.feature.dynamic

import erl.bilico.data.network.BiliClient
import erl.bilico.data.repository.CdnOption
import erl.bilico.data.repository.LiveRepository
import erl.bilico.data.repository.PlaybackCdn
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.ioDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface DynamicPreviewTarget {
    val cacheKey: String

    data class Video(val bvid: String) : DynamicPreviewTarget {
        override val cacheKey: String get() = "v:$bvid"
    }

    data class Live(val roomId: Long) : DynamicPreviewTarget {
        override val cacheKey: String get() = "l:$roomId"
    }
}

internal data class DynamicPreviewMedia(
    val target: DynamicPreviewTarget,
    val videoUrl: String,
    val audioUrl: String? = null,
    val headers: Map<String, String>,
    val isLive: Boolean = false,
)

/**
 * 动态页静音预览流解析器：
 * - 视频：优先请求 480P 单文件 MP4（fnval=1），起播快且无需双路音画同步；
 * - 直播：优先选择 HLS（.m3u8）线路，兼容 Android / iOS 双端原生播放；
 * - 内置 LRU 缓存、失败冷却和同目标请求合并，避免来回滑动重复打接口。
 */
internal class DynamicPreviewResolver(
    private val client: BiliClient,
    private val liveRepository: LiveRepository,
) {
    private data class CacheEntry(
        val media: DynamicPreviewMedia?,
        val expiresAtMs: Long,
    )

    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, CacheEntry>(CAPACITY)
    private val inFlight = HashMap<String, Deferred<DynamicPreviewMedia?>>()

    suspend fun resolve(target: DynamicPreviewTarget, cdn: CdnOption = CdnOption.Auto): DynamicPreviewMedia? {
        val key = target.cacheKey
        when (target) {
            is DynamicPreviewTarget.Video -> if (target.bvid.isBlank()) return null
            is DynamicPreviewTarget.Live -> if (target.roomId <= 0L) return null
        }
        val now = currentTimeMillis()
        mutex.withLock {
            val cached = cache[key]
            if (cached != null && now < cached.expiresAtMs) {
                cache.remove(key)
                cache[key] = cached
                return cached.media
            }
            if (cached != null) cache.remove(key)
        }
        return coroutineScope {
            val deferred = mutex.withLock {
                inFlight[key]?.let { return@withLock it }
                async(ioDispatcher) {
                    try {
                        when (target) {
                            is DynamicPreviewTarget.Video -> fetchVideoPreview(target, cdn)
                            is DynamicPreviewTarget.Live -> fetchLivePreview(target)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                }.also { created ->
                    inFlight[key] = created
                }
            }
            try {
                val result = deferred.await()
                val ttl = when {
                    result == null -> FAILURE_COOLDOWN_MS
                    target is DynamicPreviewTarget.Live -> LIVE_SUCCESS_TTL_MS
                    else -> VIDEO_SUCCESS_TTL_MS
                }
                mutex.withLock {
                    cache[key] = CacheEntry(result, currentTimeMillis() + ttl)
                    while (cache.size > CAPACITY) {
                        val oldestKey = cache.keys.firstOrNull() ?: break
                        cache.remove(oldestKey)
                    }
                    if (inFlight[key] === deferred) inFlight.remove(key)
                }
                result
            } catch (t: Throwable) {
                mutex.withLock {
                    if (inFlight[key] === deferred) inFlight.remove(key)
                }
                throw t
            }
        }
    }

    private suspend fun fetchVideoPreview(
        target: DynamicPreviewTarget.Video,
        cdn: CdnOption,
    ): DynamicPreviewMedia? = withContext(ioDispatcher) {
        val bvid = target.bvid
        client.buvid.ensure()
        val infoResp = client.api.videoInfo(bvid)
        val info = infoResp.data ?: return@withContext null
        val cid = info.cid.takeIf { it > 0L } ?: info.pages.firstOrNull()?.cid ?: return@withContext null
        val headers = client.mediaRequestHeaders(bvid)

        val mp4Params = mapOf(
            "bvid" to bvid,
            "cid" to cid.toString(),
            "qn" to VIDEO_PREVIEW_QUALITY.toString(),
            "fnval" to "1",
            "fnver" to "0",
            "platform" to "html5",
            "high_quality" to "1",
            "try_look" to "1",
        )
        val legacy = runCatching { client.api.playUrlLegacy(mp4Params) }.getOrNull()
        val durl = legacy?.takeIf { it.code == 0 }?.data?.durl?.firstOrNull()
        if (durl != null && durl.url.isNotBlank()) {
            val picked = PlaybackCdn.candidates(listOf(durl.url) + durl.backupUrl.orEmpty(), cdn)
                .firstOrNull()
                ?: durl.url
            return@withContext DynamicPreviewMedia(
                target = target,
                videoUrl = picked,
                audioUrl = null,
                headers = headers,
                isLive = false,
            )
        }
        null
    }

    private suspend fun fetchLivePreview(
        target: DynamicPreviewTarget.Live,
    ): DynamicPreviewMedia? = withContext(ioDispatcher) {
        val playback = liveRepository.playback(
            roomId = target.roomId,
            qn = LIVE_PREVIEW_QUALITY,
        ).getOrNull() ?: return@withContext null
        val candidate = playback.candidates.firstOrNull { it.isHls }
            ?: return@withContext null
        DynamicPreviewMedia(
            target = target,
            videoUrl = candidate.url,
            audioUrl = null,
            headers = client.liveStreamHeaders(),
            isLive = true,
        )
    }

    private companion object {
        const val VIDEO_PREVIEW_QUALITY = 32
        const val LIVE_PREVIEW_QUALITY = 150
        const val CAPACITY = 64
        const val VIDEO_SUCCESS_TTL_MS = 20 * 60 * 1000L
        const val LIVE_SUCCESS_TTL_MS = 5 * 60 * 1000L
        const val FAILURE_COOLDOWN_MS = 60 * 1000L
    }
}
