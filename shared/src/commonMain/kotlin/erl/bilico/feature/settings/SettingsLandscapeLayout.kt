package erl.bilico.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.ui.AppBarSurface
import erl.bilico.ui.BlurEffectsEnabled
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.ShortListOverscrollHost
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import erl.bilico.ui.layerBackdropIf
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.topBarScrollPx
import io.github.suqi8.coui.kmp.anim.COUIMoveEase
import io.github.suqi8.coui.kmp.basic.AppBarBlurOverlayDefaults
import io.github.suqi8.coui.kmp.basic.BindScrollToTop
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.ListDetailViewDefaults
import io.github.suqi8.coui.kmp.basic.LocalEdgeToEdge
import io.github.suqi8.coui.kmp.basic.ProvideAppBarMaterialRecorder
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.LocalBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class SettingsPrimaryCategory(
    val key: String,
    val title: String,
    val group: SettingsGroup?,
    val sections: List<SettingsGroupSection>,
)

private data class DetailPaneTarget(
    val key: String,
    val order: Int,
    val listState: LazyListState,
)

private data class DetailTitleTarget(
    val title: String,
    val order: Int,
)

private const val SEARCH_PANE_KEY = "__settings_search__"

/**
 * 横屏设置双栏布局（方案 A · COUI ListDetailView 独立双顶栏）。
 *
 * 左栏拥有独立顶栏（返回 + 标题「设置」+ 搜索）与弹性滑动选中胶囊；
 * 中间使用 COUI 0.33dp 分割线；
 * 右栏拥有独立顶栏展示当前大类名称，首张设置卡片与左栏首卡顶部严格齐平，第二组起展示小标题，
 * 避免小标题与顶栏模糊区冲突。
 */
