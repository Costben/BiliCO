package erl.bilico.feature.message

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.ImSessionUi
import erl.bilico.data.model.MessageCursor
import erl.bilico.data.model.MessageEntry
import erl.bilico.data.model.MessageKind
import erl.bilico.data.model.MessagePage
import erl.bilico.platform.KeyValueStore
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.ioDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 离开消息页后留下的各分类内容。再次进入先原样显示，后台静默拉第一页，
 * 只有真正多出来的条目才播插入动画。内存里一份，同时落盘，杀进程重开也能秒出；换账号就作废。
 */
internal object MessageCache {
    @Serializable
    class KindSnapshot(val items: List<MessageEntry>, val cursor: MessageCursor? = null, val isEnd: Boolean = false)

    @Serializable
    class SessionSnapshot(val sessions: List<ImSessionUi>, val endTs: Long? = null, val isEnd: Boolean = false)

    private var ownerMid: Long = -1L
    private var persistedMid: Long = -1L
    private val kinds = mutableMapOf<MessageKind, KindSnapshot>()
    private var sessions: SessionSnapshot? = null

    private var store: KeyValueStore? = null
    private val json = Json { ignoreUnknownKeys = true }
    private val io = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val writeLock = Mutex()
    private val attachLock = Mutex()
    @Volatile
    private var attached = false

    fun isAttached(): Boolean = attached

    fun preloadAsync(context: PlatformContext) {
        if (attached) return
        io.launch { attachAsync(context) }
    }

    suspend fun attachAsync(context: PlatformContext) {
        if (attached) return
        attachLock.withLock {
            if (attached) return
            val loaded = withContext(ioDispatcher) {
                val kv = KeyValueStore(context, STORE_NAME)
                val mid = kv.getLong(KEY_MID, -1L)
                if (mid < 0L) {
                    Triple(kv, -1L, Pair(emptyMap<MessageKind, KindSnapshot>(), null as SessionSnapshot?))
                } else {
                    val decodedKinds = buildMap {
                        MESSAGE_KINDS.forEach { kind ->
                            kv.getString(kindKey(kind))
                                ?.let { runCatching { json.decodeFromString<KindSnapshot>(it) }.getOrNull() }
                                ?.let { put(kind, it) }
                        }
                    }
                    val decodedSessions = kv.getString(KEY_SESSIONS)
                        ?.let { runCatching { json.decodeFromString<SessionSnapshot>(it) }.getOrNull() }
                    Triple(kv, mid, Pair(decodedKinds, decodedSessions))
                }
            }
            withContext(Dispatchers.Main.immediate) {
                if (!attached) {
                    store = loaded.first
                    if (loaded.second >= 0L && ownerMid < 0L) {
                        ownerMid = loaded.second
                        persistedMid = loaded.second
                        kinds.putAll(loaded.third.first)
                        sessions = loaded.third.second
                    }
                    attached = true
                }
            }
        }
    }

    /** 第一次用时把上次落盘的内容读回内存；之后再调是空操作。 */
    fun attach(context: PlatformContext) {
        if (attached) return
        val kv = KeyValueStore(context, STORE_NAME)
        store = kv
        val mid = kv.getLong(KEY_MID, -1L)
        if (mid >= 0L && ownerMid < 0L) {
            ownerMid = mid
            persistedMid = mid
            MESSAGE_KINDS.forEach { kind ->
                kv.getString(kindKey(kind))
                    ?.let { runCatching { json.decodeFromString<KindSnapshot>(it) }.getOrNull() }
                    ?.let { kinds[kind] = it }
            }
            sessions = kv.getString(KEY_SESSIONS)
                ?.let { runCatching { json.decodeFromString<SessionSnapshot>(it) }.getOrNull() }
        }
        attached = true
    }

    fun kind(mid: Long, kind: MessageKind): KindSnapshot? = if (mid == ownerMid) kinds[kind] else null

    fun sessions(mid: Long): SessionSnapshot? = if (mid == ownerMid) sessions else null

    fun putKind(mid: Long, kind: MessageKind, snapshot: KindSnapshot) {
        claim(mid)
        kinds[kind] = snapshot
        persist { kv -> kv.putString(kindKey(kind), json.encodeToString(KindSnapshot.serializer(), snapshot)) }
    }

