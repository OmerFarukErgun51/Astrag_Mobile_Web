package com.astrag.mobile.web.presentation.workers

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.SelectedPdf

@Composable
expect fun rememberPersonnelPdfPicker(
    onSelected: (SelectedPdf) -> Unit,
    onError: (String) -> Unit
): () -> Unit

expect fun discardPersonnelPdf(pdf: SelectedPdf)
