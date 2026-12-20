package erl.bilico.shared

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import erl.bilico.player.IosMediaSession
import platform.UIKit.UIViewController

@OptIn(ExperimentalComposeUiApi::class)
fun MainViewController(): UIViewController {
    IosMediaSession.install()
    return ComposeUIViewController(
        configure = {
            parallelRendering = false
            // 全应用输入面板与弹窗均已显式处理 WindowInsets.ime / imePadding，禁用 Compose iOS
            // 默认的整屏上移行为，避免面板退场或拖动时把底层背景页面连带顶起再回落。
            onFocusBehavior = OnFocusBehavior.DoNothing
        },
    ) {
        BiliCoApp()
    }
}

fun updateDuoWindowGeometry(
    safeLeft: Double,
    safeTop: Double,
    safeRight: Double,
    safeBottom: Double,
    verticalBarEdge: Int,
    occlusionsEncoded: String,
    divisionsEncoded: String,
) {
    erl.bilico.platform.setIosDuoWindowGeometry(
        safeLeft = safeLeft,
        safeTop = safeTop,
        safeRight = safeRight,
        safeBottom = safeBottom,
        verticalBarEdge = verticalBarEdge,
        occlusionsEncoded = occlusionsEncoded,
        divisionsEncoded = divisionsEncoded,
    )
}
