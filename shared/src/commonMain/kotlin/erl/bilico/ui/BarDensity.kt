package erl.bilico.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.utils.rememberGalleryDensity

private const val PhoneMaxShortEdgeDp = 600f
private const val TargetBarShortEdgeDp = 360f
private const val BaselineDpi = 160f

internal data class CurrentDisplayInfo(
    val shortEdgePx: Int,
    val density: Float,
    val smallestWidthDp: Float,
    val isDefaultDisplay: Boolean,
)

@Composable
internal expect fun rememberCurrentDisplayInfo(): CurrentDisplayInfo?

/**
 * 顶栏与底栏容器作用域：沿用 `rememberBarDensity()`，在 ColorOS 手机保持 360dp 系统相册密度，
 * 同时把非 ColorOS 高分辨率手机（如三星 2K 屏）补齐到 360dp 短边基准，平板与 iOS 保持原比例。
 */
@Composable
fun PinnedBarDensity(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides rememberBarDensity(), content = content)
}

@Composable
fun rememberBarDensity(): Density {
    val gallery = rememberGalleryDensity()
    val platform = LocalDensity.current
    val info = rememberCurrentDisplayInfo()
    return remember(gallery, platform, info) {
        if (info == null) {
            Density(density = gallery.density, fontScale = platform.fontScale)
        } else {
            computeBarDensity(
                galleryDensity = gallery,
                platformDensity = platform,
                shortEdgePx = info.shortEdgePx,
                displayDensity = info.density,
                smallestWidthDp = info.smallestWidthDp,
                isDefaultDisplay = info.isDefaultDisplay,
            )
        }
    }
}

internal fun computeBarDensity(
    galleryDensity: Density,
    platformDensity: Density,
    shortEdgePx: Int,
    displayDensity: Float,
    smallestWidthDp: Float,
    isDefaultDisplay: Boolean,
): Density {
    if (shortEdgePx <= 0 || smallestWidthDp >= PhoneMaxShortEdgeDp) {
        val target = if (isDefaultDisplay) {
            galleryDensity.density
        } else {
            platformDensity.density
        }
        return Density(density = target, fontScale = platformDensity.fontScale)
    }
    val shortEdge360Dpi = (shortEdgePx / TargetBarShortEdgeDp * BaselineDpi).toInt()
    val shortEdge360Density = shortEdge360Dpi / BaselineDpi
    val targetDensity = if (isDefaultDisplay) {
        maxOf(galleryDensity.density, shortEdge360Density)
    } else {
        shortEdge360Density
    }
    return Density(density = targetDensity, fontScale = platformDensity.fontScale)
}

/** 状态栏高度（当前窗口 [LocalDensity]）加上按 [rememberBarDensity] 测量的栏行高，换算回当前 dp。 */
@Composable
fun pinnedHeight(row: Dp): Dp = pinnedHeight(listOf(row))

@Composable
fun pinnedHeight(row1: Dp, row2: Dp): Dp = pinnedHeight(listOf(row1, row2))

@Composable
private fun pinnedHeight(rows: List<Dp>): Dp {
    val local = LocalDensity.current
    val statusPx = WindowInsets.statusBars.getTop(local)
    val rowsPx = with(rememberBarDensity()) { rows.fold(0f) { acc, row -> acc + row.toPx() } }
    return with(local) { (statusPx + rowsPx).toDp() }
}

/** 把按 [rememberBarDensity] 测量的尺寸换算成当前 [LocalDensity] 下的 [Dp]。 */
@Composable
fun pinnedDp(value: Dp): Dp {
    val local = LocalDensity.current
    val px = with(rememberBarDensity()) { value.toPx() }
    return with(local) { px.toDp() }
}

/** 玻璃顶栏下首屏内容的上沿：栏高加上材质往下多画的渐隐模糊带，再留出 [gap]。 */
fun glassBarContentTop(topBarHeight: Dp, gap: Dp): Dp =
    topBarHeight + AppBarBlurOverlayDefaults.ExtraHeight + gap

/**
 * 双行分段顶栏（状态栏 + 标题行 52dp + 胶囊行 40dp）的总高度，
 * 已含下缘探出的 [TwoRowTopAppBarDefaults.ExtraHeight]；列表内容从它下面起排。
 */
@Composable
fun twoRowBarContentTop(gap: Dp = 4.dp): Dp =
    pinnedHeight(TwoRowTopAppBarDefaults.segmentBarHeight()) +
        pinnedDp(TwoRowTopAppBarDefaults.ExtraHeight) + gap
