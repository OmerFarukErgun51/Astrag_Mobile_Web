package com.astrag.mobile.web.domain.model

data class Workspace(
    val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val creatorEmail: String = "",
    val createdAt: Long = 0L,
    // Şantiye bazlı bakım modu — global bakım modundan bağımsız. Aktifken, aktif şantiyesi bu olan
    // kullanıcılar (sistem admini + boss/manager bypass) blok ekranı görür. Her şantiye kendi
    // bayrağını taşır; biri, birkaçı veya hepsi ayrı ayrı bakımda olabilir.
    val maintenanceActive: Boolean = false,
    val maintenanceMessage: String = "",
    // Bakımın otomatik biteceği an (epoch ms). 0 = süresiz (elle kapatılana kadar).
    val maintenanceUntil: Long = 0L
)
