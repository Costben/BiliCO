package erl.bilico.data.settings

/** 视频超分的画质档位：关闭 / 效率 / 画质，与 PiliPlus 的三档一致。 */
enum class SuperResolutionMode(val id: Int, val label: String) {
    OFF(0, "关闭"),
    EFFICIENCY(1, "效率"),
    QUALITY(2, "画质"),
    ;

    companion object {
        fun fromId(id: Int): SuperResolutionMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/**
 * 视频超分设置：[enabled] 是设置页里的总开关，关闭后播放器底栏不显示超分图标；
 * [mode] 是上次选的档位，打开总开关后从这一档开始生效。
 */
data class SuperResolutionSettings(
    val enabled: Boolean = false,
    val mode: SuperResolutionMode = SuperResolutionMode.EFFICIENCY,
) {
    /** 真正参与渲染的档位：总开关关着就是关闭。 */
    val activeMode: SuperResolutionMode
        get() = if (enabled) mode else SuperResolutionMode.OFF
}
