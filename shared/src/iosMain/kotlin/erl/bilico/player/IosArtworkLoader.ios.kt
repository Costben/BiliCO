package erl.bilico.player

import erl.bilico.data.network.BILI_USER_AGENT
import erl.bilico.platform.dlFileUriToPath
import erl.bilico.platform.logWarn
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.*
import platform.MediaPlayer.MPMediaItemArtwork
import platform.UIKit.UIImage
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
internal class IosArtworkCache {
    private var cachedUrl: String = ""
    private var cachedArtwork: MPMediaItemArtwork? = null
    private var loadingUrl: String = ""

    fun artworkFor(url: String, onLoaded: () -> Unit): MPMediaItemArtwork? {
        if (url.isBlank()) return null
        if (url == cachedUrl) return cachedArtwork
        if (url == loadingUrl) return null
        loadingUrl = url
        if (url.startsWith("file://", ignoreCase = true)) {
            val data = NSData.dataWithContentsOfFile(dlFileUriToPath(url))
            val img = data?.let { UIImage(data = it) }
            if (img != null) {
                cachedUrl = url
                cachedArtwork = MPMediaItemArtwork(boundsSize = img.size) { _ -> img }
            }
            loadingUrl = ""
            return cachedArtwork
        }
        val normalized = when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://", ignoreCase = true) ->
                "https://${url.removePrefix("http://").removePrefix("HTTP://")}"
            else -> url
        }
        val nsUrl = NSURL.URLWithString(normalized) ?: run {
            loadingUrl = ""
            return null
        }
        val req = NSMutableURLRequest(
            uRL = nsUrl,
            cachePolicy = NSURLRequestUseProtocolCachePolicy,
            timeoutInterval = 10.0,
        ).apply {
            setValue("https://www.bilibili.com/", forHTTPHeaderField = "Referer")
            setValue(BILI_USER_AGENT, forHTTPHeaderField = "User-Agent")
        }
        NSURLSession.sharedSession.dataTaskWithRequest(req) { data, _, err ->
            val img = data?.let { UIImage(data = it) }
            dispatch_async(dispatch_get_main_queue()) {
                if (loadingUrl == url) loadingUrl = ""
                if (img != null) {
                    cachedUrl = url
                    cachedArtwork = MPMediaItemArtwork(boundsSize = img.size) { _ -> img }
                    onLoaded()
                } else if (err != null) {
                    logWarn("IosMediaSession", "artwork load failed: ${err.localizedDescription}")
                }
            }
        }.resume()
        return null
    }
}
