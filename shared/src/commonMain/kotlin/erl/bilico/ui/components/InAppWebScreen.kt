package erl.bilico.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.PlatformBackHandler
import erl.bilico.platform.RichBiliWebView
import erl.bilico.platform.openExternalUrl
import erl.bilico.platform.platformMobileWebUserAgent
import erl.bilico.platform.rememberBiliWebViewController
import erl.bilico.ui.NavState
import erl.bilico.ui.PinnedBarDensity
import erl.bilico.ui.pageContainerColor
import erl.bilico.ui.pinnedHeight
import io.github.suqi8.coui.kmp.basic.HighlightedIconButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarDefaults
import io.github.suqi8.coui.kmp.basic.couiTopAppBarActionItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.line.OpenInBrowser
import io.github.suqi8.coui.kmp.icon.line.WebRefresh
import io.github.suqi8.coui.kmp.theme.COUITheme

private val IN_APP_COOKIE_DOMAINS = listOf(
    "https://www.bilibili.com",
    "https://m.bilibili.com",
    "https://t.bilibili.com",
    "https://api.bilibili.com",
    "https://api.live.bilibili.com",
    "https://passport.bilibili.com",
    "https://mall.bilibili.com",
    "https://live.bilibili.com",
    "https://space.bilibili.com",
    "https://member.bilibili.com",
    "https://message.bilibili.com",
)

/** 通用应用内 H5 WebView 页面：自动同步 B 站登录 Cookie，支持互动抽奖、活动网页链接等直接访问。 */
@Composable
fun InAppWebScreen(
    container: AppContainer,
    nav: NavState,
    url: String,
    defaultTitle: String = "网页",
) {
    val context = LocalPlatformContext.current
    val controller = rememberBiliWebViewController()
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember(url, defaultTitle) { mutableStateOf(defaultTitle.ifBlank { "网页" }) }
    var currentUrl by remember(url) { mutableStateOf(url) }

    PlatformBackHandler {
        if (!controller.goBack()) nav.pop()
    }

    val pageColor = pageContainerColor()
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val initialCookies = remember(url, container.session.mid(), container.session.csrf()) {
        container.session.webCookies()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topBarHeight)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (progress in 1..99) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(COUITheme.colorScheme.dividerLine),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress / 100f)
                            .background(COUITheme.colorScheme.primary),
                    )
                }
            }
            RichBiliWebView(
                url = url,
                initialCookies = initialCookies,
                cookieDomains = IN_APP_COOKIE_DOMAINS,
                userAgent = platformMobileWebUserAgent,
                controller = controller,
                onProgressChanged = { progress = it },
                onTitleChanged = { title ->
                    if (title.isNotBlank() && !title.startsWith("http") && !title.contains("bilibili.com/")) {
                        pageTitle = title
                    }
                },
                onUrlChanged = { nextUrl ->
                    if (nextUrl.isNotBlank()) currentUrl = nextUrl
                },
                onCloseRequest = { nav.pop() },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }

        PinnedBarDensity {
            SmallTopAppBar(
                title = pageTitle,
                modifier = Modifier.align(Alignment.TopCenter),
                color = pageColor,
                showDivider = true,
                navigationIcon = {
                    BackIconButton {
                        if (!controller.goBack()) nav.pop()
                    }
                },
                actions = {
                    HighlightedIconButton(
                        onClick = { controller.reload() },
                        modifier = Modifier.couiTopAppBarActionItem(),
                    ) {
                        Icon(
                            imageVector = COUIIcons.Line.WebRefresh,
                            contentDescription = "刷新",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    HighlightedIconButton(
                        onClick = {
                            val target = controller.currentUrl?.takeIf { it.isNotBlank() } ?: currentUrl
                            openExternalUrl(context, target)
                        },
                        modifier = Modifier.couiTopAppBarActionItem(),
                    ) {
                        Icon(
                            imageVector = COUIIcons.Line.OpenInBrowser,
                            contentDescription = "在浏览器中打开",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        }
    }
}
