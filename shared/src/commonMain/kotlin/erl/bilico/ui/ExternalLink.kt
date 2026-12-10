package erl.bilico.ui

private val BvidPattern = Regex("BV[0-9A-Za-z]{10}")
private val DigitsPattern = Regex("\\d+")

sealed interface ExternalLink {
    data class Video(val bvid: String? = null, val aid: Long? = null, val startSec: Long = 0L) : ExternalLink
    data class Article(val cvId: Long) : ExternalLink
    data class Opus(val dynamicId: String) : ExternalLink
    data class Pgc(val seasonId: Long = 0L, val epId: Long = 0L, val startSec: Long = 0L) : ExternalLink
    data class LiveRoom(val roomId: Long) : ExternalLink
    data class Space(val mid: Long) : ExternalLink
    data class Search(val query: String) : ExternalLink
    data class ShortLink(val url: String) : ExternalLink
    data class WebPage(val url: String) : ExternalLink
    data object Home : ExternalLink
}

fun parseExternalLink(rawUrl: String): ExternalLink? = parseExternalLinkInternal(rawUrl.trim(), depth = 0)

private fun parseExternalLinkInternal(rawUrl: String, depth: Int): ExternalLink? {
    if (depth > 3 || rawUrl.isEmpty()) return null
    val parsed = parseUriParts(rawUrl) ?: return null
    val startSec = parsed.query["t"]
        ?.substringBefore('.')
        ?.toLongOrNull()
        ?.takeIf { it in 1L..Long.MAX_VALUE / 1000L } ?: 0L

    return when (parsed.scheme) {
        "http", "https" -> parseHttpLink(rawUrl, parsed, startSec, depth)
        "bilibili" -> parseBilibiliScheme(parsed, startSec, depth)
        else -> null
    }
}

private fun parseHttpLink(
    rawUrl: String,
    uri: UriParts,
    startSec: Long,
    depth: Int,
): ExternalLink? {
    val seg = uri.segments
    return when (uri.host) {
        "www.bilibili.com", "m.bilibili.com" -> {
            val head = seg.firstOrNull()?.lowercase() ?: return null
            when (head) {
                "video" -> parseVideoToken(seg.getOrNull(1), startSec)
                "s" -> if (seg.getOrNull(1)?.equals("video", ignoreCase = true) == true) {
                    parseVideoToken(seg.getOrNull(2), startSec)
                } else {
                    null
                }
                "read" -> parseArticleId(seg, uri.query)?.let { ExternalLink.Article(it) }
                "opus", "dynamic" -> seg.getOrNull(1)
                    ?.stripHtmlSuffix()
                    ?.takeIf { DigitsPattern.matches(it) }
                    ?.let { ExternalLink.Opus(it) }
                "bangumi" -> if (seg.getOrNull(1)?.equals("play", ignoreCase = true) == true) {
                    parsePgcToken(seg.getOrNull(2), startSec)
                } else {
                    null
                }
                "space" -> seg.getOrNull(1)
                    ?.stripHtmlSuffix()
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
                    ?.let { ExternalLink.Space(it) }
                else -> null
            }
        }
        "t.bilibili.com" -> seg.firstOrNull()
            ?.stripHtmlSuffix()
            ?.takeIf { DigitsPattern.matches(it) }
            ?.let { ExternalLink.Opus(it) }
        "space.bilibili.com" -> seg.firstOrNull()
            ?.stripHtmlSuffix()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { ExternalLink.Space(it) }
        "live.bilibili.com" -> seg.firstOrNull { DigitsPattern.matches(it.stripHtmlSuffix()) }
            ?.stripHtmlSuffix()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { ExternalLink.LiveRoom(it) }
        "b23.tv", "bili2233.cn" -> if (seg.isNotEmpty()) ExternalLink.ShortLink(rawUrl) else null
        "mall.bilibili.com" -> uri.query["url"]
            ?.let { parseExternalLinkInternal(it, depth + 1) }
        else -> null
    }
}

