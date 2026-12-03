package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.User

/** workspaceId/workspaceIds/approvedWorkspaceIds alanlarının yeni değerleri (CSV alanlar, Firestore şemasıyla birebir). */
data class WorkspaceMembershipUpdate(
    val workspaceId: String,
    val workspaceIds: String,
    val approvedWorkspaceIds: String
)

private fun csvList(csv: String): List<String> = csv.split(",").filter { it.isNotBlank() }

/**
 * Kişi [workspaceId] şantiyesinde onay bekliyor mu? Genel workspaceStatus alanı yalnız kişinin
 * AKTİF şantiyesini anlatır; başka bir şantiyenin detayında o alana bakmak yanlış sonuç verir
 * (ör. A'da onaylı kişi B'de bekliyorken onay düğmesi hiç görünmüyordu).
 */
fun isPendingInWorkspace(user: User, workspaceId: String): Boolean =
    workspaceId in csvList(user.workspaceIds) && workspaceId !in csvList(user.approvedWorkspaceIds)

/**
 * Kullanıcı bir şantiyeye katılım isteği gönderdiğinde ya da bir yetkili onu onayladığında
 * workspaceId/workspaceIds/approvedWorkspaceIds alanlarının alacağı yeni değerleri hesaplar.
 * status == "approved" ise approvedWorkspaceIds'e de eklenir; "pending" ise yalnız workspaceIds'e
 * eklenir ve approved listesinden çıkarılır (yeniden onay bekliyor demektir).
 */
fun addWorkspaceReference(user: User, workspaceId: String, status: String): WorkspaceMembershipUpdate {
    val ids = csvList(user.workspaceIds).toMutableList()
    if (!ids.contains(workspaceId)) ids.add(workspaceId)

    val approved = csvList(user.approvedWorkspaceIds).toMutableList()
    if (status == "approved") {
        if (!approved.contains(workspaceId)) approved.add(workspaceId)
    } else if (status == "pending") {
        approved.remove(workspaceId)
    }

    return WorkspaceMembershipUpdate(
        workspaceId = workspaceId,
        workspaceIds = ids.distinct().joinToString(","),
        approvedWorkspaceIds = approved.distinct().joinToString(",")
    )
}

/**
 * Bir kullanıcı şantiyeden çıkarıldığında (kick) ya da şantiye tamamen silindiğinde
 * workspaceId/workspaceIds/approvedWorkspaceIds alanlarının alacağı yeni değerleri hesaplar.
 * Çıkarılan şantiye o an aktif şantiyesiyse, kalan onaylı şantiyelerden ilkine geçilir;
 * hiç kalmadıysa aktif şantiye boşa düşer (çağıran taraf status alanını ayrıca "" yapmalı).
 */
fun removeWorkspaceReference(user: User, workspaceId: String): WorkspaceMembershipUpdate {
    val ids = csvList(user.workspaceIds).filter { it != workspaceId }
    val approved = csvList(user.approvedWorkspaceIds).filter { it != workspaceId }
    val newActiveId = if (user.workspaceId == workspaceId) approved.firstOrNull() ?: "" else user.workspaceId
    return WorkspaceMembershipUpdate(
        workspaceId = newActiveId,
        workspaceIds = ids.joinToString(","),
        approvedWorkspaceIds = approved.joinToString(",")
    )
}

/** Kullanıcıyı bir şantiyeden "atılma nedeni"yle işaretler (kara liste). Aynı şantiye için tekrar çağrılırsa sebep güncellenir. */
fun applyWorkspaceBan(user: User, workspaceId: String, reason: String): User =
    user.copy(bannedWorkspaces = user.bannedWorkspaces + (workspaceId to reason))

/** Kullanıcının belirli bir şantiyeden daha önce atılıp atılmadığını ve varsa sebebini döner. */
fun banReasonFor(user: User, workspaceId: String): String? = user.bannedWorkspaces[workspaceId]

/**
 * Kullanıcının aktif şantiyesine EN SON onaylandığı an (epoch ms) — bundan ÖNCEKİ verileri
 * (izin, görev, canlı akış) kendi görünümünden gizlemek için kullanılır. Fiş arşivinde yetkili
 * rollerin geçmiş mali kayıtları okuyabilmesi ReceiptVisibility ile ayrıca belirlenir. Bir çalışan
 * şantiyeden atılıp tekrar katılınca bu değer YENİLENİR; böylece atılmadan önceki geçmişi
 * kendi ekranında görmez, ama diğer yetkililer (kendi eski katılım tarihleri daha eski
 * olduğu için) o veriyi görmeye devam eder. ROL AYRIMI YOK — Müdür dahil HERKES için
 * uygulanır (kullanıcı talebi: yeni katılan hiç kimse, hangi rolde olursa olsun, önceki
 * şantiye geçmişine erişemesin). Kayıt yoksa (workspaceJoinedAt'te bu şantiye için hiç
 * damga yok — ör. şantiyeyi kuran ilk kurucu, ya da eski/göç etmiş üyeler) 0 kabul edilir,
 * yani kısıtlama YOKTUR — bu, "hiç onay akışından geçmemiş" anlamına gelir, "kısıtlanmasın"
 * diye özel bir rol istisnası DEĞİLDİR.
 */
// Cihaz saati sapması + Firestore'un bekleyen yazımlarda "createdAt" için sunucu zaman damgası
// yerine YEREL saat TAHMİNİ kullanması (ServerTimestampBehavior.ESTIMATE) yüzünden, katılım anına
// çok yakın oluşturulan bir kayıt (ör. katıldıktan hemen sonra çekilen bir fiş fotoğrafı) kendi
// katılım damgasından birkaç saniye/dakika ÖNCEYMİŞ gibi görünüp yanlışlıkla gizlenebiliyordu.
private const val JOIN_CUTOFF_GRACE_MILLIS = 5 * 60 * 1000L // 5 dakika tolerans

fun workspaceJoinCutoff(user: User?): Long {
    if (user == null) return 0L
    val joinedAt = user.workspaceJoinedAt[user.workspaceId] ?: return 0L
    return (joinedAt - JOIN_CUTOFF_GRACE_MILLIS).coerceAtLeast(0L)
}