    fun putSessions(mid: Long, snapshot: SessionSnapshot) {
        claim(mid)
        sessions = snapshot
        persist { kv -> kv.putString(KEY_SESSIONS, json.encodeToString(SessionSnapshot.serializer(), snapshot)) }
    }

    private fun claim(mid: Long) {
        if (mid == ownerMid) return
        ownerMid = mid
        kinds.clear()
        sessions = null
    }

    private fun persist(write: (KeyValueStore) -> Unit) {
        val kv = store ?: return
        val mid = ownerMid
        io.launch {
            writeLock.withLock {
                runCatching {
                    // C10: 首次写入或切换账号时先同步账号主键，避免落盘记录留在 mid=-1 下次启动失效。
                    if (persistedMid != mid) {
                        MessageKind.entries.forEach { kv.remove(kindKey(it)) }
                        kv.remove(KEY_SESSIONS)
                        kv.putLong(KEY_MID, mid)
                        persistedMid = mid
                    }
                    write(kv)
                }
            }
        }
    }

    private fun kindKey(kind: MessageKind) = "kind_${kind.name}"
    private const val STORE_NAME = "bilico_message_cache"
    private const val KEY_MID = "mid"
    private const val KEY_SESSIONS = "sessions"
}

internal class MergedPage(val items: List<MessageEntry>, val cursor: MessageCursor?, val isEnd: Boolean)

/**
 * 把新拉到的第一页并进已有列表。
 * 新页和旧列表接得上：新页在前，旧列表里没出现在新页的接在后面，游标沿用旧的（翻页进度不丢）；
 * 新页已经盖住旧列表末尾，或者完全接不上（中间断档）：直接换成新页。
 */
internal fun mergeFirstPage(
    old: List<MessageEntry>,
    oldCursor: MessageCursor?,
    oldIsEnd: Boolean,
    page: MessagePage,
): MergedPage {
    val freshKeys = page.items.mapTo(HashSet()) { it.key }
    val overlaps = old.any { it.key in freshKeys }
    if (old.isEmpty() || !overlaps || old.last().key in freshKeys) {
        return MergedPage(page.items, page.cursor, page.isEnd || page.items.isEmpty())
    }
    return MergedPage(page.items + old.filter { it.key !in freshKeys }, oldCursor, oldIsEnd)
}

/**
 * 新条目入场：从上方错峰落下，带一点回弹，同时淡入、轻微放大。
 * [order] 是它在这批新条目里的序号，小于 0 表示不是新条目；[played] 记已经播过的，滑出屏幕再回来不重播。
 */
@Composable
internal fun Modifier.freshDropIn(key: Any, order: Int, played: MutableSet<Any>): Modifier {
    val progress = remember(key) { Animatable(if (order >= 0 && key !in played) 0f else 1f) }
    LaunchedEffect(key) {
        if (progress.value < 1f) {
            played += key
            delay(order.coerceAtMost(MAX_STAGGERED) * STAGGER_MS)
            progress.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 380f))
        }
    }
    val dropPx = with(LocalDensity.current) { 26.dp.toPx() }
    return graphicsLayer {
        val p = progress.value
        alpha = (p * 1.6f).coerceIn(0f, 1f)
        translationY = (1f - p) * -dropPx
        val s = 0.93f + 0.07f * p
        scaleX = s
        scaleY = s
    }
}

private const val STAGGER_MS = 90L
private const val MAX_STAGGERED = 6

/**
 * 列表停在最顶上时有新条目插到前面，让新条目露出来，而不是被列表按 key 锚在旧的第一条上藏到视口外。
 * 用户已经往下滑了就不管，阅读位置保持不动。
 */
@Composable
internal fun KeepTopOnInsert(listState: LazyListState, firstKey: Any?) {
    val last = remember { arrayOf(firstKey) }
    if (firstKey != last[0]) {
        if (last[0] != null && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            listState.requestScrollToItem(0)
        }
        last[0] = firstKey
    }
}

internal val MESSAGE_KINDS = listOf(MessageKind.REPLY, MessageKind.AT, MessageKind.LIKE, MessageKind.SYSTEM)
