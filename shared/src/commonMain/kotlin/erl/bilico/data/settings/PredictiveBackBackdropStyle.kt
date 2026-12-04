package erl.bilico.data.settings

enum class PredictiveBackBackdropStyle(val id: Int, val label: String) {
    BLUR(0, "模糊"),
    DIM(1, "压暗"),
    BLUR_AND_DIM(2, "COUI 风格"),
    NONE(3, "无"),
    ;

    companion object {
        fun fromId(id: Int): PredictiveBackBackdropStyle =
            entries.firstOrNull { it.id == id } ?: BLUR
    }
}
