package erl.bilico.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.settings.LandscapeSplitLayout
import erl.bilico.data.settings.StatusBarPillSettings
import erl.bilico.di.AppContainer
import erl.bilico.feature.video.ColorOSMoveEase
import erl.bilico.feature.video.drawSplitStatusBarPill
import erl.bilico.feature.video.rememberStableStatusBarHeightPx
import erl.bilico.feature.video.resolveSplitStatusBarAccent
import erl.bilico.platform.LocalScreenConfig
import erl.bilico.ui.NavState
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.ui.components.SectionTitle
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.ChipTab
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Ok
import io.github.suqi8.coui.kmp.icon.extended.Play
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class SplitLayoutEditorTab(val index: Int, val label: String) {
    LANDSCAPE_VIDEO(0, "横屏视频"),
    PORTRAIT_VIDEO(1, "竖屏视频"),
    STATUS_BAR_PILL(2, "状态栏胶囊"),
}

/**
 * 分栏布局统一编辑页：
 * 含「横屏视频」「竖屏视频」「状态栏胶囊」三个分页，上方提供带页面变换动效与右上角胶囊的实时预览。
 */
@Composable
internal fun LandscapeSplitLayoutSettingsScreen(
    container: AppContainer,
    nav: NavState,
) {
    val landscapeLayout by container.settings.landscapeSplitLayout.collectAsStateWithLifecycle()
    val portraitVideoLayout by container.settings.portraitVideoSplitLayout.collectAsStateWithLifecycle()
    val statusBarPill by container.settings.statusBarPill.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableStateOf(SplitLayoutEditorTab.LANDSCAPE_VIDEO) }

    val screenConfig = LocalScreenConfig.current
    val statusBarPx = rememberStableStatusBarHeightPx()
    val pillAccent = resolveSplitStatusBarAccent(COUITheme.colorScheme.primary)
    val realOverlayPath = remember { Path() }
    val realOverlaySize = remember { FloatArray(3) }

    val editingPortraitVideo = activeTab == SplitLayoutEditorTab.PORTRAIT_VIDEO
    val activeLayout = if (editingPortraitVideo) portraitVideoLayout else landscapeLayout
    val onSelectLayout: (LandscapeSplitLayout) -> Unit = { selected ->
        if (editingPortraitVideo) {
            container.settings.setPortraitVideoSplitLayout(selected)
        } else {
            container.settings.setLandscapeSplitLayout(selected)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                if (activeTab == SplitLayoutEditorTab.STATUS_BAR_PILL &&
                    screenConfig.isLandscape &&
                    statusBarPx > 0f
                ) {
                    drawSplitStatusBarPill(
                        pill = statusBarPill,
                        statusBarPx = statusBarPx,
                        color = pillAccent,
                        pathCache = realOverlayPath,
                        sizeCache = realOverlaySize,
                    )
                }
            },
    ) {
        SecondaryPage(title = "分栏布局", onBack = nav::pop) {
            item(key = "target-switcher") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SplitLayoutEditorTab.entries.forEach { tab ->
                        ChipTab(
                            label = tab.label,
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            backdrop = null,
                        )
                    }
                }
            }

            item(key = "live-preview") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("landscape_layout_preview_card"),
                    cornerRadius = CardDefaults.GroupCornerRadius,
                    insideMargin = PaddingValues(18.dp),
                    weight = CardDefaults.GroupWeight,
                ) {
                    LandscapeLayoutAnimatedPreview(
                        layout = activeLayout,
                        portraitVideo = editingPortraitVideo,
                        statusBarPill = statusBarPill,
                        forceLightRightPane = activeTab == SplitLayoutEditorTab.STATUS_BAR_PILL,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = when (activeTab) {
                            SplitLayoutEditorTab.LANDSCAPE_VIDEO ->
                                "横屏视频选择「左简介右评论」或「左固定摘要」可将简介移至视频下方并去掉上下黑条。"
                            SplitLayoutEditorTab.PORTRAIT_VIDEO ->
                                "竖屏视频若把简介放在下方，播放器下方剩余高度会偏短；希望视频占满左侧全高建议选择「左视频右详情」。"
                            SplitLayoutEditorTab.STATUS_BAR_PILL ->
                                "浅色横屏分栏下右上角胶囊用于衬托白色状态栏图标；横屏打开本页时，屏幕右上角也会同步实时预览。"
                        },
                        style = COUITheme.textStyles.footnote1,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }

            item(key = "editor-body") {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val forward = targetState.index >= initialState.index
                        val enterOffset = if (forward) { w: Int -> w / 6 } else { w: Int -> -w / 6 }
                        val exitOffset = if (forward) { w: Int -> -w / 8 } else { w: Int -> w / 8 }
                        (fadeIn(tween(240, easing = ColorOSMoveEase)) +
                            slideInHorizontally(tween(260, easing = ColorOSMoveEase), enterOffset))
                            .togetherWith(
                                fadeOut(tween(150)) +
                                    slideOutHorizontally(tween(180), exitOffset),
                            )
                    },
                    label = "layoutEditorBody",
                ) { tab ->
                    when (tab) {
                        SplitLayoutEditorTab.LANDSCAPE_VIDEO,
                        SplitLayoutEditorTab.PORTRAIT_VIDEO,
                        -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SectionTitle(
                                    if (tab == SplitLayoutEditorTab.PORTRAIT_VIDEO) {
                                        "竖屏视频分栏排布"
                                    } else {
                                        "横屏视频分栏排布"
                                    },
                                )
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("landscape_layout_options_card"),
                                    cornerRadius = CardDefaults.GroupCornerRadius,
                                    insideMargin = PaddingValues(0.dp),
                                    weight = CardDefaults.GroupWeight,
                                ) {
                                    val entries = LandscapeSplitLayout.entries
                                    entries.forEachIndexed { index, option ->
                                        val pos = when (index) {
                                            0 -> CardListPosition.Head
                                            entries.lastIndex -> CardListPosition.Tail
                                            else -> CardListPosition.Middle
                                        }
                                        val selected = activeLayout == option
                                        BasicComponent(
                                            title = option.label,
                                            summary = layoutOptionDescription(option),
                                            onClick = { onSelectLayout(option) },
                                            modifier = Modifier.testTag("landscape_layout_option_${option.name.lowercase()}"),
                                            cardListPosition = pos,
                                            endActions = {
                                                LayoutRadioBadge(
                                                    selected = selected,
                                                    modifier = Modifier.align(Alignment.CenterVertically),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        SplitLayoutEditorTab.STATUS_BAR_PILL -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SectionTitle("状态栏胶囊调节")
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
                                            container.settings.setStatusBarPill(
                                                container.settings.statusBarPill.value,
                                                persist = true,
                                            )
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
                                            container.settings.setStatusBarPill(
                                                container.settings.statusBarPill.value,
                                                persist = true,
                                            )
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
                                            container.settings.setStatusBarPill(
                                                container.settings.statusBarPill.value,
                                                persist = true,
                                            )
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
                                            container.settings.setStatusBarPill(
                                                container.settings.statusBarPill.value,
                                                persist = true,
                                            )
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
                                            container.settings.setStatusBarPill(
                                                container.settings.statusBarPill.value,
                                                persist = true,
                                            )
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
                        }
                    }
                }
            }

            item(key = "bottom-space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun layoutOptionDescription(layout: LandscapeSplitLayout): String = when (layout) {
    LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT ->
        "视频固定左上角，下方完整简介与推荐向上滚动；右侧常驻评论区（无标签切换）"
    LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS ->
        "左侧固定核心简介、标签与卡片操作栏；右侧先显示「选集」或「推荐」，再显示「评论」"
    LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL ->
        "最初经典排布：左侧整列全高播放视频，右侧切换「简介」与「评论」"
}

@Composable
private fun LayoutRadioBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = COUITheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) scheme.primary else Color.Transparent,
        animationSpec = tween(200),
    )
    val border by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.onSurfaceSecondary.copy(alpha = 0.35f),
        animationSpec = tween(200),
    )
    Box(
        modifier = modifier
            .padding(start = 8.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.5.dp, border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = COUIIcons.Ok,
                contentDescription = "已选中",
                tint = scheme.onPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun LandscapeLayoutAnimatedPreview(
    layout: LandscapeSplitLayout,
    portraitVideo: Boolean,
    statusBarPill: StatusBarPillSettings,
    forceLightRightPane: Boolean,
) {
    val scheme = COUITheme.colorScheme
    val isDark = if (forceLightRightPane) false else scheme.background.luminance() < 0.5f
    val previewPageBg = if (isDark) Color(0xFF0E1014) else Color(0xFFF0F1F2)
    val previewCardBg = if (isDark) Color(0xFF1C1F26) else Color.White
    val previewMuted = if (isDark) Color(0xFF323743) else Color(0xFFD8DCE4)
    val previewDivider = if (isDark) Color(0xFF282D37) else Color(0xFFE3E6EC)
    val previewTextColor = if (isDark) Color(0xFFF0F2F5) else Color(0xFF15171A)
    val previewSecondaryColor = if (isDark) Color(0xFF9EA5B2) else Color(0xFF68707A)
    val pillAccent = resolveSplitStatusBarAccent(scheme.primary)

    val targetPlayerHeightFraction = when {
        layout == LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL -> 1f
        portraitVideo -> 0.70f
        else -> 0.54f
    }
    val playerHeightFraction by animateFloatAsState(
        targetValue = targetPlayerHeightFraction,
        animationSpec = tween(LAYOUT_PREVIEW_ANIM_MS, easing = ColorOSMoveEase),
    )
    val belowAlpha by animateFloatAsState(
        targetValue = if (layout == LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL) 0f else 1f,
        animationSpec = tween(LAYOUT_PREVIEW_FADE_MS, easing = ColorOSMoveEase),
    )
    val videoFrameAspect by animateFloatAsState(
        targetValue = if (portraitVideo) 9f / 16f else 16f / 9f,
        animationSpec = tween(LAYOUT_PREVIEW_ANIM_MS, easing = ColorOSMoveEase),
    )

    val previewPillPath = remember { Path() }
    val previewPillSize = remember { FloatArray(3) }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 336.dp)
                .aspectRatio(16f / 10f)
                .clip(SquircleShape(14.dp))
                .background(previewPageBg)
                .border(1.5.dp, previewDivider, SquircleShape(14.dp)),
        ) {
            val totalW = maxWidth
            val totalH = maxHeight
            val leftW = totalW * 0.58f
            val rightW = totalW - leftW
            val playerH = totalH * playerHeightFraction
            val belowH = (totalH - playerH).coerceAtLeast(0.dp)
            val statusBarH = 22.dp
            val pillScale = (rightW.value / 420f).coerceIn(0.45f, 0.78f)
            val density = LocalDensity.current
            val statusBarPx = with(density) { statusBarH.toPx() }
            val scaledPill = StatusBarPillSettings(
                widthDp = statusBarPill.widthDp * pillScale,
                heightDp = statusBarPill.heightDp * pillScale,
                cornerRadiusDp = statusBarPill.cornerRadiusDp * pillScale,
                endInsetDp = statusBarPill.endInsetDp * pillScale,
                topOffsetDp = statusBarPill.topOffsetDp * pillScale,
            )

            // 左侧：顶部播放器（动画调整高度）+ 下方简介（带舒适上下边距）
            Box(
                modifier = Modifier
                    .width(leftW)
                    .height(totalH)
                    .clipToBounds(),
            ) {
                if (belowAlpha > 0.01f && belowH > 1.dp) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, playerH.roundToPx()) }
                            .width(leftW)
                            .height(belowH)
                            .alpha(belowAlpha)
                            .clipToBounds()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        AnimatedContent(
                            targetState = layout,
                            transitionSpec = {
                                (fadeIn(tween(240, easing = ColorOSMoveEase)) +
                                    slideInVertically(tween(260, easing = ColorOSMoveEase)) { it / 6 })
                                    .togetherWith(fadeOut(tween(140)))
                            },
                            label = "previewLeftBelow",
                        ) { target ->
                            when (target) {
                                LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT -> PreviewLeftInfoScroll(
                                    cardBg = previewCardBg,
                                    muted = previewMuted,
                                    accent = scheme.primary,
                                    compact = portraitVideo,
                                )

                                LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS -> PreviewLeftSummaryCard(
                                    cardBg = previewCardBg,
                                    muted = previewMuted,
                                    accent = scheme.primary,
                                    compact = portraitVideo,
                                )

                                LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL -> Unit
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(leftW)
                        .height(playerH)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    val stageGradient = Brush.linearGradient(
                        listOf(Color(0xFF21364C), Color(0xFF101722), Color(0xFF26182E)),
                    )
                    Box(
                        modifier = Modifier
                            .then(
                                if (portraitVideo) {
                                    Modifier.fillMaxHeight().aspectRatio(videoFrameAspect, matchHeightConstraintsFirst = true)
                                } else {
                                    Modifier.fillMaxWidth().aspectRatio(videoFrameAspect)
                                },
                            )
                            .background(stageGradient),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = COUIIcons.Play,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.38f)
                                    .fillMaxHeight()
                                    .background(scheme.primary),
                            )
                        }
                    }
                }
            }

            // 右侧栏：状态栏留白 + 页签栏 + 对应内容区（留足上下边距）
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(rightW)
                    .height(totalH)
                    .background(previewPageBg)
                    .border(width = 0.5.dp, color = previewDivider, shape = SquircleShape(0.dp))
                    .drawBehind {
                        if (!isDark || forceLightRightPane) {
                            drawSplitStatusBarPill(
                                pill = scaledPill,
                                statusBarPx = statusBarPx,
                                color = pillAccent,
                                pathCache = previewPillPath,
                                sizeCache = previewPillSize,
                            )
                        }
                    },
            ) {
                Spacer(Modifier.height(statusBarH))

                PreviewRightTopBar(
                    layout = layout,
                    cardBg = previewCardBg,
                    muted = previewMuted,
                    textColor = previewTextColor,
                    secondaryColor = previewSecondaryColor,
                    dividerColor = previewDivider,
                )

                AnimatedContent(
                    targetState = layout,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    transitionSpec = {
                        val forward = targetState.code >= initialState.code
                        val enterOffset = if (forward) { w: Int -> w / 5 } else { w: Int -> -w / 5 }
                        val exitOffset = if (forward) { w: Int -> -w / 6 } else { w: Int -> w / 6 }
                        (fadeIn(tween(260, easing = ColorOSMoveEase)) +
                            slideInHorizontally(tween(280, easing = ColorOSMoveEase), enterOffset))
                            .togetherWith(
                                fadeOut(tween(160)) +
                                    slideOutHorizontally(tween(200), exitOffset),
                            )
                    },
                    label = "previewRightBody",
                ) { target ->
                    when (target) {
                        LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT -> PreviewCommentsSkeleton(
                            cardBg = previewCardBg,
                            muted = previewMuted,
                            accent = scheme.primary,
                        )

                        LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS -> PreviewSelectionOrRecommendSkeleton(
                            cardBg = previewCardBg,
                            muted = previewMuted,
                            accent = scheme.primary,
                        )

                        LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL -> PreviewFullDetailSkeleton(
                            cardBg = previewCardBg,
                            muted = previewMuted,
                            accent = scheme.primary,
                        )
                    }
                }
            }

            // 顶层模拟状态栏：左上时间 + 右上角状态图标（衬在强调色胶囊上方）
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(statusBarH)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "19:50",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Row(
                    modifier = Modifier.padding(end = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 模拟 WiFi 与电池图标固定在右上角，胶囊位置调节时可直观看到相对对齐效果。
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                    Box(
                        modifier = Modifier
                            .width(13.dp)
                            .height(7.dp)
                            .border(1.dp, Color.White, SquircleShape(2.dp))
                            .padding(1.5.dp),
                    ) {
                        Box(Modifier.fillMaxWidth(0.75f).fillMaxHeight().background(Color.White))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRightTopBar(
    layout: LandscapeSplitLayout,
    cardBg: Color,
    muted: Color,
    textColor: Color,
    secondaryColor: Color,
    dividerColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = layout,
            transitionSpec = {
                fadeIn(tween(220, easing = ColorOSMoveEase))
                    .togetherWith(fadeOut(tween(140)))
            },
            modifier = Modifier.weight(1f),
            label = "previewTabBar",
        ) { target ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (target) {
                    LandscapeSplitLayout.LEFT_INFO_RIGHT_COMMENT -> {
                        PreviewTabPill("评论", active = true, cardBg, textColor, secondaryColor)
                    }
                    LandscapeSplitLayout.LEFT_SUMMARY_RIGHT_TABS -> {
                        PreviewTabPill("选集", active = true, cardBg, textColor, secondaryColor)
                        PreviewTabPill("评论", active = false, cardBg, textColor, secondaryColor)
                    }
                    LandscapeSplitLayout.LEFT_PLAYER_RIGHT_DETAIL -> {
                        PreviewTabPill("简介", active = true, cardBg, textColor, secondaryColor)
                        PreviewTabPill("评论", active = false, cardBg, textColor, secondaryColor)
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(16.dp)
                .clip(CircleShape)
                .background(muted.copy(alpha = 0.55f)),
        )
    }
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(dividerColor))
}

@Composable
private fun PreviewTabPill(
    label: String,
    active: Boolean,
    cardBg: Color,
    textColor: Color,
    secondaryColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) cardBg else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 2.5.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) textColor else secondaryColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PreviewLeftInfoScroll(
    cardBg: Color,
    muted: Color,
    accent: Color,
    compact: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
    ) {
        PreviewUpHeaderRow(muted = muted, accent = accent)
        Box(Modifier.fillMaxWidth(0.86f).height(8.dp).clip(CircleShape).background(muted))
        if (!compact) {
            Box(Modifier.fillMaxWidth(0.65f).height(5.dp).clip(CircleShape).background(muted.copy(alpha = 0.65f)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(5) {
                Box(Modifier.weight(1f).height(14.dp).clip(SquircleShape(4.dp)).background(cardBg))
            }
        }
        if (!compact) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(SquircleShape(6.dp))
                    .background(cardBg)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(muted))
            }
        }
    }
}

