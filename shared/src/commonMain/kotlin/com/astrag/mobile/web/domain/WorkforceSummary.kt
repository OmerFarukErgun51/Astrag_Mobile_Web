package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.*

data class WorkspaceWorkforce(val workspaceId: String, val name: String, val counts: Map<String, Int>) {
    val total: Int get() = counts.values.sum()
}

fun selectedWorkspaceWorkforce(viewer: User, workspaces: List<Workspace>, users: List<User>, employees: List<Employee>): WorkspaceWorkforce? =
    workforceByWorkspace(viewer, workspaces.filter { it.id == viewer.workspaceId }, users, employees).singleOrNull()

fun workforceByWorkspace(viewer: User, workspaces: List<Workspace>, users: List<User>, employees: List<Employee>): List<WorkspaceWorkforce> {
    if (!viewer.isActive) return emptyList()
    val roles = listOf("manager", "hr", "engineer", "foreman", "worker").filter { roleLevel(it) < roleLevel(viewer.role) }
    val approved = personnelWorkspaceIds(viewer)
    val accounts = users.filter { it.isActive && it.email.isNotBlank() }.distinctBy { it.email.lowercase() }
    val workers = employees.filter { !it.archived && canReadPersonnel(viewer, it) }.distinctBy { it.id }
    return workspaces.distinctBy { it.id }.filter { viewer.role == "boss" || it.id in approved }.map { site ->
        WorkspaceWorkforce(site.id, site.name, roles.associateWith { role ->
            if (role == "worker") workers.count { site.id in it.assignedWorkspaceIds }
            else accounts.count { it.role == role && site.id in personnelWorkspaceIds(it) }
        })
    }.sortedWith(compareBy({ it.name.lowercase() }, { it.workspaceId }))
}
