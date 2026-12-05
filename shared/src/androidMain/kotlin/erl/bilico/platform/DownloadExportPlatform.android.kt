package erl.bilico.platform

import android.content.ContentResolver
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import erl.bilico.data.repository.DownloadExportFormat
import erl.bilico.data.repository.ExportDirectory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.coroutines.CoroutineContext

private const val PREF_EXPORT_TREE_URI = "export_tree_uri"
private const val PREF_EXPORT_TREE_NAME = "export_tree_name"
private const val EXPORT_COPY_BUFFER_BYTES = 64 * 1024
private const val DEFAULT_MUXER_SAMPLE_BUFFER_BYTES = 2 * 1024 * 1024

actual fun supportedExportFormats(): List<DownloadExportFormat> = listOf(
    DownloadExportFormat.MP4,
    DownloadExportFormat.M4A,
    DownloadExportFormat.RAW,
)

actual fun loadSavedExportDirectory(context: PlatformContext): ExportDirectory? {
    val store = KeyValueStore(context, "bilico")
    val rawUri = store.getString(PREF_EXPORT_TREE_URI)?.takeIf { it.isNotBlank() } ?: return null
    val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null
    val hasGrant = context.androidContext.contentResolver.persistedUriPermissions.any {
        it.uri == uri && it.isWritePermission
    }
    if (!hasGrant) return null
    val savedName = store.getString(PREF_EXPORT_TREE_NAME)?.takeIf { it.isNotBlank() }
        ?: formatTreeUriDisplayName(uri)
    return ExportDirectory(uri = rawUri, displayName = savedName)
}

actual fun saveExportDirectory(context: PlatformContext, directory: ExportDirectory) {
    val store = KeyValueStore(context, "bilico")
    store.putString(PREF_EXPORT_TREE_URI, directory.uri)
    store.putString(PREF_EXPORT_TREE_NAME, directory.displayName)
}

@Composable
actual fun rememberExportDirectoryPicker(
    onPicked: (ExportDirectory?) -> Unit,
): () -> Unit {
    val context = LocalPlatformContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) {
            currentOnPicked(null)
            return@rememberLauncherForActivityResult
        }
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.androidContext.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val dir = ExportDirectory(
            uri = uri.toString(),
            displayName = formatTreeUriDisplayName(uri),
        )
        saveExportDirectory(context, dir)
        currentOnPicked(dir)
    }
    return { launcher.launch(null) }
}

private fun formatTreeUriDisplayName(uri: Uri): String {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
    if (docId.startsWith("primary:", ignoreCase = true)) {
        val rel = docId.substringAfter(':').trim('/')
        return if (rel.isEmpty()) "内部存储根目录" else "内部存储/$rel"
    }
    if (docId.contains(':')) {
        val volume = docId.substringBefore(':').ifBlank { "外部存储" }
        val rel = docId.substringAfter(':').trim('/')
        return if (rel.isEmpty()) volume else "$volume/$rel"
    }
    return docId.ifBlank { uri.lastPathSegment ?: "已选目录" }
}

