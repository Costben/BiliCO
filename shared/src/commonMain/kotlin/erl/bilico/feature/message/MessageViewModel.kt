package erl.bilico.feature.message

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import erl.bilico.data.model.ImSessionUi
import erl.bilico.data.model.MessageCursor
import erl.bilico.data.model.MessageEntry
import erl.bilico.data.model.MessageJumpTarget
import erl.bilico.data.model.MessageKind
import erl.bilico.data.model.MessageUnreadSummary
import erl.bilico.data.repository.ImRepository
import erl.bilico.data.repository.MessageRepository
import erl.bilico.data.session.SessionRepository
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.currentTimeMillis
import erl.bilico.ui.Route
import erl.bilico.ui.components.awaitChoreographyAndSpin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 单个通知消息分类的一页内容；各分类各自独立，左右滑动互不打断。 */
data class MessageKindState(
    val items: List<MessageEntry> = emptyList(),
    val highlightedKeys: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isEnd: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    /** 已有内容在显示、后台正在静默拉新。 */
    val isRefreshing: Boolean = false,
    /** 是否由用户手动下拉刷新触发；仅下拉刷新驱动下拉转圈，不随进页静默刷新弹出。 */
    val isPullRefreshing: Boolean = false,
    /** 最近一次静默刷新多出来的条目，按出现顺序；界面据此播插入动画。 */
    val freshKeys: List<String> = emptyList(),
)

data class MessageUiState(
    val kinds: Map<MessageKind, MessageKindState> = emptyMap(),
    val unread: MessageUnreadSummary = MessageUnreadSummary(),
    // 私信会话
    val sessions: List<ImSessionUi> = emptyList(),
    val isSessionsLoading: Boolean = false,
    val isSessionsLoadingMore: Boolean = false,
    val isSessionsEnd: Boolean = false,
    val sessionsLoaded: Boolean = false,
    val sessionsEndTs: Long? = null,
    val sessionsError: String? = null,
    val isSessionsRefreshing: Boolean = false,
    val isSessionsPullRefreshing: Boolean = false,
    val freshSessionIds: List<Long> = emptyList(),
    /** C10: 缓存读盘/还原是否已完成，决定首次空列表是否显示骨架屏。 */
    val cacheRestored: Boolean = false,
) {
    fun of(kind: MessageKind): MessageKindState = kinds[kind] ?: MessageKindState()
}

