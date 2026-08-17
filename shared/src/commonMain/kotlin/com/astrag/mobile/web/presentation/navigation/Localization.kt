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

    // Türkçe'ye ÖZGÜ harfler (İngilizce'de hiç geçmez) — bir metnin muhtemelen ZATEN Türkçe
    // olduğunu ucuza/güvenle anlamak için kullanılır (bkz. tContent). KÖK NEDEN (kullanıcı
    // bildirimi: "Fişler" menü etiketi Türkçe moddayken "Balıklar"a döndü): Google'ın "sl=auto"
    // algılaması KISA/BELİRSİZ metinlerde (özellikle bir dilden kendi diline "çeviri" istendiğinde)
    // yanlış dil algılayıp gerçek bir kelimeyi TAMAMEN alakasız bir kelimeye çevirebiliyor. Bu
    // yüzden hedef dil zaten metnin göründüğü dilse, Google'a hiç SORULMAZ — metin öylece kalır.
    private val TURKISH_ONLY_CHARS = setOf('ı', 'İ', 'ğ', 'Ğ', 'ş', 'Ş', 'ç', 'Ç')
    private fun looksTurkish(text: String): Boolean = text.any { it in TURKISH_ONLY_CHARS }

    // Google'ın ücretsiz/resmi olmayan çeviri uç noktası KISA/BELİRSİZ Türkçe kelimelerde bazen
    // tamamen alakasız bir sonuç veriyor (kanıtlanmış örnek: "Fişler" -> "Fishes"/"Balıklar",
    // "fiş" kelimesi "fish" ile karıştırılıyor). Böyle BİLİNEN, tekrar tekrar yanlış çıkan sabit
    // arayüz etiketleri için canlı çeviriye hiç gitmeden doğru sonucu doğrudan döneriz.
    private val KNOWN_TRANSLATIONS = mapOf(
        ("en" to "Fişler") to "Receipts"
    )

    private fun translateAndCache(text: String, lang: String) {
        val key = cacheKey(lang, text)
        if (pendingRequests.contains(key)) return
        pendingRequests.add(key)
        scope.launch {
            try {
                val result = translateText(text, lang)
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

    /**
     * Yerelleştirme Fonksiyonu — SABİT ARAYÜZ METNİ için (butonlar, başlıklar, etiketler).
     * Bu projede sabit arayüz metinleri HER ZAMAN Türkçe yazılır; lang="tr" iken hiçbir ağ
     * isteği atılmadan metin olduğu gibi döner (tek yönlü: yalnız TR->EN). Kullanıcı içeriği
     * (görev başlığı, takvim notu gibi HER İKİ dilde de yazılmış olabilecek metinler) için
     * bunun yerine [tContent] kullanılır — ikisinin karıştırılması "Fişler"in "Balıklar"a
     * dönmesi gibi hatalara yol açar.
     */
    fun t(text: String, lang: String): String {
        if (lang == "tr" || text.isEmpty()) {
            return text
        }

        KNOWN_TRANSLATIONS[lang to text]?.let { return it }

        val key = cacheKey(lang, text)
        val translated = translationMap[key]
        if (translated != null) return translated

        translateAndCache(text, lang)
        return text
    }

    /**
     * Yerelleştirme Fonksiyonu — KULLANICI İÇERİĞİ için (görev başlığı/açıklaması, takvim notu
     * gibi kullanıcının Türkçe VEYA İngilizce yazmış olabileceği serbest metinler). İKİ YÖNLÜ:
     * metin zaten [lang] dilinde GÖRÜNÜYORSA (bkz. looksTurkish) hiç dokunulmaz; değilse arka
     * planda çevrilip önbelleğe alınır.
     */
    fun tContent(text: String, lang: String): String {
        if (text.isEmpty()) return text
        if (lang == "tr" && looksTurkish(text)) return text

        val key = cacheKey(lang, text)
        val translated = translationMap[key]
        if (translated != null) return translated

        translateAndCache(text, lang)
        return text
    }

    // Gerekirse dışarıdan manuel önbellekleme desteği
    fun cacheTranslation(original: String, lang: String, translated: String) {
        translationMap = translationMap + (cacheKey(lang, original) to translated)
    }
}