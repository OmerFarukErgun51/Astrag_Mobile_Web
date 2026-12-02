package com.astrag.mobile.web.data

import com.astrag.mobile.web.domain.model.*
import com.astrag.mobile.web.presentation.auth.AuthUser

fun createUserIos(
    username: String,
    email: String,
    name: String,
    surname: String = "",
    role: String,
    phone: String = "",
    hireDate: String,
    totalLeaveDays: Int = 14,
    usedLeaveDays: Int = 0,
    dailyWage: Double = 0.0,
    profilePictureUrl: String = "",
    isActive: Boolean = true,
    workspaceId: String = "",
    workspaceStatus: String = "",
    workspaceIds: String = "",
    approvedWorkspaceIds: String = "",
    uid: String = "",
    shortId: String = "",
    createdAt: String = "",
    approvedAt: String = "",
    bannedWorkspaces: Map<String, String> = emptyMap(),
    workspaceJoinedAt: Map<String, Long> = emptyMap(),
    approvedByEmail: Map<String, String> = emptyMap(),
    pendingSinceMillis: Map<String, Long> = emptyMap(),
    isAdmin: Boolean = false,
    isPrimaryAdmin: Boolean = false,
    primaryAdminSince: Long = 0L
): User = User(
    username = username,
    email = email,
    name = name,
    surname = surname,
    role = role,
    phone = phone,
    hireDate = hireDate,
    totalLeaveDays = totalLeaveDays,
    usedLeaveDays = usedLeaveDays,
    dailyWage = dailyWage,
    profilePictureUrl = profilePictureUrl,
    isActive = isActive,
    workspaceId = workspaceId,
    workspaceStatus = workspaceStatus,
    workspaceIds = workspaceIds,
    approvedWorkspaceIds = approvedWorkspaceIds,
    uid = uid,
    shortId = shortId,
    createdAt = createdAt,
    approvedAt = approvedAt,
    bannedWorkspaces = bannedWorkspaces,
    workspaceJoinedAt = workspaceJoinedAt,
    approvedByEmail = approvedByEmail,
    pendingSinceMillis = pendingSinceMillis,
    isAdmin = isAdmin,
    isPrimaryAdmin = isPrimaryAdmin,
    primaryAdminSince = primaryAdminSince
)

fun createWorkspaceIos(
    id: String = "",
    name: String = "",
    inviteCode: String = "",
    creatorEmail: String = "",
    createdAt: Long = 0L,
    maintenanceActive: Boolean = false,
    maintenanceMessage: String = "",
    maintenanceUntil: Long = 0L
): Workspace = Workspace(
    id = id,
    name = name,
    inviteCode = inviteCode,
    creatorEmail = creatorEmail,
    createdAt = createdAt,
    maintenanceActive = maintenanceActive,
    maintenanceMessage = maintenanceMessage,
    maintenanceUntil = maintenanceUntil
)

fun createLeaveRequestIos(
    id: String,
    workerName: String,
    workerEmail: String = "",
    role: String,
    startDate: String,
    endDate: String,
    reason: String,
    status: String,
    leaveType: String = "Yıllık İzin",
    totalDays: Int = 1,
    rejectionReason: String = "",
    decidedBy: String = "",
    decidedByEmail: String = "",
    decidedByRole: String = "",
    decidedAt: Long = 0L,
    createdAt: Long = 0L,
    employeeId: String = "",
    recordedByEmail: String = "",
    recordedByName: String = ""
): LeaveRequest = LeaveRequest(
    id = id,
    workerName = workerName,
    workerEmail = workerEmail,
    role = role,
    startDate = startDate,
    endDate = endDate,
    reason = reason,
    status = status,
    leaveType = leaveType,
    totalDays = totalDays,
    rejectionReason = rejectionReason,
    decidedBy = decidedBy,
    decidedByEmail = decidedByEmail,
    decidedByRole = decidedByRole,
    decidedAt = decidedAt,
    createdAt = createdAt,
    employeeId = employeeId,
    recordedByEmail = recordedByEmail,
    recordedByName = recordedByName
)

