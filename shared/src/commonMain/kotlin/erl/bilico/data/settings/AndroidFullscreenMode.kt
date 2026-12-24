package erl.bilico.data.settings

/** Android 播放器全屏横屏切换方式。 */
enum class AndroidFullscreenMode(val id: Int, val label: String) {
    /** C1: 应用内自绘旋转配合系统无缝转屏。 */
    SEAMLESS(0, "无缝横屏"),

    /** 直接使用系统原生横竖屏切换，用于无缝转屏异常时回落。 */
    SYSTEM(1, "系统旋转"),
    ;

    companion object {
        fun fromId(id: Int): AndroidFullscreenMode =
            entries.firstOrNull { it.id == id } ?: SEAMLESS
    }
}
