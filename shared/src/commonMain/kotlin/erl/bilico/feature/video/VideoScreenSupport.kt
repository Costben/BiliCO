package erl.bilico.feature.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.model.FavoriteFolder
import erl.bilico.data.model.FeedVideo
import erl.bilico.data.model.PlaybackEndMode
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.model.VideoDetail
import erl.bilico.data.model.VideoEpisode
import erl.bilico.data.repository.BlockSnapshot
import erl.bilico.data.settings.DanmakuSettings
import erl.bilico.data.settings.SettingsRepository
import erl.bilico.data.util.VideoAspectCache
import erl.bilico.di.AppContainer
import erl.bilico.di.LocalAppContainer
import erl.bilico.platform.DeviceSensorOrientation
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.PlatformOrientation
import erl.bilico.platform.WideScreenMinWidthDp
import erl.bilico.platform.currentWindowLandscapeOrientation
import erl.bilico.platform.platformSupportsOrientationAngleThreshold
import erl.bilico.platform.rememberDeviceOrientationReading
import erl.bilico.platform.shareText
import erl.bilico.player.BiliPlayer
import erl.bilico.player.BiliPlayerListener
import erl.bilico.player.PlaybackBridge
import erl.bilico.player.PlayerStates
import erl.bilico.player.hasPlayIntent
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun currentLandscapeSide(context: PlatformContext): Int =
    if (currentWindowLandscapeOrientation(context) == PlatformOrientation.LandscapeLeft) -1 else 1

internal fun submitDanmaku(
    draft: String,
    aid: Long,
    cid: Long,
    positionMs: Long,
    container: AppContainer,
    scope: CoroutineScope,
    viewModel: VideoViewModel,
    danmakuController: DanmakuController,
    currentPosition: () -> Long?,
    onSent: () -> Unit,
) {
    val text = draft.trim()
    when {
        text.isEmpty() -> Unit
        !container.session.isLoggedIn() -> viewModel.showLoginHint()
        else -> scope.launch {
            container.danmaku.send(aid, cid, text, positionMs)
                .onSuccess { dmid ->
                    onSent()
                    val showAtMs = maxOf(positionMs, currentPosition() ?: positionMs)
                    danmakuController.appendSelf(content = text, timeMs = showAtMs, serverId = dmid)
                    danmakuController.reload(positionMs)
                    viewModel.showMessage("弹幕已发送")
                }
                .onFailure { viewModel.showMessage(it.message ?: "发送弹幕失败") }
        }
    }
}

internal fun VideoUiState.qualityLabel(): String? {
    val source = source ?: return null
    val active = source.qualities.firstOrNull { it.quality == activeQuality }
    return active?.label?.takeIf { it.isNotBlank() } ?: "${activeQuality}P"
}

internal val DETAIL_PAGES = listOf("info", "comment")

@Stable
internal class PlayerFullscreenController(
    val fullscreen: Boolean,
    val portraitStage: Boolean,
    val deviceSide: Int,
    val applyFullscreen: (Boolean) -> Unit,
)

