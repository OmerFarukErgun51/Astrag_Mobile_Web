package com.astrag.mobile.web.presentation.workers

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.SelectedPdf

@Composable
actual fun rememberPersonnelPdfPicker(onSelected: (SelectedPdf) -> Unit, onError: (String) -> Unit): () -> Unit =
    { onError("PDF seçimi bu iOS sürümünde henüz desteklenmiyor.") }

actual fun discardPersonnelPdf(pdf: SelectedPdf) = Unit
