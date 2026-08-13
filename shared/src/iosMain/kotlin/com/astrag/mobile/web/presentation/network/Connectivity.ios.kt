package com.astrag.mobile.web.presentation.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.Network.*
import platform.darwin.dispatch_get_main_queue

@Composable
actual fun rememberIsOnline(): Boolean {
    var isOnline by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        val monitor = nw_path_monitor_create()
        nw_path_monitor_set_update_handler(monitor) { path ->
            val status = nw_path_get_status(path)
            isOnline = status == nw_path_status_satisfied
        }
        nw_path_monitor_set_queue(monitor, dispatch_get_main_queue())
        nw_path_monitor_start(monitor)

        onDispose {
            nw_path_monitor_cancel(monitor)
        }
    }

    return isOnline
}