@Composable
internal fun rememberPlayerFullscreenController(
    videoAspect: Float,
    autoRotateMode: Int,
    inPipMode: Boolean,
    orientationEnabled: Boolean = true,
): PlayerFullscreenController {
    val screenConfig = LocalScreenConfig.current
    val windowLandscape = screenConfig.isLandscape
    val isWideScreen = screenConfig.maxScreenWidthDp >= WideScreenMinWidthDp
    val settings = LocalAppContainer.current?.settings
    val rawAllowLandscape = settings?.allowLandscape?.collectAsStateWithLifecycle()?.value ?: false
    val foldableMode = settings?.foldableMode?.collectAsStateWithLifecycle()?.value ?: false
    val allowLandscape = resolveEffectiveAllowLandscape(
        rawAllowLandscape = rawAllowLandscape,
        foldableMode = foldableMode,
        isWideScreen = isWideScreen,
    )
    val landscapeAutoFullscreen = settings?.landscapeAutoFullscreen?.collectAsStateWithLifecycle()?.value ?: false
    val portraitFullscreenOnly = settings?.portraitFullscreen?.collectAsStateWithLifecycle()?.value ?: false
    val angleDegrees = settings?.autoRotateAngleDegrees?.collectAsStateWithLifecycle()?.value ?: 30
    val delayMs = settings?.autoRotateDelayMs?.collectAsStateWithLifecycle()?.value ?: 500
    val ignoreSystemLock = settings?.autoRotateIgnoreSystemLock?.collectAsStateWithLifecycle()?.value ?: false
    var fullscreen by rememberSaveable {
        mutableStateOf(windowLandscape && allowLandscape && landscapeAutoFullscreen)
    }
    val rotatesInPlace = rememberFullscreenRotationPolicy().rotateInPlace
    val allowAutoLandscape = videoAspect >= 1f
    val autoFullscreenOnSensor = landscapeAutoFullscreen || !allowLandscape
    val sensorEnabled = orientationEnabled && autoRotateMode > 0
    val checkIsAutoRotate = platformSupportsOrientationAngleThreshold && !ignoreSystemLock
    val reading = rememberDeviceOrientationReading(
        mode = if (sensorEnabled) autoRotateMode else 0,
        angleDegrees = angleDegrees,
        delayMs = delayMs,
    )
    var deviceSide by remember { mutableIntStateOf(0) }
    var isManualFS by rememberSaveable { mutableStateOf(false) }
    var lastHandledSequence by remember { mutableLongStateOf(0L) }
    var prevWindowLandscape by remember { mutableStateOf(windowLandscape) }

    if (
        shouldAutoEnterFullscreenOnWindowLandscape(
            wasWindowLandscape = prevWindowLandscape,
            nowWindowLandscape = windowLandscape,
            fullscreen = fullscreen,
            effectiveAllowLandscape = allowLandscape,
            landscapeAutoFullscreen = landscapeAutoFullscreen,
            allowAutoLandscape = allowAutoLandscape,
            inPipMode = inPipMode,
            orientationEnabled = orientationEnabled,
        )
    ) {
        isManualFS = false
        fullscreen = true
    } else if (
        shouldAutoExitFullscreenOnWindowPortrait(
            wasWindowLandscape = prevWindowLandscape,
            nowWindowLandscape = windowLandscape,
            fullscreen = fullscreen,
            isManualFS = isManualFS,
            effectiveAllowLandscape = allowLandscape,
            landscapeAutoFullscreen = landscapeAutoFullscreen,
            allowAutoLandscape = allowAutoLandscape,
            inPipMode = inPipMode,
            orientationEnabled = orientationEnabled,
        )
    ) {
        fullscreen = false
    }
    if (prevWindowLandscape != windowLandscape) {
        prevWindowLandscape = windowLandscape
    }

    val portraitStage = resolvePortraitStage(
        videoAspect = videoAspect,
        inLandscapeFullscreen = fullscreen && (windowLandscape || rotatesInPlace),
        portraitFullscreenOnly = portraitFullscreenOnly,
        windowLandscape = windowLandscape,
    )
    val applyFullscreen: (Boolean) -> Unit = { value ->
        isManualFS = true
        fullscreen = value
    }

    LaunchedEffect(
        reading,
        sensorEnabled,
        checkIsAutoRotate,
        allowAutoLandscape,
        autoFullscreenOnSensor,
        isWideScreen,
        windowLandscape,
        inPipMode,
    ) {
        if (!sensorEnabled) {
            deviceSide = 0
            lastHandledSequence = 0L
            return@LaunchedEffect
        }
        if (reading.sequence < lastHandledSequence) {
            lastHandledSequence = 0L
        }
        if (reading.sequence == 0L || reading.sequence == lastHandledSequence) {
            return@LaunchedEffect
        }
        lastHandledSequence = reading.sequence
        if (inPipMode) return@LaunchedEffect

        val orientation = reading.orientation ?: return@LaunchedEffect
        when (orientation) {
            DeviceSensorOrientation.PortraitUp -> deviceSide = 0
            DeviceSensorOrientation.LandscapeLeft -> deviceSide = -1
            DeviceSensorOrientation.LandscapeRight -> deviceSide = 1
            DeviceSensorOrientation.PortraitDown -> Unit
        }
        if (checkIsAutoRotate &&
            !reading.isSystemAutoRotate &&
            (!fullscreen ||
                !allowAutoLandscape ||
                orientation == DeviceSensorOrientation.PortraitUp ||
                orientation == DeviceSensorOrientation.PortraitDown)
        ) {
            return@LaunchedEffect
        }
        when (orientation) {
            DeviceSensorOrientation.PortraitUp -> {
                if (autoFullscreenOnSensor && allowAutoLandscape && fullscreen && !isManualFS) {
                    fullscreen = false
                }
            }
            DeviceSensorOrientation.PortraitDown -> Unit
            DeviceSensorOrientation.LandscapeLeft,
            DeviceSensorOrientation.LandscapeRight,
            -> {
                if (autoFullscreenOnSensor &&
                    allowAutoLandscape &&
                    !fullscreen &&
                    !(isWideScreen && windowLandscape && isManualFS)
                ) {
                    isManualFS = false
                    fullscreen = true
                }
            }
        }
    }

    return PlayerFullscreenController(
        fullscreen = fullscreen,
        portraitStage = portraitStage,
        deviceSide = deviceSide,
        applyFullscreen = applyFullscreen,
    )
}

