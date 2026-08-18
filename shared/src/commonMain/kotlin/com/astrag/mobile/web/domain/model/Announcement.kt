package com.astrag.mobile.web.domain.model

data class Announcement(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val senderEmail: String = "",
    val timestamp: Long = 0L
)