class MessageViewModel(
    private val repository: MessageRepository,
    private val imRepository: ImRepository,
    private val session: SessionRepository,
    private val context: PlatformContext,
) : ViewModel() {

    private val initialUnread = repository.unread.value
    val initialKind: MessageKind = initialUnread.preferredInitialKind()

    private val _state = MutableStateFlow(MessageUiState(unread = initialUnread))
    val state: StateFlow<MessageUiState> = _state.asStateFlow()

    private val pendingHighlightCounts = MESSAGE_KINDS.associateWith { initialUnread.countOf(it) }.toMutableMap()

    private val cursors = mutableMapOf<MessageKind, MessageCursor?>()
    private val loading = mutableSetOf<MessageKind>()
    private val activePullWaiters = mutableMapOf<MessageKind, suspend () -> Unit>()
    /** 这次停留期间已经静默拉过新的分类；从缓存恢复的分类第一次被看到时才拉。 */
    private val refreshed = mutableSetOf<MessageKind>()
    private var resolvingJump = false
    private var returned = false
    private var restoredMid: Long = -1L
    private val cacheReady = CompletableDeferred<Unit>()

    /** 已经播过入场动画的条目，翻到别的分类再回来不重播。 */
    val playedFreshKeys = mutableSetOf<Any>()

    private val mid: Long get() = session.mid()

    init {
        viewModelScope.launch {
            repository.unread.collect { summary ->
                _state.update { it.copy(unread = summary) }
            }
        }
        if (MessageCache.isAttached()) {
            restoreCacheFromMemory()
            cacheReady.complete(Unit)
            ensureLoaded(initialKind)
        } else {
            viewModelScope.launch {
                MessageCache.attachAsync(context)
                restoreCacheFromMemory()
                cacheReady.complete(Unit)
                ensureLoaded(initialKind)
            }
        }
    }

    private fun restoreCacheFromMemory() {
        if (!session.isLoggedIn()) {
            restoredMid = -1L
            cursors.clear()
            refreshed.clear()
            _state.update { MessageUiState(unread = it.unread, cacheRestored = true) }
            return
        }
        val currentMid = mid
        val switchedAccount = restoredMid != currentMid
        if (switchedAccount) {
            cursors.clear()
            refreshed.clear()
            playedFreshKeys.clear()
        }
        restoredMid = currentMid
        val restored = MESSAGE_KINDS.mapNotNull { kind ->
            val snap = MessageCache.kind(currentMid, kind) ?: return@mapNotNull null
            cursors[kind] = snap.cursor
            kind to MessageKindState(items = snap.items, isEnd = snap.isEnd, loaded = true)
        }.toMap()
        val s = MessageCache.sessions(currentMid)
        _state.update { st ->
            val baseKinds = if (switchedAccount) restored else st.kinds + restored
            if (s == null) {
                if (switchedAccount) {
                    MessageUiState(kinds = baseKinds, unread = st.unread, cacheRestored = true)
                } else {
                    st.copy(kinds = baseKinds, cacheRestored = true)
                }
            } else {
                st.copy(
                    kinds = baseKinds,
                    sessions = s.sessions,
                    isSessionsLoading = false,
                    sessionsLoaded = true,
                    sessionsEndTs = s.endTs,
                    isSessionsEnd = s.isEnd,
                    sessionsError = null,
                    cacheRestored = true,
                )
            }
        }
    }

    /** 若页面存活期间登录状态或账号变化，先同步该账号的缓存状态再继续拉取。 */
    private fun syncAccountIfChanged() {
        val currentMid = if (session.isLoggedIn()) mid else -1L
        if (currentMid != restoredMid) {
            restoreCacheFromMemory()
        }
    }

    private fun runAfterCacheReady(action: () -> Unit) {
        if (cacheReady.isCompleted) {
            syncAccountIfChanged()
            action()
            return
        }
        // C10: UI 首帧 LaunchedEffect 可能早于异步读盘结束，等待缓存就绪后再决定是否显示加载状态。
        viewModelScope.launch {
            cacheReady.await()
            syncAccountIfChanged()
            action()
        }
    }

    /** 页面重新回到栈顶：刷新红点，并对当前分类静默拉一次新。第一次进页由 [ensureLoaded] 负责。 */
    fun refreshOnReturn(currentKind: MessageKind) {
        viewModelScope.launch { repository.refreshUnread(force = true) }
        if (!returned) return run { returned = true }
        runAfterCacheReady {
            refreshed.clear()
            ensureLoadedReady(currentKind)
        }
    }

    /** 顶栏刷新按钮：有内容时静默拉新，加载失败时重来。 */
    fun manualRefresh(kind: MessageKind) {
        runAfterCacheReady {
            refreshed -= kind
            val st = _state.value
            if (if (kind == MessageKind.SESSION) st.sessionsError != null else st.of(kind).error != null) reloadReady(kind) else ensureLoadedReady(kind)
        }
    }

    /** 下拉刷新：已有内容时静默合并，失败或尚未加载完成时重新拉第一页，并等归位动画完成再收起刷新态。 */
    fun pullRefresh(
        kind: MessageKind,
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        runAfterCacheReady {
            if (!session.isLoggedIn()) return@runAfterCacheReady
            refreshed -= kind
            if (loading.contains(kind)) {
                val startedAt = currentTimeMillis()
                activePullWaiters[kind] = {
                    awaitChoreographyAndSpin(startedAt, minimumSpinMillis, minAfterBarrierMillis, waitBeforeCommit)
                }
                if (kind == MessageKind.SESSION) {
                    _state.update { it.copy(isSessionsPullRefreshing = true) }
                } else {
                    update(kind) { it.copy(isPullRefreshing = true) }
                }
                return@runAfterCacheReady
            }
            val st = _state.value
            if (kind == MessageKind.SESSION) {
                if (st.sessionsLoaded && st.sessionsError == null) {
                    loadSessions(
                        firstPage = true,
                        silent = true,
                        markPullRefreshing = true,
                        minimumSpinMillis = minimumSpinMillis,
                        minAfterBarrierMillis = minAfterBarrierMillis,
                        waitBeforeCommit = waitBeforeCommit,
                    )
                } else {
                    loadSessions(
                        firstPage = true,
                        silent = false,
                        markRefreshing = true,
                        markPullRefreshing = true,
                        minimumSpinMillis = minimumSpinMillis,
                        minAfterBarrierMillis = minAfterBarrierMillis,
                        waitBeforeCommit = waitBeforeCommit,
                    )
                }
            } else {
                val cur = st.of(kind)
                if (cur.loaded && cur.error == null) {
                    refresh(
                        kind = kind,
                        markPullRefreshing = true,
                        minimumSpinMillis = minimumSpinMillis,
                        minAfterBarrierMillis = minAfterBarrierMillis,
                        waitBeforeCommit = waitBeforeCommit,
                    )
                } else {
                    load(
                        kind = kind,
                        firstPage = true,
                        markRefreshing = true,
                        markPullRefreshing = true,
                        minimumSpinMillis = minimumSpinMillis,
                        minAfterBarrierMillis = minAfterBarrierMillis,
                        waitBeforeCommit = waitBeforeCommit,
                    )
                }
            }
        }
    }

    /** 点击回复、@、点赞通知条目后跳转到对应的视频、动态、专栏或用户主页。 */
    fun openEntry(
        entry: MessageEntry,
        onNavigate: (Route) -> Unit,
        onError: (String) -> Unit,
    ) {
        when (val target = entry.target) {
            is MessageJumpTarget.VideoBvid -> onNavigate(
                Route.Video(
                    bvid = target.bvid,
                    commentRootId = target.commentRootId,
                    commentTargetId = target.commentTargetId,
                )
            )
            is MessageJumpTarget.Opus -> onNavigate(
                Route.Opus(
                    dynamicId = target.dynamicId,
                    title = target.title,
                    commentRootId = target.commentRootId,
                    commentTargetId = target.commentTargetId,
                )
            )
            is MessageJumpTarget.Article -> onNavigate(
                Route.Article(
                    cvId = target.cvId,
                    title = target.title,
                    commentRootId = target.commentRootId,
                    commentTargetId = target.commentTargetId,
                )
            )
            is MessageJumpTarget.PgcSeason -> onNavigate(Route.Pgc(seasonId = target.seasonId))
            is MessageJumpTarget.PgcEpisode -> onNavigate(Route.Pgc(seasonId = 0L, epId = target.epId))
            is MessageJumpTarget.LiveRoom -> onNavigate(Route.LiveRoom(target.roomId))
            is MessageJumpTarget.VideoAid -> {
                if (resolvingJump) return
                resolvingJump = true
                viewModelScope.launch {
                    repository.resolveBvid(target.aid)
                        .onSuccess { bvid ->
                            onNavigate(
                                Route.Video(
                                    bvid = bvid,
                                    commentRootId = target.commentRootId,
                                    commentTargetId = target.commentTargetId,
                                )
                            )
                        }
                        .onFailure { err -> onError(err.message ?: "无法打开该视频") }
                    resolvingJump = false
                }
            }
            null -> {
                if (entry.senderMid > 0L) {
                    onNavigate(Route.Space(entry.senderMid))
                } else {
                    onError("该通知暂不支持跳转")
                }
            }
        }
    }

    /** 第一次滑到某一类时拉它的第一页。 */
    fun ensureLoaded(kind: MessageKind) {
        runAfterCacheReady { ensureLoadedReady(kind) }
    }

    private fun ensureLoadedReady(kind: MessageKind) {
        if (loading.contains(kind)) return
        if (kind == MessageKind.SESSION) {
            val cur = _state.value
            if (cur.isSessionsLoading) return
            if (cur.sessionsLoaded) {
                if (refreshed.add(kind)) loadSessions(firstPage = true, silent = true)
                return
            }
            refreshed += kind
            loadSessions(firstPage = true)
            return
        }
        val current = _state.value.of(kind)
        if (current.isLoading) return
        if (current.loaded) {
            if (current.error == null && refreshed.add(kind)) refresh(kind)
            return
        }
        refreshed += kind
        load(kind, firstPage = true)
    }

    /** 有内容在显示时静默拉第一页：没变化就什么都不动，有新条目才合并进来并标出来播动画。 */
    private fun refresh(
        kind: MessageKind,
        markPullRefreshing: Boolean = false,
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        if (!session.isLoggedIn() || !loading.add(kind)) return
        update(kind) { it.copy(isRefreshing = true, isPullRefreshing = markPullRefreshing) }
        val startedAt = currentTimeMillis()
        viewModelScope.launch {
            val result = repository.page(kind, null)
            awaitChoreographyAndSpin(startedAt, minimumSpinMillis, minAfterBarrierMillis, waitBeforeCommit)
            activePullWaiters.remove(kind)?.invoke()
            result
                .onSuccess { page ->
                    repository.markKindViewed(kind)
                    val old = _state.value.of(kind)
                    val merged = mergeFirstPage(old.items, cursors[kind], old.isEnd, page)
                    val oldKeys = old.items.mapTo(HashSet()) { it.key }
                    val added = merged.items.map { it.key }.filter { it !in oldKeys }
                    val highlightCount = (pendingHighlightCounts.remove(kind) ?: 0).coerceAtLeast(0)
                    val highlights = added + page.items.take(highlightCount).map { it.key }
                    cursors[kind] = merged.cursor
                    update(kind) { st ->
                        st.copy(
                            items = if (merged.items == st.items) st.items else merged.items,
                            isEnd = merged.isEnd,
                            highlightedKeys = st.highlightedKeys + highlights,
                            freshKeys = if (added.isEmpty()) st.freshKeys else added,
                            isRefreshing = false,
                            isPullRefreshing = false,
                        )
                    }
                    saveKind(kind)
                }
                .onFailure { update(kind) { it.copy(isRefreshing = false, isPullRefreshing = false) } }
            loading -= kind
        }
    }

    /** 失败重试：丢掉这一类的游标和已有内容重来。 */
    fun reload(kind: MessageKind) {
        runAfterCacheReady { reloadReady(kind) }
    }

    private fun reloadReady(kind: MessageKind) {
        if (loading.contains(kind)) return
        if (kind == MessageKind.SESSION) {
            loadSessions(firstPage = true)
        } else {
            load(kind, firstPage = true)
        }
    }

    fun loadMore(kind: MessageKind) {
        if (!cacheReady.isCompleted) return
        if (kind == MessageKind.SESSION) {
            val cur = _state.value
            if (loading.contains(kind) || cur.isSessionsEnd || cur.sessions.isEmpty()) return
            loadSessions(firstPage = false)
            return
        }
        val current = _state.value.of(kind)
        if (loading.contains(kind) || current.isEnd || current.items.isEmpty()) return
        load(kind, firstPage = false)
    }

    private fun load(
        kind: MessageKind,
        firstPage: Boolean,
        markRefreshing: Boolean = false,
        markPullRefreshing: Boolean = false,
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        if (!loading.add(kind)) return
        if (!session.isLoggedIn()) {
            loading -= kind
            set(kind, MessageKindState())
            return
        }
        if (firstPage) {
            cursors[kind] = null
            set(kind, MessageKindState(isLoading = true, isRefreshing = markRefreshing, isPullRefreshing = markPullRefreshing))
        } else {
            update(kind) { it.copy(isLoadingMore = true) }
        }
        val pageCursor = if (firstPage) null else cursors[kind]
        val startedAt = currentTimeMillis()
        viewModelScope.launch {
            val result = repository.page(kind, pageCursor)
            awaitChoreographyAndSpin(startedAt, minimumSpinMillis, minAfterBarrierMillis, waitBeforeCommit)
            activePullWaiters.remove(kind)?.invoke()
            result
                .onSuccess { page ->
                    cursors[kind] = page.cursor
                    val highlightCount = if (firstPage) {
                        (pendingHighlightCounts.remove(kind) ?: 0).coerceAtLeast(0)
                    } else {
                        0
                    }
                    val newHighlights = if (highlightCount > 0) {
                        page.items.take(highlightCount).mapTo(LinkedHashSet()) { it.key }
                    } else {
                        emptySet()
                    }
                    if (firstPage) {
                        repository.markKindViewed(kind)
                    }
                    update(kind) { state ->
                        state.copy(
                            items = if (firstPage) page.items else state.items + page.items,
                            highlightedKeys = if (firstPage) newHighlights else state.highlightedKeys,
                            isLoading = false,
                            isRefreshing = false,
                            isPullRefreshing = false,
                            isLoadingMore = false,
                            loaded = true,
                            isEnd = page.isEnd || page.items.isEmpty(),
                            error = null,
                        )
                    }
                    saveKind(kind)
                }
                .onFailure { error ->
                    update(kind) {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isPullRefreshing = false,
                            isLoadingMore = false,
                            error = if (firstPage) error.message ?: "消息加载失败" else it.error,
                        )
                    }
                }
            loading -= kind
        }
    }

    private fun loadSessions(
        firstPage: Boolean,
        silent: Boolean = false,
        markRefreshing: Boolean = false,
        markPullRefreshing: Boolean = false,
        minimumSpinMillis: Long = 0L,
        minAfterBarrierMillis: Long = 0L,
        waitBeforeCommit: (suspend () -> Long?)? = null,
    ) {
        val kind = MessageKind.SESSION
        if (!loading.add(kind)) return
        if (!session.isLoggedIn()) {
            loading -= kind
            _state.update {
                it.copy(
                    sessions = emptyList(),
                    isSessionsLoading = false,
                    isSessionsRefreshing = false,
                    isSessionsPullRefreshing = false,
                    sessionsLoaded = false,
                )
            }
            return
        }
        if (firstPage) {
            _state.update {
                if (silent) it.copy(isSessionsRefreshing = true, isSessionsPullRefreshing = markPullRefreshing)
                else it.copy(
                    isSessionsLoading = true,
                    isSessionsRefreshing = markRefreshing,
                    isSessionsPullRefreshing = markPullRefreshing,
                    sessionsError = null,
                )
            }
        } else {
            _state.update { it.copy(isSessionsLoadingMore = true) }
        }
        val endTs = if (firstPage) null else _state.value.sessionsEndTs
        val startedAt = currentTimeMillis()
        viewModelScope.launch {
            val result = imRepository.sessions(endTs)
            awaitChoreographyAndSpin(startedAt, minimumSpinMillis, minAfterBarrierMillis, waitBeforeCommit)
            activePullWaiters.remove(kind)?.invoke()
            result
                .onSuccess { (list, nextTs) ->
                    _state.update {
                        val oldIds = it.sessions.mapTo(HashSet()) { s -> s.talkerId }
                        val added = if (silent && oldIds.isNotEmpty()) {
                            list.map { s -> s.talkerId }.filter { id -> id !in oldIds }
                        } else {
                            emptyList()
                        }
                        it.copy(
                            sessions = if (firstPage) list else it.sessions + list,
                            isSessionsRefreshing = false,
                            isSessionsPullRefreshing = false,
                            freshSessionIds = added.ifEmpty { it.freshSessionIds },
                            isSessionsLoading = false,
                            isSessionsLoadingMore = false,
                            sessionsLoaded = true,
                            sessionsEndTs = nextTs,
                            isSessionsEnd = nextTs == null,
                            sessionsError = null,
                        )
                    }
                    _state.value.let { st ->
                        MessageCache.putSessions(mid, MessageCache.SessionSnapshot(st.sessions, st.sessionsEndTs, st.isSessionsEnd))
                    }
                }
                .onFailure { error ->
                    _state.update {
                        if (silent) {
                            it.copy(
                                isSessionsLoading = false,
                                isSessionsLoadingMore = false,
                                isSessionsRefreshing = false,
                                isSessionsPullRefreshing = false,
                            )
                        } else {
                            it.copy(
                                isSessionsLoading = false,
                                isSessionsRefreshing = false,
                                isSessionsPullRefreshing = false,
                                isSessionsLoadingMore = false,
                                sessionsError = if (firstPage) {
                                    error.message ?: "私信加载失败"
                                } else {
                                    it.sessionsError
                                },
                            )
                        }
                    }
                }
            loading -= kind
        }
    }

    private fun saveKind(kind: MessageKind) {
        val st = _state.value.of(kind)
        if (!st.loaded || st.error != null) return
        MessageCache.putKind(mid, kind, MessageCache.KindSnapshot(st.items, cursors[kind], st.isEnd))
    }

    private fun set(kind: MessageKind, state: MessageKindState) {
        _state.update { it.copy(kinds = it.kinds + (kind to state)) }
    }

    private fun update(kind: MessageKind, transform: (MessageKindState) -> MessageKindState) {
        _state.update {
            val current = it.of(kind)
            it.copy(kinds = it.kinds + (kind to transform(current)))
        }
    }
}