actual suspend fun exportPlatformMediaToDirectory(
    context: PlatformContext,
    directory: ExportDirectory,
    baseName: String,
    videoPath: String,
    videoExt: String,
    audioPath: String?,
    format: DownloadExportFormat,
    onProgress: (Float) -> Unit,
): Result<Int> = withContext(ioDispatcher) {
    val ctx = currentCoroutineContext()
    val resolver = context.androidContext.contentResolver
    val treeUri = runCatching { Uri.parse(directory.uri) }.getOrElse {
        return@withContext Result.failure(IllegalArgumentException("导出目录无效"))
    }
    try {
        when (format) {
            DownloadExportFormat.RAW -> {
                var count = 0
                val videoFileName = if (audioPath == null && videoExt.equals("mp4", ignoreCase = true)) {
                    "$baseName.mp4"
                } else {
                    "$baseName.video.$videoExt"
                }
                val videoMime = if (videoFileName.endsWith(".mp4")) "video/mp4" else "application/octet-stream"
                streamLocalFileToSaf(resolver, treeUri, videoFileName, videoMime, File(videoPath), ctx) { p ->
                    onProgress(if (audioPath != null) p * 0.7f else p)
                }
                count++
                if (audioPath != null && File(audioPath).exists()) {
                    streamLocalFileToSaf(
                        resolver,
                        treeUri,
                        "$baseName.audio.m4s",
                        "application/octet-stream",
                        File(audioPath),
                        ctx,
                    ) { p ->
                        onProgress(0.7f + p * 0.3f)
                    }
                    count++
                }
                onProgress(1f)
                Result.success(count)
            }

            DownloadExportFormat.MP4 -> {
                if (audioPath == null && videoExt.equals("mp4", ignoreCase = true)) {
                    streamLocalFileToSaf(resolver, treeUri, "$baseName.mp4", "video/mp4", File(videoPath), ctx, onProgress)
                    onProgress(1f)
                    return@withContext Result.success(1)
                }
                val tempOut = File(context.androidContext.cacheDir, "export_${System.nanoTime()}.mp4")
                try {
                    muxTracksToMp4(
                        videoPath = videoPath,
                        audioPath = audioPath,
                        outFile = tempOut,
                        includeVideo = true,
                        includeAudio = audioPath != null,
                        ctx = ctx,
                    ) { p -> onProgress(p * 0.85f) }
                    streamLocalFileToSaf(resolver, treeUri, "$baseName.mp4", "video/mp4", tempOut, ctx) { p ->
                        onProgress(0.85f + p * 0.15f)
                    }
                    onProgress(1f)
                    Result.success(1)
                } finally {
                    runCatching { tempOut.delete() }
                }
            }

            DownloadExportFormat.M4A -> {
                val sourceAudio = audioPath ?: videoPath
                val tempOut = File(context.androidContext.cacheDir, "export_${System.nanoTime()}.m4a")
                try {
                    muxTracksToMp4(
                        videoPath = null,
                        audioPath = sourceAudio,
                        outFile = tempOut,
                        includeVideo = false,
                        includeAudio = true,
                        ctx = ctx,
                    ) { p -> onProgress(p * 0.85f) }
                    streamLocalFileToSaf(resolver, treeUri, "$baseName.m4a", "audio/mp4", tempOut, ctx) { p ->
                        onProgress(0.85f + p * 0.15f)
                    }
                    onProgress(1f)
                    Result.success(1)
                } finally {
                    runCatching { tempOut.delete() }
                }
            }

            DownloadExportFormat.MOV -> {
                Result.failure(UnsupportedOperationException("Android 暂不支持直接封装 MOV"))
            }
        }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

actual suspend fun exportPlatformTextFileToDirectory(
    context: PlatformContext,
    directory: ExportDirectory,
    fileName: String,
    mimeType: String,
    content: String,
): Result<Unit> = withContext(ioDispatcher) {
    val ctx = currentCoroutineContext()
    val resolver = context.androidContext.contentResolver
    val treeUri = runCatching { Uri.parse(directory.uri) }.getOrElse {
        return@withContext Result.failure(IllegalArgumentException("导出目录无效"))
    }
    var createdUri: Uri? = null
    try {
        ctx.ensureActive()
        createdUri = createUniqueSafDocument(resolver, treeUri, mimeType, fileName)
        resolver.openOutputStream(createdUri, "w")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("无法写入目标文件")
        Result.success(Unit)
    } catch (cancel: CancellationException) {
        createdUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        throw cancel
    } catch (t: Throwable) {
        createdUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        Result.failure(t)
    }
}

private fun muxTracksToMp4(
    videoPath: String?,
    audioPath: String?,
    outFile: File,
    includeVideo: Boolean,
    includeAudio: Boolean,
    ctx: CoroutineContext,
    onProgress: (Float) -> Unit,
) {
    val videoExtractor = if (includeVideo && videoPath != null) MediaExtractor() else null
    val audioExtractor = if (includeAudio && audioPath != null) MediaExtractor() else null
    var muxer: MediaMuxer? = null
    var started = false
    try {
        var videoSourceIdx = -1
        var videoFormat: MediaFormat? = null
        if (videoExtractor != null) {
            videoExtractor.setDataSource(videoPath!!)
            videoSourceIdx = findTrackIndex(videoExtractor, "video/")
            if (videoSourceIdx < 0) error("缓存中未找到有效视频轨")
            videoExtractor.selectTrack(videoSourceIdx)
            videoFormat = videoExtractor.getTrackFormat(videoSourceIdx)
        }

        var audioSourceIdx = -1
        var audioFormat: MediaFormat? = null
        if (audioExtractor != null) {
            audioExtractor.setDataSource(audioPath!!)
            audioSourceIdx = findTrackIndex(audioExtractor, "audio/")
            if (audioSourceIdx < 0) error("缓存中未找到有效音频轨")
            audioExtractor.selectTrack(audioSourceIdx)
            audioFormat = audioExtractor.getTrackFormat(audioSourceIdx)
        }

        muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        val videoMuxIdx = if (videoFormat != null) {
            addTrackChecked(muxer, videoFormat, "视频")
        } else {
            -1
        }
        val audioMuxIdx = if (audioFormat != null) {
            addTrackChecked(muxer, audioFormat, "音频")
        } else {
            -1
        }

        if (videoFormat != null && videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
            muxer.setOrientationHint(videoFormat.getInteger(MediaFormat.KEY_ROTATION))
        }

        val durationUs = maxOf(
            videoFormat?.takeIf { it.containsKey(MediaFormat.KEY_DURATION) }?.getLong(MediaFormat.KEY_DURATION) ?: 0L,
            audioFormat?.takeIf { it.containsKey(MediaFormat.KEY_DURATION) }?.getLong(MediaFormat.KEY_DURATION) ?: 0L,
        )

        val maxSampleBytes = maxOf(
            DEFAULT_MUXER_SAMPLE_BUFFER_BYTES,
            videoFormat?.takeIf { it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) }?.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) ?: 0,
            audioFormat?.takeIf { it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) }?.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) ?: 0,
        )
        var buffer = ByteBuffer.allocateDirect(maxSampleBytes)
        val bufferInfo = MediaCodec.BufferInfo()

        muxer.start()
        started = true

        var videoDone = videoExtractor == null || videoMuxIdx < 0
        var audioDone = audioExtractor == null || audioMuxIdx < 0
        var lastReportedProgress = -1f

        while (!videoDone || !audioDone) {
            ctx.ensureActive()
            val vPts = if (!videoDone) videoExtractor!!.sampleTime else Long.MAX_VALUE
            val aPts = if (!audioDone) audioExtractor!!.sampleTime else Long.MAX_VALUE
            if (vPts < 0L && !videoDone) {
                videoDone = true
                continue
            }
            if (aPts < 0L && !audioDone) {
                audioDone = true
                continue
            }

            val writeVideo = !videoDone && (audioDone || vPts <= aPts)
            val activeExtractor = if (writeVideo) videoExtractor!! else audioExtractor!!
            val targetMuxTrack = if (writeVideo) videoMuxIdx else audioMuxIdx

            val sampleSize = activeExtractor.readSampleData(buffer, 0)
            if (sampleSize < 0) {
                if (writeVideo) videoDone = true else audioDone = true
                continue
            }
            val pts = activeExtractor.sampleTime
            if (pts < 0L) {
                if (writeVideo) videoDone = true else audioDone = true
                continue
            }

            val sampleFlags = activeExtractor.sampleFlags
            var muxFlags = 0
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                muxFlags = muxFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            bufferInfo.set(0, sampleSize, pts, muxFlags)
            muxer.writeSampleData(targetMuxTrack, buffer, bufferInfo)
            activeExtractor.advance()

            if (durationUs > 0L) {
                val p = (pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
                if (p - lastReportedProgress >= 0.02f) {
                    lastReportedProgress = p
                    onProgress(p)
                }
            }
        }
        onProgress(1f)
    } finally {
        if (started) {
            runCatching { muxer?.stop() }
        }
        runCatching { muxer?.release() }
        runCatching { videoExtractor?.release() }
        runCatching { audioExtractor?.release() }
    }
}

