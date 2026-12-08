package erl.bilico.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer

internal actual val platformReduceExitRouteBlur: Boolean = false

internal actual val platformUseVeiledAppBarBackdrop: Boolean = false

internal actual fun DrawScope.rasterizeLayerToImageBitmap(layer: GraphicsLayer, scale: Float): ImageBitmap? = null

internal actual fun warmupExitSnapshotter() = Unit
