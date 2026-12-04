@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.astrag.mobile.web.presentation.navigation

import com.astrag.mobile.web.platform.iosDownload
import kotlinx.coroutines.CancellationException
import platform.Foundation.*

actual suspend fun translateText(text: String, targetLang: String): String {
    if (text.isBlank() || targetLang !in setOf("tr", "en")) return text
    return try {
        val encoded = NSString.create(string = text).stringByAddingPercentEncodingWithAllowedCharacters(
            NSCharacterSet.alphanumericCharacterSet
        ) ?: return text
        val bytes = iosDownload("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded", 2L * 1024 * 1024)
        val data = NSString.create(string = bytes.decodeToString()).dataUsingEncoding(NSUTF8StringEncoding)!!
        val json = NSJSONSerialization.JSONObjectWithData(data, 0u, null) as? List<*>
        val parts = json?.firstOrNull() as? List<*>
        parts?.mapNotNull { (it as? List<*>)?.firstOrNull() as? String }?.joinToString("")?.ifBlank { text } ?: text
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        text
    }
}
