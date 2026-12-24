package erl.bilico.data.settings

/** iOS 播放器全屏横屏切换方式。 */
enum class IosFullscreenMode(val id: Int, val label: String) {
    /** 仿 YouTube 式系统真横屏：视频容器平滑旋转放大，状态栏从物理顶部划出。 */
    SMOOTH_SYSTEM(0, "平滑缩放"),

    /** 单控制器系统直转（同 PiliPlus / iPad）：弹幕与字幕随页面同步旋转，状态栏从物理顶部划出。 */
    DIRECT_SYSTEM(1, "系统旋转"),

    /** 应用内无缝旋转：不改变系统窗口方向，状态栏仍在侧边。 */
    IN_PLACE(2, "应用内旋转"),

    /** 双窗口切换：动画期间竖屏保持不动，到位后切入横屏窗口。 */
    DUAL_WINDOW(3, "双窗无缝"),
    ;

    companion object {
        fun fromId(id: Int): IosFullscreenMode =
            entries.firstOrNull { it.id == id } ?: SMOOTH_SYSTEM
    }
}
