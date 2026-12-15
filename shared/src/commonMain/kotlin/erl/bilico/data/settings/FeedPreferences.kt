package erl.bilico.data.settings

import erl.bilico.platform.PlatformContext
import erl.bilico.data.booleanPreferencesKey
import erl.bilico.data.intPreferencesKey
import erl.bilico.data.floatPreferencesKey
import erl.bilico.platform.KeyValueStore
import erl.bilico.data.stringPreferencesKey
import erl.bilico.data.biliDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 推荐流封面的裁切比例。[ratio] 是宽高比，封面按它裁成固定高度。 */
enum class CoverAspect(val code: Int, val label: String, val ratio: Float) {
    WIDE(0, "16:9", 16f / 9f),
    CLASSIC(1, "4:3", 4f / 3f),
    ;

    companion object {
        fun fromCode(code: Int): CoverAspect = entries.firstOrNull { it.code == code } ?: WIDE
    }
}

/** 首页顶部分段分类（推荐、关注、热门、排行榜、番剧、影视、直播）。 */
enum class HomeTabType(
    val id: String,
    val label: String,
    val summary: String,
) {
    RECOMMEND("recommend", "推荐", "个性化推荐视频流"),
    FOLLOWING("following", "关注", "关注 UP 主发布的最新视频"),
    HOT("hot", "热门", "全站综合热门视频"),
    RANKING("ranking", "排行榜", "全站与各分区实时榜单"),
    BANGUMI("bangumi", "番剧", "番剧热播排行榜"),
    CINEMA("cinema", "影视", "电影、电视剧、纪录片与综艺"),
    LIVE("live", "直播", "正在直播的推荐房间"),
    ;

    companion object {
        val DEFAULT_ORDER: List<HomeTabType> = listOf(
            RECOMMEND,
            FOLLOWING,
            HOT,
            RANKING,
            BANGUMI,
            CINEMA,
            LIVE,
        )

        fun fromId(id: String): HomeTabType? = entries.firstOrNull { it.id == id }
    }
}

/** 排行榜分区选择器的呈现样式：横滑标签或点击展开更多菜单。 */
enum class RankingSectionStyle(val code: Int, val label: String) {
    CHIPS(0, "横滑标签"),
    MENU(1, "展开菜单"),
    ;

    companion object {
        fun fromCode(code: Int): RankingSectionStyle = entries.firstOrNull { it.code == code } ?: CHIPS
    }
}

