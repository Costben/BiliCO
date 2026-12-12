package erl.bilico.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import erl.bilico.di.AppContainer
import erl.bilico.feature.article.ArticleScreen
import erl.bilico.feature.chat.ChatScreen
import erl.bilico.feature.comment.EmoteManagerScreen
import erl.bilico.feature.download.DownloadsScreen
import erl.bilico.feature.dynamic.DynamicDetailScreen
import erl.bilico.feature.favorite.FavoriteFolderScreen
import erl.bilico.feature.favorite.FavoriteFoldersScreen
import erl.bilico.feature.following.FollowingScreen
import erl.bilico.feature.history.HistoryScreen
import erl.bilico.feature.live.LiveRoomScreen
import erl.bilico.feature.login.LoginScreen
import erl.bilico.feature.login.WebLoginScreen
import erl.bilico.feature.me.WebProfileEditScreen
import erl.bilico.feature.message.MessageScreen
import erl.bilico.feature.pgc.BangumiFollowScreen
import erl.bilico.feature.pgc.PgcScreen
import erl.bilico.feature.search.SearchScreen
import erl.bilico.feature.settings.AboutScreen
import erl.bilico.feature.settings.BlockManagerScreen
import erl.bilico.feature.settings.LandscapeSplitLayoutSettingsScreen
import erl.bilico.feature.settings.SettingsCategoryScreen
import erl.bilico.feature.settings.SettingsScreen
import erl.bilico.feature.settings.StatsOverlaySettingsScreen
import erl.bilico.feature.settings.WideScreenSettingsScreen
import erl.bilico.feature.space.SpaceCollectionScreen
import erl.bilico.feature.space.SpaceScreen
import erl.bilico.feature.update.UpdateScreen
import erl.bilico.feature.video.VideoScreen
import erl.bilico.data.settings.PredictiveBackBackdropStyle
import erl.bilico.feature.watchlater.WatchLaterScreen
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.ScreenConfig
import erl.bilico.platform.platformUsesOffscreenExpandCompositing
import erl.bilico.ui.components.InAppWebScreen
import io.github.suqi8.coui.kmp.basic.LocalTransitionFastGlass
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.utils.CardExpandBackdropStyle
import io.github.suqi8.coui.kmp.utils.CardExpandTransitionDefaults
import io.github.suqi8.coui.kmp.utils.PredictiveBackMotionDefaults
import io.github.suqi8.coui.kmp.utils.predictiveBackBackgroundScrim