fun createReceiptIos(
    id: String,
    category: String,
    date: String,
    amount: Double,
    uploadedBy: String,
    uploaderEmail: String = "",
    uploaderRole: String = "",
    vendor: String,
    photoPath: String = "",
    paid: Boolean = false,
    createdAt: Long = 0L,
    isPending: Boolean = false,
    employeeId: String = "",
    employeeName: String = ""
): Receipt = Receipt(
    id = id,
    category = category,
    date = date,
    amount = amount,
    uploadedBy = uploadedBy,
    uploaderEmail = uploaderEmail,
    uploaderRole = uploaderRole,
    vendor = vendor,
    photoPath = photoPath,
    paid = paid,
    createdAt = createdAt,
    isPending = isPending,
    employeeId = employeeId,
    employeeName = employeeName
)

fun createTaskCategoryIos(
    id: String,
    projectId: String,
    name: String,
    order: Int = 0,
    createdAt: Long = 0L
): TaskCategory = TaskCategory(
    id = id,
    projectId = projectId,
    name = name,
    order = order,
    createdAt = createdAt
)

fun createTaskIos(
    id: String,
    title: String,
    projectId: String = "",
    categoryId: String = "",
    category: String = "",
    description: String,
    location: String = "",
    assigneeEmail: String,
    assigneeName: String,
    priority: String,
    status: String,
    deadline: String,
    startedAt: String = "",
    completedAt: String = "",
    progressPercent: Int = 0,
    checklist: List<ChecklistItem> = emptyList(),
    isNumerical: Boolean = false,
    targetValue: Double = 0.0,
    currentValue: Double = 0.0,
    unit: String = "",
    assignees: List<TaskAssignee> = emptyList(),
    note: String = "",
    blockedReason: String = "",
    evidencePhotoUrl: String = "",
    creatorEmail: String,
    creatorName: String,
    creatorRole: String = "",
    createdAt: Long = 0L,
    resolvedByName: String = "",
    resolvedByEmail: String = "",
    resolvedAt: String = "",
    revisionNote: String = "",
    lastMessageAt: Long = 0L,
    lastMessageByEmail: String = "",
    lastMessageByName: String = "",
    lastMessageByRole: String = "",
    isPending: Boolean = false,
    conversationEmails: List<String> = emptyList()
): Task = Task(
    id = id,
    title = title,
    projectId = projectId,
    categoryId = categoryId,
    category = category,
    description = description,
    location = location,
    assigneeEmail = assigneeEmail,
    assigneeName = assigneeName,
    priority = priority,
    status = status,
    deadline = deadline,
    startedAt = startedAt,
    completedAt = completedAt,
    progressPercent = progressPercent,
    checklist = checklist,
    isNumerical = isNumerical,
    targetValue = targetValue,
    currentValue = currentValue,
    unit = unit,
    assignees = assignees,
    note = note,
    blockedReason = blockedReason,
    evidencePhotoUrl = evidencePhotoUrl,
    creatorEmail = creatorEmail,
    creatorName = creatorName,
    creatorRole = creatorRole,
    createdAt = createdAt,
    resolvedByName = resolvedByName,
    resolvedByEmail = resolvedByEmail,
    resolvedAt = resolvedAt,
    revisionNote = revisionNote,
    lastMessageAt = lastMessageAt,
    lastMessageByEmail = lastMessageByEmail,
    lastMessageByName = lastMessageByName,
    lastMessageByRole = lastMessageByRole,
    isPending = isPending,
    conversationEmails = conversationEmails
)

fun createTaskAssigneeIos(
    email: String,
    name: String,
    contributedValue: Double = 0.0,
    note: String = "",
    isActive: Boolean = true
): TaskAssignee = TaskAssignee(
    email = email,
    name = name,
    contributedValue = contributedValue,
    note = note,
    isActive = isActive
)

fun createChecklistItemIos(
    id: String,
    text: String,
    isDone: Boolean = false
): ChecklistItem = ChecklistItem(
    id = id,
    text = text,
    isDone = isDone
)

fun createProgressUpdateIos(
    id: String,
    authorEmail: String,
    authorName: String,
    text: String,
    photoUrl: String = "",
    timestamp: Long = 0L,
    stamp: String = "",
    isPending: Boolean = false
): ProgressUpdate = ProgressUpdate(
    id = id,
    authorEmail = authorEmail,
    authorName = authorName,
    text = text,
    photoUrl = photoUrl,
    timestamp = timestamp,
    stamp = stamp,
    isPending = isPending
)

fun createAuthUserIos(
    uid: String,
    email: String,
    displayName: String
): AuthUser = AuthUser(
    uid = uid,
    email = email,
    displayName = displayName
)
