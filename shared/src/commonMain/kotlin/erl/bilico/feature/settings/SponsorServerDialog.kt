package erl.bilico.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.repository.CommunitySponsorServer
import erl.bilico.data.repository.SponsorBlockRepository
import erl.bilico.ui.components.COUISmoothCapsuleShape
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch

/**
 * 空降助手服务器配置弹窗：支持自定义节点地址、恢复默认、连通性测试与社区镜像列表选择。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SponsorServerDialog(
    currentUrl: String,
    repository: SponsorBlockRepository,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(currentUrl) { mutableStateOf(currentUrl) }
    var show by remember { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf<String?>(null) }
    var settled by remember { mutableStateOf(false) }

    var checking by remember { mutableStateOf(false) }
    var checkMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    var showNodes by remember { mutableStateOf(false) }
    var loadingNodes by remember { mutableStateOf(false) }
    var nodeError by remember { mutableStateOf<String?>(null) }
    var communityNodes by remember { mutableStateOf(SponsorBlockRepository.BUILTIN_SERVERS) }

    val scope = rememberCoroutineScope()
    val scheme = COUITheme.colorScheme

    LaunchedEffect(Unit) { show = true }

    val trimmed = text.trim()
    val normalized = SponsorBlockRepository.normalizeServerOrigin(trimmed)
    val isInvalid = trimmed.isNotEmpty() && normalized.isEmpty()

    OverlayDialog(
        show = show,
        title = "服务器地址",
        summary = "留空使用默认节点并自动回退",
        messageBottomPadding = DialogDefaults.MessageBottomPaddingWithCustomContent,
        defaultWindowInsetsPadding = true,
        outsideMargin = DpSize(16.dp, 8.dp),
        onDismissRequest = { show = false },
        onDismissFinished = {
            if (!settled) {
                settled = true
                val toSave = pendingSave
                if (toSave != null) {
                    onSave(toSave)
                }
                onDismiss()
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TextField(
                value = text,
                onValueChange = {
                    text = it
                    checkMessage = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                label = "https://bsb.mugendaimewtype.com（留空为默认）",
                backgroundMode = TextFieldMode.Line,
                singleLine = true,
                showClearButton = true,
            )

            if (isInvalid) {
                Text(
                    text = "请输入有效的 http:// 或 https:// 服务器地址",
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    style = COUITheme.textStyles.footnote1,
                    color = scheme.error,
                )
            } else {
                checkMessage?.let { (ok, msg) ->
                    Text(
                        text = msg,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                        style = COUITheme.textStyles.footnote1,
                        color = if (ok) scheme.primary else scheme.error,
                    )
                }
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ServerActionChip(
                    label = if (checking) "测试中..." else "测试连通",
                    enabled = !checking && !isInvalid,
                    onClick = {
                        checking = true
                        checkMessage = null
                        val target = normalized
                        scope.launch {
                            val result = repository.checkServer(target)
                            checking = false
                            checkMessage = result.fold(
                                onSuccess = { ms ->
                                    val hostLabel = target.ifEmpty { SponsorBlockRepository.PRIMARY_ORIGIN }
                                        .removePrefix("https://")
                                        .removePrefix("http://")
                                    true to "$hostLabel 连接正常（${ms}ms）"
                                },
                                onFailure = { err ->
                                    false to (err.message ?: "连接失败")
                                },
                            )
                        }
                    },
                )

                ServerActionChip(
                    label = when {
                        loadingNodes -> "拉取列表中..."
                        showNodes -> "收起节点列表"
                        else -> "选择社区节点"
                    },
                    enabled = !loadingNodes,
                    onClick = {
                        if (showNodes) {
                            showNodes = false
                        } else {
                            showNodes = true
                            loadingNodes = true
                            nodeError = null
                            scope.launch {
                                repository.fetchCommunityServers()
                                    .onSuccess { list ->
                                        communityNodes = list
                                    }
                                    .onFailure { err ->
                                        communityNodes = SponsorBlockRepository.BUILTIN_SERVERS
                                        nodeError = "拉取在线列表失败，已展示内置节点（${err.message ?: "网络异常"}）"
                                    }
                                loadingNodes = false
                            }
                        }
                    },
                )

                if (trimmed.isNotEmpty() || currentUrl.isNotEmpty()) {
                    ServerActionChip(
                        label = "恢复默认",
                        enabled = !checking,
                        onClick = {
                            text = ""
                            checkMessage = null
                        },
                    )
                }
            }

            if (showNodes) {
                nodeError?.let { err ->
                    Text(
                        text = err,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 6.dp),
                        style = COUITheme.textStyles.footnote2,
                        color = scheme.onSurfaceSecondary,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 8.dp)
                        .heightIn(max = 210.dp)
                        .scrollEndHaptic()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    communityNodes.forEach { node ->
                        CommunityNodeRow(
                            node = node,
                            selected = normalized == node.url,
                            onClick = {
                                text = node.url
                                checkMessage = null
                            },
                        )
                    }
                }
            }

            DialogButtonBar(
                negative = DialogButtonBarAction(text = "取消", onClick = { show = false }),
                positive = DialogButtonBarAction(
                    text = "保存",
                    enabled = !isInvalid,
                    recommended = true,
                    onClick = {
                        pendingSave = normalized
                        show = false
                    },
                ),
            )
        }
    }
}

@Composable
private fun ServerActionChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Box(
        modifier = Modifier
            .clip(COUISmoothCapsuleShape)
            .background(scheme.surfaceVariant.copy(alpha = if (enabled) 0.72f else 0.36f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = COUITheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
        )
    }
}

@Composable
private fun CommunityNodeRow(
    node: CommunitySponsorServer,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val shape = SquircleShape(12.dp)
    val meta = listOfNotNull(
        when (node.role) {
            "primary" -> "主节点"
            "mirror" -> "镜像"
            else -> node.role.takeIf { it.isNotBlank() }
        },
        node.region.takeIf { it.isNotBlank() },
        when (node.mode) {
            "read-only" -> "只读"
            else -> null
        },
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) scheme.primary.copy(alpha = 0.14f)
                else scheme.surfaceVariant.copy(alpha = 0.48f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.url.removePrefix("https://").removePrefix("http://"),
                style = COUITheme.textStyles.body2.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = COUITheme.textStyles.footnote2,
                    color = scheme.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Text(
                text = "当前",
                modifier = Modifier.padding(start = 8.dp),
                style = COUITheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.primary,
            )
        }
    }
}
