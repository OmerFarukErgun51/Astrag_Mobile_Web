package com.astrag.mobile.web.presentation.tasks

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.astrag.mobile.web.presentation.loadIosPhoto

@Composable
actual fun TaskNetworkImage(url: String, modifier: Modifier) {
    val preview = produceState<Preview>(Preview.Loading, url) {
        value = Preview.Loading
        val image = loadIosPhoto(url)
        value = if (image == null) Preview.Unavailable else Preview.Ready(image)
    }.value

    when (preview) {
        is Preview.Ready -> Image(preview.image, "Görev fotoğrafı", modifier, contentScale = ContentScale.Fit)
        else -> Box(modifier.background(Color.LightGray), contentAlignment = Alignment.Center) {
            Text(if (preview == Preview.Loading) "Fotoğraf yükleniyor…" else "Fotoğraf açılamadı.")
        }
    }
}

private sealed interface Preview {
    data object Loading : Preview
    data object Unavailable : Preview
    data class Ready(val image: ImageBitmap) : Preview
}
