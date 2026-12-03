package com.astrag.mobile.web.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dataTaskWithURL
import kotlin.coroutines.resume

@OptIn(ExperimentalForeignApi::class)
internal suspend fun loadIosPhoto(path: String): ImageBitmap? {
    val url = NSURL.URLWithString(path)
    val data = when {
        path.startsWith("/") || url?.isFileURL() == true -> withContext(Dispatchers.Default) {
            val file = if (path.startsWith("/")) path else url?.path ?: return@withContext null
            NSData.dataWithContentsOfFile(file)
        }
        url != null && url.scheme in listOf("https", "http") -> suspendCancellableCoroutine<NSData?> { continuation ->
            val request = NSURLSession.sharedSession.dataTaskWithURL(url) { result, _, error ->
                continuation.resume(if (error == null) result else null)
            }
            continuation.invokeOnCancellation { request.cancel() }
            request.resume()
        }
        else -> null
    } ?: return null

    return withContext(Dispatchers.Default) {
        if (data.length == 0uL || data.length > Int.MAX_VALUE.toULong()) return@withContext null
        val bytes = data.bytes?.readBytes(data.length.toInt()) ?: return@withContext null
        runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
    }
}
