package erl.bilico.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import erl.bilico.platform.rememberHorizontalSafePadding
import erl.bilico.ui.components.SectionTitle
import erl.bilico.ui.components.ShortListOverscrollHost
import erl.bilico.ui.components.navBottomPadding
import erl.bilico.ui.glassBarContentTop
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

internal data class SettingsPrimaryCategory(
    val key: String,
    val title: String,
    val group: SettingsGroup?,
    val sections: List<SettingsGroupSection>,
)

@Composable
internal fun SettingsLandscapePane(
    groups: List<SettingsGroupSection>,
    selectedKey: String,
    onSelectKey: (String) -> Unit,
    leftListState: LazyListState,
    rightListState: LazyListState,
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
    val activeCategory = categories.firstOrNull { it.key == selectedKey } ?: categories.firstOrNull()
    val resolvedKey = activeCategory?.key.orEmpty()
    LaunchedEffect(resolvedKey) {
        rightListState.scrollToItem(0)
    }

    val safePadding = rememberHorizontalSafePadding()
    val layoutDirection = LocalLayoutDirection.current
    val contentTop = glassBarContentTop(topBarHeight, 10.dp)
    val bottomPadding = 24.dp + navBottomPadding()
    val scheme = COUITheme.colorScheme

    Row(modifier = modifier.fillMaxSize()) {
        ShortListOverscrollHost(
            listState = leftListState,
            modifier = Modifier
                .weight(0.34f)
                .fillMaxHeight(),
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
                start = 12.dp + safePadding.calculateLeftPadding(layoutDirection),
                top = contentTop,
                end = 6.dp,
                bottom = bottomPadding,
            ),
        ) {
            item(key = "primary-card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(6.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    categories.forEach { category ->
                        val selected = category.key == resolvedKey
                        val rowBg = if (selected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SquircleShape(12.dp))
                                .background(rowBg)
                                .clickable { onSelectKey(category.key) }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                .testTag("settings_category_${category.key}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = category.title,
                                style = COUITheme.textStyles.body1,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) scheme.primary else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        }

        ShortListOverscrollHost(
            listState = rightListState,
            modifier = Modifier
                .weight(0.66f)
                .fillMaxHeight(),
        ) { listScrollEnabled ->
            LazyColumn(
                state = rightListState,
                userScrollEnabled = listScrollEnabled,
                overscrollEffect = null,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .testTag("settings_landscape_detail_list"),
            contentPadding = PaddingValues(
                start = 6.dp,
                top = contentTop,
                end = 12.dp + safePadding.calculateRightPadding(layoutDirection),
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val sections = activeCategory?.sections.orEmpty()
            sections.forEachIndexed { index, section ->
                if (index == 0 || sections.size > 1) {
                    item(key = "detail-title-${section.key}") {
                        SectionTitle(
                            text = section.title,
                            topPadding = if (index == 0) 4.dp else 14.dp,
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
