package erl.bilico.feature.video

import androidx.compose.runtime.Composable

internal actual object SystemRotationAnimation {
    actual val appDriven: Boolean = false
}

@Composable
internal actual fun StagePlatformWindowAttributesEffect(seamlessRotation: Boolean) = Unit