private fun addTrackChecked(muxer: MediaMuxer, format: MediaFormat, kind: String): Int {
    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
    return try {
        muxer.addTrack(format)
    } catch (t: Throwable) {
        throw IllegalStateException(
            "当前${kind}编码（$mime）不支持系统 MP4 封装，可改选原始流 (.m4s) 导出",
            t,
        )
    }
}

private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
    for (i in 0 until extractor.trackCount) {
        val format = extractor.getTrackFormat(i)
        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith(mimePrefix)) return i
    }
    return -1
}

private fun streamLocalFileToSaf(
    resolver: ContentResolver,
    treeUri: Uri,
    desiredName: String,
    mimeType: String,
    srcFile: File,
    ctx: CoroutineContext,
    onProgress: (Float) -> Unit,
) {
    if (!srcFile.exists() || srcFile.length() <= 0L) {
        error("缓存文件不存在或为空")
    }
    var createdUri: Uri? = null
    try {
        createdUri = createUniqueSafDocument(resolver, treeUri, mimeType, desiredName)
        val total = srcFile.length().coerceAtLeast(1L)
        val buf = ByteArray(EXPORT_COPY_BUFFER_BYTES)
        var copied = 0L
        var lastReport = 0f
        FileInputStream(srcFile).use { input ->
            resolver.openOutputStream(createdUri, "w")?.use { output ->
                while (true) {
                    ctx.ensureActive()
                    val read = input.read(buf)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buf, 0, read)
                    copied += read
                    val p = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    if (p - lastReport >= 0.03f) {
                        lastReport = p
                        onProgress(p)
                    }
                }
                output.flush()
            } ?: error("无法打开导出目标文件")
        }
        onProgress(1f)
    } catch (cancel: CancellationException) {
        createdUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        throw cancel
    } catch (t: Throwable) {
        createdUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        throw t
    }
}

