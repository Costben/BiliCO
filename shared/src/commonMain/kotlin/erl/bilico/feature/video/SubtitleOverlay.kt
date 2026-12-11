package erl.bilico.feature.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import erl.bilico.data.model.PlayerAuxiliaryInfo
import erl.bilico.data.model.SubtitleCue
import erl.bilico.data.model.SubtitleTrack
import erl.bilico.data.model.VideoChapter
import erl.bilico.data.repository.SubtitleRepository
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Stable
internal class SubtitleController(
    private val repository: SubtitleRepository,
    private val scope: CoroutineScope,
) {
    var tracks by mutableStateOf<List<SubtitleTrack>>(emptyList())
        private set

    var selectedTrackKey by mutableStateOf<String?>(null)
        private set

    var cues by mutableStateOf<List<SubtitleCue>>(emptyList())
        private set

    var chapters by mutableStateOf<List<VideoChapter>>(emptyList())
        private set

    private var attachJob: Job? = null
    private var cueJob: Job? = null
    private val cueCache = mutableMapOf<String, List<SubtitleCue>>()
    private var attachedKey = ""

    fun clear() {
        attachedKey = ""
        attachJob?.cancel()
        cueJob?.cancel()
        tracks = emptyList()
        selectedTrackKey = null
        cues = emptyList()
        chapters = emptyList()
    }

    fun attach(
        bvid: String = "",
        aid: Long = 0L,
        cid: Long,
        preferLocal: Boolean = false,
        onAuxiliaryLoaded: ((PlayerAuxiliaryInfo) -> Unit)? = null,
    ) {
        if (cid <= 0L) {
            clear()
            return
        }
        val key = "$bvid|$aid|$cid|$preferLocal"
        if (key == attachedKey) return
        clear()
        attachedKey = key

        attachJob = scope.launch {
            repository.fetchPlayerInfo(bvid = bvid, aid = aid, cid = cid, preferLocal = preferLocal)
                .onSuccess { info ->
                    tracks = info.subtitles
                    chapters = info.chapters
                    // 若存在非 AI 的官方字幕，默认自动开启第一条；仅 AI 字幕时保留手动开启，避免干扰。
                    val autoTrack = info.subtitles.firstOrNull { !it.isAi }
                    if (autoTrack != null) {
                        selectTrack(autoTrack.key)
                    }
                    onAuxiliaryLoaded?.invoke(info)
                }
        }
    }

    fun selectTrack(trackKey: String?) {
        selectedTrackKey = trackKey
        cueJob?.cancel()
        if (trackKey == null) {
            cues = emptyList()
            return
        }
        val track = tracks.firstOrNull { it.key == trackKey } ?: run {
            cues = emptyList()
            return
        }
        cueCache[track.key]?.let { cached ->
            cues = cached
            return
        }
        cueJob = scope.launch {
            repository.fetchCues(track.url).onSuccess { loaded ->
                cueCache[track.key] = loaded
                if (selectedTrackKey == track.key) {
                    cues = loaded
                }
            }
        }
    }

    val buttonLabel: String?
        get() {
            if (tracks.isEmpty()) return null
            val active = tracks.firstOrNull { it.key == selectedTrackKey }
            return if (active != null) "字幕开" else "字幕"
        }
}

@Composable
internal fun SubtitleOverlay(
    cues: List<SubtitleCue>,
    positionMs: Long,
    fullscreen: Boolean,
    controlsVisible: Boolean,
    inPip: Boolean,
    modifier: Modifier = Modifier,
    positionMsProvider: (() -> Long)? = null,
) {
    if (cues.isEmpty()) return
    val controlsAvoidAnim = remember { Animatable(if (controlsVisible) 1f else 0f) }
    LaunchedEffect(controlsVisible) {
        val target = if (controlsVisible) 1f else 0f
        if (controlsAvoidAnim.targetValue != target) {
            controlsAvoidAnim.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = if (controlsVisible) 200 else 150,
                    easing = ColorOSMoveEase,
                ),
            )
        }
    }
    val currentPosMs = positionMsProvider?.invoke() ?: positionMs
    val text = remember(cues, currentPosMs / 100) { findActiveSubtitleText(cues, currentPosMs) }
    if (text.isBlank()) return

    if (inPip) {
        Box(
            modifier = modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                text = text,
                modifier = Modifier
                    .clip(SquircleShape(6.dp))
                    .background(Color(0xBF000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                fontSize = 11.sp,
                lineHeight = 11.sp * 1.35f,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val density = LocalDensity.current
    val comp = LocalStageSubtitleCompensation.current
    val portraitIdle = !fullscreen && comp?.inStage() != true
    Box(
        modifier = modifier.padding(horizontal = 20.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(
            text = text,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val portraitFactor = 13f / 16f
                    val measureMaxW = if (portraitIdle && constraints.hasBoundedWidth) {
                        (constraints.maxWidth / portraitFactor).roundToInt().coerceAtLeast(1)
                    } else {
                        constraints.maxWidth
                    }
                    val placeable = measurable.measure(
                        constraints.copy(minWidth = 0, maxWidth = measureMaxW),
                    )
                    val reportedW = if (portraitIdle) {
                        (placeable.width * portraitFactor)
                            .roundToInt()
                            .coerceIn(constraints.minWidth.coerceAtMost(constraints.maxWidth), constraints.maxWidth)
                    } else {
                        placeable.width
                    }
                    val placeX = (reportedW - placeable.width) / 2
                    layout(reportedW, placeable.height) {
                        val activeComp = comp?.takeIf { it.isActive() }
                        val stageT = activeComp?.stageProgress() ?: if (fullscreen) 1f else 0f
                        val s = activeComp?.currentScale()?.coerceAtLeast(0.01f) ?: 1f
                        val trimY = activeComp?.bottomClipInsetPx() ?: 0f
                        val baseRestDp = lerp(12f, 24f, stageT)
                        val avoid = controlsAvoidAnim.value.coerceIn(0f, 1f)
                        val targetScreenBottomDp = lerp(baseRestDp, 84f, avoid)
                        val targetScreenBottomPx = with(density) { targetScreenBottomDp.dp.toPx() }
                        val bottomOffsetPx = (trimY + targetScreenBottomPx / s).roundToInt()
                        placeable.placeRelative(placeX, -bottomOffsetPx)
                    }
                }
                .graphicsLayer {
                    val activeComp = comp?.takeIf { it.isActive() }
                    val stageT = activeComp?.stageProgress() ?: if (fullscreen) 1f else 0f
                    val s = activeComp?.currentScale()?.coerceAtLeast(0.01f) ?: 1f
                    val screenFactor = lerp(13f, 16f, stageT) / 16f
                    val localScale = screenFactor / s
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleX = localScale
                    scaleY = localScale
                }
                .clip(SquircleShape(6.dp))
                .background(Color(0xBF000000))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 16.sp,
            lineHeight = 16.sp * 1.35f,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
    }
}

private fun findActiveSubtitleText(cues: List<SubtitleCue>, positionMs: Long): String {
    var low = 0
    var high = cues.lastIndex
    var candidate = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (cues[mid].startMs <= positionMs) {
            candidate = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    if (candidate < 0) return ""
    // 相邻两条可能起止重叠，向前回看最多 2 条。
    val lines = mutableListOf<String>()
    for (i in (candidate - 2).coerceAtLeast(0)..candidate) {
        val cue = cues[i]
        if (positionMs in cue.startMs..cue.endMs) {
            lines.add(cue.content)
        }
    }
    return lines.joinToString("\n")
}