@Composable
private fun PreviewLeftSummaryCard(
    cardBg: Color,
    muted: Color,
    accent: Color,
    compact: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
            PreviewUpHeaderRow(muted = muted, accent = accent)
            Box(Modifier.fillMaxWidth(0.88f).height(8.dp).clip(CircleShape).background(muted))
            if (!compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) {
                        Box(Modifier.width(24.dp).height(10.dp).clip(SquircleShape(4.dp)).background(cardBg))
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SquircleShape(8.dp))
                .background(cardBg)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(5) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (it == 0) accent.copy(alpha = 0.8f) else muted))
            }
        }
    }
}

@Composable
private fun PreviewUpHeaderRow(muted: Color, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(accent.copy(alpha = 0.65f)))
            Box(Modifier.width(42.dp).height(6.dp).clip(CircleShape).background(muted))
        }
        Box(Modifier.width(22.dp).height(10.dp).clip(CircleShape).background(accent))
    }
}

@Composable
private fun PreviewCommentsSkeleton(cardBg: Color, muted: Color, accent: Color) {
    Box(Modifier.fillMaxSize()) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            repeat(3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SquircleShape(8.dp))
                        .background(cardBg)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(muted))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.width(38.dp).height(5.dp).clip(CircleShape).background(muted))
                        Box(Modifier.fillMaxWidth(0.9f).height(5.dp).clip(CircleShape).background(muted.copy(alpha = 0.65f)))
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(18.dp)
                .clip(CircleShape)
                .background(accent),
        )
    }
}

