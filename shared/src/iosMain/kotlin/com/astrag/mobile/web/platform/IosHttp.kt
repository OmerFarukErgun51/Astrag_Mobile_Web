@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.astrag.mobile.web.platform

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.*
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { result ->
    if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
}

/** Native transport shared by images and translations. */
internal suspend fun iosDownload(url: String, maxBytes: Long = 20L * 1024 * 1024): ByteArray =
    suspendCancellableCoroutine { continuation ->
        val target = NSURL.URLWithString(url)
        if (target == null || target.scheme != "https") {
            continuation.resumeWithException(IllegalArgumentException("Geçersiz HTTPS adresi"))
            return@suspendCancellableCoroutine
        }
        val request = NSMutableURLRequest.requestWithURL(target).apply { timeoutInterval = 15.0 }
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (!continuation.isActive) return@dataTaskWithRequest
            val status = (response as? NSHTTPURLResponse)?.statusCode ?: 0
            if (error != null || data == null || status !in 200..299 || data.length.toLong() > maxBytes) {
                continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: "İndirme başarısız: $status"))
            } else continuation.resume(data.toByteArray())
        }
        continuation.invokeOnCancellation { task.cancel() }
        task.resume()
    }
