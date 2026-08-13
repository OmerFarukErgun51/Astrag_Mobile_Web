package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.domain.model.Project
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
    // Dönüş değeri: dinleyiciyi durdurmak için çağrılacak fonksiyon (DisposableEffect'in
    // onDispose'unda kullanılır) — aksi halde her kategori/görev değişiminde eski dinleyici
    // asla kapanmayan bir Firestore bağlantısı olarak birikir (ADIM 11).
    val observeCategories: (workspaceId: String, onUpdate: (List<TaskCategory>) -> Unit) -> () -> Unit,
    val addCategory: (workspaceId: String, name: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteCategory: (workspaceId: String, categoryId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val renameCategory: (workspaceId: String, categoryId: String, newName: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Kategoriyi VE altındaki TÜM görevlerini (Aktif+Tamamlanan, kanıt/sohbet fotoğrafları dahil)
    // kalıcı olarak siler — deleteCategory'den farkı: görevler Firestore'da yetim KALMAZ.
    // Proje silme akışı (bkz. TasksScreen), projenin her kategorisi için bunu ayrı ayrı çağırır.
    val deleteCategoryWithTasks: (workspaceId: String, categoryId: String, onDone: (Boolean, String?) -> Unit) -> Unit,

    // Proje işlemleri — kategorilerden BAĞIMSIZ kalıcı kayıt (bkz. Project.kt): bir projenin
    // son kategorisi silinse bile proje listede kaybolmasın diye. TasksScreen, proje listesini
    // bu kayıtlarla kategori adlarından türetilen proje adlarının BİRLEŞİMİ olarak gösterir.
    val observeProjects: (workspaceId: String, onUpdate: (List<Project>) -> Unit) -> () -> Unit,
    val addProject: (workspaceId: String, name: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteProject: (workspaceId: String, projectId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val renameProject: (workspaceId: String, projectId: String, newName: String, onDone: (Boolean, String?) -> Unit) -> Unit,

    // Görev işlemleri — kategori kapsamlı
    val observeTasks: (workspaceId: String, categoryId: String, onUpdate: (List<Task>) -> Unit) -> () -> Unit,

    /** Tüm kategorilerdeki görevleri birleşik düz liste olarak dinler (bildirimler için). */
    val observeAllTasks: (workspaceId: String, onUpdate: (List<Task>) -> Unit) -> Unit,

    val saveTask: (workspaceId: String, categoryId: String, task: Task, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteTask: (workspaceId: String, categoryId: String, taskId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val uploadEvidencePhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim (rename’dan etkilenir)
        categoryId: String,
        taskId: String,
        taskStatus: String,      // görev belgesinin Aktif mi Tamamlanan altında mı olduğunu bulmak için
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
    // taskStatus: konuşma, görevin BULUNDUĞU yerin (Aktif ya da Tamamlanan) altında tutulur;
    // "completed" ise Tamamlanan/{taskId}/Mesajlar, aksi halde Aktif/{taskId}/Mesajlar okunur/yazılır.
    val observeProgressUpdates: (
        workspaceId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,
        onUpdate: (List<ProgressUpdate>) -> Unit
    ) -> () -> Unit,
    val addProgressUpdate: (
        workspaceId: String,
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
    val newMessageId: (workspaceId: String, categoryId: String, taskId: String, taskStatus: String) -> String,
    /** Tamamlanan (ya da aktif) bir görevin TÜM konuşma mesajlarını siler — yalnız yetkili
     *  (yönetici/mühendis) çağırır; UI o yetkiyi kontrol eder. */
    val clearTaskConversation: (
        workspaceId: String,
        categoryId: String,
        taskId: String,
        taskStatus: String,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    val uploadProgressPhoto: (
        workspaceId: String,
        workspaceName: String,   // Storage klasörü için görünür isim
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
    val messageErrors: Map<String, String>
)

@Composable
expect fun rememberTasksRepository(): TasksRepository
