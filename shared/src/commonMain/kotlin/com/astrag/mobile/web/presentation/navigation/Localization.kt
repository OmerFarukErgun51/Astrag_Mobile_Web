package com.astrag.mobile.web.presentation.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

expect suspend fun translateText(text: String, targetLang: String): String

object Localization {
    // Dinamik olarak doldurulacak çeviri tablosu (Compose State)
    private var translationMap by mutableStateOf(mapOf<String, String>())

    // Aynı metin için mükerrer ağ istekleri atılmasını önlemek için istek kuyruğu
    private val pendingRequests = mutableSetOf<String>()

    private val scope = CoroutineScope(Dispatchers.Default)

    /**
     * Yerelleştirme Fonksiyonu
     * Türkçe metin alır, eğer dil "en" ise arka planda Google Translate'e sorup
     * tamamlandığında ekranı otomatik günceller.
     */
    fun t(text: String, lang: String): String {
        if (lang == "tr" || text.isEmpty()) {
            return text
        }

        // Önbellekte çeviri varsa anında döndür (0 ms gecikme)
        val translated = translationMap[text]
        if (translated != null) {
            return translated
        }

        // Çeviri henüz yapılmamışsa ve sıraya alınmamışsa arka planda başlat
        if (!pendingRequests.contains(text)) {
            pendingRequests.add(text)
            scope.launch {
                try {
                    val result = translateText(text, "en")
                    // Compose state ve kuyruk güncellemelerini Main Thread'de güvenli şekilde yapıyoruz
                    withContext(Dispatchers.Main) {
                        translationMap = translationMap + (text to result)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        pendingRequests.remove(text)
                    }
                }
            }
        }

        // Çeviri tamamlanana kadar orijinal Türkçe metni ekranda göster (UI donmaz)
        return text
    }

    // Gerekirse dışarıdan manuel önbellekleme desteği
    fun cacheTranslation(original: String, translated: String) {
        translationMap = translationMap + (original to translated)
    }
}