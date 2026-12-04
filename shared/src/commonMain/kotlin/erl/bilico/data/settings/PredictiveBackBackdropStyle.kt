package erl.bilico.data.settings

enum class PredictiveBackBackdropStyle(val id: Int, val label: String) {
    BLUR(0, "全程模糊"),
    DIM(1, "全程压暗"),
    BLUR_AND_DIM(2, "COUI 风格"),
    ;

    companion object {
        fun fromId(id: Int): PredictiveBackBackdropStyle =
            entries.firstOrNull { it.id == id } ?: BLUR
    }
}
