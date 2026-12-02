package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Match the existing iOS repository boundary without pretending data was saved to Firebase. */
@Composable
actual fun rememberPersonnelRepository(): PersonnelRepository = remember {
    val unsupported = "Personel ve PDF işlemleri bu iOS sürümünde henüz desteklenmiyor."
    IosRepositoryRegistry.personnelRepository ?: PersonnelRepository(
        observeEmployees = { _, _, onError -> onError(unsupported); {} },
        saveEmployee = { _, done -> done(false, unsupported) },
        observeHistory = { _, _, onError -> onError(unsupported); {} },
        observeDocuments = { _, _, onError -> onError(unsupported); {} },
        uploadDocument = { _, _, _, _, done -> done(false, unsupported) },
        finishDocumentUpload = { _, done -> done(false, unsupported) },
        archiveDocument = { _, _, done -> done(false, unsupported) },
        openDocument = { _, done -> done(false, unsupported) }
    )
}