@Composable
internal fun SettingsLandscapeSplitScreen(
    groups: List<SettingsGroupSection>,
    filteredGroups: List<SettingsGroupSection>,
    selectedKey: String,
    onSelectKey: (String) -> Unit,
    searchQuery: String,
    searchExpanded: Boolean,
    searchTerms: List<String>,
    onSearchQueryChange: (String) -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    leftListState: LazyListState,
    searchListState: LazyListState,
    topBarHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val categories = remember(groups) {
        groups.groupBy { it.headerGroupKey }.map { (key, list) ->
            SettingsPrimaryCategory(
                key = key,
                title = list.first().group?.title ?: list.first().title,
                group = list.first().group,
                sections = list,
            )
        }
    }
    val activeCategoryIndex = categories.indexOfFirst { it.key == selectedKey }.let { if (it >= 0) it else 0 }
    val activeCategory = categories.getOrNull(activeCategoryIndex)
    val resolvedKey = activeCategory?.key.orEmpty()
    val trimmedQuery = searchQuery.trim()
    val inSearchResults = trimmedQuery.isNotEmpty()

    val pageColor = pageContainerColor()
    val scheme = COUITheme.colorScheme
    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    val leftSafePadding = safePadding.calculateLeftPadding(layoutDirection)
    val rightSafePadding = safePadding.calculateRightPadding(layoutDirection)
    val contentTop = glassBarContentTop(topBarHeight, 10.dp)
    val bottomPadding = 24.dp + navBottomPadding()

    val leftBackdrop = rememberLayerBackdrop()
    val rightBackdrop = rememberLayerBackdrop()

    val rightPaneKey = if (inSearchResults) SEARCH_PANE_KEY else resolvedKey
    val rightPaneOrder = if (inSearchResults) -1 else activeCategoryIndex
    val activeRightListState = remember(rightPaneKey) {
        if (rightPaneKey == SEARCH_PANE_KEY) searchListState else LazyListState()
    }
    val detailTarget = remember(rightPaneKey, rightPaneOrder, activeRightListState) {
        DetailPaneTarget(
            key = rightPaneKey,
            order = rightPaneOrder,
            listState = activeRightListState,
        )
    }
    val detailTitleTarget = remember(inSearchResults, activeCategory?.title, rightPaneOrder) {
        DetailTitleTarget(
            title = if (inSearchResults) "搜索结果" else activeCategory?.title.orEmpty(),
            order = rightPaneOrder,
        )
    }

    BindScrollToTop(activeRightListState)

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(pageColor)) {
        val mainWidth = (maxWidth * 0.36f).coerceIn(ListDetailViewDefaults.MinMainWidth, 388.dp)

        Row(modifier = Modifier.fillMaxSize()) {
            // 左栏：独立 backdrop + 一级目录 + 独立搜索顶栏
            Box(
                modifier = Modifier
                    .width(mainWidth)
                    .fillMaxHeight()
                    .background(pageColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdropIf(BlurEffectsEnabled, leftBackdrop)
                        .background(pageColor),
                ) {
                    ShortListOverscrollHost(
                        listState = leftListState,
                        modifier = Modifier.fillMaxSize(),
                    ) { listScrollEnabled ->
                        LazyColumn(
                            state = leftListState,
                            userScrollEnabled = listScrollEnabled,
                            overscrollEffect = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEndHaptic()
                                .testTag("settings_landscape_primary_list"),
                            contentPadding = PaddingValues(
                                start = 12.dp + leftSafePadding,
                                top = contentTop,
                                end = 12.dp,
                                bottom = bottomPadding,
                            ),
                        ) {
                            item(key = "primary-card") {
                                SettingsPrimaryCategoryCard(
                                    categories = categories,
                                    selectedKey = if (inSearchResults) "" else resolvedKey,
                                    onSelectKey = { key ->
                                        if (inSearchResults || searchExpanded) {
                                            onSearchQueryChange("")
                                            onSearchExpandedChange(false)
                                        }
                                        onSelectKey(key)
                                    },
                                )
                            }
                        }
                    }
                }

                CompositionLocalProvider(
                    LocalBackdrop provides if (BlurEffectsEnabled) leftBackdrop else null,
                    LocalEdgeToEdge provides true,
                ) {
                    SettingsSearchTopBar(
                        title = "设置",
                        query = searchQuery,
                        expanded = searchExpanded,
                        onQueryChange = onSearchQueryChange,
                        onExpandedChange = onSearchExpandedChange,
                        onBack = onBack,
                        listState = leftListState,
                        leadingInset = leftSafePadding,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }

            // COUI ListDetailView 0.33dp 分割线
            Box(
                modifier = Modifier
                    .width(ListDetailViewDefaults.DividerWidth)
                    .fillMaxHeight()
                    .background(scheme.dividerLine),
            )

            // 右栏：独立 backdrop + 方向感知动画详情区 / 搜索结果 + 独立大类顶栏
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(pageColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdropIf(BlurEffectsEnabled, rightBackdrop)
                        .background(pageColor),
                ) {
                    AnimatedContent(
                        targetState = detailTarget,
                        contentKey = { it.key },
                        transitionSpec = {
                            val movingDown = targetState.order >= initialState.order
                            val enterOffset: (Int) -> Int = { height ->
                                val delta = (height * 0.03f).roundToInt().coerceIn(14, 34)
                                if (movingDown) delta else -delta
                            }
                            val exitOffset: (Int) -> Int = { height ->
                                val delta = (height * 0.02f).roundToInt().coerceIn(8, 22)
                                if (movingDown) -delta else delta
                            }
                            (fadeIn(
                                animationSpec = tween(durationMillis = 240, easing = COUIMoveEase),
                            ) + slideInVertically(
                                animationSpec = tween(durationMillis = 300, easing = COUIMoveEase),
                                initialOffsetY = enterOffset,
                            )) togetherWith (fadeOut(
                                animationSpec = tween(durationMillis = 150, easing = COUIMoveEase),
                            ) + slideOutVertically(
                                animationSpec = tween(durationMillis = 200, easing = COUIMoveEase),
                                targetOffsetY = exitOffset,
                            )) using SizeTransform(clip = true)
                        },
                        label = "settings_landscape_detail_switch",
                        modifier = Modifier.fillMaxSize(),
                    ) { target ->
                        if (target.key == SEARCH_PANE_KEY) {
                            SettingsSearchResultsLayer(
                                visible = true,
                                query = trimmedQuery,
                                terms = searchTerms,
                                filteredGroups = filteredGroups,
                                parentTitle = "设置",
                                listState = target.listState,
                                topBarHeight = topBarHeight,
                                startPadding = 16.dp,
                                endPadding = 16.dp + rightSafePadding,
                            )
                        } else {
                            val sections = categories.firstOrNull { it.key == target.key }?.sections.orEmpty()
                            ShortListOverscrollHost(
                                listState = target.listState,
                                modifier = Modifier.fillMaxSize(),
                            ) { listScrollEnabled ->
                                LazyColumn(
                                    state = target.listState,
                                    userScrollEnabled = listScrollEnabled,
                                    overscrollEffect = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scrollEndHaptic()
                                        .testTag("settings_landscape_detail_list"),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        top = contentTop,
                                        end = 16.dp + rightSafePadding,
                                        bottom = bottomPadding,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    sections.forEachIndexed { index, section ->
                                        // 方案 A：大类名称已在右栏独立顶栏显示，第 1 组直接起卡与左栏首卡顶部齐平，第 2 组起展示小标题。
                                        if (index > 0) {
                                            item(key = "detail-title-${section.key}") {
                                                SectionTitle(
                                                    text = section.title,
                                                    topPadding = 14.dp,
                                                )
                                            }
                                        }
                                        item(key = "detail-card-${section.key}") {
                                            SettingsGroupCard(
                                                entries = section.entries,
                                                showDividers = section.showDividers,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CompositionLocalProvider(
                    LocalBackdrop provides if (BlurEffectsEnabled) rightBackdrop else null,
                    LocalEdgeToEdge provides true,
                ) {
                    SettingsLandscapeDetailTopBar(
                        titleTarget = detailTitleTarget,
                        listState = activeRightListState,
                        trailingInset = rightSafePadding,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsPrimaryCategoryCard(
    categories: List<SettingsPrimaryCategory>,
    selectedKey: String,
    onSelectKey: (String) -> Unit,
) {
    val scheme = COUITheme.colorScheme
    val density = LocalDensity.current
    val rowBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    val indicatorTop = remember { Animatable(0f) }
    val indicatorHeight = remember { Animatable(0f) }
    var indicatorReady by remember { mutableStateOf(false) }

    val activeBounds = if (selectedKey.isNotEmpty()) rowBounds[selectedKey] else null
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (indicatorReady && activeBounds != null) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = COUIMoveEase),
        label = "settings_category_indicator_alpha",
    )

    LaunchedEffect(activeBounds) {
        val (targetTop, targetHeight) = activeBounds ?: return@LaunchedEffect
        if (!indicatorReady) {
            indicatorTop.snapTo(targetTop)
            indicatorHeight.snapTo(targetHeight)
            indicatorReady = true
        } else {
            launch {
                indicatorTop.animateTo(
                    targetValue = targetTop,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                )
            }
            launch {
                indicatorHeight.animateTo(
                    targetValue = targetHeight,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                )
            }
        }
    }

    val itemShape = remember {
        SquircleShape(
            cornerRadius = (CardDefaults.GroupCornerRadius - 6.dp).coerceAtLeast(12.dp),
            capsuleCircleBlend = false,
            weight = CardDefaults.GroupWeight,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(6.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (indicatorReady && indicatorHeight.value > 0f && indicatorAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, indicatorTop.value.roundToInt()) }
                        .height(with(density) { indicatorHeight.value.toDp() })
                        .graphicsLayer { alpha = indicatorAlpha }
                        .clip(itemShape)
                        .background(scheme.primary.copy(alpha = 0.12f)),
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                categories.forEach { category ->
                    val selected = category.key == selectedKey
                    val interactionSource = remember(category.key) { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed) 0.975f else 1f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "settings_category_press_scale",
                    )
                    val pressOverlayAlpha by animateFloatAsState(
                        targetValue = if (pressed && !selected) 0.05f else 0f,
                        animationSpec = tween(durationMillis = 120),
                        label = "settings_category_press_alpha",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) scheme.primary else scheme.onSurface,
                        animationSpec = tween(durationMillis = 200, easing = COUIMoveEase),
                        label = "settings_category_text_color",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val top = coords.positionInParent().y
                                val height = coords.size.height.toFloat()
                                val existing = rowBounds[category.key]
                                if (existing == null || existing.first != top || existing.second != height) {
                                    rowBounds[category.key] = top to height
                                }
                            }
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                            .clip(itemShape)
                            .background(scheme.onSurface.copy(alpha = pressOverlayAlpha))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectKey(category.key) },
                            )
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("settings_category_${category.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = category.title,
                            style = COUITheme.textStyles.headline1,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsLandscapeDetailTopBar(
    titleTarget: DetailTitleTarget,
    listState: LazyListState,
    trailingInset: Dp,
    modifier: Modifier = Modifier,
) {
    val pageColor = pageContainerColor()
    PinnedBarDensity {
        val density = LocalDensity.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val barRowHeight = TopAppBarDefaults.SmallTopAppBarCenterHeight
        val pageBarHeight = statusBarTop + barRowHeight
        val barBlurEnabled = BlurEffectsEnabled
        val barScrollFraction: () -> Float = {
            if (barBlurEnabled) {
                AppBarBlurOverlayDefaults.scrollAlpha(listState.topBarScrollPx(), density)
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
        Box(modifier.fillMaxWidth()) {
            ProvideAppBarMaterialRecorder(barLayer) {
                AppBarSurface(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = pageColor,
                    scrollFraction = barScrollFraction,
                ) {
                    Box(Modifier.fillMaxWidth().height(pageBarHeight))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 20.dp,
                        top = statusBarTop,
                        end = 20.dp + trailingInset,
                    )
                    .height(barRowHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                AnimatedContent(
                    targetState = titleTarget,
                    contentKey = { it.title },
                    transitionSpec = {
                        val movingDown = targetState.order >= initialState.order
                        val shiftPx = with(density) { 8.dp.roundToPx() }
                        (fadeIn(
                            animationSpec = tween(durationMillis = 220, easing = COUIMoveEase),
                        ) + slideInVertically(
                            animationSpec = tween(durationMillis = 260, easing = COUIMoveEase),
                            initialOffsetY = { if (movingDown) shiftPx else -shiftPx },
                        )) togetherWith (fadeOut(
                            animationSpec = tween(durationMillis = 130, easing = COUIMoveEase),
                        ) + slideOutVertically(
                            animationSpec = tween(durationMillis = 180, easing = COUIMoveEase),
                            targetOffsetY = { if (movingDown) -shiftPx else shiftPx },
                        )) using SizeTransform(clip = false)
                    },
                    label = "settings_landscape_detail_title",
                ) { current ->
                    Text(
                        text = current.title,
                        fontSize = with(LocalDensity.current) { TopAppBarDefaults.ToolbarTitleTextSize.toSp() },
                        fontWeight = FontWeight(550),
                        color = COUITheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.testTag("settings_landscape_detail_title"),
                    )
                }
            }
        }
    }
}