/** 横屏双指缩放换列时的动效版本：全部支持以双指中点为焦点自适应。 */
enum class PinchReflowStyle(
    val code: Int,
    val label: String,
    val summary: String,
) {
    /** 1. 之前抽动很多的版本（已升级双指中点适应）。 */
    CLASSIC_BOUNCE(
        0,
        "高弹原版（抽动多 · 中点适应）",
        "围绕双指中点缩放回弹 + 卡片错峰过冲弹簧，锁定手指标的卡片不跑偏",
    ),

    /** 2. 温柔弹性版本（已升级双指中点适应）。 */
    GENTLE_ELASTIC(
        1,
        "温柔弹性版（中点适应）",
        "围绕双指中点 ±5% 轻柔跟手，全卡同步低过冲温柔落位并锚定当前卡片",
    ),

    /** 3. 微跟手同步版本（已升级双指中点适应）。 */
    MICRO_SYNC(
        2,
        "微跟手同步版（中点适应）",
        "围绕双指中点 ±6% 实时微跟手与轻拖动，换列后无回弹同步平滑落位",
    ),

    /** 4. 之前安装的零回弹直线版本（已升级双指中点适应）。 */
    LINEAR_NO_BOUNCE(
        3,
        "零回弹直线版（中点适应）",
        "无外层缩放，临界阻尼直线滑移落位，同时锁定双指中点卡片不跳位置",
    ),

    /** 5. 焦点中心连续重排：围绕两指焦点像素放射缩放并实时逐卡过渡，文字不拉伸。 */
    FOCAL_CONTINUOUS(
        4,
        "焦点中心连续重排（推荐）",
        "以两指中点为绝对中心向四周发散/聚拢，逐卡实时跟随手指连续过渡并锁定焦点",
    ),

    /** 6. dokar3/pinch-zoom-grid 方案：逐卡跟手位移+比例缩放，松手按速度吸附或回弹。 */
    DOKAR3_CONTINUOUS(
        5,
        "dokar3 逐卡跟手重排",
        "跟随手指进度 0→100% 逐卡位移与等比缩放，松手按捏合速度自动吸附或回弹",
    ),

    /** 7. aldefy/compose-pinch-grid 方案：防抖死区 + 15% 张开补偿 + 呼吸交叉淡入。 */
    ALDEFY_BREATH(
        6,
        "aldefy 呼吸淡入切换",
        "带防抖死区与 15% 张开灵敏度补偿，围绕双指中点 ±10% 呼吸缩放并柔淡入换列",
    ),

    /** 8. iOS UIKit UICollectionViewTransitionLayout 方案：双布局矩形连续插值 + 减速停靠。 */
    UIKIT_TRANSITION(
        7,
        "iOS 官方过渡插值",
        "复刻 UICollectionViewTransitionLayout，实时插值两套格子坐标与尺寸并减速停稳",
    ),

    /** 9. ColorOS 17 相册原生方案：双指平滑滤波 + 整块网格锚点缩放 + COUIEase 交叉渐隐 + 柔停。 */
    COLOROS_GALLERY(
        8,
        "ColorOS 17 相册原生版",
        "双指平滑滤波与中心锚点整块缩放 + COUIEase 交叉过渡，前快后柔停稳无过冲",
    ),
    ;

    val isContinuous: Boolean
        get() = this == FOCAL_CONTINUOUS || this == DOKAR3_CONTINUOUS || this == UIKIT_TRANSITION

    companion object {
        fun fromCode(
            code: Int,
            default: PinchReflowStyle = COLOROS_GALLERY,
        ): PinchReflowStyle = entries.firstOrNull { it.code == code } ?: default
    }
}

/** 横屏双指缩放切换列数时的模式：单次切换，或单次手势不松手连续切换。 */
enum class PinchStepMode(
    val code: Int,
    val label: String,
    val summary: String,
) {
    ONE_BY_ONE(
        0,
        "单次切换",
        "每次双指缩放最多切换 1 列，松手后再继续切换下一列",
    ),
    CONTINUOUS(
        1,
        "连续切换",
        "单次双指缩放不松手即可连续跨越多个列数",
    ),
    ;

    companion object {
        fun fromCode(
            code: Int,
            default: PinchStepMode = ONE_BY_ONE,
        ): PinchStepMode = entries.firstOrNull { it.code == code } ?: default
    }
}

/** 首页顶部分段的排列顺序与隐藏集合；新增分类默认可见并排在末尾。 */
data class HomeTabsLayout(
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
) {
    fun orderedTabs(): List<HomeTabType> {
        val valid = order.mapNotNull(HomeTabType::fromId).distinct()
        val missing = HomeTabType.DEFAULT_ORDER.filterNot { it in valid }
        return valid + missing
    }

    fun visibleTabs(): List<HomeTabType> {
        val visible = orderedTabs().filterNot { it.id in hidden }
        return visible.ifEmpty { listOf(HomeTabType.RECOMMEND) }
    }
}

