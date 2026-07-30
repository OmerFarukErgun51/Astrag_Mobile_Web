package com.astrag.mobile.web.domain.model

data class LeaveRequest(
    val id: String,
    val workerName: String,
    val role: String,
    val startDate: String,
    val endDate: String,
    val reason: String,
    var status: String // "pending", "approved", "rejected"
)