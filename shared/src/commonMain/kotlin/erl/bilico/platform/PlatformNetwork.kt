package erl.bilico.platform

import androidx.compose.runtime.Composable

/** 实时监听当前是否连接 Wi-Fi 或有线网络（用于流量敏感的自动播放等策略）。 */
@Composable
expect fun rememberIsWifiConnected(): Boolean
