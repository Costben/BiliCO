package erl.bilico.data.settings

import erl.bilico.data.PrefKey
import erl.bilico.data.biliDataStore
import erl.bilico.data.booleanPreferencesKey
import erl.bilico.data.model.DynamicCommonCardKind
import erl.bilico.platform.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class DynamicCardDisplaySettings(
    val enabled: Boolean = true,
    val showReserve: Boolean = true,
    val showActivity: Boolean = true,
    val showGame: Boolean = true,
    val showPgc: Boolean = true,
    val showVideo: Boolean = true,
    val showOther: Boolean = true,
) {
    fun isKindEnabled(kind: DynamicCommonCardKind): Boolean = when (kind) {
        DynamicCommonCardKind.RESERVE -> showReserve
        DynamicCommonCardKind.ACTIVITY -> showActivity
        DynamicCommonCardKind.GAME -> showGame
        DynamicCommonCardKind.PGC -> showPgc
        DynamicCommonCardKind.VIDEO -> showVideo
        DynamicCommonCardKind.OTHER -> showOther
    }

    fun shouldShow(kind: DynamicCommonCardKind): Boolean = enabled && isKindEnabled(kind)
}

/** 动态页附加卡片（预约、活动、游戏等）的显示总开关与分类开关。 */
class DynamicCardPreferences(
    private val context: PlatformContext,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(DynamicCardDisplaySettings())
    val state: StateFlow<DynamicCardDisplaySettings> = _state.asStateFlow()

    suspend fun restore() {
        val prefs = context.biliDataStore.data.first()
        _state.value = DynamicCardDisplaySettings(
            enabled = prefs[KEY_ENABLED] ?: true,
            showReserve = prefs[KEY_RESERVE] ?: true,
            showActivity = prefs[KEY_ACTIVITY] ?: true,
            showGame = prefs[KEY_GAME] ?: true,
            showPgc = prefs[KEY_PGC] ?: true,
            showVideo = prefs[KEY_VIDEO] ?: true,
            showOther = prefs[KEY_OTHER] ?: true,
        )
    }

    fun setEnabled(enabled: Boolean) {
        if (_state.value.enabled == enabled) return
        _state.value = _state.value.copy(enabled = enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_ENABLED] = enabled } }
    }

    fun setKindEnabled(kind: DynamicCommonCardKind, visible: Boolean) {
        if (_state.value.isKindEnabled(kind) == visible) return
        val key = keyFor(kind)
        _state.value = when (kind) {
            DynamicCommonCardKind.RESERVE -> _state.value.copy(showReserve = visible)
            DynamicCommonCardKind.ACTIVITY -> _state.value.copy(showActivity = visible)
            DynamicCommonCardKind.GAME -> _state.value.copy(showGame = visible)
            DynamicCommonCardKind.PGC -> _state.value.copy(showPgc = visible)
            DynamicCommonCardKind.VIDEO -> _state.value.copy(showVideo = visible)
            DynamicCommonCardKind.OTHER -> _state.value.copy(showOther = visible)
        }
        scope.launch { context.biliDataStore.edit { it[key] = visible } }
    }

    private fun keyFor(kind: DynamicCommonCardKind): PrefKey<Boolean> = when (kind) {
        DynamicCommonCardKind.RESERVE -> KEY_RESERVE
        DynamicCommonCardKind.ACTIVITY -> KEY_ACTIVITY
        DynamicCommonCardKind.GAME -> KEY_GAME
        DynamicCommonCardKind.PGC -> KEY_PGC
        DynamicCommonCardKind.VIDEO -> KEY_VIDEO
        DynamicCommonCardKind.OTHER -> KEY_OTHER
    }

    companion object {
        const val PREF_ENABLED = "dynamic_cards_enabled"
        const val PREF_RESERVE = "dynamic_cards_reserve"
        const val PREF_ACTIVITY = "dynamic_cards_activity"
        const val PREF_GAME = "dynamic_cards_game"
        const val PREF_PGC = "dynamic_cards_pgc"
        const val PREF_VIDEO = "dynamic_cards_video"
        const val PREF_OTHER = "dynamic_cards_other"

        private val KEY_ENABLED = booleanPreferencesKey(PREF_ENABLED)
        private val KEY_RESERVE = booleanPreferencesKey(PREF_RESERVE)
        private val KEY_ACTIVITY = booleanPreferencesKey(PREF_ACTIVITY)
        private val KEY_GAME = booleanPreferencesKey(PREF_GAME)
        private val KEY_PGC = booleanPreferencesKey(PREF_PGC)
        private val KEY_VIDEO = booleanPreferencesKey(PREF_VIDEO)
        private val KEY_OTHER = booleanPreferencesKey(PREF_OTHER)
    }
}
