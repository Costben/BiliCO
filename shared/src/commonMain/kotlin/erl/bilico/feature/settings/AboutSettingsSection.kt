package erl.bilico.feature.settings

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.openExternalUrl

internal fun aboutSettingsEntries(
    context: PlatformContext,
    versionName: String,
    onOpenAbout: () -> Unit,
): List<SettingsEntry> = listOf(
    SettingsEntry(
        id = "telegram_channel",
        title = "更新频道",
        summary = "https://t.me/coui_unofficial_release",
        keywords = "telegram tg 频道 更新 发布 channel release",
    ) { pos ->
        SettingsArrowRow(
            title = "更新频道",
            modifier = Modifier.testTag("settings_telegram_channel"),
            summary = "https://t.me/coui_unofficial_release",
            cardListPosition = pos,
            onClick = { openExternalUrl(context, "https://t.me/coui_unofficial_release") },
        )
    },
    SettingsEntry(
        id = "telegram_group",
        title = "讨论群",
        summary = "https://t.me/coui_unofficial",
        keywords = "telegram tg 讨论 群 交流 反馈 group chat",
    ) { pos ->
        SettingsArrowRow(
            title = "讨论群",
            modifier = Modifier.testTag("settings_telegram_group"),
            summary = "https://t.me/coui_unofficial",
            cardListPosition = pos,
            onClick = { openExternalUrl(context, "https://t.me/coui_unofficial") },
        )
    },
    SettingsEntry(
        id = "about",
        title = "关于 BiliCO",
        summary = "v$versionName",
        keywords = "开源 仓库 致谢 版本",
    ) { pos ->
        SettingsArrowRow(
            title = "关于 BiliCO",
            modifier = Modifier.testTag("settings_about"),
            summary = "v$versionName",
            cardListPosition = pos,
            onClick = onOpenAbout,
        )
    },
)