@Composable
private fun PreviewSelectionOrRecommendSkeleton(cardBg: Color, muted: Color, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SquircleShape(8.dp))
                .background(cardBg)
                .padding(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.width(28.dp).height(11.dp).clip(SquircleShape(4.dp)).background(accent.copy(alpha = 0.28f)))
                Box(Modifier.width(28.dp).height(11.dp).clip(SquircleShape(4.dp)).background(muted.copy(alpha = 0.6f)))
            }
        }
        repeat(2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SquircleShape(8.dp))
                    .background(cardBg)
                    .padding(7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.width(36.dp).height(22.dp).clip(SquircleShape(4.dp)).background(muted))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth(0.9f).height(5.dp).clip(CircleShape).background(muted))
                    Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(muted.copy(alpha = 0.65f)))
                }
            }
        }
    }
}

@Composable
private fun PreviewFullDetailSkeleton(cardBg: Color, muted: Color, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        PreviewUpHeaderRow(muted = muted, accent = accent)
        Box(Modifier.fillMaxWidth(0.85f).height(7.dp).clip(CircleShape).background(muted))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SquircleShape(8.dp))
                .background(cardBg)
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(5) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(muted))
            }
        }
        repeat(2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SquircleShape(8.dp))
                    .background(cardBg)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.width(34.dp).height(20.dp).clip(SquircleShape(4.dp)).background(muted))
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(muted))
            }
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

private const val LAYOUT_PREVIEW_ANIM_MS = 340
private const val LAYOUT_PREVIEW_FADE_MS = 220
