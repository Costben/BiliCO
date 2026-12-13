package erl.bilico.feature.me

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.session.StoredSession
import erl.bilico.data.util.Formatters
import erl.bilico.ui.components.Avatar
import erl.bilico.ui.components.COUISmoothCapsuleShape
import erl.bilico.ui.components.PreferenceDivider
import erl.bilico.ui.components.TopBarTextButton
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Add
import io.github.suqi8.coui.kmp.icon.extended.ChevronForward
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.layout.SheetCloseCapsule
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * 切换账号底部面板：COUI 统一样式卡片组展示已保存账号，点一行直接切换，
 * 右上角「管理」开启或关闭行内移除操作，底部整卡入口「添加其他账号」。
 *
 * 「我的」和「设置」共用同一份面板，登录态为空时也允许打开：只要名册里还有账号，
 * 就不该强迫用户重新扫码。
 */
@Composable
internal fun AccountSwitchDialog(
    sessions: List<StoredSession>,
    activeMid: Long?,
    activeAppLoginAvailable: Boolean = false,
    onDismiss: () -> Unit,
    onSwitch: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }

    val hasRemovable = sessions.any { it.mid != activeMid }
    LaunchedEffect(hasRemovable) {
        if (!hasRemovable && editing) editing = false
    }

    val scheme = COUITheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    OverlayBottomSheet(
        show = show,
        title = null,
        insideMargin = DpSize(12.dp, 0.dp),
        startAction = {
            Box(Modifier.fillMaxWidth()) {
                SheetCloseCapsule(
                    onClick = { show = false },
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                Text(
                    text = "切换账号",
                    style = COUITheme.textStyles.main.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = scheme.onSurface,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        },
        endAction = {
            if (hasRemovable || editing) {
                TopBarTextButton(
                    text = if (editing) "完成" else "管理",
                    onClick = { editing = !editing },
                    contentColor = if (editing) scheme.primary else scheme.onSurface,
                )
            }
        },
        onDismissRequest = { show = false },
        onDismissFinished = {
            if (!settled) {
                settled = true
                val action = pending
                pending = null
                if (action != null) action() else onDismiss()
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .scrollEndHaptic(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "accounts") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    if (sessions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "还没有保存过账号",
                                style = COUITheme.textStyles.body1,
                                color = scheme.onSurfaceSecondary,
                            )
                        }
                    } else {
                        Column(Modifier.fillMaxWidth()) {
                            sessions.forEachIndexed { index, session ->
                                AccountRow(
                                    session = session,
                                    active = session.mid == activeMid,
                                    appLoginAvailable = session.mid == activeMid && activeAppLoginAvailable,
                                    editing = editing,
                                    isDark = isDark,
                                    onSwitch = {
                                        pending = { onSwitch(session.mid) }
                                        show = false
                                    },
                                    onRemove = { onRemove(session.mid) },
                                )
                                if (index < sessions.lastIndex) {
                                    PreferenceDivider()
                                }
                            }
                        }
                    }
                }
            }

            item(key = "add-account") {
                val addBg = scheme.primary.copy(alpha = if (isDark) 0.18f else 0.11f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(SquircleShape(CardDefaults.GroupCornerRadius, CardDefaults.GroupWeight))
                        .background(addBg)
                        .clickable {
                            pending = onAdd
                            show = false
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = COUIIcons.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = scheme.primary,
                        )
                        Text(
                            text = "添加其他账号",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary,
                        )
                    }
                }
            }

            item(key = "bottom-space") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AccountRow(
    session: StoredSession,
    active: Boolean,
    appLoginAvailable: Boolean,
    editing: Boolean,
    isDark: Boolean,
    onSwitch: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !editing && !active, onClick = onSwitch)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val avatarUrl = remember(session.face) {
            Formatters.sizedImageUrl(session.face, 120, 120)
        }
        Avatar(url = avatarUrl, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = session.name.ifBlank { "UID ${session.mid}" },
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (active) {
                    Text(
                        text = "当前",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                        modifier = Modifier
                            .clip(SquircleShape(6.dp))
                            .background(scheme.primary.copy(alpha = if (isDark) 0.18f else 0.11f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val badgeBg = if (appLoginAvailable) {
                    scheme.primary.copy(alpha = if (isDark) 0.18f else 0.10f)
                } else {
                    scheme.surfaceContainerHigh
                }
                val badgeColor = if (appLoginAvailable) scheme.primary else scheme.onSurfaceSecondary
                Text(
                    text = if (appLoginAvailable) "APP 登录" else "网页登录",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = badgeColor,
                    modifier = Modifier
                        .clip(SquircleShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
                Text(
                    text = "UID ${session.mid}",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceSecondary,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        AnimatedContent(
            targetState = editing,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "accountRowTrailing",
        ) { isEditing ->
            if (isEditing) {
                if (!active) {
                    Text(
                        text = "移除",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.error,
                        modifier = Modifier
                            .clip(COUISmoothCapsuleShape)
                            .background(scheme.error.copy(alpha = if (isDark) 0.18f else 0.10f))
                            .clickable(onClick = onRemove)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            } else if (active) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = COUIIcons.Ok,
                        contentDescription = "当前账号",
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = COUIIcons.ChevronForward,
                    contentDescription = "切换账号",
                    tint = scheme.onSurfaceSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
