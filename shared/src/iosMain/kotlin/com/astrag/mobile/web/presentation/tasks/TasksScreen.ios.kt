@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.astrag.mobile.web.presentation.tasks

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.astrag.mobile.web.platform.iosDownload
import com.astrag.mobile.web.platform.toByteArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile

@Composable
actual fun TaskNetworkImage(url: String, modifier: Modifier) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        try {
            val bytes = if (url.startsWith("https://")) iosDownload(url) else withContext(Dispatchers.Default) {
                val path = if (url.startsWith("file://")) NSURL.URLWithString(url)?.path else url
                requireNotNull(path?.let { NSData.dataWithContentsOfFile(it) }).toByteArray()
            }
            bitmap = withContext(Dispatchers.Default) { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val image = bitmap
    if (image != null) {
        Image(bitmap = image, contentDescription = "Görev fotoğrafı", modifier = modifier, contentScale = ContentScale.Fit)
    } else Box(modifier, contentAlignment = Alignment.Center) {
        if (failed) Text("Görsel yüklenemedi") else CircularProgressIndicator()
    }
}