internal fun shareVideo(context: PlatformContext, title: String, bvid: String) {
    shareText(context, "$title\nhttps://www.bilibili.com/video/$bvid", "分享视频")
}

@Composable
internal fun VideoScreenDialogs(
    coinDialogVisible: Boolean,
    coined: Int,
    onSelectCoin: (Int) -> Unit,
    onDismissCoin: () -> Unit,
    favoriteFolders: List<FavoriteFolder>?,
    onConfirmFavorite: (addMediaIds: List<Long>, delMediaIds: List<Long>, nowFavorited: Boolean) -> Unit,
    onDismissFavorite: () -> Unit,
    onCreateFavoriteFolder: (suspend (title: String, intro: String, isPrivate: Boolean) -> Result<FavoriteFolder>)? = null,
    danmakuSettingsDialogVisible: Boolean = false,
    danmakuSettings: DanmakuSettings? = null,
    settingsRepository: SettingsRepository? = null,
    onDismissDanmakuSettings: () -> Unit = {},
    chapterDialogVisible: Boolean = false,
    chapters: List<VideoChapter> = emptyList(),
    showChapterThumbnails: Boolean = true,
    positionMs: Long = 0L,
    onSelectChapter: (VideoChapter) -> Unit = {},
    onDismissChapter: () -> Unit = {},
    sponsorSubmitDialog: (@Composable (inlineInStage: Boolean) -> Unit)? = null,
    castDialog: (@Composable (inlineInStage: Boolean) -> Unit)? = null,
    downloadDialog: (@Composable (inlineInStage: Boolean) -> Unit)? = null,
    reportVideoDialog: (@Composable (inlineInStage: Boolean) -> Unit)? = null,
    inlineInStage: Boolean = false,
) {
    if (danmakuSettingsDialogVisible && danmakuSettings != null && settingsRepository != null) {
        DanmakuSettingsDialog(
            settings = danmakuSettings,
            repository = settingsRepository,
            onDismiss = onDismissDanmakuSettings,
            inlineInStage = inlineInStage,
        )
    }

    if (!inlineInStage && coinDialogVisible) {
        CoinDialog(
            remaining = (2 - coined).coerceIn(1, 2),
            onSelect = onSelectCoin,
            onDismiss = onDismissCoin,
        )
    }

    if (!inlineInStage) {
        favoriteFolders?.let { folders ->
            FavoriteFolderDialog(
                folders = folders,
                onConfirm = onConfirmFavorite,
                onDismiss = onDismissFavorite,
                onCreateFolder = onCreateFavoriteFolder,
            )
        }
    }

    if (chapterDialogVisible && chapters.isNotEmpty()) {
        ChapterDialog(
            chapters = chapters,
            positionMs = positionMs,
            onSelectChapter = onSelectChapter,
            onDismiss = onDismissChapter,
            showThumbnails = showChapterThumbnails,
            inlineInStage = inlineInStage,
        )
    }

    sponsorSubmitDialog?.invoke(inlineInStage)
    castDialog?.invoke(inlineInStage)
    downloadDialog?.invoke(inlineInStage)
    reportVideoDialog?.invoke(inlineInStage)
}

@Composable
internal fun rememberSponsorSubmitDialog(
    visible: Boolean,
    bvid: String,
    cid: Long,
    durationMs: Long,
    currentPositionMs: () -> Long,
    controller: SponsorBlockController,
    sponsorUserIdProvider: () -> String,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
): (@Composable (Boolean) -> Unit)? = if (visible && cid > 0L) {
    { inlineInStage ->
        SponsorSubmitDialog(
            bvid = bvid,
            cid = cid,
            durationMs = durationMs,
            currentPositionMs = currentPositionMs,
            controller = controller,
            sponsorUserIdProvider = sponsorUserIdProvider,
            inlineInStage = inlineInStage,
            onSuccess = onSuccess,
            onDismiss = onDismiss,
        )
    }
} else null

