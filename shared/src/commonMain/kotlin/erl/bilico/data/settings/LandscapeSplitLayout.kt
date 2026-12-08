package erl.bilico.data.settings

/** 横屏非全屏视频详情页的左右分栏排布方式。 */
enum class LandscapeSplitLayout(val code: Int, val label: String) {
    /** 方案 A：左侧视频固定顶部、下方简介可向上滚动，右侧常驻评论区。 */
    LEFT_INFO_RIGHT_COMMENT(0, "左简介右评论"),

    /** 方案 B：左侧固定视频与核心简介摘要，右侧先显示选集/推荐再显示评论。 */
    LEFT_SUMMARY_RIGHT_TABS(1, "左固定摘要"),

    /** 经典版：左侧全高播放器，右侧切换简介与评论。 */
    LEFT_PLAYER_RIGHT_DETAIL(2, "左视频右详情"),
    ;

    companion object {
        fun fromCode(
            code: Int,
            default: LandscapeSplitLayout = LEFT_INFO_RIGHT_COMMENT,
        ): LandscapeSplitLayout = entries.firstOrNull { it.code == code } ?: default
    }
}
