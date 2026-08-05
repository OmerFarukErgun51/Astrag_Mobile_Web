package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.runtime.Composable

/** O anki hava durumu bilgisi. */
data class WeatherInfo(
    val city: String,
    val temperatureC: Double,
    val description: String // emoji + kısa açıklama, ör. "☀️ Açık"
)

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