@Composable
internal fun rememberCastDialog(
    visible: Boolean,
    bvid: String,
    cid: Long,
    qn: Int,
    title: String,
    positionProvider: () -> Long,
    onDismiss: () -> Unit,
): (@Composable (Boolean) -> Unit)? = if (visible && cid > 0L) {
    { inlineInStage ->
        erl.bilico.feature.cast.CastSheet(
            request = erl.bilico.feature.cast.CastMediaRequest(
                title = title,
                bvid = bvid,
                cid = cid,
                qn = qn,
                initialPositionMs = positionProvider(),
            ),
            inlineInStage = inlineInStage,
            onDismiss = onDismiss,
        )
    }
} else null

@Composable
internal fun rememberReportVideoDialog(
    visible: Boolean,
    aid: Long,
    bvid: String,
    title: String,
    onDismiss: () -> Unit,
): (@Composable (Boolean) -> Unit)? = if (visible && aid > 0L) {
    { inlineInStage ->
        erl.bilico.ui.components.ReportDialog(
            target = erl.bilico.ui.components.ReportTarget.Video(
                aid = aid,
                bvid = bvid,
                title = title,
            ),
            inlineInStage = inlineInStage,
            onDismiss = onDismiss,
        )
    }
} else null

@Composable
internal fun BindPlayerEvents(
    player: BiliPlayer,
    viewModel: VideoViewModel,
    container: AppContainer,
    bvid: String,
    onPlayingChanged: (Boolean) -> Unit,
    onBufferingChanged: (Boolean) -> Unit,
    onPlayIntentChanged: (Boolean) -> Unit = {},
    onError: (String) -> Unit,
    onVideoAspectChanged: (Float) -> Unit = {},
    onPlaybackEnded: (() -> Unit)? = null,
    onPlaybackLeaveEnded: (() -> Unit)? = null,
) {
    val currentOnPlaying by rememberUpdatedState(onPlayingChanged)
    val currentOnBuffering by rememberUpdatedState(onBufferingChanged)
    val currentOnPlayIntent by rememberUpdatedState(onPlayIntentChanged)
    val currentOnError by rememberUpdatedState(onError)
    val currentOnAspect by rememberUpdatedState(onVideoAspectChanged)
    val currentOnEnded by rememberUpdatedState(onPlaybackEnded)
    val currentOnLeaveEnded by rememberUpdatedState(onPlaybackLeaveEnded)
    val currentViewModel by rememberUpdatedState(viewModel)
    val currentBvid by rememberUpdatedState(bvid)

    fun ownsCurrentMedia(): Boolean = PlaybackBridge.isRouteMediaOwned(player, currentBvid)

    DisposableEffect(player, bvid) {
        currentOnPlaying(player.isPlaying)
        currentOnBuffering(player.playbackState == PlayerStates.STATE_BUFFERING)
        currentOnPlayIntent(player.hasPlayIntent)
        val initialSize = player.videoSize
        if (ownsCurrentMedia() && initialSize.width > 0 && initialSize.height > 0) {
            currentOnAspect(initialSize.width.toFloat() / initialSize.height.toFloat())
        }
        val listener = object : BiliPlayerListener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                currentOnPlaying(isPlaying)
                if (isPlaying) currentOnLeaveEnded?.invoke()
            }

            override fun onPlayIntentChanged(hasPlayIntent: Boolean) {
                currentOnPlayIntent(hasPlayIntent)
            }

            override fun onVideoSizeChanged(width: Int, height: Int) {
                if (ownsCurrentMedia() && width > 0 && height > 0) {
                    currentOnAspect(width.toFloat() / height.toFloat())
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                currentOnBuffering(state == PlayerStates.STATE_BUFFERING)
                currentOnPlayIntent(player.hasPlayIntent)
                if (state == PlayerStates.STATE_READY) {
                    currentViewModel.markPlaybackStarted()
                } else if (state == PlayerStates.STATE_ENDED) {
                    currentViewModel.flushHeartbeat(player.duration.coerceAtLeast(0L) / 1000, container.scope)
                    val ended = currentOnEnded
                    if (ended != null) ended() else currentViewModel.playNextPart()
                }
                if (state != PlayerStates.STATE_ENDED) currentOnLeaveEnded?.invoke()
            }

            override fun onPlayerError(message: String) {
                currentOnError(message)
            }
        }
        player.addListener(listener)
        onDispose {
            currentViewModel.flushHeartbeat(player.currentPosition.coerceAtLeast(0L) / 1000, container.scope)
            player.removeListener(listener)
        }
    }
}

