package erl.bilico.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import erl.bilico.platform.LocalConsumedSideSafePadding
import erl.bilico.ui.LocalVerticalRailActive
import io.github.suqi8.coui.kmp.basic.ListPopupDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider

/** 折叠屏外屏垂直系统栏激活时，把弹层可用的窗口范围收进侧栏以内。 */
@Composable
internal fun rememberRailAwarePopupPositionProvider(
    base: PopupPositionProvider = ListPopupDefaults.DropdownPositionProvider,
): PopupPositionProvider {
    val railActive = LocalVerticalRailActive.current
    val consumed = LocalConsumedSideSafePadding.current
    val density = LocalDensity.current
    return remember(railActive, consumed, density, base) {
        val leftInset = with(density) { consumed.left.roundToPx() }
        val rightInset = with(density) { consumed.right.roundToPx() }
        if (!railActive || (leftInset == 0 && rightInset == 0)) {
            base
        } else {
            object : PopupPositionProvider {
                override fun getMargins() = base.getMargins()

                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowBounds: IntRect,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                    popupMargin: IntRect,
                    alignment: PopupPositionProvider.Align,
                ): IntOffset {
                    val left = windowBounds.left + leftInset
                    val right = (windowBounds.right - rightInset).coerceAtLeast(left)
                    return base.calculatePosition(
                        anchorBounds = anchorBounds,
                        windowBounds = IntRect(left, windowBounds.top, right, windowBounds.bottom),
                        layoutDirection = layoutDirection,
                        popupContentSize = popupContentSize,
                        popupMargin = popupMargin,
                        alignment = alignment,
                    )
                }
            }
        }
    }
}
