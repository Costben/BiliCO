package erl.bilico.data.util

import erl.bilico.platform.SynchronizedMap

/** 判断宽高比是否属于竖屏视频。 */
fun isPortraitVideoAspect(aspect: Float): Boolean = aspect > 0f && aspect < 1f

/** 从 App 端 `bilibili://story/...` 深链里解析 `player_width` / `player_height`。 */
fun parseStoryUriAspect(uri: String): Float {
    val query = uri.substringAfter('?', "")
    if (query.isEmpty()) return 0f
    var width = 0
    var height = 0
    query.split('&').forEach { pair ->
        val sep = pair.indexOf('=')
        if (sep <= 0) return@forEach
        val key = pair.substring(0, sep)
        val value = pair.substring(sep + 1).toIntOrNull() ?: return@forEach
        when (key) {
            "player_width" -> width = value
            "player_height" -> height = value
        }
    }
    if (width <= 0 || height <= 0) return 0f
    return width.toFloat() / height.toFloat()
}

/**
 * 内存级视频宽高比缓存：`bvid -> aspect`。
 *
 * 列表接口（如热门、排行榜、相关推荐、下载任务）与详情/播放接口拿到的视频比例统一沉淀到这里，
 * 让列表封面徽标和二次打开视频页从首帧就能知道真实横竖屏与比例，避免骨架错配闪现。
 */
object VideoAspectCache {
    private const val MAX_ENTRIES = 1024
    private val map = SynchronizedMap<String, Float>()

    fun record(bvid: String, aspect: Float) {
        if (bvid.isBlank() || aspect <= 0f) return
        if (map.size() >= MAX_ENTRIES) {
            map.clear()
        }
        map[bvid] = aspect
    }

    fun recordIfAbsent(bvid: String, aspect: Float) {
        if (bvid.isBlank() || aspect <= 0f) return
        if (map[bvid] != null) return
        record(bvid, aspect)
    }

    fun resolve(bvid: String, directAspect: Float = 0f): Float =
        directAspect.takeIf { it > 0f } ?: map[bvid] ?: 0f

    fun isPortrait(bvid: String, directAspect: Float = 0f): Boolean =
        isPortraitVideoAspect(resolve(bvid, directAspect))
}
