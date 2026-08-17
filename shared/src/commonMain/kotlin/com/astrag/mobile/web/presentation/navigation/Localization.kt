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
    // Dinamik olarak doldurulacak çeviri tablosu (Compose State). Anahtar "lang|metin" —
    // YALNIZ metne göre anahtarlamak KÖK NEDENdi: kullanıcı içeriği (görev başlığı vb.) hem
    // Türkçe hem İngilizce moda çevrilebilir hale gelince, aynı orijinal metnin farklı hedef
    // dillere ait iki ayrı çevirisi aynı anahtarı paylaşıp birbirinin üzerine yazardı.
    private var translationMap by mutableStateOf(mapOf<String, String>())

    // Aynı metin+dil için mükerrer ağ istekleri atılmasını önlemek için istek kuyruğu
    private val pendingRequests = mutableSetOf<String>()

    private val scope = CoroutineScope(Dispatchers.Default)

    private fun cacheKey(lang: String, text: String) = "$lang|$text"

    /**
     * Yerelleştirme Fonksiyonu — İKİ YÖNLÜ.
     * Metni verilen [lang]'a çevirir (kaynak dil otomatik algılanır, bkz. translateText).
     * Örn. Türkçe yazılmış bir görev başlığı lang="en" iken İngilizce'ye; İngilizce yazılmış bir
     * başlık lang="tr" iken Türkçe'ye çevrilir. Çeviri arka planda yapılıp önbelleğe alınır,
     * tamamlandığında ekran otomatik güncellenir.
     */
    fun t(text: String, lang: String): String {
        if (text.isEmpty()) {
            return text
        }

        val key = cacheKey(lang, text)

        // Önbellekte çeviri varsa anında döndür (0 ms gecikme)
        val translated = translationMap[key]
        if (translated != null) {
            return translated
        }

        // Çeviri henüz yapılmamışsa ve sıraya alınmamışsa arka planda başlat
        if (!pendingRequests.contains(key)) {
            pendingRequests.add(key)
            scope.launch {
                try {
                    val result = translateText(text, lang)
                    // Compose state ve kuyruk güncellemelerini Main Thread'de güvenli şekilde yapıyoruz
                    withContext(Dispatchers.Main) {
                        translationMap = translationMap + (key to result)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        pendingRequests.remove(key)
                    }
                }
            }
        }

        // Çeviri tamamlanana kadar orijinal metni ekranda göster (UI donmaz)
        return text
    }

    // Gerekirse dışarıdan manuel önbellekleme desteği
    fun cacheTranslation(original: String, lang: String, translated: String) {
        translationMap = translationMap + (cacheKey(lang, original) to translated)
    }
}