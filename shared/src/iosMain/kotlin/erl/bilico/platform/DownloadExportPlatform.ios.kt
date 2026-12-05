package erl.bilico.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import erl.bilico.data.repository.DownloadExportFormat
import erl.bilico.data.repository.ExportDirectory
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.*
import platform.CoreMedia.*
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.coroutines.resume

private const val PREF_EXPORT_DIR_BOOKMARK = "export_dir_bookmark"
private const val PREF_EXPORT_DIR_NAME = "export_dir_name"

actual fun supportedExportFormats(): List<DownloadExportFormat> = listOf(
    DownloadExportFormat.MP4,
    DownloadExportFormat.MOV,
    DownloadExportFormat.M4A,
    DownloadExportFormat.RAW,
)

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun loadSavedExportDirectory(context: PlatformContext): ExportDirectory? {
    val store = KeyValueStore(context, "bilico")
    val b64 = store.getString(PREF_EXPORT_DIR_BOOKMARK)?.takeIf { it.isNotBlank() } ?: return null
    val name = store.getString(PREF_EXPORT_DIR_NAME)?.takeIf { it.isNotBlank() } ?: "已选目录"
    val resolved = resolveSecurityScopedBookmark(b64) ?: return null
    return ExportDirectory(
        uri = b64,
        displayName = resolved.lastPathComponent ?: name,
    )
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun resolveSecurityScopedBookmark(b64: String): NSURL? {
    val data = NSData.create(base64EncodedString = b64, options = 0uL) ?: return null
    return NSURL.URLByResolvingBookmarkData(
        data,
        options = 0uL,
        relativeToURL = null,
        bookmarkDataIsStale = null,
        error = null,
    )
}

actual fun saveExportDirectory(context: PlatformContext, directory: ExportDirectory) {
    val store = KeyValueStore(context, "bilico")
    store.putString(PREF_EXPORT_DIR_BOOKMARK, directory.uri)
    store.putString(PREF_EXPORT_DIR_NAME, directory.displayName)
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberExportDirectoryPicker(
    onPicked: (ExportDirectory?) -> Unit,
): () -> Unit {
    val context = LocalPlatformContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                if (url == null) {
                    currentOnPicked(null)
                    return
                }
                val accessed = url.startAccessingSecurityScopedResource()
                val bookmark = try {
                    url.bookmarkDataWithOptions(
                        options = 0uL,
                        includingResourceValuesForKeys = null,
                        relativeToURL = null,
                        error = null,
                    )
                } finally {
                    if (accessed) url.stopAccessingSecurityScopedResource()
                }
                if (bookmark == null) {
                    currentOnPicked(null)
                    return
                }
                val b64 = bookmark.base64EncodedStringWithOptions(0uL)
                val dir = ExportDirectory(
                    uri = b64,
                    displayName = url.lastPathComponent ?: "已选目录",
                )
                saveExportDirectory(context, dir)
                currentOnPicked(dir)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                currentOnPicked(null)
            }
        }
    }
    return {
        dispatch_async(dispatch_get_main_queue()) {
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFolder))
            picker.allowsMultipleSelection = false
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private fun resolveSecurityScopedDirectory(directory: ExportDirectory): NSURL? =
    resolveSecurityScopedBookmark(directory.uri)

