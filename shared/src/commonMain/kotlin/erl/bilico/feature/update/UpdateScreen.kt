package erl.bilico.feature.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.ui.NavState
import erl.bilico.ui.components.ErrorState
import erl.bilico.ui.components.LoadingState
import erl.bilico.ui.components.SecondaryPage
import erl.bilico.update.AppUpdater
import erl.bilico.update.UpdateInfo
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
fun UpdateScreen(
    container: AppContainer,
    nav: NavState,
) {
    val context = LocalPlatformContext.current
    val current = remember { AppUpdater.currentVersion(context) }

    val acceptPrerelease by container.settings.acceptPrerelease.collectAsStateWithLifecycle()

    var releases by remember { mutableStateOf<List<UpdateInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload, acceptPrerelease) {
        error = null
        runCatching { AppUpdater.releases(container.updater.http, includePrerelease = acceptPrerelease) }
            .onSuccess { releases = it }
            .onFailure {
                releases = null
                error = it.message ?: "获取更新日志失败"
            }
    }

    SecondaryPage(
        title = "更新日志",
        onBack = nav::pop,
        actions = {
            HighlightedIconButton(
                onClick = { reload++ },
                modifier = Modifier.couiTopAppBarActionItem().testTag("update_reload"),
            ) {
                Icon(COUIIcons.Refresh, "刷新", Modifier.size(24.dp))
            }
        },
    ) {
        val list = releases
        when {
            error != null -> item(key = "error") {
                ErrorState(error!!) { reload++ }
            }

            list == null -> item(key = "loading") {
                LoadingState()
            }

            list.isEmpty() -> item(key = "empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = if (acceptPrerelease) {
                            "暂无已发布的版本记录"
                        } else {
                            "暂无正式版发布记录（可在设置中开启「接收预发布版本」）"
                        },
                        fontSize = 13.sp,
                        color = COUITheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }

            else -> items(list, key = { it.version }) { release ->
                ReleaseCard(
                    release = release,
                    isCurrent = release.version == current,
                    onPreview = { container.updater.previewUpdate(release) },
                )
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: UpdateInfo,
    isCurrent: Boolean,
    onPreview: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("changelog_${release.version}"),
        cornerRadius = CardDefaults.GroupCornerRadius,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        weight = CardDefaults.GroupWeight,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "v${release.version}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (isCurrent) Tag("当前版本")
                if (release.prerelease) Tag("预发布")
                Spacer(Modifier.weight(1f))
                Text(
                    release.publishedAt.take(10),
                    fontSize = 11.sp,
                    color = COUITheme.colorScheme.onSurfaceSecondary,
                )
            }
            if (release.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                MarkdownText(release.notes)
            }
            Spacer(Modifier.height(10.dp))
            TextButton(
                text = "预览更新弹窗",
                onClick = onPreview,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("changelog_preview_${release.version}"),
                colors = ButtonDefaults.textButtonColors(
                    textColor = COUITheme.colorScheme.primary,
                ),
            )
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = COUITheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp),
    )
}
