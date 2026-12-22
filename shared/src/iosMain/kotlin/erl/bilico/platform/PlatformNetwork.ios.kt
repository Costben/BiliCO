package erl.bilico.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.Network.nw_interface_type_wifi
import platform.Network.nw_interface_type_wiredEthernet
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.Network.nw_path_uses_interface_type
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

@Composable
actual fun rememberIsWifiConnected(): Boolean {
    var isWifi by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val monitor = nw_path_monitor_create()
        val queue = dispatch_queue_create("erl.bilico.network.monitor", null)
        nw_path_monitor_set_update_handler(monitor) { path ->
            val satisfied = nw_path_get_status(path) == nw_path_status_satisfied
            val wifiOrEthernet = satisfied && (
                nw_path_uses_interface_type(path, nw_interface_type_wifi) ||
                    nw_path_uses_interface_type(path, nw_interface_type_wiredEthernet)
                )
            dispatch_async(dispatch_get_main_queue()) {
                isWifi = wifiOrEthernet
            }
        }
        nw_path_monitor_set_queue(monitor, queue)
        nw_path_monitor_start(monitor)
        onDispose {
            nw_path_monitor_cancel(monitor)
        }
    }
    return isWifi
}
