package com.astrag.mobile.web.domain.model

data class Workspace(
    val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val creatorEmail: String = "",
    val createdAt: Long = 0L
)