private fun parseBilibiliScheme(
    uri: UriParts,
    startSec: Long,
    depth: Int,
): ExternalLink? {
    val seg = uri.segments
    return when (uri.host) {
        "video" -> parseVideoToken(
            seg.firstOrNull() ?: uri.query["bvid"] ?: uri.query["aid"] ?: uri.query["avid"],
            startSec,
            allowBareNumericAid = true,
        )
        "" -> parseVideoToken(
            uri.query["bvid"] ?: uri.query["av"] ?: uri.query["aid"],
            startSec,
            allowBareNumericAid = true,
        )
        "article" -> parseCvNumber(seg.firstOrNull() ?: uri.query["id"])
            ?.let { ExternalLink.Article(it) }
        "opus" -> {
            val id = when {
                seg.size >= 2 && seg[0].equals("detail", ignoreCase = true) -> seg[1]
                seg.size == 1 -> seg[0]
                else -> uri.query["id"]
            }?.stripHtmlSuffix()
            id?.takeIf { DigitsPattern.matches(it) }?.let { ExternalLink.Opus(it) }
        }
        "following", "dt" -> {
            val id = when {
                seg.size >= 2 && seg[0].equals("detail", ignoreCase = true) -> seg[1]
                seg.size == 1 -> seg[0]
                else -> uri.query["id"]
            }?.stripHtmlSuffix()
            id?.takeIf { DigitsPattern.matches(it) }?.let { ExternalLink.Opus(it) }
        }
        "pgc", "bangumi" -> parseBilibiliPgc(seg, startSec)
        "live" -> (seg.firstOrNull() ?: uri.query["room_id"])
            ?.stripHtmlSuffix()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { ExternalLink.LiveRoom(it) }
        "space" -> (seg.firstOrNull() ?: uri.query["mid"])
            ?.stripHtmlSuffix()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { ExternalLink.Space(it) }
        "search" -> ExternalLink.Search(uri.query["keyword"] ?: uri.query["q"] ?: "")
        "browser", "mall" -> {
            val inner = uri.query["url"] ?: uri.query["bili_ref"] ?: return null
            parseExternalLinkInternal(inner, depth + 1)
                ?: inner.takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true)
                }?.let { ExternalLink.WebPage(it) }
        }
        "root", "home" -> ExternalLink.Home
        else -> null
    }
}

private fun parseVideoToken(
    raw: String?,
    startSec: Long,
    allowBareNumericAid: Boolean = false,
): ExternalLink.Video? {
    val token = raw?.stripHtmlSuffix()?.trim().orEmpty()
    if (token.isEmpty()) return null
    if (BvidPattern.matches(token)) return ExternalLink.Video(bvid = token, startSec = startSec)
    val aidDigits = when {
        token.startsWith("av", ignoreCase = true) -> token.drop(2)
        allowBareNumericAid -> token
        else -> ""
    }
    val aid = aidDigits.takeIf { it.isNotEmpty() && DigitsPattern.matches(it) }
        ?.toLongOrNull()
        ?.takeIf { it > 0L }
        ?: return null
    return ExternalLink.Video(aid = aid, startSec = startSec)
}

private fun parseArticleId(segments: List<String>, query: Map<String, String>): Long? {
    val second = segments.getOrNull(1)
    parseCvNumber(second)?.let { return it }
    if (second != null && (second.equals("mobile", ignoreCase = true) || second.equals("pc", ignoreCase = true))) {
        parseCvNumber(segments.getOrNull(2))?.let { return it }
    }
    return parseCvNumber(query["id"])
}

private fun parseCvNumber(raw: String?): Long? {
    val token = raw?.stripHtmlSuffix()?.trim().orEmpty()
    if (token.isEmpty()) return null
    val digits = if (token.startsWith("cv", ignoreCase = true)) token.drop(2) else token
    return digits.takeIf { it.isNotEmpty() && DigitsPattern.matches(it) }
        ?.toLongOrNull()
        ?.takeIf { it > 0L }
}

private fun parsePgcToken(raw: String?, startSec: Long): ExternalLink.Pgc? {
    val token = raw?.stripHtmlSuffix()?.trim().orEmpty()
    return when {
        token.startsWith("ep", ignoreCase = true) -> token.drop(2)
            .toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { ExternalLink.Pgc(epId = it, startSec = startSec) }
        token.startsWith("ss", ignoreCase = true) -> token.drop(2)
            .toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { ExternalLink.Pgc(seasonId = it, startSec = startSec) }
        else -> null
    }
}

