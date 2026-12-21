package erl.bilico.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.platform.PlatformBackHandler
import erl.bilico.platform.rememberSingleColumnHorizontalPadding
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.LocalVerticalRailActive
import erl.bilico.ui.NavState
import erl.bilico.ui.PublishVerticalRailTopButtons
import erl.bilico.ui.Route
import erl.bilico.ui.VerticalRailButton
import erl.bilico.ui.backRailButton
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.ShortListOverscrollHost
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarSearchState
import io.github.suqi8.coui.kmp.basic.topAppBarSearchContent
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.Search
import io.github.suqi8.coui.kmp.icon.extended.Close
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

@Composable
fun SettingsScreen(
    container: AppContainer,
    nav: NavState,
) {
    val hub = rememberSettingsHub(container, nav)
    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight) +
        settingsTopBarRailHeaderPad()
    val mainListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val isLandscape = LocalScreenConfig.current.isLandscape
    val railActive = LocalVerticalRailActive.current
    var selectedCategoryKey by rememberSaveable { mutableStateOf("display") }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    if (railActive) {
        val closeSearch = {
            searchQuery = ""
            searchExpanded = false
        }
        PublishVerticalRailTopButtons(
            ownerKey = "settings_main_rail",
            topButtons = listOf(
                backRailButton { if (searchExpanded) closeSearch() else nav.pop() },
                VerticalRailButton(
                    icon = if (searchExpanded) COUIIcons.Close else COUIIcons.Basic.Search,
                    contentDescription = if (searchExpanded) "关闭搜索" else "搜索设置",
                    active = searchExpanded,
                    slotKey = "settings_search",
                    onClick = { if (searchExpanded) closeSearch() else searchExpanded = true },
                ),
            ),
        )
    }

    val trimmedQuery = searchQuery.trim()
    val inSearchResults = trimmedQuery.isNotEmpty()
    val searchTerms = remember(trimmedQuery) { parseSettingsSearchTerms(trimmedQuery) }
    val searchTransition = rememberTopAppBarSearchState(active = inSearchResults)

    if (!isLandscape) {
        val activeListState = if (inSearchResults) searchListState else mainListState
        BindScrollToTop(activeListState)
    }

    LaunchedEffect(trimmedQuery) {
        if (inSearchResults && (searchListState.firstVisibleItemIndex != 0 || searchListState.firstVisibleItemScrollOffset != 0)) {
            searchListState.scrollToItem(0)
        }
    }

    PlatformBackHandler(enabled = searchExpanded) {
        searchQuery = ""
        searchExpanded = false
    }

    val filteredGroups = filterSettingsGroups(hub.groups, searchTerms)

    if (isLandscape) {
        SettingsLandscapeSplitScreen(
            groups = hub.groups,
            filteredGroups = filteredGroups,
            selectedKey = selectedCategoryKey,
            onSelectKey = { selectedCategoryKey = it },
            searchQuery = searchQuery,
            searchExpanded = searchExpanded,
            searchTerms = searchTerms,
            onSearchQueryChange = { searchQuery = it },
            onSearchExpandedChange = { searchExpanded = it },
            onBack = nav::pop,
            leftListState = mainListState,
            searchListState = searchListState,
            topBarHeight = topBarHeight,
        )
    } else {
        Box(Modifier.fillMaxSize().background(pageColor)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdropIf(BlurEffectsEnabled, backdrop)
                    .background(pageColor),
            ) {
                if (searchTransition.isContentVisible) {
                    val horizontalPadding = rememberSingleColumnHorizontalPadding()
                    val direction = LocalLayoutDirection.current
                    ShortListOverscrollHost(
                        listState = mainListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .topAppBarSearchContent(searchTransition),
                    ) { listScrollEnabled ->
                        LazyColumn(
                            state = mainListState,
                            userScrollEnabled = listScrollEnabled,
                            overscrollEffect = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEndHaptic()
                                .testTag("settings_level1_list"),
                            contentPadding = PaddingValues(
                                start = horizontalPadding.calculateLeftPadding(direction),
                                top = glassBarContentTop(topBarHeight, 10.dp),
                                end = horizontalPadding.calculateRightPadding(direction),
                                bottom = 24.dp + navBottomPadding(),
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(
                                items = hub.categoryCardGroups,
                                key = { index, card -> "category-card-$index-${card.firstOrNull()?.key.orEmpty()}" },
                            ) { _, entries ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    cornerRadius = CardDefaults.GroupCornerRadius,
                                    insideMargin = PaddingValues(0.dp),
                                    weight = CardDefaults.GroupWeight,
                                ) {
                                    entries.forEachIndexed { index, item ->
                                        ArrowPreference(
                                            title = item.group.title,
                                            cardListPosition = cardPositionFor(index, entries.size),
                                            modifier = Modifier.testTag("settings_category_entry_${item.key}"),
                                            onClick = { nav.push(Route.SettingsCategory(item.key)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSearchResultsLayer(
                    visible = inSearchResults,
                    query = trimmedQuery,
                    terms = searchTerms,
                    filteredGroups = filteredGroups,
                    parentTitle = "设置",
                    listState = searchListState,
                    topBarHeight = topBarHeight,
                )
            }

            CompositionLocalProvider(
                LocalBackdrop provides if (BlurEffectsEnabled) backdrop else null,
                LocalEdgeToEdge provides true,
            ) {
                SettingsSearchTopBar(
                    title = "设置",
                    query = searchQuery,
                    expanded = searchExpanded,
                    onQueryChange = { searchQuery = it },
                    onExpandedChange = { searchExpanded = it },
                    onBack = nav::pop,
                    listState = if (inSearchResults) searchListState else mainListState,
                    showBackButton = !railActive,
                    showSearchButton = !railActive,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }

    hub.Dialogs()
}

@Composable
fun SettingsCategoryScreen(
    container: AppContainer,
    nav: NavState,
    categoryKey: String,
) {
    val hub = rememberSettingsHub(container, nav)
    val sections = hub.sectionsForCategory(categoryKey)
    val pageTitle = hub.categoryTitle(categoryKey)

    SecondaryPage(
        title = pageTitle,
        onBack = nav::pop,
        platformBarMaterial = false,
    ) {
        val showSectionTitles = sections.size > 1
        sections.forEachIndexed { index, section ->
            if (showSectionTitles) {
                item(key = "section-title-${section.key}") {
                    SectionTitle(
                        text = section.title,
                        topPadding = if (index == 0) 4.dp else 14.dp,
                    )
                }
            }
            item(key = "section-card-${section.key}") {
                SettingsGroupCard(
                    entries = section.entries,
                    showDividers = section.showDividers,
                )
            }
        }
    }

    hub.Dialogs()
}
