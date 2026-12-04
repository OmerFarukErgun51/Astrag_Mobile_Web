package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.runtime.*
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidBecomeActiveNotification

object IosWeatherRegistry {
    var fetch: (((WeatherInfo?) -> Unit) -> Unit)? = null
    var locationEnabled: (() -> Boolean)? = null
    var openSettings: (() -> Unit)? = null
}

@Composable
actual fun rememberWeatherFetcher(onResult: (WeatherInfo?) -> Unit): () -> Unit {
    val currentResult = rememberUpdatedState(onResult)
    return remember {
        {
            val fetch = IosWeatherRegistry.fetch
            if (fetch == null) currentResult.value(null)
            else fetch { currentResult.value(it) }
        }
    }
}

@Composable
actual fun rememberDeviceLocationOn(): Boolean {
    var enabled by remember { mutableStateOf(IosWeatherRegistry.locationEnabled?.invoke() ?: false) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) {
            enabled = IosWeatherRegistry.locationEnabled?.invoke() ?: false
        }
        onDispose { center.removeObserver(observer) }
    }
    return enabled
}

@Composable
actual fun rememberOpenLocationSettings(): () -> Unit {
    return remember { { IosWeatherRegistry.openSettings?.invoke(); Unit } }
}