private fun parseBilibiliPgc(segments: List<String>, startSec: Long): ExternalLink.Pgc? {
    segments.firstNotNullOfOrNull { parsePgcToken(it, startSec) }?.let { return it }
    val epIdx = segments.indexOfFirst { it.equals("ep", ignoreCase = true) }
    if (epIdx >= 0) {
        segments.getOrNull(epIdx + 1)
            ?.stripHtmlSuffix()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { return ExternalLink.Pgc(epId = it, startSec = startSec) }
    }
    val seasonIdx = segments.indexOfFirst { it.equals("season", ignoreCase = true) }
    if (seasonIdx >= 0) {
        segments.getOrNull(seasonIdx + 1)
            ?.stripHtmlSuffix()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { return ExternalLink.Pgc(seasonId = it, startSec = startSec) }
    }
    return null
}

private fun String.stripHtmlSuffix(): String =
    if (endsWith(".html", ignoreCase = true)) dropLast(5) else this

private data class UriParts(
    val scheme: String,
    val host: String,
    val segments: List<String>,
    val query: Map<String, String>,
)

private fun parseUriParts(raw: String): UriParts? {
    val noFragment = raw.substringBefore('#')
    val schemeEnd = noFragment.indexOf("://")
    if (schemeEnd <= 0) return null
    val scheme = noFragment.substring(0, schemeEnd).lowercase()
    val afterScheme = noFragment.substring(schemeEnd + 3)
    val queryStart = afterScheme.indexOf('?')
    val authorityAndPath = if (queryStart >= 0) afterScheme.substring(0, queryStart) else afterScheme
    val rawQuery = if (queryStart >= 0) afterScheme.substring(queryStart + 1) else ""
    val pathStart = authorityAndPath.indexOf('/')
    val authority = if (pathStart >= 0) authorityAndPath.substring(0, pathStart) else authorityAndPath
    val rawPath = if (pathStart >= 0) authorityAndPath.substring(pathStart + 1) else ""
    val host = authority.substringAfter('@').substringBefore(':').lowercase()
    val segments = rawPath.split('/').filter { it.isNotEmpty() }.map { decodePercentSafe(it, plusAsSpace = false) }
    val query = buildMap {
        if (rawQuery.isEmpty()) return@buildMap
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = decodePercentSafe(if (eq >= 0) pair.substring(0, eq) else pair, plusAsSpace = true)
            val value = if (eq >= 0) decodePercentSafe(pair.substring(eq + 1), plusAsSpace = true) else ""
            if (key.isNotEmpty() && key !in this) put(key, value)
        }
    }
    return UriParts(scheme, host, segments, query)
}

private fun decodePercentSafe(input: String, plusAsSpace: Boolean): String {
    if ('%' !in input && (!plusAsSpace || '+' !in input)) return input
    val bytes = ByteArray(input.length * 3)
    var out = 0
    var i = 0
    while (i < input.length) {
        val c = input[i]
        when {
            plusAsSpace && c == '+' -> {
                bytes[out++] = ' '.code.toByte()
                i++
            }
            c == '%' && i + 2 < input.length -> {
                val hi = input[i + 1].hexDigitOrMinusOne()
                val lo = input[i + 2].hexDigitOrMinusOne()
                if (hi >= 0 && lo >= 0) {
                    bytes[out++] = ((hi shl 4) or lo).toByte()
                    i += 3
                } else {
                    bytes[out++] = '%'.code.toByte()
                    i++
                }
            }
            c.code < 0x80 -> {
                bytes[out++] = c.code.toByte()
                i++
            }
            else -> {
                val end = if (c.isHighSurrogate() && i + 1 < input.length && input[i + 1].isLowSurrogate()) i + 2 else i + 1
                val utf8 = input.substring(i, end).encodeToByteArray()
                utf8.copyInto(bytes, out)
                out += utf8.size
                i = end
            }
        }
    }
    return bytes.decodeToString(0, out)
}

private fun Char.hexDigitOrMinusOne(): Int = when (this) {
    in '0'..'9' -> this - '0'
    in 'a'..'f' -> this - 'a' + 10
    in 'A'..'F' -> this - 'A' + 10
    else -> -1
}
