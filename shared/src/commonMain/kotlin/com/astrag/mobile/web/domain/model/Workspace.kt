package com.astrag.mobile.web.domain.model

data class Workspace(
    val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val creatorEmail: String = "",
    val createdAt: Long = 0L,
    // İsim değişikliği sırasında Storage klasörü taşınırken true olur; diğer cihazlar bu süre
    // boyunca yazma işlemlerini banner üzerinden görüp bekletebilir (bkz. MainLayout MigratingBanner).
    val isMigrating: Boolean = false
)
