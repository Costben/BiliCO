package erl.bilico.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 系统应用画在卡片后面的页面底色：浅色取主题 surface，深色是 `#303030`。
 * COUI 深色的 background 是 `#1E1E1E`，比系统页面暗一整档，卡片会浮在更深的底上。
 *
 * 开启「纯黑模式」后，深色下的页面底色改为纯黑（不混入任何灰）；卡片、胶囊、弹窗等其余元素
 * 仍走主题原色，所以只有背景这一层变黑。
 */
@Composable
fun pageContainerColor(): Color {
    val scheme = COUITheme.colorScheme
    if (LocalPureBlackMode.current && scheme.background.luminance() < 0.5f) return Color.Black
    return AppBarBlurOverlayDefaults.containerColor()
}
