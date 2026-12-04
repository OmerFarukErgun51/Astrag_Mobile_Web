package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.runtime.Composable

/** O anki hava durumu bilgisi. */
data class WeatherInfo(
    val city: String,
    val temperatureC: Double,
    val description: String // emoji + kısa açıklama, ör. "☀️ Açık"
)

fun weatherCodeDescription(code: Int): String = when (code) {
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

/**
 * Konum iznini ister, cihazın konumunu alır ve o anki hava durumunu getirir
 * (Open-Meteo — ücretsiz, API anahtarı gerektirmez). translateText'teki gibi expect/actual.
 * Dönen lambda çağrılınca akış başlar; sonuç (izin verilmez/başarısız olursa null) [onResult] ile döner.
 */
@Composable
expect fun rememberWeatherFetcher(onResult: (WeatherInfo?) -> Unit): () -> Unit

/**
 * Cihazın konum servisinin (ana konum anahtarı) açık olup olmadığını reaktif döner.
 * Uygulama öne geldiğinde (ON_RESUME) yeniden kontrol edilir; kullanıcı ayarlardan
 * konumu kapatıp dönerse değer güncellenir.
 */
@Composable
expect fun rememberDeviceLocationOn(): Boolean

/**
 * Telefonun konum ayarları ekranını açan bir eylem döner. Kullanıcı "Konum Aç"a
 * basınca sistem konum ayarlarına yönlendirilir; oradan konumu açıp geri döndüğünde
 * [rememberDeviceLocationOn] güncellenir ve hava durumu otomatik getirilir.
 */
@Composable
expect fun rememberOpenLocationSettings(): () -> Unit
