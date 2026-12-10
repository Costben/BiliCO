package erl.bilico.data.settings

enum class PlayerLoadingStyle(val id: Int, val label: String) {
    ACCENT_RING(0, "强调色圆环"),
    BILI_TV(1, "小电视"),
    COVER_DISSOLVE(2, "封面消融"),
    ;

    companion object {
        fun fromId(id: Int): PlayerLoadingStyle =
            entries.firstOrNull { it.id == id } ?: ACCENT_RING
    }
}
