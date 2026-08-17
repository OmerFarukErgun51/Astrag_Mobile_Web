package com.astrag.mobile.web.presentation.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * JSON veya URL formatındaki Unicode kaçış dizilerini (\u0026 gibi) normal karakterlere dönüştürür.
 */
fun unescapeUnicode(str: String): String {
    val regex = """\\u([0-9a-fA-F]{4})""".toRegex()
    return regex.replace(str) { matchResult ->
        try {
            val hexVal = matchResult.groupValues[1]
            val charVal = hexVal.toInt(16).toChar()
            charVal.toString()
        } catch (e: Exception) {
            matchResult.value // Hata durumunda orijinali bırak
        }
    }
}

actual suspend fun translateText(text: String, targetLang: String): String = withContext(Dispatchers.IO) {
    if (text.isBlank()) return@withContext text

    try {
        val encoded = URLEncoder.encode(text, "UTF-8")
        // sl=auto: kaynak dil ARTIK sabit "tr" değil, Google otomatik algılar — İki yönlü çeviri
        // (TR->EN VE EN->TR) için gerekli. Metin zaten hedef dildeyse Google Translate bunu
        // tespit edip metni olduğu gibi (ya da eşdeğer haliyle) döner, zararsızdır.
        val urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 3000
        conn.readTimeout = 3000
        
        // Google APIs engellemesini aşmak için User-Agent
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
        
        if (conn.responseCode == 200) {
            val response = conn.inputStream.bufferedReader().use { it.readText() }
            // Parse: [[["translated_text","original_text",...]]]
            val regex = """^\[\[\["([^"]+)"""".toRegex()
            val match = regex.find(response)
            if (match != null) {
                var result = match.groupValues[1]
                
                // Unicode kaçış karakterlerini çöz (\u0026 -> &)
                result = unescapeUnicode(result)
                
                // JSON tırnak kaçışlarını çöz
                result = result.replace("\\\"", "\"")
                result = result.replace("\\'", "'")
                result = result.replace("\\\\", "\\")
                
                return@withContext result
            }
        }
        return@withContext text
    } catch (e: Exception) {
        e.printStackTrace()
        return@withContext text
    }
}