@OptIn(ExperimentalForeignApi::class)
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
    val dirUrl = resolveSecurityScopedDirectory(directory)
        ?: return@withContext Result.failure(IllegalStateException("导出目录授权已失效，请重新选择目录"))
    val accessed = dirUrl.startAccessingSecurityScopedResource()
    try {
        val fm = NSFileManager.defaultManager
        when (format) {
            DownloadExportFormat.RAW -> {
                var count = 0
                val videoFileName = if (audioPath == null && videoExt.equals("mp4", ignoreCase = true)) {
                    "$baseName.mp4"
                } else {
                    "$baseName.video.$videoExt"
                }
                val dstVideo = uniqueChildFileUrl(dirUrl, videoFileName)
                val dstVideoPath = dstVideo.path ?: error("无效的目标路径")
                if (!fm.copyItemAtPath(videoPath, toPath = dstVideoPath, error = null)) {
                    error("复制视频缓存文件失败")
                }
                count++
                onProgress(if (audioPath != null) 0.7f else 1f)
                if (audioPath != null && fm.fileExistsAtPath(audioPath)) {
                    val dstAudio = uniqueChildFileUrl(dirUrl, "$baseName.audio.m4s")
                    val dstAudioPath = dstAudio.path ?: error("无效的音频目标路径")
                    if (!fm.copyItemAtPath(audioPath, toPath = dstAudioPath, error = null)) {
                        error("复制音频缓存文件失败")
                    }
                    count++
                }
                onProgress(1f)
                Result.success(count)
            }

            DownloadExportFormat.MP4, DownloadExportFormat.MOV, DownloadExportFormat.M4A -> {
                if (format == DownloadExportFormat.MP4 && audioPath == null && videoExt.equals("mp4", ignoreCase = true)) {
                    val dst = uniqueChildFileUrl(dirUrl, "$baseName.mp4")
                    val dstPath = dst.path ?: error("无效的目标路径")
                    if (!fm.copyItemAtPath(videoPath, toPath = dstPath, error = null)) {
                        error("复制视频文件失败")
                    }
                    onProgress(1f)
                    return@withContext Result.success(1)
                }

                val workDir = "${NSTemporaryDirectory()}bilico_export_${currentTimeMillis()}"
                dlEnsureDir(workDir)
                try {
                    val tempVideoAlias = "$workDir/in_video.mp4"
                    val tempAudioAlias = "$workDir/in_audio.m4a"
                    val needVideo = format != DownloadExportFormat.M4A
                    val needAudio = format == DownloadExportFormat.M4A || audioPath != null

                    val composition = AVMutableComposition()
                    if (needVideo) {
                        if (!fm.createSymbolicLinkAtPath(tempVideoAlias, withDestinationPath = videoPath, error = null)) {
                            fm.copyItemAtPath(videoPath, toPath = tempVideoAlias, error = null)
                        }
                        val vAsset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(tempVideoAlias), options = null)
                        val vTracks = vAsset.tracksWithMediaType(AVMediaTypeVideo)
                        val srcVideoTrack = vTracks.firstOrNull() as? platform.AVFoundation.AVAssetTrack
                            ?: error("缓存中未找到有效视频轨")
                        val compVideoTrack = composition.addMutableTrackWithMediaType(
                            AVMediaTypeVideo,
                            preferredTrackID = kCMPersistentTrackID_Invalid,
                        )
                            ?: error("无法创建视频封装轨")
                        val range = CMTimeRangeMake(start = CMTimeMake(0, 600), duration = vAsset.duration)
                        compVideoTrack.insertTimeRange(range, ofTrack = srcVideoTrack, atTime = CMTimeMake(0, 600), error = null)
                    }
                    if (needAudio) {
                        val audioSrcPath = audioPath ?: videoPath
                        if (!fm.createSymbolicLinkAtPath(tempAudioAlias, withDestinationPath = audioSrcPath, error = null)) {
                            fm.copyItemAtPath(audioSrcPath, toPath = tempAudioAlias, error = null)
                        }
                        val aAsset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(tempAudioAlias), options = null)
                        val aTracks = aAsset.tracksWithMediaType(AVMediaTypeAudio)
                        val srcAudioTrack = aTracks.firstOrNull() as? platform.AVFoundation.AVAssetTrack
                            ?: error("缓存中未找到有效音频轨")
                        val compAudioTrack = composition.addMutableTrackWithMediaType(
                            AVMediaTypeAudio,
                            preferredTrackID = kCMPersistentTrackID_Invalid,
                        )
                            ?: error("无法创建音频封装轨")
                        val range = CMTimeRangeMake(start = CMTimeMake(0, 600), duration = aAsset.duration)
                        compAudioTrack.insertTimeRange(range, ofTrack = srcAudioTrack, atTime = CMTimeMake(0, 600), error = null)
                    }

                    val ext = format.ext
                    val fileType = when (format) {
                        DownloadExportFormat.MP4 -> AVFileTypeMPEG4
                        DownloadExportFormat.MOV -> AVFileTypeQuickTimeMovie
                        DownloadExportFormat.M4A -> AVFileTypeAppleM4A
                        DownloadExportFormat.RAW -> AVFileTypeMPEG4
                    }
                    val tempOutPath = "$workDir/output.$ext"
                    val tempOutUrl = NSURL.fileURLWithPath(tempOutPath)
                    val session = AVAssetExportSession(asset = composition, presetName = AVAssetExportPresetPassthrough)
                    session.outputURL = tempOutUrl
                    session.outputFileType = fileType
                    session.shouldOptimizeForNetworkUse = true

                    exportSessionAwait(session, onProgress)

                    val dst = uniqueChildFileUrl(dirUrl, "$baseName.$ext")
                    val dstPath = dst.path ?: error("无效的目标路径")
                    if (!fm.moveItemAtPath(tempOutPath, toPath = dstPath, error = null)) {
                        if (!fm.copyItemAtPath(tempOutPath, toPath = dstPath, error = null)) {
                            error("写入目标目录失败")
                        }
                    }
                    onProgress(1f)
                    Result.success(1)
                } finally {
                    dlDeleteDirectory(workDir)
                }
            }
        }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (t: Throwable) {
        Result.failure(t)
    } finally {
        if (accessed) dirUrl.stopAccessingSecurityScopedResource()
    }
}

