package erl.bilico.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import erl.bilico.platform.platformUseRasterizedExitSnapshot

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
    content: @Composable () -> Unit,
) {
    val exitLayer = rememberGraphicsLayer()
    val recordedRef = remember { BooleanArray(1) }
    val rasterRef = remember { arrayOfNulls<ImageBitmap>(1) }
    var snapshotCaptured by remember { mutableStateOf(false) }
    val active = exiting && !hasSurfaceView
    val alphaChannel = LocalSnapshotAlphaChannel.current
    if (!active) {
        recordedRef[0] = false
        rasterRef[0] = null
        if (snapshotCaptured) snapshotCaptured = false
        exitLayer.alpha = 1f
        exitLayer.setOffscreenCaching(false)
    }
    SideEffect {
        alphaChannel?.handlesAlpha = active
    }
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (active) {
                    Modifier.drawWithContent {
                        if (!recordedRef[0]) {
                            exitLayer.record {
                                if (alphaChannel != null && alphaChannel.containerColor != Color.Unspecified) {
                                    drawRect(alphaChannel.containerColor)
                                }
                                this@drawWithContent.drawContent()
                            }
                            rasterRef[0] = if (platformUseRasterizedExitSnapshot) {
                                rasterizeLayerToImageBitmap(exitLayer)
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
                                drawImage(bmp, alpha = a)
                            } else {
                                // 仅在真正半透明淡入淡出时才启用离屏合成，alpha=1 时直接绘制省去每帧整屏离屏纹理拷贝。
                                exitLayer.setOffscreenCaching(a < 0.999f)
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
                if (active && allowPointerThroughWhenFrozen && snapshotCaptured) {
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
