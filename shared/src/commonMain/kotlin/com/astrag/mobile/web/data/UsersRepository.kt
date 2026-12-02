package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.AdminAuditEntry
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Announcement

/**
 * Firestore 'users' koleksiyonu ile çalışan depo.
 * - saveUser: kaydı buluta yazar (doküman kimliği = e-posta).
 * - observeUsers: koleksiyonu canlı dinler, her değişimde güncel listeyi verir.
 * - setStatus: bir kullanıcının onay durumunu değiştirir ("pending"/"approved").
 */
class UsersRepository(
    val saveUser: (user: User, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Aktif şantiyedeki kullanıcıları dinler: /Şantiyeler/{workspaceId}/Kullanıcılar
    val observeUsers: (workspaceId: String, onUsers: (List<User>) -> Unit) -> Unit,
    // Global kullanıcı listesini dinler: /Kullanıcılar (giriş/kurucu tespiti için)
    val observeGlobalUsers: (onUsers: (List<User>) -> Unit) -> Unit,
    val setStatus: (email: String, status: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Onay: durumu "approved" yapar ve rolü atar (kayıt tarihi/kısa ID bozulmaz).
    // approverEmail: onaylayan yetkilinin e-postası — User.approvedByEmail[workspaceId]'e yazılır
    // (bkz. ADIM 8/2 "Çakışan Yetki Bildirimi").
    val approveUser: (email: String, role: String, approverEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    val deleteUser: (email: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Girişte TAZE (bulut) doğrulama: bellekteki liste bayat olabileceğinden, giriş/kayıt kararı
    // için kullanıcının dokümanını anlık okur. onResult(user, error):
    //  - error == null && user != null  → kayıt VAR (giriş)
    //  - error == null && user == null  → kayıt kesinlikle YOK (kaydol → onay bekler)
    //  - error != null                  → okuma başarısız (çağıran tarafta bilinen listeye düşülür)
    val getUser: (email: String, onResult: (User?, String?) -> Unit) -> Unit,
    // Hesap taşıma: mevcut profili (rol/onay/kısa ID/kayıt tarihi) yeni e-postaya taşır,
    // eski kaydı otomatik siler. newUser yeni e-posta ve yeni uid'i taşır.
    val migrateUser: (oldEmail: String, newUser: User, onDone: (Boolean, String?) -> Unit) -> Unit,
    val updateUserWorkspace: (email: String, workspaceId: String, status: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // reason boşsa yalnız çıkarma yapılır; doluysa kişi ayrıca bu şantiyeden "kara listeye" alınır
    // (bannedWorkspaces[workspaceId] = reason) → tekrar başvurunca onaylayana uyarı gösterilir.
    val removeUserFromWorkspace: (email: String, workspaceId: String, reason: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Çalışanlar ekranından TAM SİLME: kullanıcıyı üye olduğu TÜM şantiyelerin alt-koleksiyon
    // kayıtlarından çıkarır VE global /Kullanıcılar/{email} kaydını tamamen siler. Hesap izi kalmaz;
    // kişi tekrar girmek isterse sıfırdan kayıt olup davet koduyla onay bekler. reason doluysa,
    // silme gerekçesi ayrı bir kayıtta (bkz. getRemovalReason) saklanır — kişi tekrar başvurup
    // bir şantiyeye onaya düşünce, onaylayacak yetkili neden tamamen silindiğini görebilsin diye.
    val removeUserFromAllWorkspaces: (email: String, reason: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Bir e-postanın daha önce Çalışanlardan TAMAMEN silinip silinmediğini ve varsa gerekçesini okur.
    // Hiç silinmemişse veya okunamazsa null döner.
    val getRemovalReason: (email: String, onResult: (String?) -> Unit) -> Unit,
    // Buluttan ANLIK kontrol: sistemde en az bir "boss" (Müdür) var mı? Kurucu (founder) kararı
    // bellekteki (bayat olabilen) listeye değil, buna göre verilir → "herkes yönetici oluyor" biter.
    // Okuma başarısızsa güvenli taraf: true (var say) → kimse otomatik Müdür olmaz.
    val bossExists: (onResult: (Boolean) -> Unit) -> Unit,
    // Admin panelinden: bir kullanıcının rolünü, üye olduğu TÜM şantiye mirror'larıyla
    // birlikte atomik değiştirir. Rütbe kısıtı YOK (assignableRolesFor admin'e uygulanmaz).
    // adminEmail: işlemi yapan admin — audit log kaydına yazılır.
    val updateUserRole: (email: String, newRole: String, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Admin panelinden: bir kullanıcının isAdmin bayrağını açar/kapatır. Kendi kendine
    // kapatma repository seviyesinde de engellenir (bkz. canRevokeAdminOf).
    val setAdminStatus: (email: String, isAdmin: Boolean, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // adminAuditLog koleksiyonunu en yeniden eskiye dinler (ilk `limit` kayıt).
    val observeAuditLog: (limit: Int, onEntries: (List<AdminAuditEntry>) -> Unit) -> Unit,
    // Bakım modunu dinler: (aktif, mesaj, primaryAdminEmail, bitisZamani) -> Unit. bitisZamani epoch
    // ms'dir; 0 süresiz demektir. primaryAdminEmail alanı artık isPrimaryAdmin bayrağı lehine
    // kullanılmıyor ama geriye dönük uyumluluk için parametre olarak kalıyor.
    val observeMaintenanceMode: (onUpdate: (Boolean, String, String, Long) -> Unit) -> Unit,
    // Bakım modunu günceller. bitisZamani epoch ms; 0 = süresiz (elle kapatılana kadar).
    val setMaintenanceMode: (aktif: Boolean, mesaj: String, bitisZamani: Long, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Global duyuruları dinler
    val observeAnnouncements: (onUpdate: (List<Announcement>) -> Unit) -> Unit,
    // Global duyuru gönderir
    val sendAnnouncement: (title: String, message: String, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Çalışanın bir şantiyedeki engelini kaldırır (bannedWorkspaces map'inden siler)
    val unbanUser: (email: String, workspaceId: String, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Şantiyeye dışarıdan yönetici atar (sahipsiz şantiye kurtarma)
    val assignWorkspaceManager: (userEmail: String, workspaceId: String, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Ana admin devri (isPrimaryAdmin alanı tabanlı): kazanan kullanıcının isAdmin/isPrimaryAdmin
    // bayrakları sağlamlaştırılır (gerekirse primaryAdminSince damgalanır) ve devirle geçersiz kalan
    // eski ana admin(ler)in isPrimaryAdmin + isAdmin bayrakları alınır. İstemci kazanan/kaybedeni
    // canlı kullanıcı listesinden hesaplar; bu çağrı yazımları toplu (batch) uygular. İdempotent.
    val reconcilePrimaryAdmin: (winnerEmail: String, stampWinnerSince: Boolean, loserEmails: List<String>, actorEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Private device registration; empty email unregisters this installation on logout.
    val syncFcmToken: (email: String) -> Unit,
    // Çıkışta bu telefonun bildirim kaydını kaldırır ve İŞ BİTİNCE onDone'u çağırır. Kayıt silme
    // Firebase oturumu gerektirdiğinden oturum ancak bundan sonra kapatılmalı.
    val releasePushDevice: (onDone: () -> Unit) -> Unit = { onDone -> syncFcmToken(""); onDone() },
    // Kişiyi AÇIKÇA verilen şantiyede onaylar (approveUser kişinin o an aktif şantiyesini
    // kullanıyordu; yetkilinin baktığı şantiye farklıysa yanlış şantiye onaylanıyordu).
    val approveUserInWorkspace: (email: String, role: String, approverEmail: String, workspaceId: String, onDone: (Boolean, String?) -> Unit) -> Unit =
        { email, role, approverEmail, _, onDone -> approveUser(email, role, approverEmail, onDone) }
)

@Composable
expect fun rememberUsersRepository(): UsersRepository
