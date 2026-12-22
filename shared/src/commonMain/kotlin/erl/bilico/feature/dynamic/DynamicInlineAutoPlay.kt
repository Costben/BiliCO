package erl.bilico.feature.dynamic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.repository.CdnOption
import erl.bilico.data.settings.DynamicAutoPlayMode
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.rememberIsWifiConnected
import erl.bilico.player.InlinePreviewPlayer
import erl.bilico.player.PlaybackBridge
import erl.bilico.ui.LocalRouteIsTop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class DynamicFocusCandidate(
    val key: String,
    val target: DynamicPreviewTarget,
    val bounds: Rect,
)

/**
 * 动态页视线焦点自动播放控制器：
 * 单一共享 [InlinePreviewPlayer] 实例，同一时刻只播放视野焦点内的一条视频或直播卡片；
 * 滑离或切页时立即停止，零额外解码器常驻。
 */
@Stable
internal class DynamicInlineAutoPlayController(
    private val context: PlatformContext,
    private val resolver: DynamicPreviewResolver,
    private val scope: CoroutineScope,
    private val cdnProvider: () -> CdnOption,
) {
    private val candidates = mutableStateMapOf<String, DynamicFocusCandidate>()
    private var viewportBounds: Rect? = null
    private var layoutTick by mutableLongStateOf(0L)

    private var _player: InlinePreviewPlayer? = null
    val player: InlinePreviewPlayer?
        get() = _player

    var activeKey by mutableStateOf<String?>(null)
        private set
    var activeTarget by mutableStateOf<DynamicPreviewTarget?>(null)
        private set
    var activeIsLive by mutableStateOf(false)
        private set
    var firstFrameReady by mutableStateOf(false)
        private set
    var muted by mutableStateOf(true)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var remainingText by mutableStateOf("")
        private set

    private var enabled by mutableStateOf(false)
    private var scrolling by mutableStateOf(false)
    private var resolveJob: Job? = null
    private var progressJob: Job? = null
    private var pendingKey: String? = null
    private var lastLoadedKey: String? = null

    fun setViewportBounds(rect: Rect) {
        if (viewportBounds != rect) {
            viewportBounds = rect
            layoutTick++
            stopIfActiveScrolledOut()
        }
    }

    fun registerVideoCandidate(key: String, bvid: String, bounds: Rect) {
        if (bvid.isBlank()) return
        registerCandidate(key, DynamicPreviewTarget.Video(bvid), bounds)
    }

    fun registerLiveCandidate(key: String, roomId: Long, bounds: Rect) {
        if (roomId <= 0L) return
        registerCandidate(key, DynamicPreviewTarget.Live(roomId), bounds)
    }

    fun registerCandidate(key: String, target: DynamicPreviewTarget, bounds: Rect) {
        if (key.isBlank()) return
        val prev = candidates[key]
        if (prev == null || prev.target != target || prev.bounds != bounds) {
            candidates[key] = DynamicFocusCandidate(key, target, bounds)
            layoutTick++
            if (key == activeKey) stopIfActiveScrolledOut()
        }
    }

    fun unregisterCandidate(key: String) {
        if (candidates.remove(key) != null) {
            layoutTick++
            if (key == activeKey || key == pendingKey) {
                stopPlayback()
            }
        }
    }

    fun updateEnvironment(canAutoPlay: Boolean, isScrolling: Boolean) {
        val wasEnabled = enabled
        enabled = canAutoPlay
        scrolling = isScrolling
        if (!canAutoPlay) {
            if (wasEnabled || activeKey != null || pendingKey != null) {
                stopPlayback()
            }
            return
        }
        if (isScrolling) {
            stopIfActiveScrolledOut()
        }
    }

    fun layoutVersion(): Long = layoutTick

    fun toggleMute() {
        val next = !muted
        muted = next
        _player?.muted = next
    }

    fun resumePositionSec(bvid: String): Long {
        val target = activeTarget as? DynamicPreviewTarget.Video ?: return 0L
        if (target.bvid != bvid || !firstFrameReady) return 0L
        val p = _player ?: return 0L
        val pos = p.currentPositionMs
        val dur = p.durationMs
        if (pos < 2_000L) return 0L
        if (dur > 0L && pos >= dur - 2_000L) return 0L
        return pos / 1_000L
    }

    fun evaluateFocusNow() {
        if (!enabled || scrolling) return
        val vp = viewportBounds ?: return
        if (vp.height <= 40f || vp.width <= 40f) return
        val chosen = pickFocusedCandidate(
            candidates = candidates.values,
            viewport = vp,
            currentKey = activeKey,
        )
        if (chosen == null) {
            stopPlayback()
            return
        }
        if (chosen.key == activeKey && lastLoadedKey == chosen.key) {
            return
        }
        if (chosen.key == pendingKey) {
            return
        }
        startFocus(chosen)
    }

    private fun stopIfActiveScrolledOut() {
        val key = activeKey ?: return
        val vp = viewportBounds ?: return
        val current = candidates[key]
        if (current == null || visibleVerticalRatio(current.bounds, vp) < OFFSCREEN_STOP_RATIO ||
            horizontalOverlapRatio(current.bounds, vp) < MIN_HORIZONTAL_OVERLAP
        ) {
            stopPlayback()
        }
    }

    private fun ensurePlayer(): InlinePreviewPlayer {
        val existing = _player
        if (existing != null) return existing
        return InlinePreviewPlayer(context).also { created ->
            created.muted = muted
            created.setCallbacks(
                onFirstFrame = {
                    if (activeKey != null) {
                        firstFrameReady = true
                        if (!activeIsLive) startProgressTicker()
                    }
                },
                onError = {
                    stopPlayback()
                },
            )
            _player = created
        }
    }

    private fun startFocus(target: DynamicFocusCandidate) {
        resolveJob?.cancel()
        progressJob?.cancel()
        pendingKey = target.key
        if (activeKey != target.key) {
            _player?.stop()
            firstFrameReady = false
            progress = 0f
            remainingText = ""
            lastLoadedKey = null
        }
        resolveJob = scope.launch {
            try {
                // 等待短暂驻留再发请求，避免慢滑过卡片时频繁起播。
                delay(SETTLE_DELAY_MS)
                if (!enabled || scrolling || pendingKey != target.key) return@launch
                val vp = viewportBounds ?: return@launch
                val latest = candidates[target.key] ?: return@launch
                if (visibleVerticalRatio(latest.bounds, vp) < MIN_KEEP_RATIO) return@launch

                val media = resolver.resolve(target.target, cdnProvider())
                if (media == null || !enabled || pendingKey != target.key) {
                    if (pendingKey == target.key) pendingKey = null
                    return@launch
                }
                val stillPresent = candidates[target.key]
                val stillVp = viewportBounds
                if (stillPresent == null || stillVp == null ||
                    visibleVerticalRatio(stillPresent.bounds, stillVp) < MIN_KEEP_RATIO
                ) {
                    pendingKey = null
                    return@launch
                }

                activeKey = target.key
                activeTarget = target.target
                activeIsLive = media.isLive
                lastLoadedKey = target.key
                firstFrameReady = false
                progress = 0f
                remainingText = ""
                val p = ensurePlayer()
                p.muted = muted
                p.load(
                    videoUrl = media.videoUrl,
                    audioUrl = media.audioUrl,
                    headers = media.headers,
                    isLive = media.isLive,
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (pendingKey == target.key) pendingKey = null
            }
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (enabled && activeKey != null && firstFrameReady && !activeIsLive) {
                val p = _player ?: break
                val dur = p.durationMs
                val pos = p.currentPositionMs
                if (dur > 0L) {
                    progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    val remainSec = ((dur - pos).coerceAtLeast(0L) + 500L) / 1_000L
                    remainingText = Formatters.formatDuration(remainSec)
                }
                delay(PROGRESS_TICK_MS)
            }
        }
    }

    fun stopPlayback() {
        resolveJob?.cancel()
        resolveJob = null
        progressJob?.cancel()
        progressJob = null
        pendingKey = null
        lastLoadedKey = null
        activeKey = null
        activeTarget = null
        activeIsLive = false
        firstFrameReady = false
        progress = 0f
        remainingText = ""
        _player?.stop()
    }

    fun release() {
        stopPlayback()
        _player?.release()
        _player = null
        candidates.clear()
    }

    private companion object {
        const val SETTLE_DELAY_MS = 260L
        const val PROGRESS_TICK_MS = 180L
        const val MIN_VISIBLE_RATIO = 0.60f
        const val MIN_TALL_VISIBLE_RATIO = 0.45f
        const val TALL_CARD_VIEWPORT_FRACTION = 0.50f
        const val MIN_KEEP_RATIO = 0.50f
        const val OFFSCREEN_STOP_RATIO = 0.25f
        const val MIN_HORIZONTAL_OVERLAP = 0.50f
        const val FOCUS_LINE_FRACTION = 0.42f
        const val HYSTERESIS_FRACTION = 0.14f
        const val TIE_DISTANCE_FRACTION = 0.06f

        fun visibleVerticalRatio(bounds: Rect, viewport: Rect): Float {
            if (bounds.height <= 1f) return 0f
            val overlap = (min(bounds.bottom, viewport.bottom) - max(bounds.top, viewport.top)).coerceAtLeast(0f)
            return overlap / bounds.height
        }

        fun horizontalOverlapRatio(bounds: Rect, viewport: Rect): Float {
            if (bounds.width <= 1f) return 0f
            val overlap = (min(bounds.right, viewport.right) - max(bounds.left, viewport.left)).coerceAtLeast(0f)
            return overlap / bounds.width
        }

        fun pickFocusedCandidate(
            candidates: Collection<DynamicFocusCandidate>,
            viewport: Rect,
            currentKey: String?,
        ): DynamicFocusCandidate? {
            if (candidates.isEmpty() || viewport.height <= 1f) return null
            val focusLineY = viewport.top + viewport.height * FOCUS_LINE_FRACTION

            data class Scored(
                val candidate: DynamicFocusCandidate,
                val visibleRatio: Float,
                val normDist: Float,
            )

            val eligible = ArrayList<Scored>(candidates.size)
            for (item in candidates) {
                val hRatio = horizontalOverlapRatio(item.bounds, viewport)
                if (hRatio < MIN_HORIZONTAL_OVERLAP) continue
                val vOverlap = (min(item.bounds.bottom, viewport.bottom) - max(item.bounds.top, viewport.top))
                    .coerceAtLeast(0f)
                val vRatio = if (item.bounds.height > 1f) vOverlap / item.bounds.height else 0f
                val tallInShortViewport = vRatio >= MIN_TALL_VISIBLE_RATIO &&
                    vOverlap >= viewport.height * TALL_CARD_VIEWPORT_FRACTION
                val keptCurrent = item.key == currentKey && vRatio >= MIN_KEEP_RATIO
                if (vRatio >= MIN_VISIBLE_RATIO || tallInShortViewport || keptCurrent) {
                    val centerY = (item.bounds.top + item.bounds.bottom) * 0.5f
                    val normDist = abs(centerY - focusLineY) / viewport.height
                    eligible.add(Scored(item, vRatio, normDist))
                }
            }
            if (eligible.isEmpty()) return null

            val best = eligible.minWith { a, b ->
                val distDiff = a.normDist - b.normDist
                when {
                    abs(distDiff) > TIE_DISTANCE_FRACTION -> if (distDiff < 0f) -1 else 1
                    abs(a.visibleRatio - b.visibleRatio) > 0.08f -> if (a.visibleRatio > b.visibleRatio) -1 else 1
                    else -> a.candidate.bounds.left.compareTo(b.candidate.bounds.left)
                }
            }
            if (currentKey != null && best.candidate.key != currentKey) {
                val current = eligible.firstOrNull { it.candidate.key == currentKey }
                if (current != null && best.normDist >= current.normDist - HYSTERESIS_FRACTION) {
                    return current.candidate
                }
            }
            return best.candidate
        }
    }
}

internal val LocalDynamicInlineAutoPlay = staticCompositionLocalOf<DynamicInlineAutoPlayController?> { null }

@Composable
internal fun rememberDynamicInlineAutoPlay(
    container: AppContainer,
    isScrolling: Boolean,
    active: Boolean,
    isTabActive: Boolean,
    viewerOpen: Boolean,
    itemsVersion: Int,
): DynamicInlineAutoPlayController {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val resolver = remember(container) { DynamicPreviewResolver(container.client, container.live) }
    val mode by container.settings.dynamicAutoPlay.collectAsStateWithLifecycle()
    val isWifi = rememberIsWifiConnected()
    val isRouteTop = LocalRouteIsTop.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isAppResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val controller = remember(context, resolver) {
        DynamicInlineAutoPlayController(
            context = context,
            resolver = resolver,
            scope = scope,
            cdnProvider = { CdnOption.fromId(container.settings.cdnOption.value) },
        )
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    val orbPlaying = PlaybackBridge.currentIsPlaying && PlaybackBridge.activePlayer != null
    val canAutoPlay = when (mode) {
        DynamicAutoPlayMode.OFF -> false
        DynamicAutoPlayMode.WIFI_ONLY -> isWifi
        DynamicAutoPlayMode.ALWAYS -> true
    } && active && isTabActive && isRouteTop && isAppResumed && !viewerOpen && !orbPlaying

    LaunchedEffect(controller, canAutoPlay, isScrolling) {
        controller.updateEnvironment(canAutoPlay = canAutoPlay, isScrolling = isScrolling)
    }
    LaunchedEffect(controller, canAutoPlay, isScrolling, itemsVersion) {
        if (!canAutoPlay || isScrolling) return@LaunchedEffect
        snapshotFlow { controller.layoutVersion() }
            .distinctUntilChanged()
            .collect {
                controller.evaluateFocusNow()
            }
    }
    return controller
}

/** 与 COUI 线性音量图标匹配的静音图标。 */
internal val InlineVolumeMuteIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "InlineVolumeMute",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(11f, 5f)
            lineTo(6f, 9f)
            horizontalLineTo(3f)
            verticalLineTo(15f)
            horizontalLineTo(6f)
            lineTo(11f, 19f)
            close()
            moveTo(16f, 9.5f)
            lineTo(21f, 14.5f)
            moveTo(21f, 9.5f)
            lineTo(16f, 14.5f)
        }
    }.build()
}
