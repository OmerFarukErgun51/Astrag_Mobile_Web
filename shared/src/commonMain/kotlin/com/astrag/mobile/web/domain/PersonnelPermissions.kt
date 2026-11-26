package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.Employee
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Workspace

fun personnelWorkspaceIds(user: User): Set<String> = user.approvedWorkspaceIds
    .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

fun canReadPersonnel(user: User, employee: Employee): Boolean {
    if (!user.isActive) return false
    if (user.role == "boss") return true
    if (employee.assignedWorkspaceIds.none { it in personnelWorkspaceIds(user) }) return false
    return when (user.role) {
        "manager", "hr", "engineer" -> true
        "foreman" -> employee.foremanEmail.equals(user.email, ignoreCase = true)
        else -> false
    }
}

fun canEditPersonnel(user: User, workspaceId: String): Boolean =
    user.isActive && workspaceId.isNotBlank() && (user.role == "boss" ||
        (user.role in setOf("manager", "hr", "engineer") && workspaceId in personnelWorkspaceIds(user)))

/** Shared identity/assignment edits require authority in every affected workspace. */
fun canEditPersonnel(user: User, employee: Employee): Boolean =
    employee.assignedWorkspaceIds.isNotEmpty() && employee.assignedWorkspaceIds.all { canEditPersonnel(user, it) }

fun canUploadPersonnelDocuments(user: User, employee: Employee): Boolean =
    canReadPersonnelDocuments(user, employee) && user.role in setOf("boss", "manager", "hr", "engineer")

fun canReadPersonnelDocuments(user: User, employee: Employee): Boolean =
    user.role in setOf("boss", "manager", "hr", "engineer") && canReadPersonnel(user, employee)

fun canAssignForeman(foreman: User, workspaceId: String): Boolean =
    foreman.isActive && foreman.role == "foreman" && workspaceId in personnelWorkspaceIds(foreman)

fun employeeValidationError(employee: Employee, today: String = ""): String? = when {
    employee.name.isBlank() || employee.surname.isBlank() -> "Ad ve soyad zorunludur."
    employee.name.length > 100 || employee.surname.length > 100 -> "Ad ve soyad en fazla 100 karakter olabilir."
    employee.jobTitle.length > 120 || employee.phone.length > 30 -> "Meslek veya telefon bilgisi çok uzun."
    employee.workspaceId.isBlank() -> "Bir şantiye seçin."
    employee.workspaceIds.any { it.isBlank() } || employee.workspaceIds.distinct().size != employee.workspaceIds.size -> "Şantiye seçimlerini kontrol edin."
    employee.workspaceIds.isNotEmpty() && employee.workspaceId !in employee.workspaceIds -> "Şantiye seçimlerini kontrol edin."
    employee.birthDate.isNotBlank() && !validPersonnelDate(employee.birthDate) -> "Geçerli bir doğum tarihi seçin."
    employee.birthDate.isNotBlank() && today.isNotBlank() && employee.birthDate > today -> "Doğum tarihi bugünden sonra olamaz."
    employee.hireDate.isNotBlank() && !validPersonnelDate(employee.hireDate) -> "Geçerli bir işe giriş tarihi seçin."
    employee.birthDate.isNotBlank() && employee.hireDate.isNotBlank() && employee.birthDate > employee.hireDate -> "Doğum tarihi işe giriş tarihinden sonra olamaz."
    else -> null
}

data class PersonnelWorkspaceGroup(val workspaceId: String, val name: String, val employees: List<Employee>)

fun groupPersonnelByWorkspace(employees: List<Employee>, workspaces: List<Workspace>, viewer: User): List<PersonnelWorkspaceGroup> {
    val names = workspaces.associate { it.id to it.name }
    val approved = personnelWorkspaceIds(viewer)
    return employees.distinctBy { it.id }.filter { canReadPersonnel(viewer, it) }
        .flatMap { employee -> employee.assignedWorkspaceIds
            .filter { viewer.role == "boss" || it in approved }.map { it to employee } }
        .groupBy({ it.first }, { it.second })
        .map { (id, people) -> PersonnelWorkspaceGroup(id, names[id] ?: id, people.sortedWith(compareBy({ it.fullName.lowercase() }, { it.id }))) }
        .sortedWith(compareBy({ it.name.lowercase() }, { it.workspaceId }))
}

fun personnelDateKey(date: Triple<Int, Int, Int>): String =
    "${date.first.toString().padStart(4, '0')}-${date.second.toString().padStart(2, '0')}-${date.third.toString().padStart(2, '0')}"

fun personnelDateValue(value: String): Triple<Int, Int, Int>? =
    if (!validPersonnelDate(value)) null else Triple(value.substring(0, 4).toInt(), value.substring(5, 7).toInt(), value.substring(8, 10).toInt())

fun displayPersonnelDate(value: String): String = personnelDateValue(value)?.let {
    "${it.third.toString().padStart(2, '0')}.${it.second.toString().padStart(2, '0')}.${it.first}"
} ?: "Seçilmedi"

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
