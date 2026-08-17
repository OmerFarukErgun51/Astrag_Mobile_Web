package com.astrag.mobile.web.domain

/**
 * Admin panelinin rol seçim listesinde gösterilen roller, rütbe sırasına göre
 * (düşükten yükseğe). Admin, RolePermissions.assignableRolesFor'un rütbe kısıtına
 * tabi DEĞİLDİR — bu listedeki herhangi bir role herhangi bir kullanıcıyı atayabilir.
 */
val ALL_ROLES = listOf("worker", "foreman", "engineer", "hr", "manager", "boss")

/**
 * Bir admin, BAŞKA bir kullanıcının admin yetkisini her zaman açıp kapatabilir.
 * KENDİ admin yetkisini asla kapatamaz — yanlışlıkla sistemde admin'siz kalmayı
 * önler (bkz. spec "Admin Yetkisi Verme / Alma"). E-posta karşılaştırması
 * büyük/küçük harf duyarsız (Firestore doküman kimlikleri lowercase tutulur).
 */
fun canRevokeAdminOf(actorEmail: String, targetEmail: String): Boolean =
    !actorEmail.equals(targetEmail, ignoreCase = true)
