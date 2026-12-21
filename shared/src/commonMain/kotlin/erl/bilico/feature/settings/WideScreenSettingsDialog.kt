package erl.bilico.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.FeedPreferences
import erl.bilico.data.settings.PinchStepMode
import erl.bilico.di.AppContainer
import erl.bilico.feature.video.rememberDraftIntSliderState
import erl.bilico.platform.isIPhoneDuoDevice
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.ui.components.SectionTitle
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
    val pinchZoomEnabled by container.settings.feed.pinchZoomEnabled.collectAsStateWithLifecycle()
    val pinchCardReflowEnabled by container.settings.feed.pinchCardReflowEnabled.collectAsStateWithLifecycle()
    val pinchStepMode by container.settings.feed.pinchStepMode.collectAsStateWithLifecycle()
    val pinchZoomSensitivity by container.settings.feed.pinchZoomSensitivity.collectAsStateWithLifecycle()
    val isDuoDevice = remember { isIPhoneDuoDevice() }
    val duoRailFullscreen by container.settings.duoVideoRailFullscreen.collectAsStateWithLifecycle()
    val duoRailShare by container.settings.duoVideoRailShare.collectAsStateWithLifecycle()
    val duoRailQueue by container.settings.duoVideoRailQueue.collectAsStateWithLifecycle()
    val duoRailDownload by container.settings.duoVideoRailDownload.collectAsStateWithLifecycle()

    val pinchEntries = listOf(
        SettingsEntry(
            id = "pinch_zoom_enabled",
            title = "双指缩放列数",
            summary = "在横屏推荐页、动态页和 UP 主个人空间使用双指缩放切换列数",
        ) { pos ->
            SettingsSwitchRow(
                checked = pinchZoomEnabled,
                onCheckedChange = container.settings.feed::setPinchZoomEnabled,
                title = "双指缩放列数",
                summary = "在横屏推荐页、动态页和 UP 主个人空间使用双指缩放切换列数",
                modifier = Modifier.testTag("settings_pinch_zoom_enabled"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "pinch_card_reflow_enabled",
            title = "卡片重排",
            summary = "切换列数时保留卡片平滑位移重排动画；关闭则仅保留整体缩放与淡入切换",
            visible = pinchZoomEnabled,
        ) { pos ->
            SettingsSwitchRow(
                checked = pinchCardReflowEnabled,
                onCheckedChange = container.settings.feed::setPinchCardReflowEnabled,
                title = "卡片重排",
                summary = "切换列数时保留卡片平滑位移重排动画；关闭则仅保留整体缩放与淡入切换",
                modifier = Modifier.testTag("settings_pinch_card_reflow_enabled"),
                cardListPosition = pos,
            )
        },
        SettingsEntry(
            id = "pinch_step_mode",
            title = "切换模式",
            summary = pinchStepMode.summary,
            visible = pinchZoomEnabled,
        ) { pos ->
            SettingsDropdownRow(
                items = PINCH_STEP_MODE_OPTIONS,
                selectedIndex = pinchStepMode.code.coerceIn(0, PINCH_STEP_MODE_OPTIONS.lastIndex),
                title = "切换模式",
                summary = pinchStepMode.summary,
                modifier = Modifier.testTag("settings_pinch_step_mode"),
                cardListPosition = pos,
                onSelectedIndexChange = { index ->
                    container.settings.feed.setPinchStepMode(PinchStepMode.fromCode(index))
                },
            )
        },
        SettingsEntry(
            id = "pinch_zoom_sensitivity",
            title = "灵敏度",
            summary = "控制双指捏合切换列数的灵敏度（越小越稳，越大越快）",
            visible = pinchZoomEnabled,
        ) { pos ->
            val sliderState = rememberDraftIntSliderState(
                pinchZoomSensitivity.coerceIn(
                    FeedPreferences.MIN_PINCH_ZOOM_SENSITIVITY,
                    FeedPreferences.MAX_PINCH_ZOOM_SENSITIVITY,
                ),
            )
            SettingsSliderRow(
                value = sliderState.draftValue,
                onValueChange = { sliderState.draftValue = it },
                onValueChangeFinished = {
                    sliderState.commit(container.settings.feed::setPinchZoomSensitivity)
                },
                title = "灵敏度",
                summary = "控制双指捏合切换列数的灵敏度（越小越稳，越大越快）",
                valueText = "${sliderState.roundedInt}%",
                valueRange = FeedPreferences.MIN_PINCH_ZOOM_SENSITIVITY.toFloat()..
                    FeedPreferences.MAX_PINCH_ZOOM_SENSITIVITY.toFloat(),
                modifier = Modifier.testTag("settings_pinch_zoom_sensitivity"),
                cardListPosition = pos,
            )
        },
    )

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
                    val foldableColumnsSlider = rememberDraftIntSliderState(
                        foldableColumns.coerceIn(FeedPreferences.MIN_COLUMNS, FeedPreferences.MAX_COLUMNS),
                    )
                    SettingsSliderRow(
                        value = foldableColumnsSlider.draftValue,
                        onValueChange = { foldableColumnsSlider.draftValue = it },
                        onValueChangeFinished = {
                            foldableColumnsSlider.commit(container.settings.feed::setFoldableColumns)
                        },
                        title = "折叠屏推荐列数",
                        summary = "展开时推荐页面每行显示的视频列数",
                        valueText = "${foldableColumnsSlider.roundedInt} 列",
                        valueRange = FeedPreferences.MIN_COLUMNS.toFloat()..FeedPreferences.MAX_COLUMNS.toFloat(),
                        steps = FeedPreferences.MAX_COLUMNS - FeedPreferences.MIN_COLUMNS - 1,
                        modifier = Modifier.testTag("settings_foldable_feed_columns"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    val foldableDynamicColumnsSlider = rememberDraftIntSliderState(
                        foldableDynamicColumns.coerceIn(FeedPreferences.MIN_COLUMNS, FeedPreferences.MAX_COLUMNS),
                    )
                    SettingsSliderRow(
                        value = foldableDynamicColumnsSlider.draftValue,
                        onValueChange = { foldableDynamicColumnsSlider.draftValue = it },
                        onValueChangeFinished = {
                            foldableDynamicColumnsSlider.commit(container.settings.feed::setFoldableDynamicColumns)
                        },
                        title = "折叠屏动态列数",
                        summary = "展开时动态页面每行显示的动态列数",
                        valueText = "${foldableDynamicColumnsSlider.roundedInt} 列",
                        valueRange = FeedPreferences.MIN_COLUMNS.toFloat()..FeedPreferences.MAX_COLUMNS.toFloat(),
                        steps = FeedPreferences.MAX_COLUMNS - FeedPreferences.MIN_COLUMNS - 1,
                        modifier = Modifier.testTag("settings_foldable_dynamic_columns"),
                        cardListPosition = CardListPosition.Tail,
                    )
                }
            }
        }
        item(key = "pinch-title") {
            SectionTitle("双指缩放列数", topPadding = 14.dp)
        }
        item(key = "pinch-list") {
            SettingsGroupCard(entries = pinchEntries)
        }
        if (isDuoDevice) {
            item(key = "duo-title") {
                SectionTitle("iPhone Duo", topPadding = 14.dp)
            }
            item(key = "duo-list") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_duo_video_rail_card"),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(0.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    SettingsSwitchRow(
                        checked = duoRailFullscreen,
                        onCheckedChange = container.settings::setDuoVideoRailFullscreen,
                        title = "全屏",
                        summary = "在视频详情页侧边栏显示全屏按钮",
                        modifier = Modifier.testTag("settings_duo_video_rail_fullscreen"),
                        cardListPosition = CardListPosition.Head,
                    )
                    SettingsSwitchRow(
                        checked = duoRailShare,
                        onCheckedChange = container.settings::setDuoVideoRailShare,
                        title = "分享",
                        summary = "在视频详情页侧边栏显示分享按钮",
                        modifier = Modifier.testTag("settings_duo_video_rail_share"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    SettingsSwitchRow(
                        checked = duoRailQueue,
                        onCheckedChange = container.settings::setDuoVideoRailQueue,
                        title = "播放队列",
                        summary = "在视频详情页侧边栏显示播放队列按钮",
                        modifier = Modifier.testTag("settings_duo_video_rail_queue"),
                        cardListPosition = CardListPosition.Middle,
                    )
                    SettingsSwitchRow(
                        checked = duoRailDownload,
                        onCheckedChange = container.settings::setDuoVideoRailDownload,
                        title = "缓存",
                        summary = "在视频详情页侧边栏显示缓存按钮",
                        modifier = Modifier.testTag("settings_duo_video_rail_download"),
                        cardListPosition = CardListPosition.Tail,
                    )
                }
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(16.dp)) }
    }
}

private val PINCH_STEP_MODE_OPTIONS = PinchStepMode.entries.map { it.label }
