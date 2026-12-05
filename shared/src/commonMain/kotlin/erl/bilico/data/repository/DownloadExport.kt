package erl.bilico.data.repository

import erl.bilico.data.model.DanmakuItem
import erl.bilico.data.model.DanmakuType
import erl.bilico.data.model.DownloadStatus
import erl.bilico.data.model.DownloadTask
import erl.bilico.data.model.SubtitleCue
import erl.bilico.data.network.DanmakuProto
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.dlFileExists
import erl.bilico.platform.dlFileLength
import erl.bilico.platform.dlReadText
import erl.bilico.platform.exportPlatformMediaToDirectory
import erl.bilico.platform.exportPlatformTextFileToDirectory
import erl.bilico.platform.ioDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

enum class DownloadExportFormat(
    val id: String,
    val label: String,
    val summary: String,
    val ext: String,
) {
    MP4(
        id = "mp4",
        label = "MP4 视频",
        summary = "将音视频无损封装为通用 .mp4 文件",
        ext = "mp4",
    ),
    MOV(
        id = "mov",
        label = "MOV 视频",
        summary = "封装为 Apple QuickTime .mov 文件",
        ext = "mov",
    ),
    M4A(
        id = "m4a",
        label = "M4A 纯音频",
        summary = "仅提取音频轨为 .m4a 文件",
        ext = "m4a",
    ),
    RAW(
        id = "m4s",
        label = "原始媒体流 (.m4s)",
        summary = "直接导出未重新封装的原始音视频缓存文件",
        ext = "m4s",
    ),
}

data class ExportDirectory(
    val uri: String,
    val displayName: String,
)

data class DownloadExportOptions(
    val format: DownloadExportFormat = DownloadExportFormat.MP4,
    val includeDanmakuXml: Boolean = false,
    val includeSubtitlesSrt: Boolean = false,
)

data class DownloadExportProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentTitle: String,
    val itemProgress: Float,
)

data class DownloadExportResult(
    val exportedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val errors: List<String>,
    val destinationLabel: String,
)

internal object DownloadExporter {

    private const val MAX_DANMAKU_SEGMENTS = 50
    private const val MAX_FILE_NAME_LEN = 80

    fun hasLocalDanmaku(storage: DownloadStorage, task: DownloadTask): Boolean {
        val first = storage.danmakuPath(task.id, 1)
        return dlFileExists(first) && dlFileLength(first) > 0L
    }

    fun hasLocalSubtitles(storage: DownloadStorage, task: DownloadTask): Boolean =
        task.subtitles.any { entry ->
            val path = storage.subtitlePath(task.id, entry.fileName)
            dlFileExists(path) && dlFileLength(path) > 0L
        }

    fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t\\u0000-\\u001F]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        val base = cleaned.ifBlank { fallback.ifBlank { "bilico_video" } }
        return if (base.length > MAX_FILE_NAME_LEN) base.substring(0, MAX_FILE_NAME_LEN).trimEnd('.', ' ') else base
    }

    suspend fun exportTasks(
        context: PlatformContext,
        storage: DownloadStorage,
        tasks: List<DownloadTask>,
        directory: ExportDirectory,
        options: DownloadExportOptions,
        onProgress: (DownloadExportProgress) -> Unit,
    ): DownloadExportResult = withContext(ioDispatcher) {
        val completed = tasks.filter { it.status == DownloadStatus.COMPLETED && storage.hasPlayableFiles(it) }
        if (completed.isEmpty()) {
            return@withContext DownloadExportResult(
                exportedCount = 0,
                skippedCount = tasks.size,
                failedCount = 0,
                errors = listOf("没有可导出的已完成缓存"),
                destinationLabel = directory.displayName,
            )
        }

        var exportedCount = 0
        var skippedCount = tasks.size - completed.size
        var failedCount = 0
        val errors = mutableListOf<String>()

        completed.forEachIndexed { idx, task ->
            currentCoroutineContext().ensureActive()
            val title = task.displayTitle
            onProgress(
                DownloadExportProgress(
                    currentIndex = idx + 1,
                    totalCount = completed.size,
                    currentTitle = title,
                    itemProgress = 0f,
                ),
            )
            val baseName = sanitizeFileName(title, task.bvid.ifBlank { task.id })
            val videoPath = storage.videoPath(task)
            val audioPath = if (task.hasAudio) storage.audioPath(task) else null

            if (options.format == DownloadExportFormat.M4A && audioPath == null && !task.videoExt.equals("mp4", ignoreCase = true)) {
                skippedCount++
                return@forEachIndexed
            }

            val mediaResult = exportPlatformMediaToDirectory(
                context = context,
                directory = directory,
                baseName = baseName,
                videoPath = videoPath,
                videoExt = task.videoExt,
                audioPath = audioPath,
                format = options.format,
            ) { progress ->
                onProgress(
                    DownloadExportProgress(
                        currentIndex = idx + 1,
                        totalCount = completed.size,
                        currentTitle = title,
                        itemProgress = progress.coerceIn(0f, 1f),
                    ),
                )
            }

            mediaResult.fold(
                onSuccess = {
                    exportedCount++
                    if (options.includeDanmakuXml) {
                        exportTaskDanmaku(context, storage, task, directory, baseName)
                    }
                    if (options.includeSubtitlesSrt) {
                        exportTaskSubtitles(context, storage, task, directory, baseName)
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    failedCount++
                    errors += "$title: ${err.message?.takeIf { it.isNotBlank() } ?: "导出失败"}"
                },
            )
        }

        DownloadExportResult(
            exportedCount = exportedCount,
            skippedCount = skippedCount,
            failedCount = failedCount,
            errors = errors,
            destinationLabel = directory.displayName,
        )
    }

    private suspend fun exportTaskDanmaku(
        context: PlatformContext,
        storage: DownloadStorage,
        task: DownloadTask,
        directory: ExportDirectory,
        baseName: String,
    ) {
        val items = mutableListOf<DanmakuItem>()
        for (idx in 1..MAX_DANMAKU_SEGMENTS) {
            val bytes = storage.readLocalDanmakuBytes(task, idx) ?: break
            items += DanmakuProto.parse(bytes)
        }
        if (items.isEmpty()) return
        val xml = buildDanmakuXml(task.cid, items)
        exportPlatformTextFileToDirectory(
            context = context,
            directory = directory,
            fileName = "$baseName.xml",
            mimeType = "text/xml",
            content = xml,
        )
    }

    private suspend fun exportTaskSubtitles(
        context: PlatformContext,
        storage: DownloadStorage,
        task: DownloadTask,
        directory: ExportDirectory,
        baseName: String,
    ) {
        val validEntries = task.subtitles.filter { entry ->
            val path = storage.subtitlePath(task.id, entry.fileName)
            dlFileExists(path) && dlFileLength(path) > 0L
        }
        if (validEntries.isEmpty()) return
        validEntries.forEach { entry ->
            val raw = dlReadText(storage.subtitlePath(task.id, entry.fileName)) ?: return@forEach
            val cues = runCatching { parseBiliSubtitleJson(raw) }.getOrDefault(emptyList())
            if (cues.isEmpty()) return@forEach
            val srt = buildSrtSubtitles(cues)
            val suffix = if (validEntries.size == 1) "" else ".${sanitizeFileName(entry.lan.ifBlank { entry.label }, "sub")}"
            exportPlatformTextFileToDirectory(
                context = context,
                directory = directory,
                fileName = "$baseName$suffix.srt",
                mimeType = "application/x-subrip",
                content = srt,
            )
        }
    }

    internal fun buildDanmakuXml(cid: Long, items: List<DanmakuItem>): String {
        val sorted = items.sortedBy { it.timeMs }
        return buildString(sorted.size * 72 + 256) {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<i>\n")
            append("  <chatserver>chat.bilibili.com</chatserver>\n")
            append("  <chatid>").append(cid).append("</chatid>\n")
            append("  <mission>0</mission>\n")
            append("  <maxlimit>").append(sorted.size).append("</maxlimit>\n")
            append("  <state>0</state>\n")
            append("  <real_name>0</real_name>\n")
            append("  <source>k-v</source>\n")
            for (item in sorted) {
                val mode = when (item.type) {
                    DanmakuType.BOTTOM -> 4
                    DanmakuType.TOP -> 5
                    DanmakuType.SCROLL -> 1
                }
                val sec = formatSeconds3(item.timeMs.toLong())
                val color = item.color and 0xFFFFFF
                val midHash = item.midHash.ifBlank { "0" }
                append("  <d p=\"")
                    .append(sec).append(',')
                    .append(mode).append(',')
                    .append(item.fontSize).append(',')
                    .append(color).append(",0,0,")
                    .append(escapeXml(midHash)).append(',')
                    .append(item.id)
                    .append("\">")
                    .append(escapeXml(item.content))
                    .append("</d>\n")
            }
            append("</i>\n")
        }
    }

    internal fun buildSrtSubtitles(cues: List<SubtitleCue>): String = buildString(cues.size * 48) {
        cues.forEachIndexed { idx, cue ->
            append(idx + 1).append('\n')
            append(formatSrtTime(cue.startMs)).append(" --> ").append(formatSrtTime(cue.endMs)).append('\n')
            append(cue.content.trim()).append("\n\n")
        }
    }

    private fun formatSeconds3(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val sec = clamped / 1000L
        val millis = (clamped % 1000L).toString().padStart(3, '0')
        return "$sec.$millis"
    }

    private fun formatSrtTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSec = clamped / 1000L
        val millis = (clamped % 1000L).toString().padStart(3, '0')
        val s = (totalSec % 60L).toString().padStart(2, '0')
        val m = ((totalSec / 60L) % 60L).toString().padStart(2, '0')
        val h = (totalSec / 3600L).toString().padStart(2, '0')
        return "$h:$m:$s,$millis"
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> {
                    val code = ch.code
                    if (code == 0x9 || code == 0xA || code == 0xD || code >= 0x20) {
                        append(ch)
                    }
                }
            }
        }
    }
}