@Composable
internal fun RouteLayer(
    entry: NavEntry,
    index: Int,
    lastIndex: Int,
    widthPx: Float,
    screenCorner: Dp,
    nav: NavState,
    container: AppContainer,
    screenConfig: ScreenConfig,
    frozen: FrozenPortrait?,
) {
    val progress: () -> Float = { entry.progress.value }
    val isMinimized = index < 0
    val activeTop = nav.stack.lastOrNull { !it.exiting }
    val activeBelowTop = nav.stack.filter { !it.exiting }.let { if (it.size >= 2) it[it.size - 2] else null }
    val isTop = !isMinimized && entry === activeTop
    val keepSurface = isTop || (
        !isMinimized && entry.exiting &&
            !(entry.route is Route.Video && activeTop?.route is Route.Video)
        )
    val belowTop = !isMinimized && entry === activeBelowTop
    val slideDriver = activeTop?.takeIf { it.animating || it.previewing } ?: nav.stack.lastOrNull { it.exiting } ?: activeTop
    val topProgress: () -> Float = { slideDriver?.progress?.value ?: 1f }
    val slide = !isMinimized && !entry.expand && (entry === slideDriver || (slideDriver != null && !slideDriver.expand))
    val slideDriverIndex = if (slideDriver != null) nav.stack.indexOf(slideDriver) else -1
    val belowSlideDriver = !isMinimized && index >= 0 && slideDriverIndex > 0 && index == slideDriverIndex - 1
    val driverTransitioning = slideDriver != null &&
        (slideDriver.exiting || slideDriver.animating || slideDriver.previewing || slideDriver.belowFrozen)
    val backdropStyle by container.settings.predictiveBackBackdropStyle.collectAsStateWithLifecycle()
    val backdropExpanding = slideDriver?.expand == true
    // 四档互斥：模糊两种转场都用模糊；压暗两种转场都用遮罩；
    // COUI 风格页面切换压暗，卡片展开/返回模糊；无则都不生效。
    val routeBackdropBlur = when (backdropStyle) {
        PredictiveBackBackdropStyle.BLUR -> true
        PredictiveBackBackdropStyle.DIM -> false
        PredictiveBackBackdropStyle.BLUR_AND_DIM -> backdropExpanding
        PredictiveBackBackdropStyle.NONE -> false
    }
    val routeBackdropDim = when (backdropStyle) {
        PredictiveBackBackdropStyle.BLUR -> false
        PredictiveBackBackdropStyle.DIM -> true
        PredictiveBackBackdropStyle.BLUR_AND_DIM -> !backdropExpanding
        PredictiveBackBackdropStyle.NONE -> false
    }
    val routeBackdropActive = belowSlideDriver && slideDriver != null && (driverTransitioning || topProgress() < 1f)
    val routeBackdropProgress: () -> Float = {
        val progress = topProgress().coerceIn(0f, 1f)
        if (slideDriver?.expand == true && (slideDriver.exiting || slideDriver.previewing)) {
            ((progress - LandedProgress) / (1f - LandedProgress)).coerceIn(0f, 1f)
        } else {
            progress
        }
    }
    val routeBackdropStyle = if (slideDriver?.expand == true) {
        CardExpandTransitionDefaults.DefaultBackdropStyle.copy(blurEnabled = BlurEffectsEnabled)
    } else {
        CardExpandTransitionDefaults.DefaultBackdropStyle.copy(
            blurEnabled = BlurEffectsEnabled,
            minScale = 1f,
        )
    }
    val cornerShape = remember(screenCorner) { SquircleShape(screenCorner) }

    val covered by remember(isMinimized, index, nav.stack.size) {
        derivedStateOf {
            isMinimized || (index >= 0 && nav.stack.drop(index + 1).any {
                !it.exiting && !it.previewing && it.progress.value >= 1f
            })
        }
    }

    val freezePlaybackOnIosExit = !platformUsesOffscreenExpandCompositing && (entry.exiting || entry.previewing)
    val bypassExitSnapshot = entry.hasSurfaceView || (entry.route.isPlayback() && !freezePlaybackOnIosExit)
    val freezeSelf = !bypassExitSnapshot && (
        (!entry.route.isPlayback() && entry.expand && entry.animating) ||
            entry.exiting ||
            entry.previewing
        )
    val freezeBelow = belowSlideDriver &&
        !bypassExitSnapshot &&
        slideDriver != null &&
        slideDriver.belowFrozen &&
        !(entry.route == Route.Main && slideDriver.minimizingToOrb)
    val freezeSnapshot = freezeSelf || freezeBelow
    // iOS 退场期间 BiliPlayerSurface 会立即卸载 UIKitView 改画静态帧，允许快照就绪后折叠内容子树让出触摸命中。
    val hasPlatformView = entry.hasSurfaceView ||
        (entry.route.isPlayback() && !freezePlaybackOnIosExit) ||
        entry.route is Route.WebPage ||
        entry.route is Route.WebLogin ||
        entry.route is Route.WebProfileEdit
    val allowPointerThroughWhenFrozen = entry.exiting && !entry.previewing && !hasPlatformView

    // 退场动画期间只要内容子树仍处于放置状态（如 Android 播放页实时缩放或快照捕获前几帧），
    // 把实际树压到栈顶页面 zIndex 之下并将视觉输出镜像回顶层，确保触摸直接落到下方目标页面不中断。
    val frozenContentCollapsed = remember(entry) { mutableStateOf(false) }
    val mirrorToOverlay = entry.exiting &&
        !entry.previewing &&
        !entry.hasSurfaceView &&
        !frozenContentCollapsed.value &&
        !isMinimized
    val mirrorLayer = rememberGraphicsLayer()
    val layerZIndex = when {
        isMinimized -> -1f
        mirrorToOverlay -> 0.5f + index * 0.01f
        else -> 1f + index * 0.01f
    }

    val layer = Modifier
        .fillMaxSize()
        .zIndex(layerZIndex)
        .then(
            if (isTop) {
                Modifier
                    .pointerInput(nav, entry) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.any { it.pressed }) {
                                    nav.releaseFrozenBelowOnTouch()
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
            } else {
                Modifier
            },
        )
        .then(
            if (mirrorToOverlay) {
                Modifier.drawWithContent {
                    if (!mirrorLayer.isReleased) {
                        mirrorLayer.record {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            } else {
                Modifier
            },
        )
        .graphicsLayer {
            if (isMinimized) {
                alpha = 0f
                scaleX = 0f
                scaleY = 0f
                clip = false
                return@graphicsLayer
            }
            if (slide) {
                translationX = when {
                    entry === slideDriver -> (1f - progress()) * widthPx
                    isTop || belowTop -> -topProgress() * widthPx / RouteParallaxDivisor
                    else -> 0f
                }
                if (entry === slideDriver && progress() < 1f) {
                    shape = cornerShape
                    clip = true
                } else {
                    clip = false
                }
            }
        }
        .drawWithContent {
            if (!covered) {
                drawContent()
            }
        }
        .then(
            if (BlurEffectsEnabled && backdropStyle != PredictiveBackBackdropStyle.DIM) {
                Modifier.fastTransitionBackdrop(
                    active = { routeBackdropActive && routeBackdropBlur },
                    progress = { if (routeBackdropActive && routeBackdropBlur) routeBackdropProgress() else 0f },
                    style = routeBackdropStyle,
                    freezeKey = slideDriver?.belowFrozen == true,
                )
            } else {
                Modifier
            },
        )
        .predictiveBackBackgroundScrim(
            active = { routeBackdropDim && routeBackdropActive },
            backProgress = { (1f - routeBackdropProgress()).coerceIn(0f, 1f) },
            maxAlpha = PredictiveBackMotionDefaults.BACK_SCRIM_MAX_ALPHA,
            color = Color.Black,
        )

    val transition = remember(entry) {
        RouteTransition(
            progress = progress,
            exiting = { entry.exiting || entry.previewing },
        )
    }

    val freeze = if (!entry.route.isPlayback() || !isTop) frozen else null
    val layerConfig = freeze?.configuration ?: screenConfig
    val freezeLayout = Modifier.layout { measurable, constraints ->
        val inner = if (freeze != null) Constraints.fixed(freeze.width, freeze.height) else constraints
        val placeable = measurable.measure(inner)
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
    }

    // 非栈顶页仍留在组合树里，必须按 isTop 停用其返回分发器，避免后台页面抢走栈顶预测性返回。
    val routeDispatcherOwner = rememberNavigationEventDispatcherOwner(
        enabled = isTop,
        parent = LocalNavigationEventDispatcherOwner.current,
    )
    SideEffect {
        routeDispatcherOwner.navigationEventDispatcher.isEnabled = isTop
    }

    // 3x iPhone 屏以 2.25x（约 345 PPI，高于视网膜阈值）采样静态快照，2x iPad 维持 1.0x 原生分辨率：
    // 外观与 3x 无可分辨差异，但像素量与纹理上传减半、模糊开销降为 42%。
    val iosRetinaSnapshotScale = (2.25f / LocalDensity.current.density).coerceIn(0.67f, 1f)
    val exitRasterizeScale = when {
        platformUsesOffscreenExpandCompositing -> 1f
        freezeSelf && (entry.exiting || entry.previewing) -> if (entry.expand) iosRetinaSnapshotScale else 1f
        freezeBelow -> iosRetinaSnapshotScale
        else -> 0f
    }

    CompositionLocalProvider(
        LocalRouteTransition provides transition,
        LocalRouteIsTop provides isTop,
        LocalRouteKeepSurface provides keepSurface,
        LocalRouteMinimized provides isMinimized,
        LocalNavEntry provides entry,
        LocalScreenConfig provides layerConfig,
        LocalNavigationEventDispatcherOwner provides routeDispatcherOwner,
        LocalTransitionFastGlass provides (
            platformReduceExitRouteBlur &&
                (entry.exiting || entry.animating || entry.previewing || entry.belowFrozen || (belowSlideDriver && driverTransitioning))
            ),
    ) {
        Box(layer.then(freezeLayout)) {
            if (entry.hasExpandOrigin || entry.route.isPlayback() || entry.route is Route.Opus) {
                ExpandLayer(entry, screenCorner, progress, { entry.fade.value }, { entry.offset.value }) {
                    ExitSnapshotHost(
                        exiting = freezeSnapshot,
                        hasSurfaceView = bypassExitSnapshot,
                        allowPointerThroughWhenFrozen = allowPointerThroughWhenFrozen,
                        rasterizeScale = exitRasterizeScale,
                        deferCaptureFrame = freezePlaybackOnIosExit && entry.route.isPlayback(),
                        collapsedState = frozenContentCollapsed,
                    ) {
                        RouteContent(entry.route, nav, container)
                    }
                }
            } else {
                ExitSnapshotHost(
                    exiting = freezeSnapshot,
                    hasSurfaceView = bypassExitSnapshot,
                    allowPointerThroughWhenFrozen = allowPointerThroughWhenFrozen,
                    rasterizeScale = exitRasterizeScale,
                    collapsedState = frozenContentCollapsed,
                ) {
                    RouteContent(entry.route, nav, container)
                }
            }
        }
        if (mirrorToOverlay) {
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(1f + index * 0.01f)
                    .drawBehind {
                        progress()
                        entry.fade.value
                        entry.offset.value
                        if (!mirrorLayer.isReleased) {
                            drawLayer(mirrorLayer)
                        }
                    },
            )
        }
    }
}

@Composable
private fun RouteContent(route: Route, nav: NavState, container: AppContainer) {
    when (route) {
        Route.Main -> MainShell(nav, container)
        is Route.Video -> VideoScreen(
            container = container,
            nav = nav,
            bvid = route.bvid,
            startPositionMs = route.startSec * 1000,
            initialCid = route.cid,
            commentRootId = route.commentRootId,
            commentTargetId = route.commentTargetId,
            commentMatchAuthor = route.commentMatchAuthor,
            commentMatchText = route.commentMatchText,
            offline = route.offline,
            promoted = route.promoted,
            cover = route.cover,
        )
        is Route.LiveRoom -> LiveRoomScreen(container, nav, route.roomId)
        is Route.Space -> SpaceScreen(nav, container, route.mid)
        is Route.SpaceCollection -> SpaceCollectionScreen(
            nav = nav,
            container = container,
            mid = route.mid,
            collectionId = route.collectionId,
            isSeason = route.isSeason,
            title = route.title,
            total = route.total,
        )
        Route.History -> HistoryScreen(container, nav)
        Route.Favorites -> FavoriteFoldersScreen(container, nav)
        is Route.FavoriteFolder -> FavoriteFolderScreen(container, nav, route.mediaId, route.title)
        Route.WatchLater -> WatchLaterScreen(container, nav)
        Route.Downloads -> DownloadsScreen(container, nav)
        Route.Following -> FollowingScreen(container, nav)
        Route.Settings -> SettingsScreen(container, nav)
        is Route.SettingsCategory -> SettingsCategoryScreen(container, nav, route.categoryKey)
        Route.StatsOverlaySettings -> StatsOverlaySettingsScreen(container, nav)
        Route.WideScreenSettings -> WideScreenSettingsScreen(container, nav)
        Route.LandscapeSplitLayoutSettings ->
            LandscapeSplitLayoutSettingsScreen(container, nav)
        Route.BlockManager -> BlockManagerScreen(container, nav)
        Route.About -> AboutScreen(container, nav)
        is Route.Pgc -> PgcScreen(container, nav, route.seasonId, route.epId, route.startSec * 1000, route.offline)
        Route.Messages -> MessageScreen(container, nav)
        Route.BangumiFollow -> BangumiFollowScreen(container, nav)
        Route.Login -> LoginScreen(container, nav)
        Route.AppLogin -> LoginScreen(container, nav, appOnly = true)
        Route.WebLogin -> WebLoginScreen(container, nav)
        Route.WebProfileEdit -> WebProfileEditScreen(container, nav)
        is Route.EmoteManager -> EmoteManagerScreen(container, nav, route.url)
        is Route.WebPage -> InAppWebScreen(container, nav, route.url, route.title)
        Route.Update -> UpdateScreen(container, nav)
        is Route.Article -> ArticleScreen(
            container = container,
            nav = nav,
            cvId = route.cvId,
            initialTitle = route.title,
            commentRootId = route.commentRootId,
            commentTargetId = route.commentTargetId,
            commentMatchAuthor = route.commentMatchAuthor,
            commentMatchText = route.commentMatchText,
        )
        is Route.Opus -> DynamicDetailScreen(
            container = container,
            nav = nav,
            dynamicId = route.dynamicId,
            commentRootId = route.commentRootId,
            commentTargetId = route.commentTargetId,
            commentMatchAuthor = route.commentMatchAuthor,
            commentMatchText = route.commentMatchText,
        )
        is Route.Chat -> ChatScreen(container, nav, route.talkerId, route.talkerName, route.talkerFace)
        is Route.Search -> SearchScreen(container, nav, route.query)
    }
}

private class FastBackdropCaptureState {
    var captured: Boolean = false
    var width: Int = 0
    var height: Int = 0
    var freezeKey: Boolean = false
    var rasterBitmap: ImageBitmap? = null
}

/**
 * iOS / Skiko 专用低负载转场底层模糊：
 * 固定 0.25x 降采样 + 单个固定 BlurEffect，每次转场只录制一次底层图层并按进度叠化淡入，
 * 避免每帧重录与动态模糊半径触发 Metal PSO 现场编译及 400 万像素高负载卡顿。
 */
@Composable
private fun Modifier.fastTransitionBackdrop(
    active: () -> Boolean,
    progress: () -> Float,
    style: CardExpandBackdropStyle,
    freezeKey: Boolean,
): Modifier {
    val density = LocalDensity.current
    val maxBlurRadiusPx = with(density) { style.maxBlurRadius.toPx() }
    val useBlur = style.blurEnabled && maxBlurRadiusPx > 0f
    val blurLayer = rememberGraphicsLayer()
    val fixedDownscale = if (platformUsesOffscreenExpandCompositing) 0.2f else 0.15f
    val fixedEffect = remember(maxBlurRadiusPx, useBlur) {
        if (useBlur) {
            val r = (maxBlurRadiusPx * fixedDownscale).coerceAtLeast(1f)
            BlurEffect(r, r, TileMode.Clamp)
        } else {
            null
        }
    }
    val captureState = remember { FastBackdropCaptureState() }

    return drawWithContent {
        if (!active()) {
            if (captureState.captured) {
                captureState.captured = false
                captureState.rasterBitmap = null
                if (!blurLayer.isReleased) {
                    blurLayer.setOffscreenCaching(false)
                    blurLayer.renderEffect = null
                }
            }
            drawContent()
            return@drawWithContent
        }
        val p = progress().coerceIn(0f, 1f)
        if (!useBlur) {
            drawContent()
            val scrimAlpha = (style.fallbackScrimMaxAlpha * p).coerceIn(0f, 1f)
            if (scrimAlpha > 0.001f) {
                drawRect(style.fallbackScrimColor, alpha = style.fallbackScrimColor.alpha * scrimAlpha)
            }
            return@drawWithContent
        }

        val minScale = style.minScale.coerceIn(0.5f, 1f)
        val scale = 1f - (1f - minScale) * p
        val canBlur = p > 0.01f && !blurLayer.isReleased && size.width >= 4f && size.height >= 4f && fixedEffect != null

        if (canBlur) {
            val scaledW = (size.width * fixedDownscale).roundToInt().coerceAtLeast(1)
            val scaledH = (size.height * fixedDownscale).roundToInt().coerceAtLeast(1)
            if (!captureState.captured ||
                captureState.width != scaledW ||
                captureState.height != scaledH ||
                captureState.freezeKey != freezeKey
            ) {
                val sx = scaledW / size.width
                val sy = scaledH / size.height
                blurLayer.setRectOutline(Offset.Zero, Size(scaledW.toFloat(), scaledH.toFloat()))
                blurLayer.clip = true
                blurLayer.setOffscreenCaching(platformUsesOffscreenExpandCompositing)
                blurLayer.renderEffect = fixedEffect
                blurLayer.record(size = IntSize(scaledW, scaledH)) {
                    withTransform({ scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) }) {
                        this@drawWithContent.drawContent()
                    }
                }
                captureState.rasterBitmap = if (platformUsesOffscreenExpandCompositing) {
                    null
                } else {
                    rasterizeLayerToImageBitmap(blurLayer, scale = 1f)
                }
                captureState.captured = true
                captureState.width = scaledW
                captureState.height = scaledH
                captureState.freezeKey = freezeKey
            }
        }

        if (!canBlur || p < 0.99f) {
            if (scale != 1f) {
                withTransform({ scale(scaleX = scale, scaleY = scale, pivot = center) }) {
                    this@drawWithContent.drawContent()
                }
            } else {
                drawContent()
            }
        }

        if (canBlur && captureState.captured) {
            val bmp = captureState.rasterBitmap
            if (bmp != null) {
                withTransform({
                    if (scale != 1f) scale(scaleX = scale, scaleY = scale, pivot = center)
                }) {
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(
                            size.width.roundToInt().coerceAtLeast(1),
                            size.height.roundToInt().coerceAtLeast(1),
                        ),
                        alpha = p,
                    )
                }
            } else {
                blurLayer.alpha = p
                val invX = size.width / captureState.width
                val invY = size.height / captureState.height
                withTransform({
                    if (scale != 1f) scale(scaleX = scale, scaleY = scale, pivot = center)
                    scale(scaleX = invX, scaleY = invY, pivot = Offset.Zero)
                }) {
                    drawLayer(blurLayer)
                }
            }
        }

        val scrimAlpha = (style.blurScrimMaxAlpha * p).coerceIn(0f, 1f)
        if (scrimAlpha > 0.001f) {
            drawRect(style.blurScrimColor, alpha = style.blurScrimColor.alpha * scrimAlpha)
        }
    }
}
