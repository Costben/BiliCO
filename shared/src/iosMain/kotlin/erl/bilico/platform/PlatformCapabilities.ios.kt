package erl.bilico.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.player.IosFullscreenTransitionBridge
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad

actual val platformSupportsAv1Dash: Boolean = false

actual val platformSupportsDolbyVision: Boolean = true

actual val platformNeedsSurfaceViewGuard: Boolean = false

actual val platformUsesOffscreenExpandCompositing: Boolean = false

actual val platformSupportsInPlaceFullscreenOption: Boolean = true

actual val platformSupportsAndroidFullscreenOption: Boolean = false

actual val platformSupportsOrientationAngleThreshold: Boolean = false

actual fun syncPlatformIosFullscreenSmoothTransition(enabled: Boolean) {
    IosFullscreenTransitionBridge.useCustomTransition = enabled
}

actual fun syncPlatformIosFullscreenMode(modeId: Int) {
    IosFullscreenTransitionBridge.transitionMode = modeId
    IosFullscreenTransitionBridge.useCustomTransition = (modeId == 0 || modeId == 3)
}

actual fun notifyPlatformStageOrientationCommitted(isLandscape: Boolean) {
    IosFullscreenTransitionBridge.notifyStageOrientationCommitted(isLandscape)
}

actual val platformUseRasterizedExitSnapshot: Boolean = false

actual val platformNeedsBackdropHoleFill: Boolean = true

actual val platformUseCompactNavBarInset: Boolean = true

actual val platformMobileWebUserAgent: String =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) " +
        "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1"

@Composable
actual fun rememberPlatformScreenCornerRadius(): Dp {
    val density = LocalDensity.current
    val hasHomeIndicator = WindowInsets.navigationBars.getBottom(density) > 0
    if (!hasHomeIndicator) return 0.dp
    return if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) 18.dp else 52.dp
}

@Composable
actual fun rememberPlatformStatusBarTopPx(): Float {
    val density = LocalDensity.current
    return WindowInsets.statusBars.getTop(density).toFloat()
        .takeIf { it > 0f } ?: with(density) { 44.dp.toPx() }
}

actual fun readWebAuthCookies(allowedNames: Set<String>): Map<String, String> = emptyMap()

actual fun normalizeNfkc(input: String): String = input.lowercase()

actual fun transliterateToSimplified(text: String): String = text

actual fun hanCharToPinyin(ch: Char): String = ""

@OptIn(ExperimentalForeignApi::class)
actual fun isIPhoneDuoDevice(): Boolean {
    val simulatorModel = platform.Foundation.NSProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] as? String
    val model = simulatorModel ?: memScoped {
        val info = alloc<platform.posix.utsname>()
        if (platform.posix.uname(info.ptr) == 0) info.machine.toKString() else ""
    }
    return model == "iPhone19,4"
}
