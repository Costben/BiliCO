package erl.bilico.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import erl.bilico.data.settings.PlayerLoadingStyle
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

private const val LOADER_ANTI_FLASH_DELAY_MS = 120L
private const val LOADER_FADE_IN_MS = 240
private const val LOADER_FADE_OUT_MS = 400
private const val COVER_DISSOLVE_MS = 380

private const val TV_DRAW_IN_MS = 580L
private const val TV_DOT_CYCLE_MS = 960L
private const val TV_RETRACT_DURATION_MS = 440L

private val BiliPink = Color(0xFFFB7299)
private val FadeInEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val SilkyFadeOutEase = CubicBezierEasing(0.38f, 0f, 0.2f, 1f)
private val SymmetricEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

@Composable
internal fun BoxScope.PlayerBufferingIndicator(
    style: PlayerLoadingStyle,
    active: Boolean,
    isPlaying: Boolean,
    coverUrl: String,
    coverKey: Any?,
    topCuePadding: Dp = 14.dp,
) {
    when (style) {
        PlayerLoadingStyle.ACCENT_RING -> AccentRingBufferingIndicator(active = active)
        PlayerLoadingStyle.BILI_TV -> BiliTvRopeBufferingIndicator(active = active)
        PlayerLoadingStyle.COVER_DISSOLVE -> CoverDissolveBufferingIndicator(
            active = active,
            isPlaying = isPlaying,
            coverUrl = coverUrl,
            coverKey = coverKey,
            topCuePadding = topCuePadding,
        )
    }
}

@Composable
internal fun PlayerCoverBackdrop(
    coverUrl: String,
    modifier: Modifier = Modifier,
) {
    if (coverUrl.isBlank()) return
    Box(modifier.background(Color.Black)) {
        AsyncImage(
            model = coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.56f),
                            ),
                            center = center,
                            radius = maxOf(size.width, size.height) * 0.7f,
                        ),
                    )
                },
        )
    }
}

@Composable
private fun rememberDebouncedBuffering(active: Boolean): Boolean {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) {
            delay(LOADER_ANTI_FLASH_DELAY_MS)
            visible = true
        } else {
            visible = false
        }
    }
    return visible
}

@Composable
private fun BoxScope.AccentRingBufferingIndicator(active: Boolean) {
    val visible = rememberDebouncedBuffering(active)
    val alphaAnim = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            alphaAnim.animateTo(1f, tween(LOADER_FADE_IN_MS, easing = FadeInEase))
        } else if (alphaAnim.value > 0f) {
            alphaAnim.animateTo(0f, tween(LOADER_FADE_OUT_MS, easing = SilkyFadeOutEase))
        }
    }

    if (visible || alphaAnim.value > 0.001f) {
        val accent = COUITheme.colorScheme.primary
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { alpha = alphaAnim.value.coerceIn(0f, 1f) },
        ) {
            CircularProgressIndicator(
                size = 36.dp,
                strokeWidth = 3.dp,
                colors = ProgressIndicatorDefaults.circularProgressIndicatorColors(
                    foregroundColor = accent,
                    backgroundColor = accent.copy(alpha = 0.22f),
                ),
            )
        }
    }
}

private enum class TvPhase {
    IDLE,
    DRAW_IN,
    HOLDING,
    RETRACTING,
}

private data class TvTrimState(
    val start: Float,
    val end: Float,
    val captionAlpha: Float,
    val dotAlphas: FloatArray,
)

private fun easeOutCubic(t: Float): Float {
    val u = 1f - t.coerceIn(0f, 1f)
    return 1f - u * u * u
}

private fun easeInOutCubic(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return if (x < 0.5f) 4f * x * x * x else {
        val u = -2f * x + 2f
        1f - (u * u * u) / 2f
    }
}

private fun buildBiliTvRopePath(scale: Float): Path = Path().apply {
    fun x(v: Float) = v * scale
    fun y(v: Float) = v * scale
    val r = 11f * scale
    moveTo(x(22f), y(6f))
    lineTo(x(36f), y(19f))
    lineTo(x(17f), y(19f))
    arcTo(Rect(x(6f), y(19f), x(6f) + 2f * r, y(19f) + 2f * r), -90f, -90f, false)
    lineTo(x(6f), y(52f))
    arcTo(Rect(x(6f), y(41f), x(6f) + 2f * r, y(41f) + 2f * r), 180f, -90f, false)
    lineTo(x(55f), y(63f))
    arcTo(Rect(x(44f), y(41f), x(44f) + 2f * r, y(41f) + 2f * r), 90f, -90f, false)
    lineTo(x(66f), y(30f))
    arcTo(Rect(x(44f), y(19f), x(44f) + 2f * r, y(19f) + 2f * r), 0f, -90f, false)
    lineTo(x(36f), y(19f))
    lineTo(x(50f), y(6f))
}

