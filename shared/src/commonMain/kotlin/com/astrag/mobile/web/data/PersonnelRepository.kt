package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.*

/** Observers return an unsubscribe function so navigating away releases every listener. */
class PersonnelRepository(
    val observeEmployees: (User, (List<Employee>) -> Unit, (String) -> Unit) -> (() -> Unit),
    val saveEmployee: (Employee, (Boolean, String?) -> Unit) -> Unit,
    val observeHistory: (String, (List<EmployeeHistoryEntry>) -> Unit, (String) -> Unit) -> (() -> Unit),
    val observeDocuments: (String, (List<PersonnelDocument>) -> Unit, (String) -> Unit) -> (() -> Unit),
    val uploadDocument: (Employee, DocumentDraft, SelectedPdf, (Float) -> Unit, (Boolean, String?) -> Unit) -> Unit,
    val finishDocumentUpload: (PersonnelDocument, (Boolean, String?) -> Unit) -> Unit,
    val archiveDocument: (PersonnelDocument, Boolean, (Boolean, String?) -> Unit) -> Unit,
    val openDocument: (PersonnelDocument, (Boolean, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberPersonnelRepository(): PersonnelRepository
