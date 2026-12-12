package erl.bilico.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import erl.bilico.platform.platformUseRasterizedExitSnapshot
import kotlin.math.roundToInt

internal class SnapshotAlphaChannel(
    val containerColor: Color = Color.Unspecified,
) {
    var handlesAlpha: Boolean = false
    var alpha: () -> Float = { 1f }
}

internal val LocalSnapshotAlphaChannel = staticCompositionLocalOf<SnapshotAlphaChannel?> { null }

@Composable
internal fun ExitSnapshotHost(
    exiting: Boolean,
    hasSurfaceView: Boolean,
    allowPointerThroughWhenFrozen: Boolean = false,
    rasterizeScale: Float = if (platformUseRasterizedExitSnapshot) 1f else 0f,
    deferCaptureFrame: Boolean = false,
    collapsedState: MutableState<Boolean>? = null,
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable () -> Unit,
) {
    val exitLayer = rememberGraphicsLayer()
    val recordedRef = remember { BooleanArray(1) }
    val rasterRef = remember { arrayOfNulls<ImageBitmap>(1) }
    var snapshotCaptured by remember { mutableStateOf(false) }
    var captureArmed by remember { mutableStateOf(false) }
    val active = exiting && !hasSurfaceView
    val alphaChannel = LocalSnapshotAlphaChannel.current
    if (!active) {
        recordedRef[0] = false
        rasterRef[0] = null
        if (snapshotCaptured) snapshotCaptured = false
        if (captureArmed) captureArmed = false
        exitLayer.alpha = 1f
        exitLayer.setOffscreenCaching(false)
    }
    if (active && deferCaptureFrame && !captureArmed) {
        androidx.compose.runtime.LaunchedEffect(active) {
            androidx.compose.runtime.withFrameNanos { }
            captureArmed = true
        }
    }
    val readyToCapture = active && (!deferCaptureFrame || captureArmed)
    val isContentCollapsed = active && allowPointerThroughWhenFrozen && snapshotCaptured
    SideEffect {
        alphaChannel?.handlesAlpha = readyToCapture
        if (collapsedState != null && collapsedState.value != isContentCollapsed) {
            collapsedState.value = isContentCollapsed
        }
    }
    Box(
        modifier
            .then(
                if (readyToCapture) {
                    Modifier.drawWithContent {
                        if (!recordedRef[0]) {
                            exitLayer.record {
                                if (alphaChannel != null && alphaChannel.containerColor != Color.Unspecified) {
                                    drawRect(alphaChannel.containerColor)
                                }
                                this@drawWithContent.drawContent()
                                if (alphaChannel != null && alphaChannel.containerColor != Color.Unspecified) {
                                    drawRect(alphaChannel.containerColor, blendMode = BlendMode.DstOver)
                                }
                            }
                            rasterRef[0] = if (rasterizeScale > 0f) {
                                rasterizeLayerToImageBitmap(exitLayer, scale = rasterizeScale)
                            } else {
                                null
                            }
                            recordedRef[0] = true
                            snapshotCaptured = true
                        }
                        val a = (alphaChannel?.alpha?.invoke() ?: 1f).coerceIn(0f, 1f)
                        if (a > 0f) {
                            val bmp = rasterRef[0]
                            if (bmp != null) {
                                exitLayer.setOffscreenCaching(false)
                                drawImage(
                                    image = bmp,
                                    dstOffset = IntOffset.Zero,
                                    dstSize = IntSize(
                                        size.width.roundToInt().coerceAtLeast(1),
                                        size.height.roundToInt().coerceAtLeast(1),
                                    ),
                                    alpha = a,
                                )
                            } else {
                                exitLayer.setOffscreenCaching(true)
                                exitLayer.alpha = a
                                drawLayer(exitLayer)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // 始终保持单一 Box 槽位，避免退出激活瞬间把 content 从 else 迁入 Box 导致整棵子树销毁重建。
        Box(
            Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isContentCollapsed) {
                    layout(0, 0) {}
                } else {
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
            },
        ) {
            content()
        }
    }
}
