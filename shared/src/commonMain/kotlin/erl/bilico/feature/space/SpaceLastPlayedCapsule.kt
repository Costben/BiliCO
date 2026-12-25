@file:OptIn(io.github.suqi8.coui.kmp.core.ExperimentalCOUIApi::class)

package erl.bilico.feature.space

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.repository.SpaceLastPlayedVideo
import erl.bilico.data.settings.SpaceLastPlayedCapsuleStyle
import erl.bilico.data.util.Formatters
import erl.bilico.ui.components.COUISmoothCapsuleShape
import erl.bilico.ui.components.inputCapsuleGlass
import io.github.suqi8.coui.kmp.anim.folmeSpring
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * UP 主空间右下角 COUI 17 液态玻璃悬浮定位入口：
 * - [SpaceLastPlayedCapsuleStyle.FLUID_CAPSULE]：双行进度胶囊（48dp，浅底圆标 + 标题/进度 + 收起）
 * - [SpaceLastPlayedCapsuleStyle.CIRCULAR_FAB]：悬浮圆钮（46dp，常态纯图标，查找时横向展开页码）
 */
@Composable
internal fun SpaceLastPlayedCapsule(
    visible: Boolean,
    style: SpaceLastPlayedCapsuleStyle,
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
        val isDark = colors.background.luminance() < 0.5f
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressProgress by animateFloatAsState(
            targetValue = if (!isLocating && isPressed) 1f else 0f,
            animationSpec = remember {
                folmeSpring(damping = 1f, response = 0.3f, visibilityThreshold = 0.001f)
            },
            label = "spaceCapsulePress",
        )
        val scale = 1f - 0.06f * pressProgress
        val progressLabel = record?.progressSec?.takeIf { it > 0 }?.let {
            Formatters.formatDuration(it.toLong())
        }

        when (style) {
            SpaceLastPlayedCapsuleStyle.FLUID_CAPSULE -> {
                FluidProgressCapsule(
                    scale = scale,
                    isDark = isDark,
                    backdrop = backdrop,
                    isLocating = isLocating,
                    locatingPage = locatingPage,
                    progressLabel = progressLabel,
                    interactionSource = interactionSource,
                    onLocate = onLocate,
                    onDismiss = onDismiss,
                )
            }

            SpaceLastPlayedCapsuleStyle.CIRCULAR_FAB -> {
                CircularMorphingFab(
                    scale = scale,
                    isDark = isDark,
                    backdrop = backdrop,
                    isLocating = isLocating,
                    locatingPage = locatingPage,
                    interactionSource = interactionSource,
                    onLocate = onLocate,
                )
            }
        }
    }
}

/** 样式 2：COUI 17 流体云双行进度胶囊（48dp 高，复用 `inputCapsuleGlass` 液态玻璃材质）。 */
@Composable
private fun FluidProgressCapsule(
    scale: Float,
    isDark: Boolean,
    backdrop: Backdrop?,
    isLocating: Boolean,
    locatingPage: Int,
    progressLabel: String?,
    interactionSource: MutableInteractionSource,
    onLocate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    val title = if (isLocating) "正在查找…" else "定位上次播放"
    val subtitle = when {
        isLocating -> "加载第 ${locatingPage.coerceAtLeast(1)} 页"
        progressLabel != null -> "看到 $progressLabel"
        else -> "回到上次位置"
    }

    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(48.dp)
            .inputCapsuleGlass(
                backdrop = backdrop,
                isDark = isDark,
                shape = COUISmoothCapsuleShape,
            )
            .clip(COUISmoothCapsuleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isLocating,
                role = Role.Button,
                onClick = onLocate,
            )
            .testTag("space_last_played_capsule")
            .padding(start = 9.dp, end = if (isLocating) 16.dp else 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = if (isDark) 0.22f else 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                SpaceLocateGlyph(
                    isLocating = isLocating,
                    tint = colors.primary,
                    size = 16.dp,
                )
            }
            Column(
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.onSurfaceSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (!isLocating) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .testTag("space_last_played_capsule_dismiss"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = COUIIcons.Close,
                        contentDescription = "收起定位胶囊",
                        tint = colors.onSurfaceSecondary.copy(alpha = 0.72f),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

/** 样式 3：COUI 17 悬浮液态玻璃圆钮（46dp 正圆，查找时横向展开显示页码）。 */
@Composable
private fun CircularMorphingFab(
    scale: Float,
    isDark: Boolean,
    backdrop: Backdrop?,
    isLocating: Boolean,
    locatingPage: Int,
    interactionSource: MutableInteractionSource,
    onLocate: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(46.dp)
            .defaultMinSize(minWidth = 46.dp)
            .inputCapsuleGlass(
                backdrop = backdrop,
                isDark = isDark,
                shape = COUISmoothCapsuleShape,
            )
            .animateContentSize(
                animationSpec = tween(durationMillis = 260, easing = LinearOutSlowInEasing),
            )
            .clip(COUISmoothCapsuleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isLocating,
                role = Role.Button,
                onClick = onLocate,
            )
            .testTag("space_last_played_capsule")
            .padding(horizontal = if (isLocating) 14.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpaceLocateGlyph(
                isLocating = isLocating,
                tint = if (isLocating) colors.primary else colors.onSurface,
                size = if (isLocating) 18.dp else 20.dp,
            )
            if (isLocating) {
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "查找第 ${locatingPage.coerceAtLeast(1)} 页…",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** COUI 17 极细圆角线性回溯时钟图标；查找中自动转为旋转弧线。 */
@Composable
private fun SpaceLocateGlyph(
    isLocating: Boolean,
    tint: Color,
    size: Dp,
) {
    val rotation = if (isLocating) {
        val transition = rememberInfiniteTransition(label = "space-locate-spin")
        val deg by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "space-locate-spin-deg",
        )
        deg
    } else {
        0f
    }
    Canvas(
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation },
    ) {
        val strokePx = (this.size.minDimension * 0.115f).coerceAtLeast(1.6.dp.toPx())
        val pad = strokePx
        val arcSize = Size(this.size.width - pad * 2f, this.size.height - pad * 2f)
        val topLeft = Offset(pad, pad)
        if (isLocating) {
            drawArc(
                color = tint,
                startAngle = -60f,
                sweepAngle = 250f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        } else {
            drawArc(
                color = tint,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            val r = arcSize.minDimension * 0.5f
            drawLine(
                color = tint,
                start = Offset(cx, cy - r * 0.48f),
                end = Offset(cx, cy + r * 0.04f),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(cx, cy + r * 0.04f),
                end = Offset(cx + r * 0.38f, cy + r * 0.28f),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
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
