package erl.bilico.data.settings

/** 视频详情页分P 的展开排布方向。 */
enum class DetailPartsLayout(val code: Int, val label: String) {
    /** 横向卡片列表滑动切换。 */
    HORIZONTAL(0, "横向"),

    /** 竖向列表展开展示。 */
    VERTICAL(1, "竖向"),
    ;

    companion object {
        fun fromCode(
            code: Int,
            default: DetailPartsLayout = HORIZONTAL,
        ): DetailPartsLayout = entries.firstOrNull { it.code == code } ?: default
    }
}
