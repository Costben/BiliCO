package erl.bilico.feature.feed

import erl.bilico.data.model.FeedVideo
import erl.bilico.platform.KeyValueStore
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.ioDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 推荐流落盘缓存：按推荐源各存一份最前面的若干条，下次打开先摆出来不转圈。
 * 记下是哪个账号存的，换了账号就不用。
 */
internal object FeedCache {
    @Serializable
    private class Snapshot(val mid: Long, val items: List<FeedVideo>)

    private var store: KeyValueStore? = null
    private val json = Json { ignoreUnknownKeys = true }
    private val io = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val writeLock = Mutex()

    fun attach(context: PlatformContext) {
        if (store == null) store = KeyValueStore(context, STORE_NAME)
    }

    fun load(mid: Long, source: Int): List<FeedVideo>? {
        val raw = store?.getString(key(source)) ?: return null
        val snap = runCatching { json.decodeFromString(Snapshot.serializer(), raw) }.getOrNull() ?: return null
        return snap.items.takeIf { snap.mid == mid && it.isNotEmpty() }
    }

    fun save(mid: Long, source: Int, items: List<FeedVideo>) {
        val kv = store ?: return
        if (items.isEmpty()) return
        val snapshot = Snapshot(mid, items.take(MAX_ITEMS))
        io.launch {
            writeLock.withLock {
                runCatching { kv.putString(key(source), json.encodeToString(Snapshot.serializer(), snapshot)) }
            }
        }
    }

    private fun key(source: Int) = "feed_$source"
    private const val STORE_NAME = "bilico_feed_cache"
    private const val MAX_ITEMS = 60
}
