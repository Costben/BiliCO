package erl.bilico.platform

import androidx.compose.runtime.Composable
import erl.bilico.data.repository.DownloadExportFormat
import erl.bilico.data.repository.ExportDirectory

expect fun supportedExportFormats(): List<DownloadExportFormat>

expect fun loadSavedExportDirectory(context: PlatformContext): ExportDirectory?

expect fun saveExportDirectory(context: PlatformContext, directory: ExportDirectory)

@Composable
expect fun rememberExportDirectoryPicker(
    onPicked: (ExportDirectory?) -> Unit,
): () -> Unit

expect suspend fun exportPlatformMediaToDirectory(
    context: PlatformContext,
    directory: ExportDirectory,
    baseName: String,
    videoPath: String,
    videoExt: String,
    audioPath: String?,
    format: DownloadExportFormat,
    onProgress: (Float) -> Unit,
): Result<Int>

expect suspend fun exportPlatformTextFileToDirectory(
    context: PlatformContext,
    directory: ExportDirectory,
    fileName: String,
    mimeType: String,
    content: String,
): Result<Unit>
