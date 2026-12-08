package erl.bilico.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.FeedPreferences
import erl.bilico.di.AppContainer
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.SecondaryPage
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme

/** 宽屏模式：非视频页面横屏、横屏打开自动全屏、分栏布局（含状态栏胶囊）与折叠屏列数。 */
@Composable
internal fun WideScreenSettingsScreen(
    container: AppContainer,
    nav: NavState,
) {
    val allowLandscape by container.settings.allowLandscape.collectAsStateWithLifecycle()
    val landscapeAutoFullscreen by container.settings.landscapeAutoFullscreen.collectAsStateWithLifecycle()
    val landscapeSplitLayout by container.settings.landscapeSplitLayout.collectAsStateWithLifecycle()
    val portraitVideoSplitLayout by container.settings.portraitVideoSplitLayout.collectAsStateWithLifecycle()
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val foldableColumns by container.settings.feed.foldableColumns.collectAsStateWithLifecycle()
    val foldableDynamicColumns by container.settings.feed.foldableDynamicColumns.collectAsStateWithLifecycle()

    SecondaryPage(title = "宽屏模式", onBack = nav::pop) {
        item(key = "hint") {
            Text(
                text = "折叠屏模式开启后，外屏保持竖屏；展开后允许横屏，并使用下面单独设置的列数。",
                style = COUITheme.textStyles.footnote1,
                color = COUITheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        item(key = "list") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wide_screen_settings_page"),
                cornerRadius = CardDefaults.GroupCornerRadius,
                insideMargin = PaddingValues(0.dp),
                weight = CardDefaults.GroupWeight,
            ) {
                SettingsSwitchRow(
                    checked = allowLandscape,
                    onCheckedChange = container.settings::setAllowLandscape,
                    title = "非视频页面横屏",
                    summary = "开启后未进入视频时可随系统横屏显示；关闭则仅视频全屏时横屏",
                    modifier = Modifier.testTag("settings_allow_landscape"),
                    cardListPosition = CardListPosition.Head,
                )
                SettingsSwitchRow(
                    checked = landscapeAutoFullscreen,
                    onCheckedChange = container.settings::setLandscapeAutoFullscreen,
                    title = "横屏打开自动全屏",
                    summary = "开启后横屏打开视频直接进入全屏；关闭则直接展示左右分栏",
                    modifier = Modifier.testTag("settings_landscape_auto_fullscreen"),
                    cardListPosition = CardListPosition.Middle,
                )
                SettingsArrowRow(
                    title = "分栏布局",
                    summary = "横屏：${landscapeSplitLayout.label} · 竖屏：${portraitVideoSplitLayout.label} · 状态栏胶囊",
                    modifier = Modifier.testTag("settings_landscape_split_layout"),
                    cardListPosition = CardListPosition.Middle,
                    onClick = { nav.push(Route.LandscapeSplitLayoutSettings) },
                )
                SettingsSwitchRow(
                    checked = foldableMode,
                    onCheckedChange = container.settings::setFoldableMode,
                    title = "折叠屏模式",
                    summary = "外屏保持竖屏；展开后允许横屏并使用独立的折叠屏列数",
                    modifier = Modifier.testTag("settings_foldable_mode"),
                    cardListPosition = if (foldableMode) CardListPosition.Middle else CardListPosition.Tail,
                )
                SettingsExpandableItem(visible = foldableMode) {
                    SettingsDropdownRow(
                        items = FOLDABLE_COLUMN_OPTIONS,
                        selectedIndex = (foldableColumns - FeedPreferences.MIN_COLUMNS)
                            .coerceIn(0, FOLDABLE_COLUMN_OPTIONS.lastIndex),
                        title = "折叠屏推荐列数",
                        summary = "展开时推荐页面每行显示的视频列数",
                        modifier = Modifier.testTag("settings_foldable_feed_columns"),
                        cardListPosition = CardListPosition.Middle,
                        onSelectedIndexChange = { index ->
                            container.settings.feed.setFoldableColumns(FeedPreferences.MIN_COLUMNS + index)
                        },
                    )
                    SettingsDropdownRow(
                        items = FOLDABLE_COLUMN_OPTIONS,
                        selectedIndex = (foldableDynamicColumns - FeedPreferences.MIN_COLUMNS)
                            .coerceIn(0, FOLDABLE_COLUMN_OPTIONS.lastIndex),
                        title = "折叠屏动态列数",
                        summary = "展开时动态页面每行显示的动态列数",
                        modifier = Modifier.testTag("settings_foldable_dynamic_columns"),
                        cardListPosition = CardListPosition.Tail,
                        onSelectedIndexChange = { index ->
                            container.settings.feed.setFoldableDynamicColumns(FeedPreferences.MIN_COLUMNS + index)
                        },
                    )
                }
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(16.dp)) }
    }
}

private val FOLDABLE_COLUMN_OPTIONS =
    (FeedPreferences.MIN_COLUMNS..FeedPreferences.MAX_COLUMNS).map { "$it 列" }
