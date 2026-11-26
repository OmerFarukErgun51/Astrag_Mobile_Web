package com.astrag.mobile.web.data

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.astrag.mobile.web.domain.employeeValidationError
import com.astrag.mobile.web.domain.personnelWorkspaceIds
import com.astrag.mobile.web.domain.personnelErrorMessage
import com.astrag.mobile.web.domain.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageException
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PERSONNEL = "Personeller"
private const val DOCUMENTS = "Belgeler"

private fun Exception.personnelMessage(fallback: String): String {
    val code = when (this) {
        is FirebaseFirestoreException -> this.code.name
        is StorageException -> when (errorCode) {
            StorageException.ERROR_NOT_AUTHORIZED -> "NOT_AUTHORIZED"
            StorageException.ERROR_NOT_AUTHENTICATED -> "NOT_AUTHENTICATED"
            StorageException.ERROR_OBJECT_NOT_FOUND -> "OBJECT_NOT_FOUND"
            StorageException.ERROR_QUOTA_EXCEEDED -> "QUOTA_EXCEEDED"
            StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> "RETRY_LIMIT_EXCEEDED"
            StorageException.ERROR_CANCELED -> "CANCELED"
            else -> "UNKNOWN"
        }
        is java.io.IOException -> "NETWORK"
        else -> cause?.let { return (it as? Exception)?.personnelMessage(fallback) ?: fallback } ?: "UNKNOWN"
    }
    Log.w("Personnel", "Personnel operation failed: $code")
    return personnelErrorMessage(code, fallback)
}

