package erl.bilico.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.FeedPreferences
import erl.bilico.data.settings.StatusBarPillSettings
import erl.bilico.di.AppContainer
import erl.bilico.feature.video.drawSplitStatusBarPill
import erl.bilico.feature.video.rememberStableStatusBarHeightPx
import erl.bilico.feature.video.resolveSplitStatusBarAccent
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.NavState
import erl.bilico.ui.components.SecondaryPage
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** 宽屏模式：非视频页面横屏、横屏打开自动全屏、折叠屏列数与横屏状态栏胶囊微调。 */
@Composable
internal fun WideScreenSettingsScreen(
    container: AppContainer,
    nav: NavState,
) {
    val allowLandscape by container.settings.allowLandscape.collectAsStateWithLifecycle()
    val landscapeAutoFullscreen by container.settings.landscapeAutoFullscreen.collectAsStateWithLifecycle()
    val foldableMode by container.settings.foldableMode.collectAsStateWithLifecycle()
    val foldableColumns by container.settings.feed.foldableColumns.collectAsStateWithLifecycle()
    val foldableDynamicColumns by container.settings.feed.foldableDynamicColumns.collectAsStateWithLifecycle()
    val statusBarPill by container.settings.statusBarPill.collectAsStateWithLifecycle()
    val screenConfig = LocalScreenConfig.current
    val statusBarPx = rememberStableStatusBarHeightPx()
    val pillAccent = resolveSplitStatusBarAccent(COUITheme.colorScheme.primary)
    val previewPath = remember { Path() }
    val previewSize = remember { FloatArray(3) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                if (screenConfig.isLandscape && statusBarPx > 0f) {
                    drawSplitStatusBarPill(
                        pill = statusBarPill,
                        statusBarPx = statusBarPx,
                        color = pillAccent,
                        pathCache = previewPath,
                        sizeCache = previewSize,
                    )
                }
            },
    ) {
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
            item(key = "pill-hint") {
                Text(
                    text = "浅色横屏状态栏胶囊：拖动下方滑块时，右上角会实时预览胶囊位置，可直接对着 WiFi 和电量图标微调。",
                    style = COUITheme.textStyles.footnote1,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            item(key = "pill-card") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_bar_pill_settings_card"),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    SettingsSliderRow(
                        value = statusBarPill.widthDp,
                        onValueChange = { raw ->
                            val current = container.settings.statusBarPill.value
                            container.settings.setStatusBarPill(
                                current.copy(widthDp = snapHalfDp(raw)),
                                persist = false,
                            )
                        },
                        onValueChangeFinished = {
                            container.settings.setStatusBarPill(container.settings.statusBarPill.value, persist = true)
                        },
                        title = "胶囊宽度",
                        valueText = formatHalfDp(statusBarPill.widthDp),
                        valueRange = StatusBarPillSettings.MIN_WIDTH_DP..StatusBarPillSettings.MAX_WIDTH_DP,
                        modifier = Modifier.testTag("settings_status_bar_pill_width"),
                        cardListPosition = CardListPosition.Head,
                    )
                    SettingsSliderRow(
                        value = statusBarPill.heightDp,
                        onValueChange = { raw ->
                            val current = container.settings.statusBarPill.value
                            container.settings.setStatusBarPill(
                                current.copy(heightDp = snapHalfDp(raw)),
                                persist = false,
                            )
                        },
                        onValueChangeFinished = {
                            container.settings.setStatusBarPill(container.settings.statusBarPill.value, persist = true)
                        },
                        title = "胶囊高度",
                        valueText = formatHalfDp(statusBarPill.heightDp),
                        valueRange = StatusBarPillSettings.MIN_HEIGHT_DP..StatusBarPillSettings.MAX_HEIGHT_DP,
                        modifier = Modifier.testTag("settings_status_bar_pill_height"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    SettingsSliderRow(
                        value = statusBarPill.cornerRadiusDp,
                        onValueChange = { raw ->
                            val current = container.settings.statusBarPill.value
                            container.settings.setStatusBarPill(
                                current.copy(cornerRadiusDp = snapHalfDp(raw)),
                                persist = false,
                            )
                        },
                        onValueChangeFinished = {
                            container.settings.setStatusBarPill(container.settings.statusBarPill.value, persist = true)
                        },
                        title = "胶囊圆角",
                        summary = "连续曲率圆角半径；超过半高后继续增大可拉长椭圆弧度",
                        valueText = formatHalfDp(statusBarPill.cornerRadiusDp),
                        valueRange = StatusBarPillSettings.MIN_CORNER_RADIUS_DP..StatusBarPillSettings.MAX_CORNER_RADIUS_DP,
                        modifier = Modifier.testTag("settings_status_bar_pill_corner_radius"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    SettingsSliderRow(
                        value = statusBarPill.endInsetDp,
                        onValueChange = { raw ->
                            val current = container.settings.statusBarPill.value
                            container.settings.setStatusBarPill(
                                current.copy(endInsetDp = snapHalfDp(raw)),
                                persist = false,
                            )
                        },
                        onValueChangeFinished = {
                            container.settings.setStatusBarPill(container.settings.statusBarPill.value, persist = true)
                        },
                        title = "左右位置（距右边缘）",
                        summary = "增大向左移，减小向右移",
                        valueText = formatHalfDp(statusBarPill.endInsetDp),
                        valueRange = StatusBarPillSettings.MIN_END_INSET_DP..StatusBarPillSettings.MAX_END_INSET_DP,
                        modifier = Modifier.testTag("settings_status_bar_pill_end_inset"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    SettingsSliderRow(
                        value = statusBarPill.topOffsetDp,
                        onValueChange = { raw ->
                            val current = container.settings.statusBarPill.value
                            container.settings.setStatusBarPill(
                                current.copy(topOffsetDp = snapHalfDp(raw)),
                                persist = false,
                            )
                        },
                        onValueChangeFinished = {
                            container.settings.setStatusBarPill(container.settings.statusBarPill.value, persist = true)
                        },
                        title = "上下位置（垂直偏移）",
                        summary = "负值向上移，正值向下移",
                        valueText = formatHalfDp(statusBarPill.topOffsetDp, signed = true),
                        valueRange = StatusBarPillSettings.MIN_TOP_OFFSET_DP..StatusBarPillSettings.MAX_TOP_OFFSET_DP,
                        modifier = Modifier.testTag("settings_status_bar_pill_top_offset"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    BasicComponent(
                        title = "恢复默认胶囊尺寸与位置",
                        onClick = container.settings::resetStatusBarPill,
                        modifier = Modifier.testTag("settings_status_bar_pill_reset"),
                        cardListPosition = CardListPosition.Tail,
                    )
                }
            }
            item(key = "bottom-space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun snapHalfDp(value: Float): Float = (value * 2f).roundToInt() / 2f

private fun formatHalfDp(value: Float, signed: Boolean = false): String {
    val snapped = (value * 2f).roundToInt()
    val sign = when {
        snapped < 0 -> "-"
        signed && snapped > 0 -> "+"
        else -> ""
    }
    val absTenths = abs(snapped) * 5
    val whole = absTenths / 10
    val frac = absTenths % 10
    return if (frac == 0) "$sign${whole} dp" else "$sign$whole.$frac dp"
}

private val FOLDABLE_COLUMN_OPTIONS =
    (FeedPreferences.MIN_COLUMNS..FeedPreferences.MAX_COLUMNS).map { "$it 列" }
