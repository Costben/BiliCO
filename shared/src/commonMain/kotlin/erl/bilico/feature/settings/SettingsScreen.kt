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
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.ShortListOverscrollHost
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarSearchState
import io.github.suqi8.coui.kmp.basic.topAppBarSearchContent
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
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
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val mainListState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val isLandscape = LocalScreenConfig.current.isLandscape
    var selectedCategoryKey by rememberSaveable { mutableStateOf("display") }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    val trimmedQuery = searchQuery.trim()
    val inSearchResults = trimmedQuery.isNotEmpty()
    val searchTerms = remember(trimmedQuery) { parseSettingsSearchTerms(trimmedQuery) }
    val searchTransition = rememberTopAppBarSearchState(active = inSearchResults)

    val activeListState = if (inSearchResults) searchListState else mainListState
    BindScrollToTop(activeListState)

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

    Box(Modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(BlurEffectsEnabled, backdrop)
                .background(pageColor),
        ) {
            if (searchTransition.isContentVisible) {
                if (isLandscape) {
                    SettingsLandscapePane(
                        groups = hub.groups,
                        selectedKey = selectedCategoryKey,
                        onSelectKey = { selectedCategoryKey = it },
                        leftListState = mainListState,
                        rightListState = detailListState,
                        topBarHeight = topBarHeight,
                        modifier = Modifier.topAppBarSearchContent(searchTransition),
                    )
                } else {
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
                listState = activeListState,
                scrollPxOverride = if (!inSearchResults && isLandscape) {
                    { maxOf(mainListState.topBarScrollPx(), detailListState.topBarScrollPx()) }
                } else {
                    null
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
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
