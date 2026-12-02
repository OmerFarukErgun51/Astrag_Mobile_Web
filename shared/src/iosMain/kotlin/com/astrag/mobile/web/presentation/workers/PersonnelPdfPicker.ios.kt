package com.astrag.mobile.web.presentation.workers

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.SelectedPdf

object IosPersonnelPdfPicker {
    var pick: (((SelectedPdf) -> Unit, (String) -> Unit) -> Unit)? = null
    var discard: ((String) -> Unit)? = null
}

@Composable
actual fun rememberPersonnelPdfPicker(onSelected: (SelectedPdf) -> Unit, onError: (String) -> Unit): () -> Unit =
    {
        val pick = IosPersonnelPdfPicker.pick
        if (pick == null) onError("PDF seçici açılamadı.") else pick(onSelected, onError)
    }

actual fun discardPersonnelPdf(pdf: SelectedPdf) {
    IosPersonnelPdfPicker.discard?.invoke(pdf.localPath)
}
