package com.astrag.mobile.web.domain.model

data class PersonnelDocument(
    val id: String,
    val employeeId: String,
    val groupId: String,
    val previousVersionId: String = "",
    val title: String,
    val category: String,
    val documentDate: String = "",
    val expiresOn: String = "",
    val storagePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val uploadedBy: String,
    val createdAt: Long = 0L,
    val status: String = "uploading",
    val archived: Boolean = false
)

data class DocumentDraft(
    val title: String,
    val category: String,
    val documentDate: String = "",
    val expiresOn: String = "",
    val groupId: String = "",
    val previousVersionId: String = ""
)

/** The platform owns this private temporary file; no shareable download URL is persisted. */
data class SelectedPdf(val localPath: String, val fileName: String, val sizeBytes: Long)

const val MAX_PERSONNEL_PDF_BYTES: Long = 10L * 1024 * 1024
val personnelDocumentCategories = listOf("İşe giriş", "Sözleşme", "Eğitim / Sertifika", "Sağlık", "İzin", "Diğer")
