package erl.bilico.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.squircle.SquircleShape

/** 竖屏视频封面右上角识别图标（线性竖屏画框 + 播放三角）。 */
internal val PortraitVideoIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "PortraitVideoIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = addPathNodes(
                "M9.0,2.8 H15.0 Q17.6,2.8 17.6,5.4 V18.6 Q17.6,21.2 15.0,21.2 H9.0 Q6.4,21.2 6.4,18.6 V5.4 Q6.4,2.8 9.0,2.8 Z",
            ),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        addPath(
            pathData = addPathNodes("M10.4,18.2 H13.6"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        addPath(
            pathData = addPathNodes("M10.5,9.1 L14.7,11.5 L10.5,13.9 Z"),
            fill = SolidColor(Color.White),
        )
    }.build()
}

private val PortraitBadgeBackground = Color(0x88000000)

/** 视频封面右上角竖屏识别角标。 */
@Composable
internal fun BoxScope.PortraitVideoCoverBadge(
    isPortrait: Boolean,
    modifier: Modifier = Modifier,
    edgePadding: Dp = 5.dp,
    iconSize: Dp = 13.dp,
    cornerRadius: Dp = 5.dp,
) {
    if (!isPortrait) return
    PortraitVideoBadgePill(
        iconSize = iconSize,
        cornerRadius = cornerRadius,
        modifier = modifier
            .align(Alignment.TopEnd)
            .padding(edgePadding),
    )
}

@Composable
internal fun PortraitVideoBadgePill(
    modifier: Modifier = Modifier,
    iconSize: Dp = 13.dp,
    cornerRadius: Dp = 5.dp,
) {
    Box(
        modifier = modifier
            .clip(SquircleShape(cornerRadius))
            .background(PortraitBadgeBackground)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .semantics { contentDescription = "竖屏视频" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = PortraitVideoIcon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = Color.White,
        )
    }
}