private fun DocumentSnapshot.employee() = Employee(
    id = id, name = getString("name").orEmpty(), surname = getString("surname").orEmpty(),
    jobTitle = getString("jobTitle").orEmpty(), phone = getString("phone").orEmpty(),
    hireDate = getString("hireDate").orEmpty(), workspaceId = getString("workspaceId").orEmpty(),
    birthDate = getString("birthDate").orEmpty(),
    workspaceIds = (get("workspaceIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
    foremanEmail = getString("foremanEmail").orEmpty(), archived = getBoolean("archived") ?: false,
    createdBy = getString("createdBy").orEmpty(), createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
    updatedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
)

private fun DocumentSnapshot.personnelDocument(employeeId: String): PersonnelDocument? {
    val path = getString("storagePath") ?: return null
    return PersonnelDocument(
        id = id, employeeId = employeeId, groupId = getString("groupId") ?: id,
        previousVersionId = getString("previousVersionId").orEmpty(), title = getString("title").orEmpty(),
        category = getString("category").orEmpty(), documentDate = getString("documentDate").orEmpty(),
        expiresOn = getString("expiresOn").orEmpty(), storagePath = path,
        fileName = getString("fileName").orEmpty(), sizeBytes = getLong("sizeBytes") ?: 0L,
        uploadedBy = getString("uploadedBy").orEmpty(), createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        status = getString("status") ?: "uploading", archived = getBoolean("archived") ?: false
    )
}

@Composable
actual fun rememberPersonnelRepository(): PersonnelRepository {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val db = FirebaseFirestore.getInstance()
        val storage = FirebaseStorage.getInstance()
        fun actor() = FirebaseAuth.getInstance().currentUser?.email?.lowercase().orEmpty()
        fun documentRef(document: PersonnelDocument) = db.collection(PERSONNEL).document(document.employeeId)
            .collection(DOCUMENTS).document(document.id)

        PersonnelRepository(
            observeEmployees = { user, onResult, onError ->
                val listeners = mutableListOf<ListenerRegistration>()
                val rows = mutableMapOf<String, List<Employee>>()
                val scopes = if (user.role == "boss") listOf("*") else personnelWorkspaceIds(user).toList()
                if (scopes.isEmpty() || user.role !in setOf("boss", "manager", "hr", "engineer", "foreman")) {
                    onResult(emptyList())
                } else scopes.flatMap { scope ->
                    if (scope == "*") listOf("*" to db.collection(PERSONNEL)) else listOf(
                        "legacy:$scope" to db.collection(PERSONNEL).whereEqualTo("workspaceId", scope),
                        "multi:$scope" to db.collection(PERSONNEL).whereArrayContains("workspaceIds", scope)
                    )
                }.forEach { (scope, scopedQuery) ->
                    var query: Query = scopedQuery
                    if (user.role == "foreman") query = query.whereEqualTo("foremanEmail", user.email.lowercase())
                    listeners += query.addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            rows.remove(scope)
                            onResult(rows.values.flatten().distinctBy { it.id })
                            onError(error.personnelMessage("İşçi kayıtları alınamadı. Yeniden deneyin."))
                        } else {
                            rows[scope] = snapshot?.documents?.map { it.employee() }.orEmpty()
                            onResult(rows.values.flatten().distinctBy { it.id }.sortedBy { it.fullName.lowercase() })
                        }
                    }
                }
                val stop: () -> Unit = { listeners.forEach { it.remove() } }
                stop
            },
            saveEmployee = save@{ employee, done ->
                val error = employeeValidationError(employee, SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date()))
                if (error != null || actor().isBlank()) {
                    done(false, error ?: "Oturum açın.")
                    return@save
                }
                val email = actor()
                val reference = if (employee.id.isBlank()) db.collection(PERSONNEL).document()
                    else db.collection(PERSONNEL).document(employee.id)
                val historyRef = reference.collection("Gecmis").document()
                fun recordData(previous: DocumentSnapshot?) = mapOf(
                    "name" to employee.name.trim(), "surname" to employee.surname.trim(),
                    "jobTitle" to employee.jobTitle.trim(), "phone" to employee.phone.trim(),
                    "hireDate" to employee.hireDate, "birthDate" to employee.birthDate, "workspaceId" to employee.workspaceId,
                    "workspaceIds" to employee.assignedWorkspaceIds,
                    "foremanEmail" to employee.foremanEmail.lowercase(), "archived" to employee.archived,
                    "createdBy" to (previous?.getString("createdBy") ?: email),
                    "createdAt" to (previous?.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedBy" to email, "updatedAt" to FieldValue.serverTimestamp(), "lastEventId" to historyRef.id
                )
                fun historyData(previous: DocumentSnapshot?) = mapOf(
                    "actorEmail" to email, "createdAt" to FieldValue.serverTimestamp(),
                    "action" to if (previous == null) "created" else "updated",
                    "workspaceId" to employee.workspaceId,
                    "workspaceIds" to employee.assignedWorkspaceIds,
                    "foremanEmail" to employee.foremanEmail.lowercase(), "archived" to employee.archived,
                    "previousWorkspaceId" to previous?.getString("workspaceId").orEmpty(),
                    "previousWorkspaceIds" to previous?.employee()?.assignedWorkspaceIds.orEmpty(),
                    "previousForemanEmail" to previous?.getString("foremanEmail").orEmpty()
                )
                // A new record cannot be read before it exists: its workspace is not yet known
                // to read rules. Create it and its history together without a preliminary read.
                if (employee.id.isBlank()) {
                    db.batch().apply {
                        set(reference, recordData(null))
                        set(historyRef, historyData(null))
                    }.commit().addOnSuccessListener { done(true, null) }
                        .addOnFailureListener { done(false, it.personnelMessage("İşçi kaydı oluşturulamadı. Yeniden deneyin.")) }
                    return@save
                }
                db.runTransaction { transaction ->
                    val previous = transaction.get(reference)
                    check(previous.exists()) { "Personel kaydı bulunamadı." }
                    transaction.set(reference, recordData(previous))
                    transaction.set(historyRef, historyData(previous))
                }.addOnSuccessListener { done(true, null) }
                    .addOnFailureListener { done(false, it.personnelMessage("İşçi kaydı güncellenemedi. Yeniden deneyin.")) }
            },
            observeHistory = { employeeId, onResult, onError ->
                val listener = db.collection(PERSONNEL).document(employeeId).collection("Gecmis")
                    .orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            onResult(emptyList()); onError(error.personnelMessage("İşlem geçmişi alınamadı. Yeniden deneyin."))
                        } else onResult(snapshot?.documents?.map { document ->
                            EmployeeHistoryEntry(document.id, document.getString("actorEmail").orEmpty(),
                                document.getString("action").orEmpty(), document.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                                document.getString("workspaceId").orEmpty(), document.getString("foremanEmail").orEmpty(),
                                document.getString("previousWorkspaceId").orEmpty(), document.getString("previousForemanEmail").orEmpty(),
                                document.getBoolean("archived") ?: false,
                                (document.get("workspaceIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                                (document.get("previousWorkspaceIds") as? List<*>)?.filterIsInstance<String>().orEmpty())
                        }.orEmpty())
                    }
                val stop: () -> Unit = { listener.remove() }
                stop
            },
            observeDocuments = { employeeId, onResult, onError ->
                val listener = db.collection(PERSONNEL).document(employeeId).collection(DOCUMENTS)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            onResult(emptyList())
                            onError(error.personnelMessage("Belgeler alınamadı. Yeniden deneyin."))
                        } else onResult(snapshot?.documents?.mapNotNull { it.personnelDocument(employeeId) }
                            ?.sortedWith(compareByDescending<PersonnelDocument> { it.createdAt }.thenByDescending { it.id }).orEmpty())
                    }
                val stop: () -> Unit = { listener.remove() }
                stop
            },
            uploadDocument = upload@{ employee, draft, pdf, progress, done ->
                val localFile = File(pdf.localPath)
                if (actor().isBlank() || !localFile.isFile || pdf.sizeBytes !in 1..MAX_PERSONNEL_PDF_BYTES || localFile.length() != pdf.sizeBytes) {
                    done(false, "PDF bulunamadı veya 10 MB sınırını aşıyor. Dosyayı yeniden seçin.")
                    return@upload
                }
                val ref = db.collection(PERSONNEL).document(employee.id).collection(DOCUMENTS).document()
                val path = "$PERSONNEL/${employee.id}/$DOCUMENTS/${ref.id}.pdf"
                val email = actor()
                val fields = mapOf(
                    "employeeId" to employee.id, "groupId" to draft.groupId.ifBlank { ref.id },
                    "previousVersionId" to draft.previousVersionId,
                    "title" to draft.title.trim(), "category" to draft.category,
                    "documentDate" to draft.documentDate, "expiresOn" to draft.expiresOn,
                    "storagePath" to path, "fileName" to pdf.fileName, "sizeBytes" to pdf.sizeBytes,
                    "uploadedBy" to email, "createdAt" to FieldValue.serverTimestamp(),
                    "status" to "uploading", "archived" to false
                )
                ref.set(fields).addOnSuccessListener {
                    val metadata = StorageMetadata.Builder().setContentType("application/pdf").build()
                    storage.reference.child(path).putFile(Uri.fromFile(localFile), metadata)
                        .addOnProgressListener { snap ->
                            progress(if (snap.totalByteCount > 0) snap.bytesTransferred.toFloat() / snap.totalByteCount else 0f)
                        }.addOnSuccessListener {
                            ref.update("status", "ready")
                                .addOnSuccessListener { localFile.delete(); done(true, null) }
                                .addOnFailureListener { done(false, "PDF yüklendi ancak kayıt tamamlanamadı. Belgedeki Tamamla düğmesini kullanın.") }
                        }.addOnFailureListener { uploadError ->
                            ref.update("status", "failed")
                            done(false, uploadError.personnelMessage("PDF yüklenemedi. Yeniden deneyin."))
                        }
                }.addOnFailureListener { done(false, it.personnelMessage("Belge kaydı oluşturulamadı. Yeniden deneyin.")) }
            },
            finishDocumentUpload = { document, done ->
                storage.reference.child(document.storagePath).metadata.addOnSuccessListener { metadata ->
                    if (metadata.sizeBytes != document.sizeBytes || metadata.contentType != "application/pdf") {
                        done(false, "PDF boyutu veya türü kayıtla uyuşmuyor.")
                    } else documentRef(document).update("status", "ready")
                        .addOnSuccessListener { done(true, null) }.addOnFailureListener { done(false, it.personnelMessage("Belge kaydı tamamlanamadı. Yeniden deneyin.")) }
                }.addOnFailureListener { done(false, it.personnelMessage("Yüklenmiş PDF doğrulanamadı. Yeniden deneyin.")) }
            },
            archiveDocument = { document, archived, done ->
                documentRef(document).update(mapOf("archived" to archived, "archivedBy" to actor(), "archivedAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { done(true, null) }.addOnFailureListener { done(false, it.personnelMessage("Belgenin arşiv durumu değiştirilemedi.")) }
            },
            openDocument = { document, done ->
                val requestedBy = actor()
                val directory = File(context.cacheDir, "personnel-pdfs").apply { mkdirs() }
                val target = File(directory, "${document.employeeId}-${document.id}.pdf")
                // Always authorize a fresh Storage read, including when a previous local copy exists.
                storage.reference.child(document.storagePath).getFile(target)
                    .addOnSuccessListener {
                        try {
                            check(requestedBy.isNotBlank() && actor() == requestedBy) { "Oturum değişti. PDF'yi tekrar açın." }
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                            done(true, null)
                        } catch (_: android.content.ActivityNotFoundException) {
                            done(false, "PDF açmak için telefona bir PDF görüntüleyici yükleyin.")
                        } catch (error: Exception) { done(false, error.personnelMessage("PDF açılamadı. Oturumunuzu kontrol edip yeniden deneyin.")) }
                    }.addOnFailureListener { target.delete(); done(false, it.personnelMessage("PDF açılamadı. Yeniden deneyin.")) }
            }
        )
    }
}
