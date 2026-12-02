package erl.bilico.feature.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.components.BrightnessIcon
import erl.bilico.ui.components.VolumeIcon
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt

/** 亮度按 5% 一档震动，音量按系统音量档震动。 */
internal const val BrightnessSteps = 20

/** 竖着的电平条：上面图标、中间轨道、下面百分比，轨道用主题色填充。 */
@Composable
internal fun LevelIndicator(
    isBrightness: Boolean,
    fraction: Float,
    isFullscreen: Boolean,
    isLandscapeWindow: Boolean,
    modifier: Modifier = Modifier,
) {
    val percent = (fraction * 100).roundToInt().coerceIn(0, 100)
    val screen = LocalScreenConfig.current
    val landscapeLayout = isFullscreen || isLandscapeWindow
    // 以平板短边（约 834dp）为基准：平板保持原尺寸，手机按短边等比缩小，最低 0.7。
    val scale = if (landscapeLayout) {
        (minOf(screen.screenWidthDp, screen.screenHeightDp) / 834f).coerceIn(0.7f, 1f)
    } else {
        1f
    }
    // 文字缩得比图形温和一些，避免手机上百分比过小。
    val textScale = scale.coerceAtLeast(0.85f)
    val minCardWidth = when {
        isFullscreen -> (72f * scale).dp
        landscapeLayout -> (64f * scale).dp
        else -> 54.dp
    }
    val cardPaddingH = if (landscapeLayout) (12f * scale).dp else 10.dp
    val cardPaddingV = if (isFullscreen) {
        (16f * scale).dp
    } else if (landscapeLayout) {
        (14f * scale).dp
    } else {
        10.dp
    }
    val itemSpacing = if (landscapeLayout) (10f * scale).dp else 6.dp
    val iconSize = if (isFullscreen) {
        (24f * scale).dp
    } else if (landscapeLayout) {
        (22f * scale).dp
    } else {
        17.dp
    }
    val trackWidth = if (landscapeLayout) (6f * scale).dp else 4.dp
    val trackHeight = when {
        isFullscreen -> (124f * scale).dp
        landscapeLayout -> (96f * scale).dp
        else -> 52.dp
    }
    val cornerRadius = if (isFullscreen) {
        (20f * scale).dp
    } else if (landscapeLayout) {
        (16f * scale).dp
    } else {
        13.dp
    }

    Column(
        modifier = modifier
            .widthIn(min = minCardWidth)
            .clip(SquircleShape(cornerRadius))
            .background(Color(0xCC000000))
            .padding(horizontal = cardPaddingH, vertical = cardPaddingV),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        Icon(
            imageVector = if (isBrightness) BrightnessIcon else VolumeIcon,
            contentDescription = if (isBrightness) "亮度" else "音量",
            modifier = Modifier.size(iconSize),
            tint = Color.White,
        )
        Box(
            modifier = Modifier
                .width(trackWidth)
                .height(trackHeight)
                .clip(SquircleShape(trackWidth / 2))
                .background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction.coerceIn(0f, 1f))
                    .clip(SquircleShape(trackWidth / 2))
                    .background(COUITheme.colorScheme.primary),
            )
        }
        Text(
            text = "$percent%",
            style = when {
                isFullscreen -> COUITheme.textStyles.footnote1.copy(
                    fontSize = (13f * textScale).sp,
                    lineHeight = (15.92f * textScale).sp,
                    fontFeatureSettings = "tnum",
                )
                landscapeLayout -> COUITheme.textStyles.footnote2.copy(
                    fontSize = (13f * textScale).sp,
                    lineHeight = (16f * textScale).sp,
                    fontFeatureSettings = "tnum",
                )
                else -> COUITheme.textStyles.footnote2.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontFeatureSettings = "tnum",
                )
            },
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
    }
}
