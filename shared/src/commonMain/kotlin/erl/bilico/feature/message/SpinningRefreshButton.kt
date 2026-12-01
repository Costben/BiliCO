package erl.bilico.feature.message

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import kotlin.math.ceil

/**
 * 顶栏刷新按钮。平时静止；[spinning] 期间匀速转；停下时不急刹，
 * 按当前转速减速转到下一个整圈再停，图标总是回到原来的朝向。
 */
@Composable
internal fun SpinningRefreshButton(spinning: Boolean, onClick: () -> Unit) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            if (angle.value == 0f) {
                // 从静止起步：先加速半圈，速度平滑接上匀速段。
                angle.animateTo(SPIN_UP_DEG, tween((2 * SPIN_UP_DEG / SPEED).toInt(), easing = QuadIn))
            }
            while (true) {
                angle.animateTo(angle.value + 360f, tween(PERIOD_MS, easing = LinearEasing))
                angle.snapTo(angle.value % 360f)
            }
        } else {
            val current = angle.value
            if (current == 0f) return@LaunchedEffect
            // 至少再转 MIN_TAIL_DEG 度，避免离整圈只差一点时像被掐断。
            val target = ceil((current + MIN_TAIL_DEG) / 360f) * 360f
            val remaining = target - current
            // 二次缓出的初速度是 2·距离/时长，令它等于匀速转速，减速段与匀速段无缝衔接。
            angle.animateTo(target, tween((2 * remaining / SPEED).toInt(), easing = QuadOut))
            angle.snapTo(0f)
        }
    }
    HighlightedIconButton(onClick = onClick, modifier = Modifier.couiTopAppBarActionItem()) {
        Icon(
            imageVector = COUIIcons.Refresh,
            contentDescription = "刷新",
            modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = angle.value },
        )
    }
}

private const val PERIOD_MS = 800
private const val SPEED = 360f / PERIOD_MS // 度/毫秒
private const val SPIN_UP_DEG = 180f
private const val MIN_TAIL_DEG = 120f
private val QuadIn = Easing { it * it }
private val QuadOut = Easing { 1f - (1f - it) * (1f - it) }