/** 信息流的外观与刷新选项：封面比例、推荐列数、单次下拉刷新拉取数量、首页分类顺序。 */
class FeedPreferences(
    private val context: PlatformContext,
    private val scope: CoroutineScope,
) {
    private val _coverAspect = MutableStateFlow(CoverAspect.WIDE)
    val coverAspect: StateFlow<CoverAspect> = _coverAspect.asStateFlow()

    private val _columns = MutableStateFlow(DEFAULT_COLUMNS)
    val columns: StateFlow<Int> = _columns.asStateFlow()

    private val _textScale = MutableStateFlow(DEFAULT_TEXT_SCALE)
    val textScale: StateFlow<Float> = _textScale.asStateFlow()

    private val _dynamicColumns = MutableStateFlow(DEFAULT_DYNAMIC_COLUMNS)
    val dynamicColumns: StateFlow<Int> = _dynamicColumns.asStateFlow()

    /** 折叠屏展开时推荐页使用的列数；仅折叠屏模式开启且处于展开态时生效。 */
    private val _foldableColumns = MutableStateFlow(DEFAULT_FOLDABLE_COLUMNS)
    val foldableColumns: StateFlow<Int> = _foldableColumns.asStateFlow()

    /** 折叠屏展开时动态页使用的列数；仅折叠屏模式开启且处于展开态时生效。 */
    private val _foldableDynamicColumns = MutableStateFlow(DEFAULT_FOLDABLE_DYNAMIC_COLUMNS)
    val foldableDynamicColumns: StateFlow<Int> = _foldableDynamicColumns.asStateFlow()

    private val syncStore = KeyValueStore(context, "bilico")

    /** 横屏下推荐页独立列数（0 表示跟随自适应宽度，1~4 为用户手动缩放/指定值）。 */
    private val _landscapeFeedColumns = MutableStateFlow(
        syncStore.getInt(KEY_LANDSCAPE_FEED_COLUMNS.name, 0).coerceIn(0, MAX_COLUMNS),
    )
    val landscapeFeedColumns: StateFlow<Int> = _landscapeFeedColumns.asStateFlow()

    /** 横屏下动态页独立列数（0 表示跟随自适应宽度，1~4 为用户手动缩放/指定值）。 */
    private val _landscapeDynamicColumns = MutableStateFlow(
        syncStore.getInt(KEY_LANDSCAPE_DYNAMIC_COLUMNS.name, 0).coerceIn(0, MAX_COLUMNS),
    )
    val landscapeDynamicColumns: StateFlow<Int> = _landscapeDynamicColumns.asStateFlow()

    /** 横屏下 UP 主个人空间独立列数（0 表示跟随自适应宽度，1~4 为用户手动缩放/指定值）。 */
    private val _landscapeSpaceColumns = MutableStateFlow(
        syncStore.getInt(KEY_LANDSCAPE_SPACE_COLUMNS.name, 0).coerceIn(0, MAX_COLUMNS),
    )
    val landscapeSpaceColumns: StateFlow<Int> = _landscapeSpaceColumns.asStateFlow()

    private val _pinchZoomEnabled = MutableStateFlow(
        if (syncStore.contains(KEY_PINCH_ZOOM_ENABLED.name)) {
            syncStore.getBoolean(KEY_PINCH_ZOOM_ENABLED.name, true)
        } else {
            true
        },
    )
    val pinchZoomEnabled: StateFlow<Boolean> = _pinchZoomEnabled.asStateFlow()

    private val _pinchCardReflowEnabled = MutableStateFlow(
        if (syncStore.contains(KEY_PINCH_CARD_REFLOW_ENABLED.name)) {
            syncStore.getBoolean(KEY_PINCH_CARD_REFLOW_ENABLED.name, true)
        } else {
            true
        },
    )
    val pinchCardReflowEnabled: StateFlow<Boolean> = _pinchCardReflowEnabled.asStateFlow()

    /** 横屏下双指缩放换列的步幅模式（一列一列地切 / 连续切换）。 */
    private val _pinchStepMode = MutableStateFlow(
        PinchStepMode.fromCode(
            syncStore.getInt(KEY_PINCH_STEP_MODE.name, PinchStepMode.ONE_BY_ONE.code),
        ),
    )
    val pinchStepMode: StateFlow<PinchStepMode> = _pinchStepMode.asStateFlow()

    /** 横屏下双指缩放换列的灵敏度百分比（20~150，默认 65）。 */
    private val _pinchZoomSensitivity = MutableStateFlow(
        syncStore.getInt(KEY_PINCH_ZOOM_SENSITIVITY.name, DEFAULT_PINCH_ZOOM_SENSITIVITY)
            .coerceIn(MIN_PINCH_ZOOM_SENSITIVITY, MAX_PINCH_ZOOM_SENSITIVITY),
    )
    val pinchZoomSensitivity: StateFlow<Int> = _pinchZoomSensitivity.asStateFlow()

    /** 横屏下双指缩放换列的动画风格（默认采用 ColorOS 17 相册原生版，其余归入实验室）。 */
    private val _pinchReflowStyle = MutableStateFlow(
        PinchReflowStyle.fromCode(
            syncStore.getInt(KEY_PINCH_REFLOW_STYLE.name, PinchReflowStyle.COLOROS_GALLERY.code),
        ),
    )
    val pinchReflowStyle: StateFlow<PinchReflowStyle> = _pinchReflowStyle.asStateFlow()

    private val _refreshCount = MutableStateFlow(DEFAULT_REFRESH_COUNT)
    val refreshCount: StateFlow<Int> = _refreshCount.asStateFlow()

    // 启动时同步读出：推荐页的 ViewModel 一创建就要据此决定拉不拉新，等不到异步 restore。
    private val _refreshOnLaunch = MutableStateFlow(
        if (syncStore.contains(KEY_REFRESH_ON_LAUNCH.name)) syncStore.getBoolean(KEY_REFRESH_ON_LAUNCH.name, true) else true,
    )

    /** 打开 App 时是否自动刷新推荐；关掉就先显示上次的内容，要新的再手动下拉。 */
    val refreshOnLaunch: StateFlow<Boolean> = _refreshOnLaunch.asStateFlow()

    private val _homeTabs = MutableStateFlow(HomeTabsLayout())
    val homeTabs: StateFlow<HomeTabsLayout> = _homeTabs.asStateFlow()

    private val _rankingSectionStyle = MutableStateFlow(
        RankingSectionStyle.fromCode(
            syncStore.getInt(KEY_RANKING_SECTION_STYLE.name, RankingSectionStyle.CHIPS.code),
        ),
    )
    val rankingSectionStyle: StateFlow<RankingSectionStyle> = _rankingSectionStyle.asStateFlow()

    private val _rankingSectionArrow = MutableStateFlow(
        if (syncStore.contains(KEY_RANKING_SECTION_ARROW.name)) syncStore.getBoolean(KEY_RANKING_SECTION_ARROW.name, true) else true,
    )
    val rankingSectionArrow: StateFlow<Boolean> = _rankingSectionArrow.asStateFlow()

    private val _rankingSectionRid = MutableStateFlow(
        syncStore.getInt(KEY_RANKING_SECTION_RID.name, 0),
    )
    val rankingSectionRid: StateFlow<Int> = _rankingSectionRid.asStateFlow()

    private val _singleRowTopBar = MutableStateFlow(
        syncStore.getBoolean(KEY_SINGLE_ROW_TOP_BAR.name, false),
    )
    val singleRowTopBar: StateFlow<Boolean> = _singleRowTopBar.asStateFlow()

    private val _homeTopBarShortcuts = MutableStateFlow(
        HomeTopBarShortcutsLayout.parse(
            leftRaw = syncStore.getString(KEY_HOME_TOP_BAR_LEFT.name),
            rightRaw = syncStore.getString(KEY_HOME_TOP_BAR_RIGHT.name),
        ),
    )
    val homeTopBarShortcuts: StateFlow<HomeTopBarShortcutsLayout> = _homeTopBarShortcuts.asStateFlow()

    suspend fun restore() {
        val prefs = context.biliDataStore.data.first()
        _coverAspect.value = CoverAspect.fromCode(prefs[KEY_COVER_ASPECT] ?: CoverAspect.WIDE.code)
        _columns.value = (prefs[KEY_COLUMNS] ?: DEFAULT_COLUMNS).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        _textScale.value = (prefs[KEY_TEXT_SCALE] ?: DEFAULT_TEXT_SCALE).coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        _dynamicColumns.value = (prefs[KEY_DYNAMIC_COLUMNS] ?: DEFAULT_DYNAMIC_COLUMNS)
            .coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        _foldableColumns.value = (prefs[KEY_FOLDABLE_COLUMNS] ?: DEFAULT_FOLDABLE_COLUMNS)
            .coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        _foldableDynamicColumns.value = (prefs[KEY_FOLDABLE_DYNAMIC_COLUMNS] ?: DEFAULT_FOLDABLE_DYNAMIC_COLUMNS)
            .coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        _landscapeFeedColumns.value = (prefs[KEY_LANDSCAPE_FEED_COLUMNS] ?: _landscapeFeedColumns.value)
            .coerceIn(0, MAX_COLUMNS)
        _landscapeDynamicColumns.value = (prefs[KEY_LANDSCAPE_DYNAMIC_COLUMNS] ?: _landscapeDynamicColumns.value)
            .coerceIn(0, MAX_COLUMNS)
        _landscapeSpaceColumns.value = (prefs[KEY_LANDSCAPE_SPACE_COLUMNS] ?: _landscapeSpaceColumns.value)
            .coerceIn(0, MAX_COLUMNS)
        _pinchZoomEnabled.value = prefs[KEY_PINCH_ZOOM_ENABLED] ?: _pinchZoomEnabled.value
        _pinchCardReflowEnabled.value = prefs[KEY_PINCH_CARD_REFLOW_ENABLED] ?: _pinchCardReflowEnabled.value
        _pinchStepMode.value = PinchStepMode.fromCode(
            prefs[KEY_PINCH_STEP_MODE] ?: _pinchStepMode.value.code,
        )
        _pinchZoomSensitivity.value = (prefs[KEY_PINCH_ZOOM_SENSITIVITY] ?: _pinchZoomSensitivity.value)
            .coerceIn(MIN_PINCH_ZOOM_SENSITIVITY, MAX_PINCH_ZOOM_SENSITIVITY)
        _pinchReflowStyle.value = PinchReflowStyle.fromCode(
            prefs[KEY_PINCH_REFLOW_STYLE] ?: _pinchReflowStyle.value.code,
        )
        _refreshCount.value = (prefs[KEY_REFRESH_COUNT] ?: DEFAULT_REFRESH_COUNT)
            .coerceIn(MIN_REFRESH_COUNT, MAX_REFRESH_COUNT)
        _refreshOnLaunch.value = prefs[KEY_REFRESH_ON_LAUNCH] ?: true
        _homeTabs.value = HomeTabsLayout(
            order = parseHomeTabIds(prefs[KEY_HOME_TABS_ORDER]),
            hidden = parseHomeTabIds(prefs[KEY_HOME_TABS_HIDDEN]).toSet(),
        )
        _rankingSectionStyle.value = RankingSectionStyle.fromCode(
            prefs[KEY_RANKING_SECTION_STYLE] ?: RankingSectionStyle.CHIPS.code,
        )
        _rankingSectionArrow.value = prefs[KEY_RANKING_SECTION_ARROW] ?: true
        _rankingSectionRid.value = prefs[KEY_RANKING_SECTION_RID] ?: 0
        _singleRowTopBar.value = prefs[KEY_SINGLE_ROW_TOP_BAR] ?: false
        _homeTopBarShortcuts.value = HomeTopBarShortcutsLayout.parse(
            leftRaw = prefs[KEY_HOME_TOP_BAR_LEFT],
            rightRaw = prefs[KEY_HOME_TOP_BAR_RIGHT],
        )
    }

    fun setCoverAspect(aspect: CoverAspect) {
        if (aspect == _coverAspect.value) return
        _coverAspect.value = aspect
        scope.launch { context.biliDataStore.edit { it[KEY_COVER_ASPECT] = aspect.code } }
    }

    fun setColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _columns.value) return
        _columns.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_COLUMNS] = resolved } }
    }

    fun setTextScale(scale: Float) {
        val resolved = scale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        if (resolved == _textScale.value) return
        _textScale.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_TEXT_SCALE] = resolved } }
    }

    fun setDynamicColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _dynamicColumns.value) return
        _dynamicColumns.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_DYNAMIC_COLUMNS] = resolved } }
    }

    fun setFoldableColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _foldableColumns.value) return
        _foldableColumns.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_FOLDABLE_COLUMNS] = resolved } }
    }

    fun setFoldableDynamicColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _foldableDynamicColumns.value) return
        _foldableDynamicColumns.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_FOLDABLE_DYNAMIC_COLUMNS] = resolved } }
    }

    fun setLandscapeFeedColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _landscapeFeedColumns.value) return
        _landscapeFeedColumns.value = resolved
        syncStore.putInt(KEY_LANDSCAPE_FEED_COLUMNS.name, resolved)
        scope.launch { context.biliDataStore.edit { it[KEY_LANDSCAPE_FEED_COLUMNS] = resolved } }
    }

    fun setLandscapeDynamicColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _landscapeDynamicColumns.value) return
        _landscapeDynamicColumns.value = resolved
        syncStore.putInt(KEY_LANDSCAPE_DYNAMIC_COLUMNS.name, resolved)
        scope.launch { context.biliDataStore.edit { it[KEY_LANDSCAPE_DYNAMIC_COLUMNS] = resolved } }
    }

    fun setLandscapeSpaceColumns(columns: Int) {
        val resolved = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        if (resolved == _landscapeSpaceColumns.value) return
        _landscapeSpaceColumns.value = resolved
        syncStore.putInt(KEY_LANDSCAPE_SPACE_COLUMNS.name, resolved)
        scope.launch { context.biliDataStore.edit { it[KEY_LANDSCAPE_SPACE_COLUMNS] = resolved } }
    }

    fun setPinchZoomEnabled(enabled: Boolean) {
        if (enabled == _pinchZoomEnabled.value) return
        _pinchZoomEnabled.value = enabled
        syncStore.putBoolean(KEY_PINCH_ZOOM_ENABLED.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_PINCH_ZOOM_ENABLED] = enabled } }
    }

    fun setPinchCardReflowEnabled(enabled: Boolean) {
        if (enabled == _pinchCardReflowEnabled.value) return
        _pinchCardReflowEnabled.value = enabled
        syncStore.putBoolean(KEY_PINCH_CARD_REFLOW_ENABLED.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_PINCH_CARD_REFLOW_ENABLED] = enabled } }
    }

    fun setPinchStepMode(mode: PinchStepMode) {
        if (mode == _pinchStepMode.value) return
        _pinchStepMode.value = mode
        syncStore.putInt(KEY_PINCH_STEP_MODE.name, mode.code)
        scope.launch { context.biliDataStore.edit { it[KEY_PINCH_STEP_MODE] = mode.code } }
    }

    fun setPinchZoomSensitivity(percent: Int) {
        val resolved = percent.coerceIn(MIN_PINCH_ZOOM_SENSITIVITY, MAX_PINCH_ZOOM_SENSITIVITY)
        if (resolved == _pinchZoomSensitivity.value) return
        _pinchZoomSensitivity.value = resolved
        syncStore.putInt(KEY_PINCH_ZOOM_SENSITIVITY.name, resolved)
        scope.launch { context.biliDataStore.edit { it[KEY_PINCH_ZOOM_SENSITIVITY] = resolved } }
    }

    fun setPinchReflowStyle(style: PinchReflowStyle) {
        if (style == _pinchReflowStyle.value) return
        _pinchReflowStyle.value = style
        syncStore.putInt(KEY_PINCH_REFLOW_STYLE.name, style.code)
        scope.launch { context.biliDataStore.edit { it[KEY_PINCH_REFLOW_STYLE] = style.code } }
    }

    fun setRefreshCount(count: Int) {
        val resolved = count.coerceIn(MIN_REFRESH_COUNT, MAX_REFRESH_COUNT)
        if (resolved == _refreshCount.value) return
        _refreshCount.value = resolved
        scope.launch { context.biliDataStore.edit { it[KEY_REFRESH_COUNT] = resolved } }
    }

    fun setRefreshOnLaunch(enabled: Boolean) {
        if (enabled == _refreshOnLaunch.value) return
        _refreshOnLaunch.value = enabled
        scope.launch { context.biliDataStore.edit { it[KEY_REFRESH_ON_LAUNCH] = enabled } }
    }

    fun setHomeTabVisible(tabId: String, visible: Boolean) {
        if (HomeTabType.fromId(tabId) == null) return
        val current = _homeTabs.value
        if (!visible && current.visibleTabs().size <= 1) return
        val hidden = if (visible) current.hidden - tabId else current.hidden + tabId
        if (hidden == current.hidden) return
        _homeTabs.value = current.copy(hidden = hidden)
        scope.launch {
            context.biliDataStore.edit { it[KEY_HOME_TABS_HIDDEN] = hidden.sorted().joinToString(",") }
        }
    }

    fun moveHomeTab(from: Int, to: Int) {
        val current = _homeTabs.value
        val ordered = current.orderedTabs().toMutableList()
        if (from !in ordered.indices || to !in ordered.indices || from == to) return
        ordered.add(to, ordered.removeAt(from))
        val order = ordered.map { it.id }
        if (order == current.order) return
        _homeTabs.value = current.copy(order = order)
        scope.launch { context.biliDataStore.edit { it[KEY_HOME_TABS_ORDER] = order.joinToString(",") } }
    }

    fun resetHomeTabs() {
        val defaults = HomeTabsLayout()
        if (_homeTabs.value == defaults) return
        _homeTabs.value = defaults
        scope.launch {
            context.biliDataStore.edit {
                it.remove(KEY_HOME_TABS_ORDER)
                it.remove(KEY_HOME_TABS_HIDDEN)
            }
        }
    }

    fun setRankingSectionStyle(style: RankingSectionStyle) {
        if (style == _rankingSectionStyle.value) return
        _rankingSectionStyle.value = style
        syncStore.putInt(KEY_RANKING_SECTION_STYLE.name, style.code)
        scope.launch { context.biliDataStore.edit { it[KEY_RANKING_SECTION_STYLE] = style.code } }
    }

    fun setRankingSectionArrow(visible: Boolean) {
        if (visible == _rankingSectionArrow.value) return
        _rankingSectionArrow.value = visible
        syncStore.putBoolean(KEY_RANKING_SECTION_ARROW.name, visible)
        scope.launch { context.biliDataStore.edit { it[KEY_RANKING_SECTION_ARROW] = visible } }
    }

    fun setRankingSectionRid(rid: Int) {
        if (rid == _rankingSectionRid.value) return
        _rankingSectionRid.value = rid
        syncStore.putInt(KEY_RANKING_SECTION_RID.name, rid)
        scope.launch { context.biliDataStore.edit { it[KEY_RANKING_SECTION_RID] = rid } }
    }

    fun setSingleRowTopBar(enabled: Boolean) {
        if (enabled == _singleRowTopBar.value) return
        _singleRowTopBar.value = enabled
        syncStore.putBoolean(KEY_SINGLE_ROW_TOP_BAR.name, enabled)
        scope.launch { context.biliDataStore.edit { it[KEY_SINGLE_ROW_TOP_BAR] = enabled } }
    }

    fun setHomeTopBarLeft(shortcut: HomeTopBarShortcut?) {
        updateHomeTopBarShortcuts(_homeTopBarShortcuts.value.withLeft(shortcut))
    }

    fun addHomeTopBarRight(shortcut: HomeTopBarShortcut) {
        updateHomeTopBarShortcuts(_homeTopBarShortcuts.value.addRight(shortcut))
    }

    fun removeHomeTopBarRight(shortcut: HomeTopBarShortcut) {
        updateHomeTopBarShortcuts(_homeTopBarShortcuts.value.removeRight(shortcut))
    }

    fun moveHomeTopBarRight(from: Int, to: Int) {
        updateHomeTopBarShortcuts(_homeTopBarShortcuts.value.moveRight(from, to))
    }

    fun setHomeTopBarShortcuts(layout: HomeTopBarShortcutsLayout) {
        updateHomeTopBarShortcuts(layout)
    }

    fun resetHomeTopBarShortcuts() {
        updateHomeTopBarShortcuts(HomeTopBarShortcutsLayout())
    }

    private fun updateHomeTopBarShortcuts(next: HomeTopBarShortcutsLayout) {
        val normalized = next.normalized()
        if (normalized == _homeTopBarShortcuts.value) return
        _homeTopBarShortcuts.value = normalized
        val leftRaw = normalized.left?.id.orEmpty()
        val rightRaw = normalized.right.joinToString(",") { it.id }
        syncStore.putString(KEY_HOME_TOP_BAR_LEFT.name, leftRaw)
        syncStore.putString(KEY_HOME_TOP_BAR_RIGHT.name, rightRaw)
        scope.launch {
            context.biliDataStore.edit {
                it[KEY_HOME_TOP_BAR_LEFT] = leftRaw
                it[KEY_HOME_TOP_BAR_RIGHT] = rightRaw
            }
        }
    }

    private fun parseHomeTabIds(raw: String?): List<String> =
        raw?.split(',')
            ?.mapNotNull { HomeTabType.fromId(it.trim())?.id }
            ?.distinct()
            .orEmpty()

    companion object {
        const val MIN_COLUMNS = 1
        const val MAX_COLUMNS = 4
        const val DEFAULT_COLUMNS = 2
        const val MIN_PINCH_ZOOM_SENSITIVITY = 20
        const val MAX_PINCH_ZOOM_SENSITIVITY = 150
        const val DEFAULT_PINCH_ZOOM_SENSITIVITY = 65
        const val MIN_TEXT_SCALE = 1f
        const val MAX_TEXT_SCALE = 1.3f
        const val DEFAULT_TEXT_SCALE = 1f
        const val DEFAULT_DYNAMIC_COLUMNS = 1
        const val DEFAULT_FOLDABLE_COLUMNS = 3
        const val DEFAULT_FOLDABLE_DYNAMIC_COLUMNS = 2
        const val MIN_REFRESH_COUNT = 6
        const val MAX_REFRESH_COUNT = 30
        const val DEFAULT_REFRESH_COUNT = 20
        val REFRESH_COUNT_OPTIONS = listOf(6, 8, 10, 12, 15, 16, 20, 24, 30)

        private val KEY_COVER_ASPECT = intPreferencesKey("feed_cover_aspect")
        private val KEY_COLUMNS = intPreferencesKey("feed_columns")
        private val KEY_TEXT_SCALE = floatPreferencesKey("feed_text_scale")
        private val KEY_DYNAMIC_COLUMNS = intPreferencesKey("dynamic_columns")
        private val KEY_FOLDABLE_COLUMNS = intPreferencesKey("foldable_feed_columns")
        private val KEY_FOLDABLE_DYNAMIC_COLUMNS = intPreferencesKey("foldable_dynamic_columns")
        private val KEY_LANDSCAPE_FEED_COLUMNS = intPreferencesKey("landscape_feed_columns")
        private val KEY_LANDSCAPE_DYNAMIC_COLUMNS = intPreferencesKey("landscape_dynamic_columns")
        private val KEY_LANDSCAPE_SPACE_COLUMNS = intPreferencesKey("landscape_space_columns")
        private val KEY_PINCH_ZOOM_ENABLED = booleanPreferencesKey("pinch_zoom_enabled")
        private val KEY_PINCH_CARD_REFLOW_ENABLED = booleanPreferencesKey("pinch_card_reflow_enabled")
        private val KEY_PINCH_STEP_MODE = intPreferencesKey("pinch_step_mode")
        private val KEY_PINCH_ZOOM_SENSITIVITY = intPreferencesKey("pinch_zoom_sensitivity")
        private val KEY_PINCH_REFLOW_STYLE = intPreferencesKey("pinch_reflow_style_v2")
        private val KEY_REFRESH_COUNT = intPreferencesKey("feed_refresh_count")
        private val KEY_REFRESH_ON_LAUNCH = booleanPreferencesKey("feed_refresh_on_launch")
        private val KEY_HOME_TABS_ORDER = stringPreferencesKey("feed_home_tabs_order")
        private val KEY_HOME_TABS_HIDDEN = stringPreferencesKey("feed_home_tabs_hidden")
        private val KEY_RANKING_SECTION_STYLE = intPreferencesKey("feed_ranking_section_style")
        private val KEY_RANKING_SECTION_ARROW = booleanPreferencesKey("feed_ranking_section_arrow")
        private val KEY_RANKING_SECTION_RID = intPreferencesKey("feed_ranking_section_rid")
        private val KEY_SINGLE_ROW_TOP_BAR = booleanPreferencesKey("feed_single_row_top_bar")
        private val KEY_HOME_TOP_BAR_LEFT = stringPreferencesKey("feed_home_top_bar_left")
        private val KEY_HOME_TOP_BAR_RIGHT = stringPreferencesKey("feed_home_top_bar_right")
    }
}
