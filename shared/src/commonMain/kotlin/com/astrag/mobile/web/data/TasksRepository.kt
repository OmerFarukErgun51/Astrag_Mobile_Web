package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.ProgressUpdate

/**
 * Görev veri katmanı arayüzü.
 *
 * Yeni Firestore hiyerarşisi:
 *   /Şantiyeler/{workspaceId}/GörevKategorileri/{categoryId}          ← kategori belgesi
 *   /Şantiyeler/{workspaceId}/GörevKategorileri/{categoryId}/Görevler ← görev alt koleksiyonu
 *
 * [observeAllTasks] App.kt'deki bildirim motoru için tüm kategorilerin görevlerini düz liste olarak dinler.
 */
class TasksRepository(
    // Kategori işlemleri
    val observeCategories: (workspaceId: String, onUpdate: (List<TaskCategory>) -> Unit) -> Unit,
    val addCategory: (workspaceId: String, name: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteCategory: (workspaceId: String, categoryId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val renameCategory: (workspaceId: String, categoryId: String, newName: String, onDone: (Boolean, String?) -> Unit) -> Unit,

    // Görev işlemleri — kategori kapsamlı
    val observeTasks: (workspaceId: String, categoryId: String, onUpdate: (List<Task>) -> Unit) -> Unit,

    /** Tüm kategorilerdeki görevleri birleşik düz liste olarak dinler (bildirimler için). */
    val observeAllTasks: (workspaceId: String, onUpdate: (List<Task>) -> Unit) -> Unit,

    val saveTask: (workspaceId: String, categoryId: String, task: Task, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteTask: (workspaceId: String, categoryId: String, taskId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val uploadEvidencePhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim (rename’dan etkilenir)
        categoryId: String,
        taskId: String,
        localPath: String,
        subfolder: String, // "sorunlar" veya "tamamlanan_görevler"
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,
    val deleteEvidencePhoto: (
        workspaceId: String,
        categoryId: String,
        taskId: String,
        subfolder: String, // "sorunlar" veya "tamamlanan_görevler"
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,

    // İlerleme Günlüğü (progress feed / chat)
    val observeProgressUpdates: (
        workspaceId: String,
        categoryId: String,
        taskId: String,
        onUpdate: (List<ProgressUpdate>) -> Unit
    ) -> Unit,
    val addProgressUpdate: (
        workspaceId: String,
        categoryId: String,
        taskId: String,
        update: ProgressUpdate,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    val uploadProgressPhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim
        categoryId: String,
        taskId: String,
        localPath: String,
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit
)

@Composable
expect fun rememberTasksRepository(): TasksRepository