@OptIn(ExperimentalForeignApi::class)
private suspend fun exportSessionAwait(
    session: AVAssetExportSession,
    onProgress: (Float) -> Unit,
) {
    val ctx = currentCoroutineContext()
    var done = false
    var finishedStatus: Long = 0L
    session.exportAsynchronouslyWithCompletionHandler {
        finishedStatus = session.status
        done = true
    }
    while (!done) {
        ctx.ensureActive()
        val status = session.status
        if (status == AVAssetExportSessionStatusWaiting || status == AVAssetExportSessionStatusExporting) {
            onProgress(session.progress.coerceIn(0f, 0.99f))
            delay(100L)
        } else {
            finishedStatus = status
            done = true
        }
    }
    if (finishedStatus == AVAssetExportSessionStatusCancelled) {
        throw CancellationException("导出已取消")
    }
    if (finishedStatus != AVAssetExportSessionStatusCompleted) {
        val msg = session.error?.localizedDescription ?: "媒体封装失败"
        throw IllegalStateException(msg)
    }
    onProgress(1f)
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual suspend fun exportPlatformTextFileToDirectory(
    context: PlatformContext,
    directory: ExportDirectory,
    fileName: String,
    mimeType: String,
    content: String,
): Result<Unit> = withContext(ioDispatcher) {
    val dirUrl = resolveSecurityScopedDirectory(directory)
        ?: return@withContext Result.failure(IllegalStateException("导出目录授权已失效，请重新选择目录"))
    val accessed = dirUrl.startAccessingSecurityScopedResource()
    try {
        val dstUrl = uniqueChildFileUrl(dirUrl, fileName)
        val ok = NSString.create(string = content).writeToURL(
            dstUrl,
            atomically = true,
            encoding = NSUTF8StringEncoding,
            error = null,
        )
        if (!ok) error("写入 $fileName 失败")
        Result.success(Unit)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (t: Throwable) {
        Result.failure(t)
    } finally {
        if (accessed) dirUrl.stopAccessingSecurityScopedResource()
    }
}

private fun uniqueChildFileUrl(dirUrl: NSURL, desiredName: String): NSURL {
    val fm = NSFileManager.defaultManager
    val direct = dirUrl.URLByAppendingPathComponent(desiredName) ?: error("无效的目标文件名")
    val directPath = direct.path
    if (directPath != null && !fm.fileExistsAtPath(directPath)) return direct

    val dot = desiredName.lastIndexOf('.')
    val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
    val ext = if (dot > 0) desiredName.substring(dot) else ""
    for (idx in 1..999) {
        val candidate = dirUrl.URLByAppendingPathComponent("$stem ($idx)$ext") ?: continue
        val path = candidate.path ?: continue
        if (!fm.fileExistsAtPath(path)) return candidate
    }
    return dirUrl.URLByAppendingPathComponent("${stem}_${currentTimeMillis()}$ext") ?: direct
}