@Composable
internal fun BoxScope.VideoMessageToast(
    message: String?,
    inPipMode: Boolean,
    inFullscreen: Boolean = false,
) {
    val shouldShow = message != null && !inPipMode
    var retainedMessage by remember { mutableStateOf(message) }
    val visibilityState = remember { MutableTransitionState(shouldShow) }
    visibilityState.targetState = shouldShow
    SideEffect {
        if (message != null) {
            retainedMessage = message
        } else if (visibilityState.isIdle && !visibilityState.currentState) {
            retainedMessage = null
        }
    }
    AnimatedVisibility(
        visibleState = visibilityState,
        enter = fadeIn(tween(220, easing = ColorOSMoveEase)) +
            slideInVertically(tween(220, easing = ColorOSMoveEase)) { it },
        exit = fadeOut(tween(180, easing = ColorOSMoveEase)) +
            slideOutVertically(tween(180, easing = ColorOSMoveEase)) { it },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .then(if (inFullscreen) Modifier else Modifier.navigationBarsPadding())
            .padding(bottom = if (inFullscreen) 64.dp else 96.dp),
    ) {
        retainedMessage?.let { text ->
            Text(
                text = text,
                modifier = Modifier
                    .clip(SquircleShape(8.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = COUITheme.textStyles.footnote1,
                color = Color.White,
            )
        }
    }
}

/** 在合集剧集列表里定位当前正在播放的条目索引。 */
internal fun findCurrentCollectionEpisodeIndex(
    episodes: List<VideoEpisode>,
    currentBvid: String,
    currentCid: Long,
): Int {
    if (episodes.isEmpty()) return -1
    if (currentCid > 0L) {
        val exact = episodes.indexOfFirst { it.bvid == currentBvid && it.cid == currentCid }
        if (exact >= 0) return exact
    }
    val byBvidNoCid = episodes.indexOfFirst { it.bvid == currentBvid && it.cid <= 0L }
    if (byBvidNoCid >= 0) return byBvidNoCid
    // 同一视频有多个分 P，合集只登记了首 P 的 cid：播到末 P 时按 bvid 回退定位当前集。
    val byBvid = episodes.indexOfLast { it.bvid == currentBvid }
    if (byBvid >= 0) return byBvid
    return if (currentCid > 0L) episodes.indexOfFirst { it.cid == currentCid } else -1
}

/** 按自动连播或列表循环规则解析合集里的下一集；不在合集内或已是末集且不循环时返回 null。 */
internal fun resolveNextCollectionEpisode(
    detail: VideoDetail?,
    currentBvid: String,
    currentCid: Long,
    loop: Boolean,
): VideoEpisode? {
    val episodes = detail?.collection?.episodes ?: return null
    if (episodes.size <= 1) return null
    val resolvedBvid = detail.bvid.ifBlank { currentBvid }
    val currentIndex = findCurrentCollectionEpisodeIndex(episodes, resolvedBvid, currentCid)
    if (currentIndex < 0) return null
    val nextIndex = currentIndex + 1
    return when {
        nextIndex in episodes.indices -> episodes[nextIndex]
        loop -> episodes.first()
        else -> null
    }
}

private fun playNextCollectionEpisode(
    state: VideoUiState,
    bvid: String,
    loop: Boolean,
    player: BiliPlayer,
    viewModel: VideoViewModel,
    nav: NavState,
    onAutoNavigateVideo: ((String) -> Unit)?,
): Boolean {
    val detail = state.detail ?: return false
    val resolvedBvid = detail.bvid.ifBlank { bvid }
    val currentCid = state.selectedCid.takeIf { it > 0L } ?: detail.cid
    val nextEpisode = resolveNextCollectionEpisode(detail, resolvedBvid, currentCid, loop) ?: return false
    if (nextEpisode.bvid == resolvedBvid) {
        val targetCid = nextEpisode.cid.takeIf { it > 0L } ?: detail.pages.firstOrNull()?.cid ?: 0L
        if (targetCid > 0L && targetCid != currentCid && viewModel.playPartByCid(targetCid)) {
            return true
        }
        if (loop) {
            player.seekTo(0L)
            player.play()
            return true
        }
        return false
    }
    onAutoNavigateVideo?.invoke(nextEpisode.bvid)
    nav.replaceTop(Route.Video(nextEpisode.bvid, 0L, nextEpisode.cid))
    return true
}

internal fun handleVideoPlaybackEnded(
    mode: PlaybackEndMode,
    player: BiliPlayer,
    viewModel: VideoViewModel,
    nav: NavState,
    state: VideoUiState,
    bvid: String = viewModel.currentBvid,
    blocks: BlockSnapshot = BlockSnapshot(),
    popupIncludesSelections: Boolean = false,
    onPromptAutoNextRecommend: ((AutoNextTarget) -> Unit)? = null,
    onAutoNavigateVideo: ((String) -> Unit)? = null,
) {
    PlaybackBridge.activeMediaId.takeIf { it.isNotEmpty() }?.let(PlaybackPositions::forget)
    val liveState = if (viewModel.currentBvid == bvid) viewModel.state.value else state
    when (mode) {
        PlaybackEndMode.OFF -> Unit
        PlaybackEndMode.SINGLE_LOOP -> {
            player.seekTo(0L)
            player.play()
        }
        PlaybackEndMode.LIST_LOOP -> {
            if (viewModel.playNextPart(loop = false)) return
            val queued = nav.playQueue.next(loop = true)
            if (queued != null) {
                onAutoNavigateVideo?.invoke(queued.video.bvid)
                nav.replaceTop(
                    Route.Video(
                        bvid = queued.video.bvid,
                        startSec = queued.startSec,
                        cover = queued.video.cover,
                        initialAspect = VideoAspectCache.resolve(queued.video.bvid, queued.video.aspect),
                    ),
                )
                return
            }
            if (playNextCollectionEpisode(liveState, bvid, loop = true, player, viewModel, nav, onAutoNavigateVideo)) return
            if (viewModel.playNextPart(loop = true)) return
            player.seekTo(0L)
            player.play()
        }
        PlaybackEndMode.AUTO_NEXT -> {
            val detail = liveState.detail
            val resolvedBvid = detail?.bvid?.ifBlank { bvid } ?: bvid
            val currentCid = liveState.selectedCid.takeIf { it > 0L } ?: detail?.cid ?: 0L
            val nextPartIndex = liveState.selectedPartIndex + 1
            val nextPart = detail?.pages?.getOrNull(nextPartIndex)
            if (nextPart != null) {
                if (popupIncludesSelections && onPromptAutoNextRecommend != null) {
                    val partTitle = nextPart.title.ifBlank { "第 ${nextPart.index} P" }
                    onPromptAutoNextRecommend(
                        AutoNextTarget.Part(
                            bvid = resolvedBvid,
                            partIndex = nextPartIndex,
                            cid = nextPart.cid,
                            title = "P${nextPart.index} $partTitle",
                            cover = detail.cover,
                        ),
                    )
                    return
                }
                if (viewModel.playNextPart(loop = false)) return
            }
            val nextQueued = nav.playQueue.peekNext()
            if (nextQueued != null) {
                if (onPromptAutoNextRecommend != null) {
                    onPromptAutoNextRecommend(AutoNextTarget.Queue(nextQueued))
                    return
                }
                val queued = nav.playQueue.next()
                if (queued != null) {
                    onAutoNavigateVideo?.invoke(queued.video.bvid)
                    nav.replaceTop(
                        Route.Video(
                            bvid = queued.video.bvid,
                            startSec = queued.startSec,
                            cover = queued.video.cover,
                            initialAspect = VideoAspectCache.resolve(queued.video.bvid, queued.video.aspect),
                        ),
                    )
                    return
                }
            }
            val nextEpisode = resolveNextCollectionEpisode(detail, resolvedBvid, currentCid, loop = false)
            if (nextEpisode != null) {
                if (popupIncludesSelections && onPromptAutoNextRecommend != null) {
                    onPromptAutoNextRecommend(
                        AutoNextTarget.Episode(
                            episode = nextEpisode,
                            cover = detail?.cover.orEmpty(),
                        ),
                    )
                    return
                }
                if (playNextCollectionEpisode(liveState, bvid, loop = false, player, viewModel, nav, onAutoNavigateVideo)) return
            }
            val next = liveState.related.firstOrNull { candidate ->
                candidate.bvid != bvid && blocks.shouldShowFeedVideo(candidate, isRelated = true)
            } ?: return
            if (onPromptAutoNextRecommend != null) {
                onPromptAutoNextRecommend(AutoNextTarget.Recommend(next))
            } else {
                onAutoNavigateVideo?.invoke(next.bvid)
                nav.replaceTop(Route.Video(next.bvid, 0L))
            }
        }
    }
}
