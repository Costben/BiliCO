package erl.bilico.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.TabRowWithContour
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.isBlurEnabled

/**
 * ColorOS 17「与电脑互联」标准的通栏分段胶囊：40dp 高、16dp 圆角、4dp 内衬，
 * 左右各留 16dp，单格最小 52dp、最大铺满。
 *
 * 玻璃档采样传进来的 [backdrop]（双行顶栏内部拿到的是 `TwoRowTopAppBar` 已蒙好的
 * 同源 backdrop）；没有 backdrop 或模糊关闭时退回不透明配色。
 *
 * 注意 [backdrop] 必须是**这个栏下面那一层**。栏若落在被采样图层自己的录制范围里，
 * 等于让图层画它自己，HWUI 会在 prepareTreeImpl 里递归到栈溢出。
 */
@Composable
internal fun BiliSegmentTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalBackdrop.current,
    horizontalPadding: Dp = TopAppBarDefaults.TitlePadding,
    onTabReselected: ((Int) -> Unit)? = null,
    onTabClick: ((Int) -> Unit)? = null,
    tabModifier: ((Int) -> Modifier)? = null,
    tabContent: (@Composable (index: Int, label: String, selected: Boolean) -> Unit)? = null,
) {
    val glass = backdrop != null && isBlurEnabled()
    TabRowWithContour(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        onTabReselected = onTabReselected,
        onTabClick = onTabClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        colors = if (glass) {
            TabRowDefaults.tabRowColors()
        } else {
            TabRowDefaults.opaqueTabRowColors()
        },
        minWidth = TabRowDefaults.TabRowWithContourMinWidth,
        maxWidth = Dp.Infinity,
        height = TabRowDefaults.TabRowWithContourHeight,
        cornerRadius = TabRowDefaults.TabRowWithContourCornerRadius,
        contourPadding = TabRowDefaults.TabRowWithContourPadding,
        segmentPadding = 8.dp,
        backdrop = backdrop,
        commitOnRelease = true,
        dragSelectionEnabled = true,
        touchMotionEnabled = true,
        tabModifier = tabModifier,
        tabContent = tabContent,
    )
}
