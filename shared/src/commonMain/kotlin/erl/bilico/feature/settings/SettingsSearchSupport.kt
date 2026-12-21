package erl.bilico.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.ui.AppBarSurface
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.LocalVerticalRailCameraCenterY
import io.github.suqi8.coui.kmp.basic.ProvideAppBarMaterialRecorder
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayeredBackdrop
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.components.BackIconButton
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.PreferenceDivider
import erl.bilico.ui.components.SearchClearButton
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.components.SettingsBlockIcon
import erl.bilico.ui.components.SettingsDanmakuIcon
import erl.bilico.ui.components.SettingsLabIcon
import erl.bilico.ui.components.SettingsPlayerIcon
import erl.bilico.ui.components.SettingsSponsorIcon
import erl.bilico.ui.components.SettingsStorageIcon
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.SearchFilterResultsContainer
import io.github.suqi8.coui.kmp.basic.SearchResultGroupCard
import io.github.suqi8.coui.kmp.basic.SearchResultGroupCardDefaults
import io.github.suqi8.coui.kmp.basic.SearchTextMatcher
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.dualtone.About
import io.github.suqi8.coui.kmp.icon.dualtone.Account
import io.github.suqi8.coui.kmp.icon.dualtone.AppUpdate
import io.github.suqi8.coui.kmp.icon.dualtone.Appearance
import io.github.suqi8.coui.kmp.icon.dualtone.SettingsGear
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/** 设置页分组元信息，用于在 [SearchResultGroupCard]、一级目录页与横屏导航栏绘制分组图标。 */
internal enum class SettingsGroup(
    val title: String,
    val icon: ImageVector,
) {
    Display("显示", COUIIcons.DualTone.Appearance),
    Player("播放器", SettingsPlayerIcon),
    Sponsor("空降助手", SettingsSponsorIcon),
    Danmaku("弹幕", SettingsDanmakuIcon),
    Block("内容过滤与屏蔽", SettingsBlockIcon),
    Storage("存储", SettingsStorageIcon),
    Update("更新", COUIIcons.DualTone.AppUpdate),
    About("关于", COUIIcons.DualTone.About),
    Account("账号", COUIIcons.DualTone.Account),
    Backup("配置备份", COUIIcons.DualTone.SettingsGear),
    Lab("实验室", SettingsLabIcon),
}

/** 一条支持搜索过滤的设置项，渲染时按过滤后的实际位置动态分配 [CardListPosition]。 */
internal class SettingsEntry(
    val id: String,
    val title: String,
    val summary: String = "",
    val keywords: String = "",
    val visible: Boolean = true,
    val content: @Composable (CardListPosition) -> Unit,
) {
    fun matchScore(groupTitle: String, terms: List<String>): Int =
        SettingsSearchMatcher.scoreEntry(this, groupTitle, terms)
}

internal data class SettingsGroupSection(
    val key: String,
    val title: String,
    val entries: List<SettingsEntry>,
    val showDividers: Boolean = false,
    /** 与前一个卡片共享分组标题时传入同一 headerGroupKey，搜索结果自动合并到同一分组卡片下。 */
    val headerGroupKey: String = key,
    /** 关联的一级分组枚举，用于在 [SearchResultGroupCard] 顶部绘制对应分组图标。 */
    val group: SettingsGroup? = null,
)

/** 搜索结果渲染上下文：为空时走普通设置项渲染，非空时启用 COUI 关键词高亮与路径副标题。 */
internal data class SettingsSearchRenderContext(
    val terms: List<String> = emptyList(),
    val breadcrumb: String = "",
) {
    val isSearchResult: Boolean get() = terms.isNotEmpty()
}

internal val LocalSettingsSearchRenderContext = compositionLocalOf { SettingsSearchRenderContext() }

internal fun parseSettingsSearchTerms(query: String): List<String> = SearchTextMatcher.parseTerms(query)

internal fun cardPositionFor(index: Int, total: Int): CardListPosition = when {
    total <= 1 -> CardListPosition.None
    index == 0 -> CardListPosition.Head
    index == total - 1 -> CardListPosition.Tail
    else -> CardListPosition.Middle
}

internal fun searchResultCardPositionFor(index: Int, total: Int): CardListPosition =
    SearchResultGroupCardDefaults.itemPositionFor(index, total)

/**
 * 按相关性分值过滤并重排设置分组与条目；查询为空时原样返回。
 *
 * 非空查询时对齐 ColorOS 17 系统设置搜索：共享同一 [SettingsGroupSection.headerGroupKey] 的子卡片
 * 会合并到同一张分组结果卡片下，统一由组内最高命中分排序。
 */
