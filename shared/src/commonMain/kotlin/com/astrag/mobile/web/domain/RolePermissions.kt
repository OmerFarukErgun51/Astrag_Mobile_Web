package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.User

/**
 * Rol tabanlı yetki kuralları — tek kaynak.
 *
 * Hiyerarşi (büyük sayı = daha yetkili):
 *   yönetici(5) > İK(4) > mühendis(3) > formen(2) > işçi(1) > atanmadı(0)
 *
 * Genel kural: bir kullanıcı yalnızca KENDİNDEN DÜŞÜK seviyedekileri görür/yönetir.
 * Yönetici kayıtları ise Çalışanlar listesinde HİÇ KİMSEYE gösterilmez (Firestore'da durur).
 */
/** Rolün ekranda gösterilecek adı (Türkçe/İngilizce). Ham "manager" yerine "Yönetici" vb. */
fun roleDisplayName(role: String, lang: String = "tr"): String = when (role) {
    "boss" -> if (lang == "en") "Director" else "Müdür"
    "manager" -> if (lang == "en") "Manager" else "Yönetici"
    "hr" -> if (lang == "en") "HR" else "İK"
    "engineer" -> if (lang == "en") "Engineer" else "Mühendis"
    "foreman" -> if (lang == "en") "Foreman" else "Formen"
    "worker" -> if (lang == "en") "Worker" else "İşçi"
    else -> if (lang == "en") "Unassigned" else "Atanmadı"
}

private fun roleLevel(role: String): Int = when (role) {
    "boss" -> 6 // Müdür: en üst — yöneticileri de yönetir
    "manager" -> 5
    "hr" -> 4
    "engineer" -> 3
    "foreman" -> 2
    "worker" -> 1
    else -> 0 // atanmadı / onay bekliyor
}

/** Çalışanlar sekmesini görebilen roller. */
fun canManageWorkers(role: String): Boolean =
    role == "boss" || role == "manager" || role == "hr" || role == "engineer"

/** Onay verebilen roller (sekmeyi görenlerle aynı). */
fun canApproveWorkers(role: String): Boolean = canManageWorkers(role)

/** Silme yetkisi olan roller (yönetici, İK ve mühendis silebilir). */
fun canDeleteWorkers(role: String): Boolean = canManageWorkers(role)

/**
 * Bir kullanıcının onay/atama sırasında verebileceği roller.
 * - Yönetici: hepsi
 * - İK: mühendise kadar (işçi, formen, mühendis)
 * - Mühendis: işçi, formen
 */
fun assignableRolesFor(role: String): List<String> = when (role) {
    "boss" -> listOf("worker", "foreman", "engineer", "hr", "manager") // Müdür yönetici atayabilir
    "manager" -> listOf("worker", "foreman", "engineer", "hr") // Yönetici, yönetici ATAYAMAZ
    "hr" -> listOf("worker", "foreman", "engineer")
    "engineer" -> listOf("worker", "foreman")
    else -> emptyList()
}

/** İzinlerde ekip izinlerini + takvimi görebilen/onaylayabilen roller. */
fun canManageLeaves(role: String): Boolean =
    role == "boss" || role == "manager" || role == "hr" || role == "engineer"

/** İzin takvimini görebilen roller (ekip izinlerini görenlerle aynı). */
fun canSeeLeaveCalendar(role: String): Boolean = canManageLeaves(role)

/**
 * viewer, requesterRole seviyeli bir izin talebini yönetebilir (görür + onay/ret) mi?
 * Yalnız yetkili roller ve yalnız KENDİNDEN DÜŞÜK seviyedeki talepler.
 * (Kendi talebini görme mantığı çağıran tarafta ayrıca eklenir.)
 */
fun canManageLeaveOf(viewerRole: String, requesterRole: String): Boolean =
    canManageLeaves(viewerRole) && roleLevel(requesterRole) < roleLevel(viewerRole)

