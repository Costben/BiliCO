package erl.bilico.data.repository

import erl.bilico.data.model.SponsorActionType
import erl.bilico.data.model.SponsorCategory
import erl.bilico.data.model.SponsorSegment
import erl.bilico.data.network.BILI_USER_AGENT
import erl.bilico.data.network.BiliClient
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.roundToLong

@Serializable
private data class RawSponsorSegment(
    @SerialName("UUID") val uuid: String = "",
    val cid: String = "",
    val category: String = "",
    val actionType: String = "",
    val segment: List<Double> = emptyList(),
    val videoDuration: Double = 0.0,
    val votes: Int = 0,
    val description: String = "",
)

@Serializable
private data class SubmitSegmentEntry(
    val segment: List<Double>,
    val category: String,
    val actionType: String,
)

@Serializable
private data class SubmitSegmentPayload(
    val videoID: String,
    val cid: String,
    val userID: String,
    val userAgent: String,
    val videoDuration: Double,
    val segments: List<SubmitSegmentEntry>,
)

@Serializable
private data class ServerListEntry(
    val url: String = "",
    val role: String = "",
    val region: String = "",
    val mode: String = "",
)

@Serializable
private data class ServerListCatalog(
    val servers: List<ServerListEntry> = emptyList(),
)

data class CommunitySponsorServer(
    val url: String,
    val role: String = "",
    val region: String = "",
    val mode: String = "",
)

private class DefinitiveSubmitException(message: String) : IllegalStateException(message)

/**
 * BiliSponsorBlock（空降助手）客户端：支持自定义服务器地址，并在异常时按默认主备节点、社区镜像及动态列表回退。
 */
