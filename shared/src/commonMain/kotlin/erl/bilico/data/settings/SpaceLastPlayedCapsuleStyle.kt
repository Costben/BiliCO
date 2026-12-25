package erl.bilico.data.settings

/** UP 主空间右下角「定位上次播放」悬浮入口的样式。 */
enum class SpaceLastPlayedCapsuleStyle(
    val code: Int,
    val label: String,
    val summary: String,
) {
    FLUID_CAPSULE(
        code = 0,
        label = "双行进度胶囊",
        summary = "显示定位上次播放与观看进度",
    ),
    CIRCULAR_FAB(
        code = 1,
        label = "悬浮圆钮",
        summary = "常态仅显示图标，查找时横向展开",
    ),
    ;

    companion object {
        fun fromCode(code: Int): SpaceLastPlayedCapsuleStyle =
            entries.firstOrNull { it.code == code } ?: FLUID_CAPSULE
    }
}