internal fun filterSettingsGroups(
    groups: List<SettingsGroupSection>,
    terms: List<String>,
): List<SettingsGroupSection> {
    if (terms.isEmpty()) return groups

    class GroupBucket(
        val template: SettingsGroupSection,
        val scoredEntries: MutableList<Pair<SettingsEntry, Int>> = ArrayList(),
    )

    val buckets = LinkedHashMap<String, GroupBucket>()
    for (section in groups) {
        for (entry in section.entries) {
            if (!entry.visible) continue
            val score = entry.matchScore(section.title, terms)
            if (score > 0) {
                val bucket = buckets.getOrPut(section.headerGroupKey) {
                    GroupBucket(
                        template = section.copy(
                            key = section.headerGroupKey,
                            title = section.group?.title ?: section.title,
                        ),
                    )
                }
                bucket.scoredEntries.add(entry to score)
            }
        }
    }

    return buckets.values
        .map { bucket ->
            val sorted = bucket.scoredEntries.sortedByDescending { it.second }
            bucket.template.copy(entries = sorted.map { it.first }) to sorted.first().second
        }
        .sortedByDescending { it.second }
        .map { it.first }
}

@Composable
internal fun SettingsGroupCard(
    entries: List<SettingsEntry>,
    showDividers: Boolean = false,
) {
    val visibleEntries = entries.filter { it.visible }
    val positionsById = remember(visibleEntries) {
        buildMap(visibleEntries.size) {
            visibleEntries.forEachIndexed { visibleIndex, entry ->
                put(entry.id, visibleIndex to cardPositionFor(visibleIndex, visibleEntries.size))
            }
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(0.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        entries.forEach { entry ->
            key(entry.id) {
                val visibleMeta = positionsById[entry.id]
                var lastPosition by remember {
                    mutableStateOf(visibleMeta?.second ?: CardListPosition.Middle)
                }
                var lastShowDivider by remember {
                    mutableStateOf(showDividers && (visibleMeta?.first ?: 0) > 0)
                }
                if (entry.visible && visibleMeta != null) {
                    lastPosition = visibleMeta.second
                    lastShowDivider = showDividers && visibleMeta.first > 0
                }
                SettingsExpandableItem(visible = entry.visible) {
                    if (lastShowDivider) {
                        PreferenceDivider()
                    }
                    entry.content(lastPosition)
                }
            }
        }
    }
}

/** 复用 COUI [SearchResultGroupCard] 展示 ColorOS 17 设置风格分组搜索结果卡片。 */
@Composable
internal fun SettingsSearchResultGroupCard(
    section: SettingsGroupSection,
    terms: List<String>,
    parentTitle: String,
    modifier: Modifier = Modifier,
) {
    val primaryColor = COUITheme.colorScheme.primary
    val headerText = remember(section.title, terms, primaryColor) {
        SearchTextMatcher.highlightText(section.title, terms, primaryColor)
    }
    val breadcrumb = remember(parentTitle, section.title) {
        if (parentTitle.isNotBlank() && parentTitle != section.title) {
            "$parentTitle > ${section.title}"
        } else {
            section.title
        }
    }
    val renderContext = remember(terms, breadcrumb) {
        SettingsSearchRenderContext(terms = terms, breadcrumb = breadcrumb)
    }

    SearchResultGroupCard(
        title = headerText,
        modifier = modifier.testTag("settings_search_group_${section.headerGroupKey}"),
        icon = section.group?.let { settingsGroup ->
            { SettingsSearchGroupIcon(settingsGroup) }
        },
    ) {
        CompositionLocalProvider(LocalSettingsSearchRenderContext provides renderContext) {
            section.entries.forEachIndexed { index, entry ->
                entry.content(searchResultCardPositionFor(index, section.entries.size))
            }
        }
    }
}

@Composable
private fun SettingsSearchGroupIcon(group: SettingsGroup) {
    Icon(
        imageVector = group.icon,
        contentDescription = null,
        modifier = Modifier.size(SearchResultGroupCardDefaults.HeaderIconSize),
        tint = COUITheme.colorScheme.primary,
    )
}

private data class SettingsSearchSnapshot(
    val query: String,
    val terms: List<String>,
    val groups: List<SettingsGroupSection>,
)

/** 复用 COUI [SearchFilterResultsContainer] 驱动 ColorOS 17 设置搜索结果层进退场与空态过渡。 */
@Composable
internal fun SettingsSearchResultsLayer(
    visible: Boolean,
    query: String,
    terms: List<String>,
    filteredGroups: List<SettingsGroupSection>,
    parentTitle: String,
    listState: LazyListState,
    topBarHeight: Dp,
    modifier: Modifier = Modifier,
    startPadding: Dp = 12.dp,
    endPadding: Dp = 12.dp,
) {
    val snapshot = remember(query, terms, filteredGroups) {
        SettingsSearchSnapshot(query = query, terms = terms, groups = filteredGroups)
    }

    SearchFilterResultsContainer(
        visible = visible,
        state = snapshot,
        isEmpty = { it.groups.isEmpty() },
        modifier = modifier,
        emptyContent = { current ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = startPadding,
                        top = glassBarContentTop(topBarHeight, SearchResultGroupCardDefaults.FirstCardTopSpacing),
                        end = endPadding,
                        bottom = 24.dp + navBottomPadding(),
                    ),
            ) {
                EmptyState("未找到与「${current.query}」相关的设置")
            }
        },
        resultsContent = { current ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .testTag("settings_search_results_list"),
                contentPadding = PaddingValues(
                    start = startPadding,
                    top = glassBarContentTop(topBarHeight, SearchResultGroupCardDefaults.FirstCardTopSpacing),
                    end = endPadding,
                    bottom = 24.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(SearchResultGroupCardDefaults.CardSpacing),
            ) {
                current.groups.forEach { group ->
                    item(key = "search-group-${group.headerGroupKey}") {
                        SettingsSearchResultGroupCard(
                            section = group,
                            terms = current.terms,
                            parentTitle = parentTitle,
                            modifier = Modifier.animateItem(
                                fadeInSpec = SearchResultGroupCardDefaults.itemFadeInSpec(),
                                placementSpec = SearchResultGroupCardDefaults.itemPlacementSpec(),
                                fadeOutSpec = SearchResultGroupCardDefaults.itemFadeOutSpec(),
                            ),
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun settingsTopBarRailHeaderPad(): Dp {
    if (!LocalVerticalRailActive.current) return 0.dp
    val cameraCenterY = LocalVerticalRailCameraCenterY.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return if (cameraCenterY != null) {
        (cameraCenterY - statusBarTop - TopAppBarDefaults.SmallTopAppBarCenterHeight / 2f)
            .coerceAtLeast(0.dp)
    } else {
        (12.dp - statusBarTop).coerceAtLeast(0.dp)
    }
}

/** 设置页顶部栏：默认展示返回与标题、右上角搜索按钮，点击后展开 COUI 搜索栏实时过滤设置项。 */
@Composable
internal fun SettingsSearchTopBar(
    title: String,
    query: String,
    expanded: Boolean,
    onQueryChange: (String) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    listState: LazyListState,
    scrollPxOverride: (() -> Float)? = null,
    leadingInset: Dp = 0.dp,
    showBackButton: Boolean = true,
    showSearchButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val pageColor = pageContainerColor()
    val railHeaderTopPad = settingsTopBarRailHeaderPad()
    PinnedBarDensity {
        val density = LocalDensity.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val barRowHeight = TopAppBarDefaults.SmallTopAppBarCenterHeight
        val pageBarHeight = statusBarTop + barRowHeight + railHeaderTopPad
        Box(modifier.fillMaxWidth()) {
            val barBlurEnabled = BlurEffectsEnabled
            val barScrollFraction: () -> Float = {
                if (barBlurEnabled) {
                    val px = scrollPxOverride?.invoke() ?: listState.topBarScrollPx()
                    AppBarBlurOverlayDefaults.scrollAlpha(px, density)
                } else {
                    1f
                }
            }
            val upstream = LocalBackdrop.current
            val upstreamLayer = upstream as? LayerBackdrop
            val barLayer = if (barBlurEnabled && upstream != null) {
                if (upstreamLayer != null) rememberLayerBackdrop(upstream = upstreamLayer) else rememberLayerBackdrop()
            } else {
                null
            }
            val barButtonBackdrop = if (barBlurEnabled && upstream != null && barLayer != null) {
                rememberLayeredBackdrop(parent = upstream, overlay = barLayer)
            } else if (barBlurEnabled) {
                upstream
            } else {
                null
            }
            ProvideAppBarMaterialRecorder(barLayer) {
                AppBarSurface(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = pageColor,
                    scrollFraction = barScrollFraction,
                ) {
                    Box(Modifier.fillMaxWidth().height(pageBarHeight))
                }
            }
            CompositionLocalProvider(LocalBackdrop provides barButtonBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = leadingInset, top = statusBarTop + railHeaderTopPad)
                        .height(barRowHeight),
                    contentAlignment = Alignment.Center,
                ) {
                TopAppBarSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    expanded = expanded,
                    onExpandedChange = { active ->
                        if (!active) onQueryChange("")
                        onExpandedChange(active)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_bar"),
                    placeholder = "搜索设置、拼音或首字母",
                    cancelText = "取消",
                    onSearch = { /* 输入即实时过滤，无需额外提交动作 */ },
                    onCancel = {
                        onQueryChange("")
                        onExpandedChange(false)
                    },
                    searchButtonContentDescription = "搜索设置",
                    gradientColor = Color.Transparent,
                    showSearchButton = showSearchButton,
                    titleContent = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (showBackButton) {
                                BackIconButton(onClick = onBack)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = title,
                                fontSize = with(LocalDensity.current) { TopAppBarDefaults.ToolbarTitleTextSize.toSp() },
                                fontWeight = FontWeight(550),
                                color = COUITheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            SearchClearButton(onClick = { onQueryChange("") })
                        }
                    },
                )
                }
            }
        }
    }
}
