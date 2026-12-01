package erl.bilico.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer

internal expect val platformReduceExitRouteBlur: Boolean

internal expect fun DrawScope.rasterizeLayerToImageBitmap(layer: GraphicsLayer): ImageBitmap?

internal expect fun warmupExitSnapshotter()