@Composable
private fun BoxScope.BiliTvRopeBufferingIndicator(active: Boolean) {
    val visible = rememberDebouncedBuffering(active)
    var phase by remember { mutableStateOf(TvPhase.IDLE) }
    var drawElapsedMs by remember { mutableLongStateOf(0L) }
    var dotCycleElapsedMs by remember { mutableLongStateOf(0L) }
    var retractStart by remember { mutableFloatStateOf(0f) }
    var retractEnd by remember { mutableFloatStateOf(1f) }
    var retractProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            if (phase == TvPhase.IDLE || phase == TvPhase.RETRACTING) {
                drawElapsedMs = 0L
                dotCycleElapsedMs = 0L
                phase = TvPhase.DRAW_IN
            }
        } else {
            when (phase) {
                TvPhase.DRAW_IN -> {
                    val drawn = easeOutCubic(drawElapsedMs.toFloat() / TV_DRAW_IN_MS)
                    if (drawn <= 0.02f) {
                        phase = TvPhase.IDLE
                    } else {
                        retractStart = 0f
                        retractEnd = drawn
                        retractProgress = 0f
                        phase = TvPhase.RETRACTING
                    }
                }
                TvPhase.HOLDING -> {
                    retractStart = 0f
                    retractEnd = 1f
                    retractProgress = 0f
                    phase = TvPhase.RETRACTING
                }
                TvPhase.IDLE, TvPhase.RETRACTING -> Unit
            }
        }
    }

    LaunchedEffect(phase) {
        when (phase) {
            TvPhase.IDLE -> Unit
            TvPhase.DRAW_IN -> {
                var prevFrame = -1L
                while (isActive && phase == TvPhase.DRAW_IN) {
                    withInfiniteAnimationFrameMillis { frameMs ->
                        if (prevFrame >= 0L) {
                            drawElapsedMs += (frameMs - prevFrame).coerceIn(0L, 64L)
                        }
                        prevFrame = frameMs
                        if (drawElapsedMs >= TV_DRAW_IN_MS) {
                            dotCycleElapsedMs = 0L
                            phase = TvPhase.HOLDING
                        }
                    }
                }
            }
            TvPhase.HOLDING -> {
                var prevFrame = -1L
                while (isActive && phase == TvPhase.HOLDING) {
                    withInfiniteAnimationFrameMillis { frameMs ->
                        if (prevFrame >= 0L) {
                            val dt = (frameMs - prevFrame).coerceIn(0L, 64L)
                            dotCycleElapsedMs = (dotCycleElapsedMs + dt) % TV_DOT_CYCLE_MS
                        }
                        prevFrame = frameMs
                    }
                }
            }
            TvPhase.RETRACTING -> {
                var prevFrame = -1L
                var elapsed = 0L
                while (isActive && phase == TvPhase.RETRACTING) {
                    withInfiniteAnimationFrameMillis { frameMs ->
                        if (prevFrame >= 0L) {
                            elapsed += (frameMs - prevFrame).coerceIn(0L, 64L)
                        }
                        prevFrame = frameMs
                        val p = (elapsed.toFloat() / TV_RETRACT_DURATION_MS).coerceIn(0f, 1f)
                        retractProgress = p
                        if (p >= 1f) {
                            phase = TvPhase.IDLE
                        }
                    }
                }
            }
        }
    }

    if (phase == TvPhase.IDLE) return

    val trim = when (phase) {
        TvPhase.IDLE -> TvTrimState(0f, 0f, 0f, floatArrayOf(0f, 0f, 0f))
        TvPhase.DRAW_IN -> {
            val p = easeOutCubic(drawElapsedMs.toFloat() / TV_DRAW_IN_MS)
            val intro = ((p - 0.50f) / 0.50f).coerceIn(0f, 1f)
            TvTrimState(
                start = 0f,
                end = p,
                captionAlpha = (p * 1.4f).coerceIn(0f, 1f),
                dotAlphas = FloatArray(3) { i ->
                    ((intro * 1.5f - i * 0.22f).coerceIn(0f, 1f)) * 0.85f
                },
            )
        }
        TvPhase.HOLDING -> {
            val angle = (dotCycleElapsedMs.toFloat() / TV_DOT_CYCLE_MS) * 2f * PI.toFloat()
            TvTrimState(
                start = 0f,
                end = 1f,
                captionAlpha = 1f,
                dotAlphas = FloatArray(3) { i ->
                    0.28f + 0.72f * sin(angle - i * 0.9f).coerceAtLeast(0f)
                },
            )
        }
        TvPhase.RETRACTING -> {
            val e = easeInOutCubic(retractProgress)
            val fadeDots = (1f - retractProgress * 3.0f).coerceIn(0f, 1f) * 0.85f
            TvTrimState(
                start = retractStart + (retractEnd - retractStart) * e,
                end = retractEnd,
                captionAlpha = (1f - retractProgress * 2.4f).coerceIn(0f, 1f),
                dotAlphas = floatArrayOf(fadeDots, fadeDots, fadeDots),
            )
        }
    }

    val pathMeasure = remember { PathMeasure() }
    val segmentPath = remember { Path() }
    var cachedScale by remember { mutableFloatStateOf(-1f) }
    var cachedPath by remember { mutableStateOf<Path?>(null) }
    var cachedLength by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(modifier = Modifier.size(25.dp)) {
            val scale = size.minDimension / 72f
            if (cachedPath == null || cachedScale != scale) {
                val p = buildBiliTvRopePath(scale)
                pathMeasure.setPath(p, false)
                cachedScale = scale
                cachedPath = p
                cachedLength = pathMeasure.length
            }
            val totalLen = cachedLength
            val startDist = (trim.start * totalLen).coerceIn(0f, totalLen)
            val stopDist = (trim.end * totalLen).coerceIn(startDist, totalLen)
            if (stopDist - startDist > 0.3f) {
                segmentPath.reset()
                if (pathMeasure.getSegment(startDist, stopDist, segmentPath, true)) {
                    drawPath(
                        path = segmentPath,
                        color = BiliPink,
                        style = Stroke(
                            width = 5.4f * scale,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            val dotXs = floatArrayOf(24f, 36f, 48f)
            val dotY = 41f * scale
            val dotRadius = 4.2f * scale
            for (i in dotXs.indices) {
                val alpha = trim.dotAlphas[i]
                if (alpha > 0.01f) {
                    drawCircle(
                        color = BiliPink.copy(alpha = alpha),
                        radius = dotRadius,
                        center = Offset(dotXs[i] * scale, dotY),
                    )
                }
            }
        }

        Text(
            text = "缓冲中…",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = (0.84f * trim.captionAlpha).coerceIn(0f, 1f)),
        )
    }
}

@Composable
private fun BoxScope.CoverDissolveBufferingIndicator(
    active: Boolean,
    isPlaying: Boolean,
    coverUrl: String,
    coverKey: Any?,
    topCuePadding: Dp,
) {
    var hasPlayedOnce by remember(coverKey) { mutableStateOf(false) }
    if (!active && isPlaying && !hasPlayedOnce) {
        hasPlayedOnce = true
    }

    val showCover = !hasPlayedOnce && coverUrl.isNotBlank()
    val coverAlpha = remember(coverKey) { Animatable(if (showCover) 1f else 0f) }
    LaunchedEffect(coverKey, showCover) {
        if (showCover) {
            if (coverAlpha.value != 1f) coverAlpha.snapTo(1f)
        } else if (coverAlpha.value > 0f) {
            coverAlpha.animateTo(0f, tween(COVER_DISSOLVE_MS, easing = SymmetricEase))
        }
    }

    if (coverAlpha.value > 0.001f && coverUrl.isNotBlank()) {
        PlayerCoverBackdrop(
            coverUrl = coverUrl,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = coverAlpha.value.coerceIn(0f, 1f) },
        )
    }

    val showCue = rememberDebouncedBuffering(active)
    val cueAlpha = remember { Animatable(0f) }
    LaunchedEffect(showCue) {
        if (showCue) {
            cueAlpha.animateTo(1f, tween(LOADER_FADE_IN_MS, easing = FadeInEase))
        } else if (cueAlpha.value > 0f) {
            cueAlpha.animateTo(0f, tween(LOADER_FADE_OUT_MS, easing = SilkyFadeOutEase))
        }
    }

    if (showCue || cueAlpha.value > 0.001f) {
        val alphaVal = cueAlpha.value.coerceIn(0f, 1f)
        val transition = rememberInfiniteTransition(label = "cover_dissolve_cue")
        val sweep by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "cover_edge_sweep",
        )
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(550, easing = SymmetricEase),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cover_dot_pulse",
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topCuePadding)
                .graphicsLayer { alpha = alphaVal }
                .clip(CircleShape)
                .background(Color(0xB8141418))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier
                    .size(6.5.dp)
                    .graphicsLayer { alpha = pulse }
                    .clip(CircleShape)
                    .background(BiliPink),
            )
            Text(
                text = "视频加载中",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.94f),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.5.dp)
                .graphicsLayer { alpha = alphaVal }
                .drawBehind {
                    drawRect(Color.White.copy(alpha = 0.10f))
                    val segW = size.width * 0.38f
                    val left = -segW + sweep * (size.width + segW)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, BiliPink, Color.White, Color.Transparent),
                            startX = left,
                            endX = left + segW,
                        ),
                    )
                },
        )
    }
}
