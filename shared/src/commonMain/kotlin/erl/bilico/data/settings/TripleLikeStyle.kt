package erl.bilico.data.settings

/** 长按点赞触发三连时的动画效果。 */
enum class TripleLikeStyle(val code: Int, val label: String, val summary: String) {
    /** 方案 1：无按压阴影，主题进度环 + 投币收藏预热 + 错峰脉冲爆点。 */
    RING_PULSE(0, "光环联动", "无按压阴影，主题进度环配合投币收藏错峰弹跳与脉冲光圈"),

    /** 方案 2：无按压阴影无外圈，拇指液态注满 + 蓄力摇摆 + 流光飞星传递。 */
    LIQUID_STAR(1, "液态飞星", "无外圈无阴影，拇指液态注满后抛出流光弧线依次点亮投币与收藏"),

    /** 方案 3：无按压阴影，点赞投币收藏三枚同步蓄力环 + 齐绽星芒礼花。 */
    SYNC_TRIPLE(2, "三环齐绽", "无按压阴影，点赞投币收藏同步亮起进度环并齐绽星芒光波"),
    ;

    companion object {
        fun fromCode(
            code: Int,
            default: TripleLikeStyle = RING_PULSE,
        ): TripleLikeStyle = entries.firstOrNull { it.code == code } ?: default
    }
}
