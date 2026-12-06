package erl.bilico.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import erl.bilico.data.backup.BackupKind
import erl.bilico.data.backup.LocalBackupRepository
import erl.bilico.data.repository.ExportDirectory
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.exportPlatformTextFileToDirectory
import erl.bilico.platform.formatEpochSeconds
import erl.bilico.platform.loadSavedExportDirectory
import erl.bilico.platform.rememberBackupFilePicker
import erl.bilico.platform.rememberExportDirectoryPicker
import erl.bilico.platform.showToast
import erl.bilico.ui.components.ConfirmDialog
import kotlinx.coroutines.launch

internal class LocalBackupActions(
    val exportPreferences: () -> Unit,
    val importPreferences: () -> Unit,
    val exportFull: () -> Unit,
    val requestImport: () -> Unit,
    private val dialogsContent: @Composable () -> Unit,
) {
    @Composable
    fun Dialogs() {
        dialogsContent()
    }
}

@Composable
internal fun rememberLocalBackupActions(container: AppContainer): LocalBackupActions {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { LocalBackupRepository(context) }
    var pendingExport by remember { mutableStateOf<BackupKind?>(null) }
    var pendingImport by remember { mutableStateOf<BackupKind?>(null) }
    var confirmFullImport by remember { mutableStateOf(false) }

    fun runExport(directory: ExportDirectory, kind: BackupKind) {
        val payload = runCatching { repository.build(kind) }.getOrElse {
            showToast(context, "导出失败：${it.message ?: "读取本地数据失败"}")
            return
        }
        val tag = if (kind == BackupKind.Preferences) "配置备份" else "完整配置备份"
        val stamp = formatEpochSeconds(currentTimeMillis() / 1000, "yyyyMMdd-HHmmss")
        val fileName = "BiliCO-$tag-$stamp.json"
        scope.launch {
            exportPlatformTextFileToDirectory(
                context = context,
                directory = directory,
                fileName = fileName,
                mimeType = "application/json",
                content = payload,
            ).onSuccess {
                showToast(context, "已导出 $fileName")
            }.onFailure {
                showToast(context, "导出失败：${it.message ?: "无法写入所选目录"}")
            }
        }
    }

    val directoryPicker = rememberExportDirectoryPicker { directory ->
        val kind = pendingExport
        pendingExport = null
        if (directory != null && kind != null) runExport(directory, kind)
    }

    fun startExport(kind: BackupKind) {
        val saved = loadSavedExportDirectory(context)
        if (saved != null) {
            runExport(saved, kind)
        } else {
            pendingExport = kind
            directoryPicker()
        }
    }

    fun runImport(kind: BackupKind, text: String) {
        scope.launch {
            showToast(context, "正在导入…")
            if (kind == BackupKind.Full) container.session.prepareForImport()
            repository.restore(text, kind)
                .onSuccess { result ->
                    container.settings.loadFromStore()
                    container.blocks.reloadConfigFromStore()
                    if (kind == BackupKind.Full) container.session.reloadAfterImport()
                    showToast(context, "导入完成，已恢复 ${result.restoredKeys} 项")
                }
                .onFailure { error ->
                    if (kind == BackupKind.Full) container.session.reloadAfterImport()
                    showToast(context, "导入失败：${error.message ?: "备份文件无效"}")
                }
        }
    }

    val importPicker = rememberBackupFilePicker { text ->
        val kind = pendingImport
        pendingImport = null
        if (text == null) return@rememberBackupFilePicker
        if (kind != null) runImport(kind, text)
    }

    return LocalBackupActions(
        exportPreferences = { startExport(BackupKind.Preferences) },
        importPreferences = {
            pendingImport = BackupKind.Preferences
            importPicker()
        },
        exportFull = { startExport(BackupKind.Full) },
        requestImport = { confirmFullImport = true },
        dialogsContent = {
            if (confirmFullImport) {
                ConfirmDialog(
                    title = "导入完整配置",
                    message = "将用完整配置备份覆盖本机的设置、屏蔽规则与登录状态，其中可能包含登录凭证，请确认文件来源可信。",
                    confirmText = "选择文件",
                    onDismiss = { confirmFullImport = false },
                    onConfirm = {
                        confirmFullImport = false
                        pendingImport = BackupKind.Full
                        importPicker()
                    },
                )
            }
        },
    )
}