/**
 * İzin ONAY/RET yetkisi (kesin matris — görünürlükten ayrı):
 *  - Yönetici: herkesi onaylar (işçi, formen, mühendis, İK).
 *  - İK: işçi, formen, mühendis (İK'yı ve yöneticiyi DEĞİL).
 *  - Mühendis: işçi, formen (başka mühendisi DEĞİL).
 *  - İK iznini yalnız yönetici onaylayabilir.
 * Kendi talebini kimse onaylayamaz (çağıran taraf ayrıca kendi talebini hariç tutar).
 */
fun canApproveLeaveOf(viewerRole: String, requesterRole: String): Boolean = when (viewerRole) {
    "boss" -> requesterRole == "worker" || requesterRole == "foreman" ||
        requesterRole == "engineer" || requesterRole == "hr" || requesterRole == "manager"
    "manager" -> requesterRole == "worker" || requesterRole == "foreman" ||
        requesterRole == "engineer" || requesterRole == "hr"
    "hr" -> requesterRole == "worker" || requesterRole == "foreman" || requesterRole == "engineer"
    "engineer" -> requesterRole == "worker" || requesterRole == "foreman"
    else -> false
}

/**
 * Onaylı bir izni ÜST makam iptal edip (reddedip) edemeyeceği:
 * kendinden düşük seviyeli birinin onayını bozabilir.
 *  - Yönetici: İK ve mühendisin onaylarını iptal edebilir.
 *  - İK: mühendisin onayını iptal edebilir.
 *  - Mühendis: kimseninkini iptal edemez.
 */
fun canOverrideApproval(viewerRole: String, approverRole: String): Boolean {
    // Onaylayan bilinmiyorsa (eski kayıt) iptal yok — aynı rütbe koruması güvenli tarafta kalsın.
    if (approverRole.isBlank()) return false
    // Yalnız KESİN üst rütbe iptal edebilir; aynı rütbe (mühendis↔mühendis) karışamaz.
    return roleLevel(viewerRole) > roleLevel(approverRole)
}

/**
 * İzin GÖRÜNÜRLÜĞÜ (kesin matris — onay/ret yetkisinden ayrı):
 *  - İşçi / Formen: yalnız KENDİ izinleri.
 *  - Mühendis: kendi + işçi + formen (başka mühendisi GÖRMEZ).
 *  - İK: kendi + mühendis + formen + işçi.
 *  - Yönetici: TÜM kullanıcıların izinleri.
 * Kendi talebi her zaman görünür (isOwn).
 */
fun canSeeLeaveOf(viewerRole: String, requesterRole: String, isOwn: Boolean): Boolean {
    if (isOwn) return true
    return when (viewerRole) {
        "boss" -> true
        "manager" -> true
        "hr" -> requesterRole == "engineer" || requesterRole == "foreman" || requesterRole == "worker"
        "engineer" -> requesterRole == "foreman" || requesterRole == "worker"
        else -> false // işçi / formen: yalnız kendi
    }
}

/**
 * Çalışanlar listesinde bir kullanıcının görebileceği kişiler:
 * - Yönetici kayıtları asla gösterilmez (herkese gizli).
 * - Onay bekleyenler (rolü atanmamış) tüm yetkili rollere görünür.
 * - Aksi halde yalnızca kendinden düşük seviyedekiler görünür.
 */
fun visiblePeopleFor(viewer: User, people: List<User>): List<User> {
    val viewerLevel = roleLevel(viewer.role)
    return people.filter { p ->
        if (p.role == "boss") return@filter false // Müdür herkese gizli
        // Yönetici yalnız Müdür'e görünür (diğerlerine gizli).
        if (p.role == "manager" && viewer.role != "boss") return@filter false
        val isPending = p.workspaceStatus == "pending" || p.role.isBlank()
        isPending || roleLevel(p.role) < viewerLevel
    }
}
