package com.astrag.mobile.web.domain.model

/** A personnel record is independent of Firebase Authentication and keeps its ID on transfer. */
data class Employee(
    val id: String = "",
    val name: String = "",
    val surname: String = "",
    val jobTitle: String = "",
    val phone: String = "",
    val hireDate: String = "",
    val birthDate: String = "",
    val workspaceId: String = "",
    val foremanEmail: String = "",
    val archived: Boolean = false,
    val createdBy: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val fullName: String get() = "$name $surname".trim()
}

data class EmployeeHistoryEntry(
    val id: String,
    val actorEmail: String,
    val action: String,
    val createdAt: Long,
    val workspaceId: String,
    val foremanEmail: String,
    val previousWorkspaceId: String,
    val previousForemanEmail: String,
    val archived: Boolean
)
