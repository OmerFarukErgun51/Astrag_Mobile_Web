package com.astrag.mobile.web.presentation.dashboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

@Composable
actual fun rememberWeatherFetcher(onResult: (WeatherInfo?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) scope.launch { fetchWeather(context, onResult) }
        else onResult(null) // izin verilmedi
    }

    return {
        if (hasLocationPermission(context)) {
            scope.launch { fetchWeather(context, onResult) }
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

private suspend fun fetchWeather(context: Context, onResult: (WeatherInfo?) -> Unit) {
    val info = withContext(Dispatchers.IO) {
        try {
            val loc = getLastKnownLocation(context) ?: return@withContext null
            val lat = loc.latitude
            val lon = loc.longitude
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"
            val json = httpGet(url) ?: return@withContext null
            val current = JSONObject(json).getJSONObject("current")
            val temp = current.getDouble("temperature_2m")
            val code = current.getInt("weather_code")
            WeatherInfo(
                city = reverseGeocodeCity(context, lat, lon),
                temperatureC = temp,
                description = weatherCodeToTr(code)
            )
        } catch (e: Exception) {
            null
        }
    }
    withContext(Dispatchers.Main) { onResult(info) }
}

@SuppressLint("MissingPermission")
private fun getLastKnownLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    var best: Location? = null
    for (p in providers) {
        try {
            val l = lm.getLastKnownLocation(p) ?: continue
            if (best == null || l.time > best.time) best = l
        } catch (e: SecurityException) {
            // izin/providers erişilemedi — sonrakini dene
        }
    }
    return best
}

private fun httpGet(urlStr: String): String? {
    return try {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4000
            readTimeout = 4000
        }
        if (conn.responseCode == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) {
        null
    }
}

private fun reverseGeocodeCity(context: Context, lat: Double, lon: Double): String {
    return try {
        @Suppress("DEPRECATION")
        val list = Geocoder(context, Locale("tr")).getFromLocation(lat, lon, 1)
        list?.firstOrNull()?.let { it.subAdminArea ?: it.adminArea ?: it.locality } ?: "Konumunuz"
    } catch (e: Exception) {
        "Konumunuz"
    }
}

/** WMO hava durumu kodunu Türkçe açıklama + emojiye çevirir. */
private fun weatherCodeToTr(code: Int): String = when (code) {
    0 -> "☀️ Açık"
    1, 2 -> "🌤️ Az bulutlu"
    3 -> "☁️ Bulutlu"
    45, 48 -> "🌫️ Sisli"
    in 51..57 -> "🌦️ Çisenti"
    in 61..67 -> "🌧️ Yağmurlu"
    in 71..77 -> "❄️ Karlı"
    in 80..82 -> "🌧️ Sağanak"
    in 85..86 -> "🌨️ Kar sağanağı"
    in 95..99 -> "⛈️ Gök gürültülü"
    else -> "🌡️ Güncel"
}
