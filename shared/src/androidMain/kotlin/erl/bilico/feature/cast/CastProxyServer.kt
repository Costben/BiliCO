package erl.bilico.feature.cast

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 本地轻量 HTTP 中转代理：帮电视加上 B 站需要的 `User-Agent` / `Referer` 并透传 `Range` 请求。
 */
internal class CastProxyServer(
    private val http: OkHttpClient,
) {
    @Volatile
    private var upstreamUrl: String = ""

    @Volatile
    private var upstreamPath: String = ""

    @Volatile
    private var upstreamHeaders: Map<String, String> = emptyMap()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    private var pool: ExecutorService? = null

    val port: Int get() = serverSocket?.localPort ?: -1

    @Synchronized
    fun startIfNeeded(): Int {
        serverSocket?.takeIf { !it.isClosed }?.let { return it.localPort }
        val socket = ServerSocket(0)
        serverSocket = socket
        val executor = Executors.newCachedThreadPool()
        pool = executor
        acceptThread = Thread {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                runCatching { executor.execute { handleClient(client) } }
                    .onFailure { runCatching { client.close() } }
            }
        }.apply {
            name = "CastProxyAccept"
            isDaemon = true
            start()
        }
        return socket.localPort
    }

    fun updateTarget(url: String, headers: Map<String, String>): String {
        upstreamUrl = url
        upstreamHeaders = headers
        val ext = inferExtension(url)
        val path = "/stream_${System.currentTimeMillis()}.$ext"
        upstreamPath = path
        return path
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
        pool?.shutdownNow()
        pool = null
    }

    private fun handleClient(client: Socket) {
        runCatching {
            client.use { socket ->
                socket.soTimeout = 15_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                val method = parts.getOrNull(0)?.uppercase() ?: return
                val rawRequestTarget = parts.getOrNull(1).orEmpty()
                val reqHeaders = mutableMapOf<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        reqHeaders[line.substring(0, colon).trim().lowercase()] =
                            line.substring(colon + 1).trim()
                    }
                }

                val out = socket.getOutputStream()
                val baseTarget = upstreamUrl
                if (baseTarget.isBlank() || rawRequestTarget == "/favicon.ico") {
                    writeSimpleStatus(out, "404 Not Found")
                    return
                }
                val resolvedTarget = resolveUpstreamUrl(baseTarget, upstreamPath, rawRequestTarget)

                if (method == "HEAD") {
                    handleHeadRequest(out, resolvedTarget, reqHeaders["range"])
                    return
                }

                val builder = Request.Builder().url(resolvedTarget)
                upstreamHeaders.forEach { (k, v) -> builder.header(k, v) }
                reqHeaders["range"]?.let { builder.header("Range", it) }
                builder.get()

                http.newCall(builder.build()).execute().use { resp ->
                    val statusText = "${resp.code} ${resp.message.ifBlank { "OK" }}"
                    val contentType = resolveContentType(resolvedTarget, resp.header("Content-Type"))
                    val headerBlock = buildString {
                        append("HTTP/1.1 $statusText\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        append("Connection: close\r\n")
                        append("transferMode.dlna.org: Streaming\r\n")
                        append("contentFeatures.dlna.org: $DLNA_FEATURES\r\n")
                        append("Content-Type: $contentType\r\n")
                        resp.header("Content-Range")?.let { append("Content-Range: $it\r\n") }
                        resp.header("Content-Length")?.let { append("Content-Length: $it\r\n") }
                        append("\r\n")
                    }
                    out.write(headerBlock.toByteArray(Charsets.ISO_8859_1))
                    val bodyStream = resp.body.byteStream()
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = bodyStream.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            }
        }
    }

    /**
     * 部分 B 站 CDN 节点会拒绝 `HEAD`（返回 403/405），改用 `GET Range: bytes=0-0` 探测总长度后再回 `200/206`。
     */
    private fun handleHeadRequest(
        out: OutputStream,
        target: String,
        requestedRange: String?,
    ) {
        val probeBuilder = Request.Builder().url(target)
        upstreamHeaders.forEach { (k, v) -> probeBuilder.header(k, v) }
        probeBuilder.header("Range", requestedRange ?: "bytes=0-0")
        probeBuilder.get()

        http.newCall(probeBuilder.build()).execute().use { resp ->
            val contentType = resolveContentType(target, resp.header("Content-Type"))
            if (requestedRange == null && resp.code == 206) {
                val totalLength = resp.header("Content-Range")
                    ?.substringAfter('/', "")
                    ?.trim()
                    ?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
                val headerBlock = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Connection: close\r\n")
                    append("transferMode.dlna.org: Streaming\r\n")
                    append("contentFeatures.dlna.org: $DLNA_FEATURES\r\n")
                    append("Content-Type: $contentType\r\n")
                    if (totalLength != null) append("Content-Length: $totalLength\r\n")
                    append("\r\n")
                }
                out.write(headerBlock.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                return
            }

            if (resp.isSuccessful) {
                val statusText = "${resp.code} ${resp.message.ifBlank { "OK" }}"
                val headerBlock = buildString {
                    append("HTTP/1.1 $statusText\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Connection: close\r\n")
                    append("transferMode.dlna.org: Streaming\r\n")
                    append("contentFeatures.dlna.org: $DLNA_FEATURES\r\n")
                    append("Content-Type: $contentType\r\n")
                    resp.header("Content-Range")?.let { append("Content-Range: $it\r\n") }
                    resp.header("Content-Length")?.let { append("Content-Length: $it\r\n") }
                    append("\r\n")
                }
                out.write(headerBlock.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                return
            }
        }

        val fallbackHead = Request.Builder().url(target).apply {
            upstreamHeaders.forEach { (k, v) -> header(k, v) }
            head()
        }.build()
        http.newCall(fallbackHead).execute().use { resp ->
            val statusText = "${resp.code} ${resp.message.ifBlank { "OK" }}"
            val contentType = resolveContentType(target, resp.header("Content-Type"))
            val headerBlock = buildString {
                append("HTTP/1.1 $statusText\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Connection: close\r\n")
                append("transferMode.dlna.org: Streaming\r\n")
                append("contentFeatures.dlna.org: $DLNA_FEATURES\r\n")
                append("Content-Type: $contentType\r\n")
                resp.header("Content-Length")?.let { append("Content-Length: $it\r\n") }
                append("\r\n")
            }
            out.write(headerBlock.toByteArray(Charsets.ISO_8859_1))
            out.flush()
        }
    }

    private fun resolveUpstreamUrl(
        baseTarget: String,
        mainPath: String,
        requestTarget: String,
    ): String {
        val cleanPath = requestTarget.substringBefore('?')
        if (requestTarget.isBlank() || cleanPath == mainPath || cleanPath == "/") {
            return baseTarget
        }
        return runCatching {
            URI(baseTarget).resolve(requestTarget.removePrefix("/")).toString()
        }.getOrDefault(baseTarget)
    }

    private fun inferExtension(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".flv") -> "flv"
            path.endsWith(".m3u8") -> "m3u8"
            else -> "mp4"
        }
    }

    private fun resolveContentType(url: String, upstreamContentType: String?): String {
        val cleaned = upstreamContentType?.trim().orEmpty()
        if (cleaned.isNotEmpty() && !cleaned.equals("application/octet-stream", ignoreCase = true)) {
            return cleaned
        }
        return when (inferExtension(url)) {
            "flv" -> "video/x-flv"
            "m3u8" -> "application/vnd.apple.mpegurl"
            else -> "video/mp4"
        }
    }

    private fun writeSimpleStatus(out: OutputStream, status: String) {
        val text = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        runCatching {
            out.write(text.toByteArray(Charsets.ISO_8859_1))
            out.flush()
        }
    }

    private companion object {
        const val DLNA_FEATURES = "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
    }
}
