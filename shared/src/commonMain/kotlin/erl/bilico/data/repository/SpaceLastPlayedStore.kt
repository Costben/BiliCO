package erl.bilico.data.repository

import erl.bilico.platform.KeyValueStore
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.currentTimeMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 某位 UP 主空间下最近一次播放的视频记录，用于「一键定位上次播放视频」。 */
@Serializable
data class SpaceLastPlayedVideo(
    val mid: Long,
    val bvid: String,
    val title: String = "",
    val progressSec: Int = 0,
    val playedAtMs: Long = 0L,
)

internal const val SPACE_LAST_PLAYED_MAX_ENTRIES = 200

/** 插入或更新某位 UP 主的最近播放记录，按时间倒序保留最新 [maxEntries] 条。 */
internal fun upsertSpaceLastPlayed(
    records: List<SpaceLastPlayedVideo>,
    entry: SpaceLastPlayedVideo,
    maxEntries: Int = SPACE_LAST_PLAYED_MAX_ENTRIES,
): List<SpaceLastPlayedVideo> {
    if (entry.mid <= 0L || entry.bvid.isBlank()) return records
    val filtered = records.filterNot { it.mid == entry.mid }
    return (listOf(entry) + filtered)
        .sortedByDescending { it.playedAtMs }
        .take(maxEntries.coerceAtLeast(1))
}

class SpaceLastPlayedStore(
    context: PlatformContext,
) {
    private val kv = KeyValueStore(context, STORE_NAME)
    private val json = Json { ignoreUnknownKeys = true }

    private val _records = MutableStateFlow(loadAll())
    val records: StateFlow<Map<Long, SpaceLastPlayedVideo>> = _records.asStateFlow()

    fun get(mid: Long): SpaceLastPlayedVideo? = _records.value[mid]

    fun record(
        mid: Long,
        bvid: String,
        title: String,
        progressSec: Int = 0,
        playedAtMs: Long = currentTimeMillis(),
    ) {
        if (mid <= 0L || bvid.isBlank()) return
        val existing = _records.value[mid]
        val resolvedProgress = if (progressSec > 0) {
            progressSec
        } else if (existing?.bvid == bvid) {
            existing.progressSec
        } else {
            0
        }
        val entry = SpaceLastPlayedVideo(
            mid = mid,
            bvid = bvid,
            title = title.ifBlank { if (existing?.bvid == bvid) existing.title else "" },
            progressSec = resolvedProgress.coerceAtLeast(0),
            playedAtMs = playedAtMs,
        )
        commit(entry)
    }

    fun updateProgress(
        mid: Long,
        bvid: String,
        progressSec: Int,
        playedAtMs: Long = currentTimeMillis(),
    ) {
        if (mid <= 0L || bvid.isBlank() || progressSec <= 0) return
        val existing = _records.value[mid]
        if (existing != null && existing.bvid != bvid) return
        val entry = SpaceLastPlayedVideo(
            mid = mid,
            bvid = bvid,
            title = existing?.title.orEmpty(),
            progressSec = progressSec,
            playedAtMs = maxOf(playedAtMs, existing?.playedAtMs ?: 0L),
        )
        commit(entry)
    }

    private fun commit(entry: SpaceLastPlayedVideo) {
        val nextList = upsertSpaceLastPlayed(_records.value.values.toList(), entry)
        _records.value = nextList.associateBy { it.mid }
        runCatching {
            kv.putString(KEY_RECORDS, json.encodeToString(nextList))
        }
    }

    private fun loadAll(): Map<Long, SpaceLastPlayedVideo> {
        val raw = kv.getString(KEY_RECORDS) ?: return emptyMap()
        return runCatching {
            json.decodeFromString<List<SpaceLastPlayedVideo>>(raw)
                .filter { it.mid > 0L && it.bvid.isNotBlank() }
                .associateBy { it.mid }
        }.getOrDefault(emptyMap())
    }

    private companion object {
        const val STORE_NAME = "space_last_played"
        const val KEY_RECORDS = "records_v1"
    }
}
