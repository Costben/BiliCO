package erl.bilico.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.TwoRowTopAppBarDefaults
import io.github.suqi8.coui.kmp.utils.rememberGalleryDensity

/**
 * 顶栏、底栏钉在 360dp 短边，不受系统「显示大小」影响；页面内容仍然跟着系统走。
 * 只把这一层套在栏上，别套到页面上。
 */
@Composable
fun PinnedBarDensity(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides rememberGalleryDensity(), content = content)
}

/** 状态栏高度加上若干「按钉住密度量出来的行高」，换算成当前密度下的 dp。 */
@Composable
fun pinnedHeight(row: Dp): Dp = pinnedHeight(listOf(row))

@Composable
fun pinnedHeight(row1: Dp, row2: Dp): Dp = pinnedHeight(listOf(row1, row2))

@Composable
private fun pinnedHeight(rows: List<Dp>): Dp {
    val local = LocalDensity.current
    val statusPx = WindowInsets.statusBars.getTop(local)
    val rowsPx = with(rememberGalleryDensity()) { rows.fold(0f) { acc, row -> acc + row.toPx() } }
    return with(local) { (statusPx + rowsPx).toDp() }
}

/**
 * 把按「钉住的 360dp 密度」排版的 [Dp] 换算成页面密度下的等长 [Dp]，不含状态栏。
 *
 * 顶栏行高都钉在 [rememberGalleryDensity]，而列表跟着系统显示大小走；
 * 两者密度不同时，直接用常量当内边距会让首项钻进第二行胶囊底下。
 */
@Composable
fun pinnedDp(value: Dp): Dp {
    val local = LocalDensity.current
    val px = with(rememberGalleryDensity()) { value.toPx() }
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
