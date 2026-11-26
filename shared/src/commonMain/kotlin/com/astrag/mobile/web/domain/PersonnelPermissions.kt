package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.model.User

fun personnelWorkspaceIds(user: User): Set<String> = user.approvedWorkspaceIds
    .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

fun canReadPersonnel(user: User, employee: Employee): Boolean {
    if (!user.isActive) return false
    if (user.role == "boss") return true
    if (employee.workspaceId !in personnelWorkspaceIds(user)) return false
    return when (user.role) {
        "manager", "hr", "engineer" -> true
        "foreman" -> employee.foremanEmail.equals(user.email, ignoreCase = true)
        else -> false
    }
}

fun canEditPersonnel(user: User, workspaceId: String): Boolean =
    user.isActive && user.role in setOf("hr", "engineer") && workspaceId in personnelWorkspaceIds(user)

fun canReadPersonnelDocuments(user: User, employee: Employee): Boolean =
    user.role in setOf("boss", "manager", "hr", "engineer") && canReadPersonnel(user, employee)

fun canAssignForeman(foreman: User, workspaceId: String): Boolean =
    foreman.isActive && foreman.role == "foreman" && workspaceId in personnelWorkspaceIds(foreman)

fun employeeValidationError(employee: Employee): String? = when {
    employee.name.isBlank() || employee.surname.isBlank() -> "Ad ve soyad zorunludur."
    employee.name.length > 100 || employee.surname.length > 100 -> "Ad ve soyad en fazla 100 karakter olabilir."
    employee.jobTitle.length > 120 || employee.phone.length > 30 -> "Meslek veya telefon bilgisi çok uzun."
    employee.workspaceId.isBlank() -> "Bir şantiye seçin."
    employee.hireDate.isNotBlank() && !validPersonnelDate(employee.hireDate) -> "İşe giriş tarihini YYYY-AA-GG biçiminde girin."
    else -> null
}

fun validPersonnelDate(value: String): Boolean {
    if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(value)) return false
    val year = value.substring(0, 4).toIntOrNull() ?: return false
    val month = value.substring(5, 7).toIntOrNull() ?: return false
    val day = value.substring(8, 10).toIntOrNull() ?: return false
    if (year !in 1900..2200 || month !in 1..12) return false
    val leap = year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)
    val days = listOf(31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    return day in 1..days[month - 1]
}
