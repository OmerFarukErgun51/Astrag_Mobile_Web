package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.Project
import com.astrag.mobile.web.domain.model.ProgressUpdate

/**
 * Görev veri katmanı arayüzü.
 *
 * Firestore hiyerarşisi (gerçek iç içe klasör yapısı — isim kuralı değil):
 *   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}                                   ← PROJE belgesi
 *   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}/Kategoriler/{categoryId}           ← kategori belgesi
 *   /Şantiyeler/{workspaceId}/GörevKategorileri/{projectId}/Kategoriler/{categoryId}/Aktif|Tamamlanan/{taskId}
 *
 * [observeAllTasks] App.kt'deki bildirim motoru için TÜM projeler/kategorilerdeki görevleri
 * düz liste olarak dinler.
 */
class TasksRepository(
    // ── Proje işlemleri ─────────────────────────────────────────────────────
    // Dönüş değeri: dinleyiciyi durdurmak için çağrılacak fonksiyon (DisposableEffect'in
    // onDispose'unda kullanılır).
    val observeProjects: (workspaceId: String, onUpdate: (List<Project>) -> Unit) -> () -> Unit,
    val addProject: (workspaceId: String, name: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Projeyi VE altındaki TÜM kategorileri/görevlerini (kanıt/sohbet fotoğrafları dahil)
    // kalıcı olarak siler.
    val deleteProject: (workspaceId: String, projectId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val renameProject: (workspaceId: String, projectId: String, newName: String, onDone: (Boolean, String?) -> Unit) -> Unit,

    // ── Kategori işlemleri — bir PROJENİN Kategoriler alt-koleksiyonunda ────
    val observeCategories: (workspaceId: String, projectId: String, onUpdate: (List<TaskCategory>) -> Unit) -> () -> Unit,
    val addCategory: (workspaceId: String, projectId: String, name: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Kategoriyi VE altındaki TÜM görevlerini (Aktif+Tamamlanan, kanıt/sohbet fotoğrafları dahil)
    // kalıcı olarak siler — Firestore üst dokümanı silmek alt-koleksiyonu silmediği için görevler
    // yetim kalmasın diye açıkça temizlenir.
    val deleteCategory: (workspaceId: String, projectId: String, categoryId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val renameCategory: (workspaceId: String, projectId: String, categoryId: String, newName: String, onDone: (Boolean, String?) -> Unit) -> Unit,

    // ── Görev işlemleri — proje + kategori kapsamlı ──────────────────────────
    val observeTasks: (workspaceId: String, projectId: String, categoryId: String, onUpdate: (List<Task>) -> Unit) -> () -> Unit,

    /** Tüm proje/kategorilerdeki görevleri birleşik düz liste olarak dinler (bildirimler için). */
    val observeAllTasks: (workspaceId: String, onUpdate: (List<Task>) -> Unit) -> Unit,

    val saveTask: (workspaceId: String, projectId: String, categoryId: String, task: Task, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteTask: (workspaceId: String, projectId: String, categoryId: String, taskId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val uploadEvidencePhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim (rename'dan etkilenir)
        projectId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,      // görev belgesinin Aktif mi Tamamlanan altında mı olduğunu bulmak için
        localPath: String,
        subfolder: String, // "sorunlar" veya "tamamlanan_görevler"
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,
    val deleteEvidencePhoto: (
        workspaceId: String,
        projectId: String,
        categoryId: String,
        taskId: String,
        subfolder: String, // "sorunlar" veya "tamamlanan_görevler"
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,

    // İlerleme Günlüğü (progress feed / chat)
    // taskStatus: konuşma, görevin BULUNDUĞU yerin (Aktif ya da Tamamlanan) altında tutulur;
    // "completed" ise Tamamlanan/{taskId}/Mesajlar, aksi halde Aktif/{taskId}/Mesajlar okunur/yazılır.
    val observeProgressUpdates: (
        workspaceId: String,
        projectId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,
        onUpdate: (List<ProgressUpdate>) -> Unit
    ) -> () -> Unit,
    val addProgressUpdate: (
        workspaceId: String,
        projectId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,
        update: ProgressUpdate,
        senderRole: String, // gönderenin o anki rolü — Task.lastMessageByRole'e denormalize edilir (ADIM 8/5)
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    /** Firestore'un kendi kriptografik otomatik ID üreticisini kullanarak yeni bir sohbet
     *  mesajı için çakışmasız bir ID döndürür. Ağ bağlantısı gerekmez (yerelde üretilir) —
     *  offline kuyruklamada da güvenle kullanılabilir. Mesaj gönderilmeden ÖNCE çağrılır,
     *  böylece UI ve (fotoğraflı mesajlarda) arka plan yükleme kuyruğu aynı ID'yi paylaşır. */
    val newMessageId: (workspaceId: String, projectId: String, categoryId: String, taskId: String, taskStatus: String) -> String,
    /** Tamamlanan (ya da aktif) bir görevin TÜM konuşma mesajlarını siler — yalnız yetkili
     *  (yönetici/mühendis) çağırır; UI o yetkiyi kontrol eder. */
    val clearTaskConversation: (
        workspaceId: String,
        projectId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    val uploadProgressPhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim
        projectId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,      // mesaj belgesinin Aktif mi Tamamlanan altında mı olduğunu bulmak için
        messageId: String,       // repo.newMessageId(...) ile önceden üretilmiş mesaj ID'si
        localPath: String,
        onDone: (url: String?, error: String?) -> Unit
    ) -> Unit,

    /**
     * Bir kullanıcıyı şantiyedeki TÜM aktif (Aktif alt-koleksiyonundaki, tamamlanan değil)
     * görevlerden çıkarır — o kişi şantiyeden atılırken çağrılır. Tek atanan alanı (assigneeEmail)
     * eşleşiyorsa boşaltılır; çoklu atama listesindeyse (assignees) listeden çıkarılır. Görevde
     * kimse kalmazsa durum "pending"e (atanmamış/bekliyor) düşürülür, aksi halde diğer atananlarla
     * devam eder. onDone(kaç görev etkilendi, hata).
     */
    val unassignUserFromActiveTasks: (workspaceId: String, email: String, onDone: (Int, String?) -> Unit) -> Unit,

    // Kayıt anında bir yazma BAŞARISIZ olursa buraya (id -> hata mesajı) yazılır; başarılı bir
    // sonraki yazımda temizlenir. Firestore'a YAZILMAZ — yalnız bu cihazın son deneme sonucu
    // (ADIM 29 — kırmızı ünlem/senkron hatası rozeti için).
    val taskErrors: Map<String, String>,
    val messageErrors: Map<String, String>,
    /**
     * Var olan görevi günceller: yalnız [original]→[updated] arasında DEĞİŞEN alanlar yazılır,
     * böylece başka cihazların arada yaptığı değişiklikler ezilmez. Durum "completed" sınırını
     * geçerse görev, sohbetiyle birlikte Aktif↔Tamamlanan arasında taşınır. Varsayılan (kısmi
     * güncelleme desteği henüz olmayan platformlar için) eski tam kayıt davranışıdır.
     */
    val updateTask: (
        workspaceId: String,
        projectId: String,
        categoryId: String,
        original: Task,
        updated: Task,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit = { workspaceId, projectId, categoryId, _, updated, onDone ->
        saveTask(workspaceId, projectId, categoryId, updated, onDone)
    },
    // Şantiye bırakılınca / oturum kapanınca tüm-görevler dinleyicisini durdurur.
    val stopObservingAllTasks: () -> Unit = {}
)

@Composable
expect fun rememberTasksRepository(): TasksRepository