class SponsorBlockRepository(
    private val http: HttpClient,
    private val customServerProvider: () -> String = { "" },
) {
    private val communityCacheMutex = Mutex()
    private var cachedCommunityServers: List<CommunitySponsorServer> = emptyList()
    private var cachedCommunityAtMs: Long = 0L

    suspend fun skipSegments(
        bvid: String,
        cid: Long,
        categories: Collection<SponsorCategory> = SponsorCategory.entries,
        bypassCache: Boolean = false,
    ): Result<List<SponsorSegment>> = withContext(ioDispatcher) {
        runCatching {
            if (bvid.isBlank() || cid <= 0L || categories.isEmpty()) return@runCatching emptyList()
            val categoriesJson = categories.joinToString(prefix = "[", postfix = "]") { "\"${it.id}\"" }
            val tried = LinkedHashSet<String>()
            var lastError: Throwable? = null

            for (origin in candidateOrigins(forSubmit = false)) {
                tried.add(origin)
                val attempt = runCatching {
                    fetchSegmentsFromEndpoint("$origin$SKIP_SEGMENTS_PATH", bvid, cid, categoriesJson, bypassCache)
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastError = attempt.exceptionOrNull()
            }

            // 本地与内置节点全挂时再按需拉取社区服务器列表兜底，正常情况下零额外请求。
            val dynamicOrigins = fetchCommunityServers().getOrDefault(emptyList())
                .map { it.url }
                .filter { it !in tried }
            for (origin in dynamicOrigins) {
                val attempt = runCatching {
                    fetchSegmentsFromEndpoint("$origin$SKIP_SEGMENTS_PATH", bvid, cid, categoriesJson, bypassCache)
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastError = attempt.exceptionOrNull()
            }

            throw (lastError ?: IllegalStateException("SponsorBlock 查询失败"))
        }
    }

    private suspend fun fetchSegmentsFromEndpoint(
        endpoint: String,
        bvid: String,
        cid: Long,
        categoriesJson: String,
        bypassCache: Boolean,
    ): List<SponsorSegment> {
        val response = http.get(endpoint) {
            timeout {
                connectTimeoutMillis = 5_000
                socketTimeoutMillis = 6_000
                requestTimeoutMillis = 8_000
            }
            parameter("videoID", bvid)
            parameter("cid", cid.toString())
            parameter("categories", categoriesJson)
            parameter("actionTypes", """["skip","mute","poi","full"]""")
            header(HttpHeaders.UserAgent, BILI_USER_AGENT)
            header("Origin", "bilibili-sponsor-block")
            header("x-ext-version", "0.5.0")
            if (bypassCache) header("x-skip-cache", "1")
        }
        val body = response.bodyAsText().trim()
        val isHtml = isHtmlResponse(response, body)
        if (response.status.value == 404 && !isHtml) return emptyList()
        if (!response.status.isSuccess() || isHtml) {
            throw IllegalStateException("SponsorBlock HTTP ${response.status.value}")
        }
        if (body.isEmpty() || body == "[]") return emptyList()
        val rawList = BiliClient.json.decodeFromString(
            ListSerializer(RawSponsorSegment.serializer()),
            body,
        )
        return rawList.mapNotNull { raw -> raw.toModel(cid) }.sortedBy { it.startMs }
    }

    suspend fun submitSegment(
        bvid: String,
        cid: Long,
        videoDurationMs: Long,
        startMs: Long,
        endMs: Long,
        category: SponsorCategory,
        actionType: SponsorActionType,
        userId: String,
        userAgent: String,
    ): Result<List<SponsorSegment>> = withContext(ioDispatcher) {
        runCatching {
            require(bvid.isNotBlank() && cid > 0L) { "缺少视频标识，无法提交" }
            require(userId.length >= 30) { "本地提交标识无效" }
            val resolvedEndMs = if (actionType == SponsorActionType.Poi) startMs else endMs
            if (actionType != SponsorActionType.Poi) {
                require(resolvedEndMs - startMs >= MIN_SEGMENT_MS) { "片段长度至少 0.5 秒" }
            }
            val startSec = (startMs.coerceAtLeast(0L) / 1000.0).round3()
            val endSec = (resolvedEndMs.coerceAtLeast(startMs) / 1000.0).round3()
            val durationSec = (videoDurationMs.coerceAtLeast(0L) / 1000.0).round3()
            val payload = SubmitSegmentPayload(
                videoID = bvid,
                cid = cid.toString(),
                userID = userId,
                userAgent = userAgent,
                videoDuration = durationSec,
                segments = listOf(
                    SubmitSegmentEntry(
                        segment = listOf(startSec, endSec),
                        category = category.id,
                        actionType = actionType.id,
                    ),
                ),
            )
            val bodyJson = BiliClient.json.encodeToString(SubmitSegmentPayload.serializer(), payload)
            val tried = LinkedHashSet<String>()
            var lastError: Throwable? = null
            for (origin in candidateOrigins(forSubmit = true)) {
                tried.add(origin)
                val attempt = runCatching {
                    submitSegmentToEndpoint(
                        endpoint = "$origin$SKIP_SEGMENTS_PATH",
                        cid = cid,
                        videoDurationMs = videoDurationMs,
                        startMs = startMs,
                        resolvedEndMs = resolvedEndMs,
                        category = category,
                        actionType = actionType,
                        bodyJson = bodyJson,
                    )
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                val err = attempt.exceptionOrNull()
                if (err is DefinitiveSubmitException) throw err
                lastError = err
            }

            val dynamicWritableOrigins = fetchCommunityServers().getOrDefault(emptyList())
                .filter { it.mode != "read-only" && it.url !in tried }
                .map { it.url }
            for (origin in dynamicWritableOrigins) {
                val attempt = runCatching {
                    submitSegmentToEndpoint(
                        endpoint = "$origin$SKIP_SEGMENTS_PATH",
                        cid = cid,
                        videoDurationMs = videoDurationMs,
                        startMs = startMs,
                        resolvedEndMs = resolvedEndMs,
                        category = category,
                        actionType = actionType,
                        bodyJson = bodyJson,
                    )
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                val err = attempt.exceptionOrNull()
                if (err is DefinitiveSubmitException) throw err
                lastError = err
            }
            throw (lastError ?: IllegalStateException("提交失败"))
        }
    }

    suspend fun checkServer(rawUrl: String): Result<Long> = withContext(ioDispatcher) {
        runCatching {
            val origin = if (rawUrl.isBlank()) PRIMARY_ORIGIN else normalizeServerOrigin(rawUrl)
            require(origin.isNotEmpty()) { "服务器地址无效" }
            val start = currentTimeMillis()
            val response = http.get("$origin$SKIP_SEGMENTS_PATH") {
                timeout {
                    connectTimeoutMillis = 5_000
                    socketTimeoutMillis = 5_000
                    requestTimeoutMillis = 6_000
                }
                parameter("videoID", "BV1xx411c7mD")
                parameter("cid", "1")
                parameter("categories", """["sponsor"]""")
                parameter("actionTypes", """["skip","mute","poi","full"]""")
                header(HttpHeaders.UserAgent, BILI_USER_AGENT)
                header("Origin", "bilibili-sponsor-block")
                header("x-ext-version", "0.5.0")
            }
            val body = response.bodyAsText().trim()
            val isHtml = isHtmlResponse(response, body)
            val valid = !isHtml && (response.status.value == 404 || (response.status.isSuccess() && body.startsWith("[")))
            if (!valid) {
                throw IllegalStateException("接口响应异常（HTTP ${response.status.value}）")
            }
            (currentTimeMillis() - start).coerceAtLeast(1L)
        }
    }

    suspend fun fetchCommunityServers(forceRefresh: Boolean = false): Result<List<CommunitySponsorServer>> =
        withContext(ioDispatcher) {
            runCatching {
                communityCacheMutex.withLock {
                    val now = currentTimeMillis()
                    if (!forceRefresh &&
                        cachedCommunityServers.isNotEmpty() &&
                        now - cachedCommunityAtMs < COMMUNITY_CACHE_TTL_MS
                    ) {
                        return@withLock cachedCommunityServers
                    }
                    val response = http.get(SERVER_LIST_URL) {
                        timeout {
                            connectTimeoutMillis = 4_000
                            socketTimeoutMillis = 4_000
                            requestTimeoutMillis = 5_000
                        }
                        header(HttpHeaders.UserAgent, BILI_USER_AGENT)
                    }
                    if (!response.status.isSuccess()) {
                        throw IllegalStateException("获取节点列表失败（HTTP ${response.status.value}）")
                    }
                    val catalog = BiliClient.json.decodeFromString(
                        ServerListCatalog.serializer(),
                        response.bodyAsText(),
                    )
                    val parsed = catalog.servers.mapNotNull { entry ->
                        val origin = normalizeServerOrigin(entry.url)
                        if (origin.isEmpty()) null
                        else CommunitySponsorServer(
                            url = origin,
                            role = entry.role.trim(),
                            region = entry.region.trim(),
                            mode = entry.mode.trim(),
                        )
                    }.distinctBy { it.url }
                    if (parsed.isEmpty()) {
                        throw IllegalStateException("节点列表为空")
                    }
                    cachedCommunityServers = parsed
                    cachedCommunityAtMs = now
                    parsed
                }
            }
        }

    private fun candidateOrigins(forSubmit: Boolean): List<String> {
        val custom = normalizeServerOrigin(customServerProvider())
        val ordered = LinkedHashSet<String>()
        if (custom.isNotEmpty()) ordered.add(custom)
        ordered.addAll(DEFAULT_ORIGINS)
        ordered.addAll(BUILTIN_MIRROR_ORIGINS)
        cachedCommunityServers
            .filter { !forSubmit || it.mode != "read-only" }
            .forEach { ordered.add(it.url) }
        return ordered.toList()
    }

    private suspend fun submitSegmentToEndpoint(
        endpoint: String,
        cid: Long,
        videoDurationMs: Long,
        startMs: Long,
        resolvedEndMs: Long,
        category: SponsorCategory,
        actionType: SponsorActionType,
        bodyJson: String,
    ): List<SponsorSegment> {
        val response = http.post(endpoint) {
            timeout {
                connectTimeoutMillis = 5_000
                socketTimeoutMillis = 6_000
                requestTimeoutMillis = 8_000
            }
            header(HttpHeaders.UserAgent, BILI_USER_AGENT)
            header("Origin", "bilibili-sponsor-block")
            header("x-ext-version", "0.5.0")
            contentType(ContentType.Application.Json)
            setBody(bodyJson)
        }
        val rawBody = response.bodyAsText().trim()
        val isHtml = isHtmlResponse(response, rawBody)
        if (!response.status.isSuccess() || isHtml) {
            val statusCode = response.status.value
            val hint = when (statusCode) {
                400 -> "参数无效，请检查起止时间与片段类型"
                403 -> "当前提交标识暂不可用"
                409 -> "该时段已存在相似片段，请勿重复提交"
                429 -> "提交过于频繁，请稍后再试"
                else -> "提交失败（HTTP $statusCode）"
            }
            val detail = rawBody.takeIf { it.isNotEmpty() && !isHtml }
            val message = if (detail != null) "$hint：$detail" else hint
            if (!isHtml && statusCode in DEFINITIVE_SUBMIT_STATUSES) {
                throw DefinitiveSubmitException(message)
            }
            throw IllegalStateException(message)
        }
        val parsed = runCatching {
            if (rawBody.startsWith("[")) {
                BiliClient.json.decodeFromString(
                    ListSerializer(RawSponsorSegment.serializer()),
                    rawBody,
                ).mapNotNull { it.toModel(cid) }
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())
        return parsed.ifEmpty {
            listOf(
                SponsorSegment(
                    uuid = "local-${currentTimeMillis()}",
                    cid = cid,
                    category = category,
                    actionType = actionType,
                    startMs = startMs,
                    endMs = resolvedEndMs,
                    videoDurationMs = videoDurationMs,
                    votes = 0,
                    description = "",
                ),
            )
        }
    }

    private fun isHtmlResponse(response: HttpResponse, trimmedBody: String): Boolean =
        response.contentType()?.match(ContentType.Text.Html) == true || trimmedBody.startsWith("<")

    private fun Double.round3(): Double = kotlin.math.round(this * 1000.0) / 1000.0

    private fun RawSponsorSegment.toModel(fallbackCid: Long): SponsorSegment? {
        val cat = SponsorCategory.fromId(category) ?: return null
        val action = SponsorActionType.fromId(actionType)
        if (action == SponsorActionType.Unknown) return null
        if (segment.size < 2) return null
        val startMs = (segment[0] * 1000.0).roundToLong().coerceAtLeast(0L)
        val endMs = (segment[1] * 1000.0).roundToLong().coerceAtLeast(startMs)
        if (action != SponsorActionType.Poi &&
            action != SponsorActionType.Full &&
            endMs - startMs < MIN_SEGMENT_MS
        ) {
            return null
        }
        return SponsorSegment(
            uuid = uuid,
            cid = cid.toLongOrNull() ?: fallbackCid,
            category = cat,
            actionType = action,
            startMs = startMs,
            endMs = endMs,
            videoDurationMs = (videoDuration * 1000.0).roundToLong().coerceAtLeast(0L),
            votes = votes,
            description = description,
        )
    }

    companion object {
        const val PRIMARY_ORIGIN = "https://bsb.mugendaimewtype.com"
        const val FALLBACK_PRIMARY_ORIGIN = "https://bsb.prts.cc"
        private const val SKIP_SEGMENTS_PATH = "/api/skipSegments"
        private const val SERVER_LIST_URL =
            "https://raw.githubusercontent.com/BilibiliSponsorBlock/server_list/main/data/servers.json"
        private const val COMMUNITY_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val MIN_SEGMENT_MS = 500L

        private val DEFAULT_ORIGINS = listOf(
            PRIMARY_ORIGIN,
            FALLBACK_PRIMARY_ORIGIN,
        )

        private val BUILTIN_MIRROR_ORIGINS = listOf(
            "https://eo.bsb.9612306.xyz",
            "https://bsb.konfan.cn",
            "https://bsb.0doo.dev",
            "https://bsb.9612306.xyz",
        )

        val BUILTIN_SERVERS = listOf(
            CommunitySponsorServer(PRIMARY_ORIGIN, role = "primary", region = "Cloudflare", mode = "read-write"),
            CommunitySponsorServer(FALLBACK_PRIMARY_ORIGIN, role = "primary", region = "SG", mode = "read-write"),
            CommunitySponsorServer("https://eo.bsb.9612306.xyz", role = "mirror", region = "EdgeOne", mode = "upstream-first"),
            CommunitySponsorServer("https://bsb.konfan.cn", role = "mirror", region = "CN", mode = "upstream-first"),
            CommunitySponsorServer("https://bsb.0doo.dev", role = "mirror", region = "HK", mode = "upstream-first"),
            CommunitySponsorServer("https://bsb.9612306.xyz", role = "mirror", region = "Cloudflare", mode = "upstream-first"),
        )

        private val DEFINITIVE_SUBMIT_STATUSES = setOf(400, 403, 409, 429)

        fun normalizeServerOrigin(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return ""
            val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
            val parsed = runCatching { Url(withScheme) }.getOrNull() ?: return ""
            if (parsed.protocol != URLProtocol.HTTP && parsed.protocol != URLProtocol.HTTPS) return ""
            val host = parsed.host
            if (host.isBlank() || host.any { it.isWhitespace() } || '/' in host) return ""
            val defaultPort = parsed.protocol.defaultPort
            val portSuffix = if (parsed.port > 0 && parsed.port != defaultPort) ":${parsed.port}" else ""
            return "${parsed.protocol.name}://$host$portSuffix"
        }
    }
}
