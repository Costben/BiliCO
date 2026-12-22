package erl.bilico.data.settings

/**
 * 动态页视频自动播放策略。
 * 默认仅在 Wi-Fi 下静音预览播放，避免消耗移动流量。
 */
enum class DynamicAutoPlayMode(val code: Int, val label: String) {
    OFF(0, "关闭"),
    WIFI_ONLY(1, "仅 Wi-Fi"),
    ALWAYS(2, "始终开启"),
    ;

    companion object {
        fun fromCode(code: Int): DynamicAutoPlayMode =
            entries.firstOrNull { it.code == code } ?: WIFI_ONLY
    }
}
