package erl.bilico.ui

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos

/**
 * 卡片所在列表的取用面：单列是 [LazyListState]，双列是 [LazyGridState]。
 * 返回落点只用得到「这行还在不在屏幕上」和「滚一点」，两边各自实现一份。
 */
@Stable
class RowScrollState(
    val visibleKeys: () -> List<Any?>,
    val scrollBy: suspend (Float) -> Float,
)

fun LazyListState.asRowScrollState(): RowScrollState =
    RowScrollState({ layoutInfo.visibleItemsInfo.map { it.key } }, { scrollBy(it) })

fun LazyGridState.asRowScrollState(): RowScrollState =
    RowScrollState({ layoutInfo.visibleItemsInfo.map { it.key } }, { scrollBy(it) })

fun LazyStaggeredGridState.asRowScrollState(): RowScrollState =
    RowScrollState({ layoutInfo.visibleItemsInfo.map { it.key } }, { scrollBy(it) })

fun ExpandOrigin.attachToRow(
    listState: RowScrollState?,
    rowKey: Any?,
    topBar: TopBarBounds?,
    itemKey: Any? = null,
) {
    this.listState = listState
    this.rowKey = rowKey
    this.topBar = topBar
    this.itemKey = itemKey
}

internal fun originNeedsBarAlignment(origin: ExpandOrigin?): Boolean {
    if (origin == null) return false
    val state = origin.listState ?: return false
    val bar = origin.topBar ?: return false
    val onScreen = origin.rowKey?.let { key -> state.visibleKeys().any { it == key } } ?: false
    if (!onScreen) return false
    val bounds = origin.bounds ?: return false
    val topLine = bar.bottom
    val topSafe = topLine + origin.clearancePx
    val topDelta = if (topLine > 0f) topSafe - bounds.top else 0f
    val bottomLine = bar.bottomBarTop
    val bottomSafe = bottomLine - origin.clearancePx
    val rawBottomDelta = if (bottomLine > 0f) bounds.bottom - bottomSafe else 0f
    val maxUpShift = if (topLine > 0f) (bounds.top - topSafe).coerceAtLeast(0f) else Float.MAX_VALUE
    val bottomDelta = rawBottomDelta.coerceAtMost(maxUpShift)
    return topDelta > 0.5f || bottomDelta > 0.5f
}

internal suspend fun alignCardBelowBar(origin: ExpandOrigin?) {
    if (origin == null) return
    val state = origin.listState ?: return
    val bar = origin.topBar ?: return
    repeat(2) {
        val onScreen = origin.rowKey?.let { key -> state.visibleKeys().any { it == key } } ?: false
        if (!onScreen) return
        val bounds = origin.bounds ?: return
        val topLine = bar.bottom
        val topSafe = topLine + origin.clearancePx
        val topDelta = if (topLine > 0f) topSafe - bounds.top else 0f

        val bottomLine = bar.bottomBarTop
        val bottomSafe = bottomLine - origin.clearancePx
        val rawBottomDelta = if (bottomLine > 0f) bounds.bottom - bottomSafe else 0f
        val maxUpShift = if (topLine > 0f) (bounds.top - topSafe).coerceAtLeast(0f) else Float.MAX_VALUE
        val bottomDelta = rawBottomDelta.coerceAtMost(maxUpShift)

        val scrollDelta = when {
            topDelta > 0.5f -> -topDelta
            bottomDelta > 0.5f -> bottomDelta
            else -> return
        }
        if (state.scrollBy(scrollDelta) == 0f) return
        withFrameNanos { }
    }
}
