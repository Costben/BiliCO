package erl.bilico.feature.download

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import erl.bilico.data.model.DownloadTask
import erl.bilico.data.repository.DownloadExportFormat
import erl.bilico.data.repository.DownloadExportOptions
import erl.bilico.data.repository.DownloadExportProgress
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.loadSavedExportDirectory
import erl.bilico.platform.rememberExportDirectoryPicker
import erl.bilico.platform.showToast
import erl.bilico.platform.supportedExportFormats
import erl.bilico.ui.nestedBlockColor
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LinearProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Folder
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import erl.bilico.ui.components.COUISmoothCapsuleShape
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DownloadExportDialog(
    tasks: List<DownloadTask>,
    viewModel: DownloadsViewModel,
    onDismiss: () -> Unit,
    onExportFinished: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val formats = remember { supportedExportFormats() }
    val anyAudio = remember(tasks) { tasks.any(viewModel::canExportAudio) }
    val anyDanmaku = remember(tasks) { tasks.any(viewModel::hasLocalDanmaku) }
    val anySubtitles = remember(tasks) { tasks.any(viewModel::hasLocalSubtitles) }

    var show by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    var directory by remember { mutableStateOf(loadSavedExportDirectory(context)) }
    var selectedFormat by remember { mutableStateOf(DownloadExportFormat.MP4) }
    var includeDanmaku by remember(anyDanmaku) { mutableStateOf(false) }
    var includeSubtitles by remember(anySubtitles) { mutableStateOf(anySubtitles) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf<DownloadExportProgress?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val pickDirectory = rememberExportDirectoryPicker { picked ->
        if (picked != null) {
            directory = picked
            errorMessage = null
        }
    }

    LaunchedEffect(Unit) { show = true }

    val colors = COUITheme.colorScheme
    val textStyles = COUITheme.textStyles
    val dimens = COUITheme.dimens
    val title = if (tasks.size == 1) "导出离线缓存" else "批量导出（${tasks.size} 项）"
    val summary = if (tasks.size == 1) tasks.first().displayTitle else "将已选缓存导出到指定目录"
    val exporting = exportJob?.isActive == true

    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        outsideMargin = DpSize(16.dp, 8.dp),
        onDismissRequest = {
            exportJob?.cancel()
            show = false
        },
        onDismissFinished = {
            if (!settled) {
                settled = true
                onDismiss()
            }
        },
    ) {
        COUITheme(colors = colors, textStyles = textStyles, dimens = dimens) {
            val scheme = COUITheme.colorScheme
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Text(
                    text = "导出路径",
                    style = COUITheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SquircleShape(12.dp))
                        .background(nestedBlockColor())
                        .clickable(enabled = !exporting) { pickDirectory() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = COUIIcons.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (directory != null) scheme.primary else scheme.onSurfaceSecondary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = directory?.displayName ?: "尚未选择导出目录",
                        modifier = Modifier.weight(1f),
                        style = COUITheme.textStyles.body2,
                        color = if (directory != null) scheme.onSurface else scheme.onSurfaceSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (directory != null) "更改" else "选择",
                        style = COUITheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = scheme.primary,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "导出格式",
                    style = COUITheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceSecondary,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    formats.forEach { fmt ->
                        val enabled = fmt != DownloadExportFormat.M4A || anyAudio
                        val selected = selectedFormat == fmt
                        Text(
                            text = fmt.label,
                            modifier = Modifier
                                .clip(COUISmoothCapsuleShape)
                                .background(
                                    when {
                                        !enabled -> scheme.surfaceContainer.copy(alpha = 0.5f)
                                        selected -> scheme.primary.copy(alpha = 0.14f)
                                        else -> scheme.surfaceContainer
                                    },
                                )
                                .then(
                                    if (selected && enabled) {
                                        Modifier.border(1.dp, scheme.primary.copy(alpha = 0.55f), COUISmoothCapsuleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(enabled = enabled && !exporting) {
                                    selectedFormat = fmt
                                    errorMessage = null
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = when {
                                !enabled -> scheme.onSurfaceSecondary.copy(alpha = 0.45f)
                                selected -> scheme.primary
                                else -> scheme.onSurface
                            },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = selectedFormat.summary,
                    style = COUITheme.textStyles.footnote2,
                    color = scheme.onSurfaceSecondary,
                )

                if (anySubtitles || anyDanmaku) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "附加文件",
                        style = COUITheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (anySubtitles) {
                            ExportOptionCheckRow(
                                label = "同时导出字幕 (.srt)",
                                checked = includeSubtitles,
                                enabled = !exporting,
                                onToggle = { includeSubtitles = !includeSubtitles },
                            )
                        }
                        if (anyDanmaku) {
                            ExportOptionCheckRow(
                                label = "同时导出弹幕 (.xml)",
                                checked = includeDanmaku,
                                enabled = !exporting,
                                onToggle = { includeDanmaku = !includeDanmaku },
                            )
                        }
                    }
                }

                val currentProgress = progress
                if (exporting && currentProgress != null) {
                    Spacer(Modifier.height(14.dp))
                    val overall = (
                        (currentProgress.currentIndex - 1 + currentProgress.itemProgress) /
                            currentProgress.totalCount.coerceAtLeast(1)
                        ).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = overall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "正在导出 ${currentProgress.currentIndex}/${currentProgress.totalCount}：${currentProgress.currentTitle}",
                        style = COUITheme.textStyles.footnote2,
                        color = scheme.onSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val err = errorMessage
                if (!err.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = err,
                        style = COUITheme.textStyles.footnote2,
                        color = scheme.error,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            DialogButtonBar(
                negative = DialogButtonBarAction(
                    text = if (exporting) "取消导出" else "取消",
                    onClick = {
                        if (exporting) {
                            exportJob?.cancel()
                            exportJob = null
                            progress = null
                        } else {
                            show = false
                        }
                    },
                ),
                positive = DialogButtonBarAction(
                    text = when {
                        exporting -> "导出中…"
                        directory == null -> "选择目录"
                        else -> "开始导出"
                    },
                    enabled = !exporting,
                    recommended = true,
                    onClick = {
                        val targetDir = directory
                        if (targetDir == null) {
                            pickDirectory()
                            return@DialogButtonBarAction
                        }
                        errorMessage = null
                        exportJob = scope.launch {
                            try {
                                val result = viewModel.exportTasks(
                                    tasks = tasks,
                                    directory = targetDir,
                                    options = DownloadExportOptions(
                                        format = selectedFormat,
                                        includeDanmakuXml = includeDanmaku && anyDanmaku,
                                        includeSubtitlesSrt = includeSubtitles && anySubtitles,
                                    ),
                                    onProgress = { p -> progress = p },
                                )
                                progress = null
                                exportJob = null
                                if (result.failedCount > 0 && result.exportedCount == 0) {
                                    errorMessage = result.errors.firstOrNull() ?: "导出失败"
                                } else {
                                    val msg = when {
                                        result.failedCount > 0 ->
                                            "已导出 ${result.exportedCount} 项（${result.failedCount} 项失败）到 ${result.destinationLabel}"
                                        result.skippedCount > 0 ->
                                            "已导出 ${result.exportedCount} 项（跳过 ${result.skippedCount} 项无音轨视频）"
                                        else ->
                                            "已导出 ${result.exportedCount} 项到 ${result.destinationLabel}"
                                    }
                                    showToast(context, msg)
                                    onExportFinished()
                                    show = false
                                }
                            } catch (_: CancellationException) {
                                progress = null
                                exportJob = null
                            }
                        }
                    },
                ),
            )
        }
    }
}

@Composable
private fun ExportOptionCheckRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = COUITheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SquircleShape(10.dp))
            .background(nestedBlockColor())
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            state = ToggleableState(checked),
            onClick = null,
            enabled = enabled,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = COUITheme.textStyles.body2,
            color = scheme.onSurface,
        )
    }
}