private fun createUniqueSafDocument(
    resolver: ContentResolver,
    treeUri: Uri,
    mimeType: String,
    desiredName: String,
): Uri {
    val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
    val existingNames = queryChildNames(resolver, treeUri, treeDocId)
    val candidateName = pickUniqueName(desiredName, existingNames)

    val created = DocumentsContract.createDocument(resolver, parentDocUri, mimeType, candidateName)
        ?: error("无法在所选目录创建文件（请确认目录写入权限仍有效）")

    // 部分系统文档提供者会给非标准 MIME 附加 .bin / .txt 后缀，按原文件名修正一次。
    val actualName = querySingleDisplayName(resolver, created)
    if (!actualName.isNullOrBlank() && actualName != candidateName) {
        return runCatching {
            DocumentsContract.renameDocument(resolver, created, candidateName) ?: created
        }.getOrDefault(created)
    }
    return created
}

private fun queryChildNames(
    resolver: ContentResolver,
    treeUri: Uri,
    treeDocId: String,
): Set<String> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
    val names = HashSet<String>()
    runCatching {
        resolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idx >= 0) {
                while (cursor.moveToNext()) {
                    cursor.getString(idx)?.let(names::add)
                }
            }
        }
    }
    return names
}

private fun querySingleDisplayName(resolver: ContentResolver, docUri: Uri): String? =
    runCatching {
        resolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()

private fun pickUniqueName(desiredName: String, existing: Set<String>): String {
    if (desiredName !in existing) return desiredName
    val dot = desiredName.lastIndexOf('.')
    val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
    val ext = if (dot > 0) desiredName.substring(dot) else ""
    for (idx in 1..999) {
        val candidate = "$stem ($idx)$ext"
        if (candidate !in existing) return candidate
    }
    return "${stem}_${System.currentTimeMillis()}$ext"
}
