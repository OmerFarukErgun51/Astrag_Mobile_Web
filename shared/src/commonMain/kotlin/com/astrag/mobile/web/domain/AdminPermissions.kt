package com.astrag.mobile.web.domain

/**
 * Admin panelinin rol seçim listesinde gösterilen roller, rütbe sırasına göre
 * (düşükten yükseğe). Admin, RolePermissions.assignableRolesFor'un rütbe kısıtına
 * tabi DEĞİLDİR — bu listedeki herhangi bir role herhangi bir kullanıcıyı atayabilir.
 */
val ALL_ROLES = listOf("foreman", "engineer", "hr", "manager", "boss")

/**
 * Bir admin, BAŞKA bir kullanıcının admin yetkisini her zaman açıp kapatabilir.
 * KENDİ admin yetkisini asla kapatamaz — yanlışlıkla sistemde admin'siz kalmayı
 * önler (bkz. spec "Admin Yetkisi Verme / Alma"). E-posta karşılaştırması
 * büyük/küçük harf duyarsız (Firestore doküman kimlikleri lowercase tutulur).
 */
fun canRevokeAdminOf(actorEmail: String, targetEmail: String, primaryAdminEmail: String): Boolean =
    actorEmail.equals(primaryAdminEmail, ignoreCase = true) &&
    !targetEmail.equals(primaryAdminEmail, ignoreCase = true)

/**
 * Admin yetkisi sadece belirli rollere (Müdür, Yönetici, İK, Mühendis) verilebilir.
 * Formen ve İşçi rollerine admin yetkisi verilemez.
 */
fun canGiveAdminTo(role: String): Boolean =
    role in setOf("boss", "manager", "hr", "engineer")

/**
 * Bakım modu bir bitiş zamanıyla (epoch ms) açılmışsa, o an geçince bakım fiilen sona
 * ermiş sayılır. Sunucu tarafı zamanlayıcı olmadığından her istemci bunu kendi anlık
 * saatiyle hesaplar. untilMillis <= 0 süresiz demektir (elle kapatılana kadar sürer).
 */
fun isMaintenanceEffectivelyActive(active: Boolean, untilMillis: Long, nowMillis: Long): Boolean =
    active && (untilMillis <= 0L || nowMillis < untilMillis)
