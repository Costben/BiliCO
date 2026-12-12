package erl.bilico.ui

import erl.bilico.platform.PlatformContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import erl.bilico.player.PlaybackBridge
import io.github.suqi8.coui.kmp.utils.PredictiveBackMotionDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

val ExpandEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** 进场曲线与时长参考系统桌面应用展开节奏，起止柔和不抢跳。 */
val ExpandInEasing = CubicBezierEasing(0.32f, 0.08f, 0.18f, 1f)
/** 缩进右下角融合球专用缓动：初段柔和减速，避免在百毫秒内骤缩产生卡顿感。 */
val OrbMinimizeEasing = CubicBezierEasing(0.22f, 0f, 0.12f, 1f)
const val ExpandEnterMillis = 420
const val ExpandExitMillis = 320
const val OrbMinimizeMillis = 440
const val RouteSlideMillis = 320
const val RouteParallaxDivisor = 4f
const val FEED_TAB_INDEX = 0
const val DYNAMIC_TAB_INDEX = 1
const val ME_TAB_INDEX = 2

val LocalNavState = staticCompositionLocalOf<NavState?> { null }

@Stable
class NavState {
    val stack = mutableStateListOf(NavEntry(Route.Main))

    val playQueue = PlayQueue()

    var minimizedEntry by mutableStateOf<NavEntry?>(null)
        private set

    var orbOrigin: ExpandOrigin? = null
    var secondaryOrbOrigin: ExpandOrigin? = null
    var inAppBackgroundPlay: () -> Boolean = { true }
    var returnBounce: () -> Boolean = { true }

    /** 预测性返回时是否让页面跟随手指偏移；缩回卡片与缩进融合球都适用。 */
    var predictiveBackFollow: () -> Boolean = { true }

    private var host: CoroutineScope? = null
    private var appContext: PlatformContext? = null

    var mainTab by mutableIntStateOf(0)
        private set

    /** 供全屏转屏收尾后通知根节点按当前真栈顶重新对齐一次状态栏图标。 */
    var statusBarSyncTick by mutableIntStateOf(0)
        private set

    fun requestStatusBarSync() {
        statusBarSyncTick++
    }

    val current: Route get() = stack.last().route

    val isMinimizingToOrb: Boolean get() = stack.any { (it.exiting || it.previewing) && it.minimizingToOrb }

    fun attach(scope: CoroutineScope, context: PlatformContext? = null) {
        host = scope
        if (context != null) appContext = context
    }

    fun setTab(index: Int) {
        mainTab = index
    }

    private fun canMinimizeSession(entry: NavEntry): Boolean =
        entry.route.isPlayback() && inAppBackgroundPlay() && PlaybackBridge.canMinimizeSession()

    /** 只要下一层不是另一个播放页（如设置、关注、首页等支持悬浮球的页面），返回时缩进右下角融合球。 */
    fun shouldMinimizeOnPop(entry: NavEntry): Boolean {
        if (!canMinimizeSession(entry)) return false
        val index = stack.indexOf(entry)
        return index > 0 && stack[index - 1].route.supportsOrbOverlay()
    }

    private fun minimizeTargetOrigin(entry: NavEntry): ExpandOrigin? {
        val index = stack.indexOf(entry)
        val prevRoute = if (index > 0) stack[index - 1].route else null
        return if (prevRoute == Route.Main) {
            orbOrigin
        } else {
            secondaryOrbOrigin?.takeIf { it.bounds != null } ?: orbOrigin
        }
    }

