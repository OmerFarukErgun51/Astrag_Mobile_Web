package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberWeatherFetcher(onResult: (WeatherInfo?) -> Unit): () -> Unit {
    return remember {
        {
            onResult(WeatherInfo("İstanbul", 24.5, "☀️ Açık"))
        }
    }
}

@Composable
actual fun rememberDeviceLocationOn(): Boolean {
    return true
}

@Composable
actual fun rememberOpenLocationSettings(): () -> Unit {
    return remember { {} }
}
