@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.space

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.repository.SpaceLastPlayedVideo
import erl.bilico.data.util.Formatters
import erl.bilico.ui.BlurEffectsEnabled
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.couiGlassSurface
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 方案 A：UP 主空间右下角 COUI 悬浮玻璃胶囊，用于一键定位「上次播放视频」。
 *
 * 仅在存在上次观看记录、且目标视频不在当前可视区域内时自动浮现；滚动定位到目标后自动淡出。
 */
@Composable
internal fun SpaceLastPlayedCapsule(
    visible: Boolean,
    record: SpaceLastPlayedVideo?,
    isLocating: Boolean,
    locatingPage: Int,
    backdrop: Backdrop?,
    onLocate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible && record != null,
        enter = fadeIn(tween(200)) +
            slideInVertically(tween(240, easing = LinearOutSlowInEasing)) { it / 2 } +
            scaleIn(tween(240, easing = LinearOutSlowInEasing), initialScale = 0.92f),
        exit = fadeOut(tween(160)) +
            slideOutVertically(tween(180)) { it / 2 } +
            scaleOut(tween(180), targetScale = 0.92f),
        modifier = modifier,
    ) {
        val colors = COUITheme.colorScheme
        val containerColor = colors.surfaceContainer
        val blurActive = BlurEffectsEnabled && backdrop != null
        val surfaceModifier = if (blurActive) {
            Modifier.couiGlassSurface(
                backdrop = backdrop,
                shape = CircleShape,
                containerColor = containerColor,
                fallback = Modifier.background(containerColor, CircleShape),
                containerAlpha = 0.86f,
            )
        } else {
            Modifier.background(containerColor, CircleShape)
        }
        val progressLabel = record?.progressSec?.takeIf { it > 0 }?.let {
            Formatters.formatDuration(it.toLong())
        }
        val label = when {
            isLocating -> "查找第 ${locatingPage.coerceAtLeast(1)} 页…"
            progressLabel != null -> "上次看到 · $progressLabel"
            else -> "定位上次播放"
        }

        Box(
            modifier = Modifier
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.16f),
                )
                .then(surfaceModifier)
                .border(
                    width = 0.85.dp,
                    color = colors.primary.copy(alpha = 0.36f),
                    shape = CircleShape,
                )
                .clip(CircleShape)
                .clickable(enabled = !isLocating, onClick = onLocate)
                .testTag("space_last_played_capsule")
                .padding(
                    start = 12.dp,
                    end = if (isLocating) 14.dp else 8.dp,
                    top = 9.dp,
                    bottom = 9.dp,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                SpaceLocateIndicatorDot(isLocating = isLocating)
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
                if (!isLocating) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .testTag("space_last_played_capsule_dismiss"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = COUIIcons.Close,
                            contentDescription = "收起定位胶囊",
                            tint = colors.onSurfaceSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceLocateIndicatorDot(isLocating: Boolean) {
    val primary = COUITheme.colorScheme.primary
    val pulseAlpha = if (isLocating) {
        val transition = rememberInfiniteTransition(label = "space-locate-dot")
        val animated by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(520),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "space-locate-dot-alpha",
        )
        animated
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(15.dp)
            .clip(CircleShape)
            .background(primary.copy(alpha = 0.16f * pulseAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(primary.copy(alpha = pulseAlpha)),
        )
    }
}

/** 定位命中目标视频时的 COUI 强调色柔和边框高亮。 */
internal fun Modifier.spaceLocatedHighlight(highlighted: Boolean): Modifier = composed {
    val alpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "space-located-highlight",
    )
    if (alpha <= 0.01f) {
        this
    } else {
        val shape = SquircleShape(CardDefaults.CornerRadius, weight = CardDefaults.Weight)
        this.border(
            width = 2.dp,
            color = COUITheme.colorScheme.primary.copy(alpha = alpha),
            shape = shape,
        )
    }
}