    fun push(route: Route, origin: ExpandOrigin? = null) {
        if (route is Route.LiveRoom && origin == null &&
            (minimizedEntry?.route as? Route.LiveRoom)?.roomId == route.roomId
        ) {
            restoreMinimized()
            return
        }
        // 新开页面时立刻收尾旧的普通退场条目（最小化进融合球除外），避免残留退场页继续冻结底层列表或抢占驱动层。
        val staleExiting = stack.filter { it.exiting && !it.minimizingToOrb }
        if (staleExiting.isNotEmpty()) {
            staleExiting.forEach { stale ->
                stale.transitionJob?.cancel()
                stale.transitionJob = null
                stale.animating = false
                stale.belowFrozen = false
                stale.origin?.recording = false
                stale.orbOverrideOrigin?.recording = false
            }
            stack.removeAll(staleExiting)
            staleExiting.forEach { it.discard() }
        }
        // 球里那条视频要在这里让位。先停掉会话、把新页压进栈，再决定旧页什么时候释放：
        // 新页还没进栈时就不算「还有别的视频页」，旧页出栈会当场同步 release 播放器，
        // 那一下在真机上要卡三四百毫秒，正好压在手势起手的那一帧上。
        val prevMinimized = if (route.isPlayback()) {
            minimizedEntry ?: stack.lastOrNull { it.exiting && it.minimizingToOrb }
        } else {
            null
        }
        val prevVideoRoute = prevMinimized?.route as? Route.Video
        val sameVideoPlayer = route is Route.Video && prevVideoRoute != null
        // 点的就是球里那一条：什么都不用停，播放器接着放，新页拿到的还是同一台。
        val sameBvid = sameVideoPlayer && route.bvid == prevVideoRoute.bvid
        if (prevMinimized != null && !sameBvid) {
            if (sameVideoPlayer) {
                // 同一台播放器接着用：只瞬间静音（0 次 Binder），旧片源等新页落位再停。
                PlaybackBridge.muteForRouteSwitch()
            } else {
                appContext?.let(PlaybackBridge::pauseAndStopSession)
            }
        }
        val entry = NavEntry(route, origin, initialProgress = 0f, initialFade = 0f)
        if (!entry.expand && host != null) {
            entry.animating = true
        }
        val freezeBelowOnPush = entry.route.isPlayback() || !entry.expand
        if (host != null && freezeBelowOnPush) {
            // 仅对无法自身快照的播放页或横滑页冻结底层列表，避免与前景复用同类 GPU 开销。
            entry.belowFrozen = true
        }
        stack.add(entry)
        entry.origin?.let {
            it.recording = true
            it.refreshKey++
        }
        var deferredDiscard: NavEntry? = null
        if (prevMinimized != null) {
            val wasInFlightOrb = prevMinimized !== minimizedEntry
            prevMinimized.minimizingToOrb = false
            if (sameVideoPlayer) {
                if (wasInFlightOrb) {
                    stack.remove(prevMinimized)
                    prevMinimized.discard()
                } else {
                    dismissMinimized(pausePlayback = false)
                }
            } else {
                if (wasInFlightOrb) stack.remove(prevMinimized) else minimizedEntry = null
                deferredDiscard = prevMinimized
            }
        }
        val scope = host
        if (scope == null) {
            entry.origin?.recording = false
            entry.belowFrozen = false
            deferredDiscard?.discard()
            return
        }
        entry.transitionJob = scope.launch {
            val job = coroutineContext[Job]
            repeat(2) { withFrameNanos { } }
            val expand = entry.expand
            if (!expand) entry.fade.snapTo(1f)
            if (expand) entry.progress.snapTo(0.002f)
            val millis = if (expand) ExpandEnterMillis else RouteSlideMillis
            entry.animating = true
            entry.belowFrozen = freezeBelowOnPush
            try {
                coroutineScope {
                    launch {
                        entry.progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(millis, easing = ExpandInEasing),
                        )
                    }
                    if (expand) {
                        launch {
                            entry.fade.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(ExpandEnterMillis, easing = ExpandInEasing),
                            )
                        }
                    }
                }
            } finally {
                if (entry.transitionJob === job) {
                    entry.transitionJob = null
                    entry.animating = false
                    entry.belowFrozen = false
                    entry.origin?.recording = false
                    if (sameVideoPlayer && !sameBvid && (entry.exiting || stack.lastOrNull() !== entry)) {
                        appContext?.let(PlaybackBridge::stopForRouteSwitch)
                    }
                }
            }
            alignCardBelowBar(entry.origin)
            deferredDiscard?.discard()
        }
    }

    /** 连续播放换下一条：同为视频页时原地更新路由，保留全屏舞台与横竖屏朝向；后台最小化期间也同步更新。 */
    fun replaceTop(route: Route) {
        if (stack.isEmpty()) return
        val top = stack.last()
        if (top.route is Route.Video && route is Route.Video) {
            top.route = route
            top.replaced = true
            return
        }
        val minimized = minimizedEntry
        if (minimized != null && minimized.route is Route.Video && route is Route.Video) {
            minimized.route = route
            minimized.replaced = true
            return
        }
        stack[stack.lastIndex] = NavEntry(route)
    }

    /** 退场期间用户一旦触碰底层页面（如立刻上下滑动态流），立即解除底层静态快照冻结以便零延迟交互。 */
    fun releaseFrozenBelowOnTouch() {
        for (i in stack.lastIndex downTo 0) {
            val e = stack[i]
            if (e.exiting && e.belowFrozen) {
                e.belowFrozen = false
                e.belowFreezeReleasedByTouch = true
            }
        }
    }

    fun pop(initialProgressVelocity: Float = 0f, initialOffsetVelocity: Offset = Offset.Zero) {
        if (stack.count { !it.exiting } <= 1) return
        val entry = stack.lastOrNull { !it.exiting } ?: return
        entry.transitionJob?.cancel()
        entry.transitionJob = null
        val targetOrb = if (shouldMinimizeOnPop(entry)) minimizeTargetOrigin(entry) else null
        val minimize = targetOrb?.bounds != null
        if (minimize) {
            entry.orbOverrideOrigin = targetOrb
            entry.minimizingToOrb = true
        } else {
            if (entry.route.isPlayback()) {
                appContext?.let(PlaybackBridge::pauseAndStopSession)
            }
        }
        val wasPreviewing = entry.previewing
        entry.previewing = false
        entry.belowFreezeReleasedByTouch = false
        entry.exiting = true
        val needAlignBeforeFreeze = !minimize && entry.expand && !wasPreviewing && originNeedsBarAlignment(entry.origin)
        if (!minimize && entry.expand && !wasPreviewing && !needAlignBeforeFreeze) {
            entry.origin?.let { it.recording = true; it.refreshKey++ }
        }
        val freezeBelowOnExit = true
        entry.belowFrozen = freezeBelowOnExit && !needAlignBeforeFreeze && !entry.belowFreezeReleasedByTouch
        val scope = host
        if (scope == null) {
            entry.origin?.recording = false
            entry.orbOverrideOrigin?.recording = false
            if (minimize) {
                entry.exiting = false
                entry.minimizingToOrb = false
                entry.orbOverrideOrigin = null
                minimizedEntry = entry
            }
            stack.remove(entry)
            if (!minimize) entry.discard()
            return
        }
        entry.transitionJob = scope.launch {
            val job = coroutineContext[Job]
            if (minimize && !wasPreviewing) withFrameNanos { }
            if (needAlignBeforeFreeze) {
                alignCardBelowBar(entry.origin)
                entry.origin?.let {
                    it.recording = true
                    it.refreshKey++
                }
            }
            val expand = entry.expand
            val baseMillis = when {
                minimize && expand -> OrbMinimizeMillis
                expand -> ExpandExitMillis
                else -> RouteSlideMillis
            }
            val remaining = entry.progress.value.coerceIn(0f, 1f)
            val baseRemaining = (baseMillis * remaining).toInt().coerceAtLeast(1)
            val hasFlingOffset = entry.offset.value != Offset.Zero || initialOffsetVelocity != Offset.Zero
            val millis = when {
                minimize && expand -> maxOf(baseRemaining, 320)
                expand && hasFlingOffset -> maxOf(baseRemaining, PredictiveBackMotionDefaults.MIN_CARD_FLING_EXIT_MILLIS)
                else -> baseRemaining
            }
            entry.animating = true
            val settleFrames = when {
                erl.bilico.platform.platformUsesOffscreenExpandCompositing -> 1
                !minimize && entry.route.isPlayback() -> 3
                else -> 2
            }
            if (freezeBelowOnExit && !wasPreviewing && !needAlignBeforeFreeze) {
                if (!entry.belowFreezeReleasedByTouch) entry.belowFrozen = true
                repeat(settleFrames) { withFrameNanos { } }
            } else if (freezeBelowOnExit && needAlignBeforeFreeze) {
                if (!entry.belowFreezeReleasedByTouch) entry.belowFrozen = true
                repeat(settleFrames) { withFrameNanos { } }
            } else if (!wasPreviewing) {
                withFrameNanos { }
            }
            try {
                coroutineScope {
                    launch {
                        val bounce = expand && !minimize && returnBounce()
                        val spec: AnimationSpec<Float> = when {
                            bounce -> ExpandReturnSpringSpec
                            minimize && expand -> tween(millis, easing = OrbMinimizeEasing)
                            else -> tween(millis, easing = ExpandEasing)
                        }
                        entry.progress.animateTo(
                            targetValue = 0f,
                            animationSpec = spec,
                            initialVelocity = if (bounce) initialProgressVelocity else 0f,
                        )
                    }
                    if (expand) {
                        launch {
                            entry.fade.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(millis, easing = ExpandEasing),
                            )
                        }
                    }
                    if (hasFlingOffset) {
                        launch {
                            if (minimize && expand) {
                                entry.offset.animateTo(Offset.Zero, tween(millis, easing = OrbMinimizeEasing))
                            } else {
                                entry.returnFlingOffset(initialOffsetVelocity)
                            }
                        }
                    }
                }
            } finally {
                if (entry.transitionJob === job) {
                    entry.transitionJob = null
                    entry.animating = false
                    entry.belowFrozen = false
                    entry.belowFreezeReleasedByTouch = false
                    entry.origin?.recording = false
                    entry.orbOverrideOrigin?.recording = false
                }
            }
            if (minimize && entry.minimizingToOrb) {
                finalizeMinimize(entry)
            } else {
                stack.remove(entry)
                entry.discard()
            }
        }
    }

    fun preparePredictivePop(entry: NavEntry) {
        entry.transitionJob?.cancel()
        entry.transitionJob = null
        entry.animating = false
        entry.belowFreezeReleasedByTouch = false
        val targetOrb = if (shouldMinimizeOnPop(entry)) minimizeTargetOrigin(entry) else null
        if (targetOrb?.bounds != null) {
            entry.orbOverrideOrigin = targetOrb
            entry.minimizingToOrb = true
            entry.belowFrozen = true
        } else if (entry.expand) {
            if (!originNeedsBarAlignment(entry.origin)) {
                entry.origin?.let { it.recording = true; it.refreshKey++ }
                entry.belowFrozen = true
            } else {
                host?.launch {
                    alignCardBelowBar(entry.origin)
                    if (entry.previewing || entry.exiting) {
                        entry.origin?.let {
                            it.recording = true
                            it.refreshKey++
                        }
                        entry.belowFrozen = true
                    }
                }
            }
        } else {
            entry.belowFrozen = true
        }
    }

    fun cancelPredictivePop(entry: NavEntry) {
        entry.previewing = false
        entry.minimizingToOrb = false
        entry.belowFrozen = false
        entry.belowFreezeReleasedByTouch = false
        entry.origin?.recording = false
        entry.orbOverrideOrigin?.recording = false
        entry.orbOverrideOrigin = null
    }

    fun restoreMinimized() {
        val entry = minimizedEntry ?: return
        if (entry.exiting || stack.lastOrNull() === entry) return
        entry.transitionJob?.cancel()
        entry.transitionJob = null
        val origin = if (stack.lastOrNull()?.route == Route.Main) {
            orbOrigin
        } else {
            secondaryOrbOrigin ?: orbOrigin
        }
        origin?.let { it.recording = true; it.refreshKey++ }
        minimizedEntry = null
        entry.orbOverrideOrigin = origin
        entry.minimizingToOrb = false
        entry.exiting = false
        entry.previewing = false
        entry.belowFreezeReleasedByTouch = false
        entry.belowFrozen = true
        stack.add(entry)
        val scope = host ?: return
        entry.transitionJob = scope.launch {
            val job = coroutineContext[Job]
            entry.progress.snapTo(0f)
            entry.fade.snapTo(0f)
            repeat(2) { withFrameNanos { } }
            val expand = entry.expand
            if (!expand) entry.fade.snapTo(1f)
            val millis = if (expand) ExpandEnterMillis else RouteSlideMillis
            entry.animating = true
            entry.belowFrozen = true
            try {
                coroutineScope {
                    launch {
                        entry.progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(millis, easing = ExpandInEasing),
                        )
                    }
                    if (expand) {
                        launch {
                            entry.fade.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(ExpandEnterMillis, easing = ExpandInEasing),
                            )
                        }
                    }
                }
            } finally {
                if (entry.transitionJob === job) {
                    entry.transitionJob = null
                    entry.animating = false
                    entry.belowFrozen = false
                    origin?.recording = false
                    entry.orbOverrideOrigin = null
                }
            }
        }
    }

    fun dismissMinimized(pausePlayback: Boolean = true) {
        val entry = minimizedEntry ?: return
        if (pausePlayback) {
            appContext?.let(PlaybackBridge::pauseAndStopSession)
        }
        minimizedEntry = null
        entry.discard()
    }

    private suspend fun finalizeMinimize(entry: NavEntry) {
        entry.exiting = false
        entry.previewing = false
        entry.minimizingToOrb = false
        entry.belowFreezeReleasedByTouch = false
        entry.orbOverrideOrigin = null
        entry.progress.snapTo(0f)
        entry.fade.snapTo(0f)
        entry.offset.snapTo(Offset.Zero)
        minimizedEntry = entry
        stack.remove(entry)
    }

    /** 未登录空态的「去登录」：退出当前二级页并切到「我的」。 */
    fun popToMe() {
        mainTab = ME_TAB_INDEX
        while (stack.size > 1) {
            val removed = stack.removeAt(stack.lastIndex)
            if (removed.route.isPlayback() && minimizedEntry == null) {
                appContext?.let(PlaybackBridge::pauseAndStopSession)
            }
            removed.discard()
        }
    }

    /** 播放页的「首页」：退出所有二级页，回到第一个标签；符合应用内后台播放时缩进融合球，否则走标准退场动画。 */
    fun popToMain() {
        val prevTab = mainTab
        mainTab = 0
        val entry = stack.lastOrNull { !it.exiting } ?: return
        val entryIndex = stack.indexOf(entry)
        if (entryIndex <= 0) return
        val hadIntermediate = entryIndex > 1
        while (stack.indexOf(entry) > 1) {
            stack.removeAt(1).discard()
        }
        val willMinimize = canMinimizeSession(entry) && orbOrigin?.bounds != null
        // 切回首页第一个标签或清掉中间页时，原卡片锚点已不在可见首页上；不缩进融合球就改为平滑右滑退场。
        if (!willMinimize && (hadIntermediate || prevTab != 0)) {
            entry.replaced = true
        }
        pop()
    }

    fun reset(route: Route) {
        dismissMinimized(pausePlayback = true)
        stack.forEach { it.discard() }
        stack.clear()
        stack.add(NavEntry(route))
    }

    /** 返回手势已经把进度拉到 0 的条目：直接出栈，不再播一次动画。 */
    fun completePredictivePop(entry: NavEntry) {
        if (stack.lastOrNull() === entry) {
            entry.animating = false
            entry.belowFrozen = false
            entry.origin?.recording = false
            entry.orbOverrideOrigin?.recording = false
            if (entry.minimizingToOrb) {
                entry.exiting = false
                entry.previewing = false
                entry.minimizingToOrb = false
                entry.orbOverrideOrigin = null
                minimizedEntry = entry
                stack.remove(entry)
                host?.launch {
                    entry.progress.snapTo(0f)
                    entry.fade.snapTo(0f)
                }
            } else {
                entry.exiting = true
                if (entry.route.isPlayback()) {
                    appContext?.let(PlaybackBridge::pauseAndStopSession)
                }
                stack.remove(entry)
                entry.discard()
            }
        }
    }
}
