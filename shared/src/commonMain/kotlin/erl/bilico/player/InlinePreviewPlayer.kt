package erl.bilico.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import erl.bilico.platform.PlatformContext

/**
 * 信息流卡片内的轻量静音预览播放器。
 * 与详情页 [BiliPlayer] 隔离：不抢占系统音频焦点，不接管锁屏/灵动岛/画中画会话。
 */
@Stable
expect class InlinePreviewPlayer(context: PlatformContext) {
    val currentPositionMs: Long
    val durationMs: Long
    var muted: Boolean

    fun setCallbacks(
        onFirstFrame: () -> Unit,
        onError: () -> Unit,
    )

    fun load(
        videoUrl: String,
        audioUrl: String? = null,
        headers: Map<String, String> = emptyMap(),
        isLive: Boolean = false,
    )

    fun stop()
    fun release()
}

@Composable
expect fun InlinePreviewSurface(
    player: InlinePreviewPlayer,
    modifier: Modifier = Modifier,
)
