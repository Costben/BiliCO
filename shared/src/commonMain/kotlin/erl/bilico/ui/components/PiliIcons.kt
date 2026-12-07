package erl.bilico.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bilico.shared.generated.resources.Res
import bilico.shared.generated.resources.piliplus_custom_icons
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Email
import io.github.suqi8.coui.kmp.icon.line.At
import io.github.suqi8.coui.kmp.icon.line.Emoji
import io.github.suqi8.coui.kmp.icon.line.PictureInPicture
import io.github.suqi8.coui.kmp.icon.line.TopBarSponsor
import io.github.suqi8.coui.kmp.icon.line.VolumeOn
import org.jetbrains.compose.resources.Font

/**
 * PiliPlus 那套图标字体。
 *
 * 字形取自 PiliPlus 的 `custom_icon.ttf`：弹幕开关、弹幕设置、稍后再看这些 COUI 没有的
 * 都在里面。个别通用图标（返回、首页、更多）继续用 COUIIcons，字体里也没有的一律用矢量补，
 * 不硬塞别的字形顶替。
 */
internal object PiliGlyph {
    const val DmOff = "\uE802"
    const val DmOn = "\uE803"
    const val DmSettings = "\uE804"
    const val Repeat = "\uE810"
    const val Share = "\uE811"
    const val ViewHeadline = "\uE823"
    const val WatchLater = "\uE824"
}

/** 字体图标按字号绘制，行高与字号一致，否则上下会多出半行留白。 */
@Composable
internal fun PiliIcon(
    glyph: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = Color.White,
) {
    val iconFont = Font(Res.font.piliplus_custom_icons)
    val fontFamily = remember(iconFont) { FontFamily(iconFont) }
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text = glyph,
        modifier = modifier.semantics {
            if (contentDescription != null) this.contentDescription = contentDescription
        },
        fontFamily = fontFamily,
        fontSize = fontSize,
        lineHeight = fontSize,
        color = tint,
        textAlign = TextAlign.Center,
    )
}

internal val EmojiIcon: ImageVector
    get() = COUIIcons.Line.Emoji

internal val SkipSegmentIcon: ImageVector
    get() = COUIIcons.Line.TopBarSponsor

internal val PipIcon: ImageVector
    get() = COUIIcons.Line.PictureInPicture

internal val BrightnessIcon: ImageVector by lazy {
    unifiedStrokeIcon(
        name = "Brightness",
        paths = listOf(
            circlePath(12f, 12f, 3.7f),
            "M12.0,3.6V5.3",
            "M12.0,18.7V20.4",
            "M3.6,12.0H5.3",
            "M18.7,12.0H20.4",
            "M6.06,6.06L7.26,7.26",
            "M17.94,6.06L16.74,7.26",
            "M6.06,17.94L7.26,16.74",
            "M17.94,17.94L16.74,16.74",
        ),
    )
}

internal val VolumeIcon: ImageVector
    get() = COUIIcons.Line.VolumeOn

internal val BellOutlineIcon: ImageVector by lazy {
    unifiedStrokeIcon(
        name = "BellOutline",
        paths = listOf(
            "M6.5,9.4C6.5,6.25 8.95,3.8 12.0,3.8C15.05,3.8 17.5,6.25 17.5,9.4V12.1" +
                "C17.5,13.55 18.1,14.7 19.05,15.5C19.65,16.0 19.3,16.8 18.52,16.8H5.48" +
                "C4.7,16.8 4.35,16.0 4.95,15.5C5.9,14.7 6.5,13.55 6.5,12.1Z",
            "M9.7,19.4C10.3,20.0 11.1,20.3 12.0,20.3C12.9,20.3 13.7,20.0 14.3,19.4",
        ),
    )
}

internal val AtSignIcon: ImageVector
    get() = COUIIcons.Line.At

internal val MailOutlineIcon: ImageVector
    get() = COUIIcons.Email

internal val DanmakuStatIcon: ImageVector by lazy {
    unifiedStrokeIcon(
        name = "DanmakuStat",
        paths = listOf(
            roundedRectPath(3.2f, 4.8f, 17.6f, 14.4f, 3.2f),
            "M7.0,10.2H9.2",
            "M12.4,10.2H17.0",
            "M7.0,14.0H12.2",
            "M15.4,14.0H17.0",
        ),
    )
}

internal val FullscreenIcon: ImageVector by lazy {
    unifiedStrokeIcon(
        name = "FullscreenExpand",
        paths = listOf(
            "M8.8,4.2H4.2V8.8",
            "M4.2,4.2L9.8,9.8",
            "M15.2,4.2H19.8V8.8",
            "M19.8,4.2L14.2,9.8",
            "M8.8,19.8H4.2V15.2",
            "M4.2,19.8L9.8,14.2",
            "M15.2,19.8H19.8V15.2",
            "M19.8,19.8L14.2,14.2",
        ),
    )
}

internal val FullscreenExitIcon: ImageVector by lazy {
    unifiedStrokeIcon(
        name = "FullscreenCollapse",
        paths = listOf(
            "M5.2,9.6H9.6V5.2",
            "M4.2,4.2L9.6,9.6",
            "M18.8,9.6H14.4V5.2",
            "M19.8,4.2L14.4,9.6",
            "M5.2,14.4H9.6V18.8",
            "M4.2,19.8L9.6,14.4",
            "M18.8,14.4H14.4V18.8",
            "M19.8,19.8L14.4,14.4",
        ),
    )
}

internal val MessageSendFilledIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MessageSendFilled",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = addPathNodes(
                "M12,1C18.075,1 23,5.925 23,12C23,18.075 18.075,23 12,23C5.925,23 1,18.075 1,12" +
                    "C1,5.925 5.925,1 12,1ZM12.273,6.57C11.999,6.57 11.735,6.684 11.546,6.884" +
                    "L7.88,10.764C7.501,11.165 7.519,11.797 7.92,12.177C8.321,12.556 8.954,12.538 " +
                    "9.333,12.137L11.273,10.083V16.37C11.273,16.922 11.721,17.37 12.273,17.37" +
                    "C12.826,17.37 13.273,16.922 13.273,16.37V10.084L15.213,12.137" +
                    "C15.592,12.538 16.226,12.556 16.627,12.177C17.028,11.797 17.046,11.165 " +
                    "16.667,10.764L13,6.884C12.811,6.684 12.548,6.57 12.273,6.57Z",
            ),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black),
        )
    }.build()
}
