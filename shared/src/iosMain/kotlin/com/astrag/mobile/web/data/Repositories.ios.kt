package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.astrag.mobile.web.domain.model.*

// Swift tarafından geçilecek gerçek Firebase repository implementasyonlarını tutan küresel kayıt noktası
object IosRepositoryRegistry {
    var personnelRepository: PersonnelRepository? = null
    var activityRepository: ActivityRepository? = null
    var leavesRepository: LeavesRepository? = null
    var receiptsRepository: ReceiptsRepository? = null
    var tasksRepository: TasksRepository? = null
    var usersRepository: UsersRepository? = null
    var workspaceRepository: WorkspaceRepository? = null
}

// Bellek içi (in-memory) veri deposu. iOS simülatöründe gerçekçi test yapabilmek için fallback olarak kullanılır.
private object IosDatabase {
    val workspaces = mutableListOf<Workspace>()
    val users = mutableListOf<User>()
    val leaves = mutableListOf<LeaveRequest>()
    val receipts = mutableListOf<Receipt>()
    val activities = mutableListOf<ActivityEvent>()
    
    val projects = mutableListOf<Project>()
    val categories = mutableMapOf<String, MutableList<TaskCategory>>()
    val tasks = mutableMapOf<String, MutableList<Task>>()
    val progressUpdates = mutableMapOf<String, MutableList<ProgressUpdate>>()
    
    val projectListeners = mutableListOf<(String, (List<Project>) -> Unit) -> Unit>()
    val categoryListeners = mutableListOf<(String, (List<TaskCategory>) -> Unit) -> Unit>()
    val taskListeners = mutableListOf<(String, String, (List<Task>) -> Unit) -> Unit>()
    val allTasksListeners = mutableListOf<(String, (List<Task>) -> Unit) -> Unit>()
    val userListeners = mutableListOf<((List<User>) -> Unit) -> Unit>()
    val workspaceUserListeners = mutableListOf<(String, (List<User>) -> Unit) -> Unit>()
    val leaveListeners = mutableListOf<(String, (List<LeaveRequest>) -> Unit) -> Unit>()
    val receiptMonthListeners = mutableListOf<(String, String, (List<Receipt>) -> Unit) -> Unit>()
    val pendingReceiptListeners = mutableListOf<(String, (List<Receipt>) -> Unit) -> Unit>()
    val activityListeners = mutableListOf<(String, (List<ActivityEvent>) -> Unit) -> Unit>()
}

@Composable
actual fun rememberActivityRepository(): ActivityRepository = remember {
    IosRepositoryRegistry.activityRepository ?: ActivityRepository(
        logActivity = { workspaceId, event, onDone ->
            IosDatabase.activities.add(event)
            onDone(true, null)
        },
        observeActivity = { workspaceId, onEvents ->
            onEvents(IosDatabase.activities)
        },
        purgeOldEvents = { _, _ -> }
    )
}

@Composable
actual fun rememberLeavesRepository(): LeavesRepository = remember {
    IosRepositoryRegistry.leavesRepository ?: LeavesRepository(
        saveLeave = { workspaceId, leave, onDone ->
            IosDatabase.leaves.removeAll { it.id == leave.id }
            IosDatabase.leaves.add(leave)
            onDone(true, null)
        },
        observeLeaves = { workspaceId, onLeaves ->
            onLeaves(IosDatabase.leaves)
        },
        deleteLeave = { workspaceId, id, onDone ->
            IosDatabase.leaves.removeAll { it.id == id }
            onDone(true, null)
        },
        getNextLeaveId = { workspaceId, onResult ->
            val nextNum = (IosDatabase.leaves.mapNotNull { it.id.removePrefix("IZN-").toIntOrNull() }.maxOrNull() ?: 0) + 1
            onResult("IZN-" + nextNum.toString().padStart(5, '0'))
        }
    )
}

@Composable
actual fun rememberReceiptsRepository(): ReceiptsRepository = remember {
    IosRepositoryRegistry.receiptsRepository ?: ReceiptsRepository(
        getNextReceiptId = { workspaceId, onResult ->
            onResult("FIS-" + (IosDatabase.receipts.size + 1).toString().padStart(5, '0'))
        },
        saveReceipt = { workspaceId, workspaceName, receipt, onDone ->
            IosDatabase.receipts.removeAll { it.id == receipt.id }
            IosDatabase.receipts.add(receipt)
            onDone(true, null)
        },
        observeReceiptsForMonth = { workspaceId, monthFolder, onReceipts ->
            onReceipts(IosDatabase.receipts)
        },
        deleteReceipt = { workspaceId, id, category, monthFolder, deleteStorage, onDone ->
            IosDatabase.receipts.removeAll { it.id == id }
            onDone(true, null)
        },
        deleteReceiptsBulk = { workspaceId, receiptsToDelete, onDone ->
            val ids = receiptsToDelete.map { it.id }.toSet()
            IosDatabase.receipts.removeAll { it.id in ids }
            onDone(true, null)
        },
        payReceipt = { workspaceId, id, category, monthFolder, onDone ->
            val index = IosDatabase.receipts.indexOfFirst { it.id == id }
            if (index != -1) {
                // Fişi ödendi olarak güncelle
            }
            onDone(true, null)
        },
        observePendingReceipts = { workspaceId, onReceipts ->
            onReceipts(IosDatabase.receipts)
        },
        fetchReceiptsForWorkspacesMonth = { workspaceIds, monthFolder, onResult ->
            onResult(workspaceIds.associateWith { IosDatabase.receipts })
        },
        fetchAllReceiptsAllTime = { workspaceId, onResult ->
            onResult(IosDatabase.receipts)
        },
        repairAllPendingReceiptMirrors = { workspaceId, onDone ->
            onDone(0)
        },
        receiptErrors = emptyMap()
    )
}

@Composable
actual fun rememberTasksRepository(): TasksRepository = remember {
    IosRepositoryRegistry.tasksRepository ?: TasksRepository(
        observeProjects = { workspaceId, onUpdate ->
            val list = IosDatabase.projects
            onUpdate(list)
            val listener: (String, (List<Project>) -> Unit) -> Unit = { wId, cb ->
                if (wId == workspaceId) cb(IosDatabase.projects)
            }
            IosDatabase.projectListeners.add(listener)
            val cancel: () -> Unit = {
                IosDatabase.projectListeners.remove(listener)
            }
            cancel
        },
        addProject = { workspaceId, name, onDone ->
            val id = name.trim().replace("/", "-")
            IosDatabase.projects.add(Project(id = id, name = name, order = 0, createdAt = 0L))
            IosDatabase.projectListeners.forEach { it(workspaceId) {} }
            onDone(true, null)
        },
        deleteProject = { workspaceId, projectId, onDone ->
            IosDatabase.projects.removeAll { it.id == projectId }
            IosDatabase.projectListeners.forEach { it(workspaceId) {} }
            onDone(true, null)
        },
        renameProject = { workspaceId, projectId, newName, onDone ->
            val index = IosDatabase.projects.indexOfFirst { it.id == projectId }
            if (index != -1) {
                IosDatabase.projects[index] = IosDatabase.projects[index].copy(name = newName)
            }
            IosDatabase.projectListeners.forEach { it(workspaceId) {} }
            onDone(true, null)
        },
        observeCategories = { workspaceId, projectId, onUpdate ->
            val list = IosDatabase.categories.getOrPut(projectId) { mutableListOf() }
            onUpdate(list)
            val listener: (String, (List<TaskCategory>) -> Unit) -> Unit = { wId, cb ->
                cb(IosDatabase.categories[projectId] ?: emptyList())
            }
            IosDatabase.categoryListeners.add(listener)
            val cancel: () -> Unit = {
                IosDatabase.categoryListeners.remove(listener)
            }
            cancel
        },
        addCategory = { workspaceId, projectId, name, onDone ->
            val list = IosDatabase.categories.getOrPut(projectId) { mutableListOf() }
            val id = "cat_${(100000..999999).random()}"
            list.add(TaskCategory(id = id, projectId = projectId, name = name, order = 0, createdAt = 0L))
            IosDatabase.categoryListeners.forEach { it(workspaceId) {} }
            onDone(true, null)
        },
        deleteCategory = { workspaceId, projectId, categoryId, onDone ->
            val list = IosDatabase.categories[projectId]
            list?.removeAll { it.id == categoryId }
            IosDatabase.categoryListeners.forEach { it(workspaceId) {} }
            onDone(true, null)
        },
        renameCategory = { workspaceId, projectId, categoryId, newName, onDone ->
            val list = IosDatabase.categories[projectId]
            val index = list?.indexOfFirst { it.id == categoryId } ?: -1
            if (index != -1) {
                list!![index] = list[index].copy(name = newName)
            }
            IosDatabase.categoryListeners.forEach { it(workspaceId) {} }
            onDone(true, null)
        },
        observeTasks = { workspaceId, projectId, categoryId, onUpdate ->
            val list = IosDatabase.tasks.getOrPut(categoryId) { mutableListOf() }
            onUpdate(list)
            val listener: (String, String, (List<Task>) -> Unit) -> Unit = { wId, cId, cb ->
                if (cId == categoryId) cb(IosDatabase.tasks[categoryId] ?: emptyList())
            }
            IosDatabase.taskListeners.add(listener)
            val cancel: () -> Unit = {
                IosDatabase.taskListeners.remove(listener)
            }
            cancel
        },
        observeAllTasks = { workspaceId, onUpdate ->
            val all = IosDatabase.tasks.values.flatten()
            onUpdate(all)
        },
        saveTask = { workspaceId, projectId, categoryId, task, onDone ->
            val list = IosDatabase.tasks.getOrPut(categoryId) { mutableListOf() }
            list.removeAll { it.id == task.id }
            list.add(task)
            IosDatabase.taskListeners.forEach { it(workspaceId, categoryId) {} }
            onDone(true, null)
        },
        deleteTask = { workspaceId, projectId, categoryId, taskId, onDone ->
            val list = IosDatabase.tasks[categoryId]
            list?.removeAll { it.id == taskId }
            IosDatabase.taskListeners.forEach { it(workspaceId, categoryId) {} }
            onDone(true, null)
        },
        uploadEvidencePhoto = { _, _, _, _, _, _, _, _, onDone ->
            onDone("https://picsum.photos/200/300", null)
        },
        deleteEvidencePhoto = { _, _, _, _, _, onDone ->
            onDone(true, null)
        },
        observeProgressUpdates = { workspaceId, projectId, categoryId, taskId, taskStatus, onUpdate ->
            val list = IosDatabase.progressUpdates.getOrPut(taskId) { mutableListOf() }
            onUpdate(list)
            val cancel: () -> Unit = {}
            cancel
        },
        addProgressUpdate = { workspaceId, projectId, categoryId, taskId, taskStatus, update, senderRole, onDone ->
            val list = IosDatabase.progressUpdates.getOrPut(taskId) { mutableListOf() }
            list.add(update)
            onDone(true, null)
        },
        newMessageId = { _, _, _, _, _ -> "msg_${(100000..999999).random()}" },
        clearTaskConversation = { workspaceId, projectId, categoryId, taskId, taskStatus, onDone ->
            IosDatabase.progressUpdates[taskId]?.clear()
            onDone(true, null)
        },
        uploadProgressPhoto = { _, _, _, _, _, _, _, _, onDone ->
            onDone("https://picsum.photos/200/300", null)
        },
        unassignUserFromActiveTasks = { _, _, onDone ->
            onDone(0, null)
        },
        taskErrors = emptyMap(),
        messageErrors = emptyMap()
    )
}

@Composable
actual fun rememberUsersRepository(): UsersRepository = remember {
    IosRepositoryRegistry.usersRepository ?: UsersRepository(
        saveUser = { user, onDone ->
            IosDatabase.users.removeAll { it.email.lowercase() == user.email.lowercase() }
            IosDatabase.users.add(user)
            onDone(true, null)
        },
        observeUsers = { workspaceId, onUsers ->
            onUsers(IosDatabase.users.filter { it.workspaceId == workspaceId })
        },
        observeGlobalUsers = { onUsers ->
            onUsers(IosDatabase.users)
        },
        setStatus = { email, status, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(workspaceStatus = status)
            }
            onDone(true, null)
        },
        approveUser = { email, role, approverEmail, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(
                    workspaceStatus = "approved",
                    role = role
                )
            }
            onDone(true, null)
        },
        deleteUser = { email, onDone ->
            IosDatabase.users.removeAll { it.email.lowercase() == email.lowercase() }
            onDone(true, null)
        },
        getUser = { email, onResult ->
            val user = IosDatabase.users.find { it.email.lowercase() == email.lowercase() }
            if (user != null) {
                onResult(user, null)
            } else {
                val defaultUser = User(
                    username = email.substringBefore("@"),
                    email = email,
                    name = "Mac",
                    surname = "Test",
                    role = "foreman",
                    hireDate = "12.08.2026",
                    workspaceId = "test_shantiye",
                    workspaceStatus = "approved",
                    workspaceIds = "test_shantiye",
                    approvedWorkspaceIds = "test_shantiye"
                )
                IosDatabase.users.add(defaultUser)
                onResult(defaultUser, null)
            }
        },
        migrateUser = { oldEmail, newUser, onDone ->
            IosDatabase.users.removeAll { it.email.lowercase() == oldEmail.lowercase() }
            IosDatabase.users.removeAll { it.email.lowercase() == newUser.email.lowercase() }
            IosDatabase.users.add(newUser)
            onDone(true, null)
        },
        updateUserWorkspace = { email, workspaceId, status, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(
                    workspaceId = workspaceId,
                    workspaceStatus = status
                )
            }
            onDone(true, null)
        },
        removeUserFromWorkspace = { email, workspaceId, reason, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(
                    workspaceId = "",
                    workspaceStatus = ""
                )
            }
            onDone(true, null)
        },
        removeUserFromAllWorkspaces = { email, reason, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(
                    workspaceId = "",
                    workspaceStatus = ""
                )
            }
            onDone(true, null)
        },
        getRemovalReason = { email, onResult ->
            onResult(null)
        },
        bossExists = { onResult ->
            onResult(IosDatabase.users.any { it.role == "boss" })
        },
        updateUserRole = { email, newRole, adminEmail, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(role = newRole)
            }
            onDone(true, null)
        },
        setAdminStatus = { email, isAdmin, adminEmail, onDone ->
            val index = IosDatabase.users.indexOfFirst { it.email.lowercase() == email.lowercase() }
            if (index != -1) {
                IosDatabase.users[index] = IosDatabase.users[index].copy(isAdmin = isAdmin)
            }
            onDone(true, null)
        },
        observeAuditLog = { limit, onEntries ->
            onEntries(emptyList())
        },
        observeMaintenanceMode = { onUpdate ->
            onUpdate(false, "", "", 0L)
        },
        setMaintenanceMode = { aktif, mesaj, bitisZamani, adminEmail, onDone ->
            onDone(true, null)
        },
        observeAnnouncements = { onUpdate ->
            onUpdate(emptyList())
        },
        sendAnnouncement = { title, message, adminEmail, onDone ->
            onDone(true, null)
        },
        unbanUser = { email, workspaceId, adminEmail, onDone ->
            onDone(true, null)
        },
        assignWorkspaceManager = { userEmail, wsId, adminEmail, onDone ->
            onDone(true, null)
        },
        reconcilePrimaryAdmin = { winnerEmail, stampWinnerSince, loserEmails, actorEmail, onDone ->
            onDone(true, null)
        },
        syncFcmToken = { _ -> }
    )
}

@Composable
actual fun rememberWorkspaceRepository(): WorkspaceRepository = remember {
    IosRepositoryRegistry.workspaceRepository ?: WorkspaceRepository(
        createWorkspace = { name, creatorEmail, onDone ->
            val id = "ws_${(100000..999999).random()}"
            val workspace = Workspace(id = id, name = name, inviteCode = "INV-${(1000..9999).random()}", creatorEmail = creatorEmail)
            IosDatabase.workspaces.add(workspace)
            onDone(workspace, null)
        },
        getWorkspaceByInviteCode = { code, onResult ->
            val ws = IosDatabase.workspaces.find { it.inviteCode == code }
            onResult(ws, if (ws != null) null else "Workspace not found")
        },
        getWorkspaceById = { id, onResult ->
            val ws = IosDatabase.workspaces.find { it.id == id }
            if (ws == null && id == "test_shantiye") {
                val defaultWs = Workspace(id = "test_shantiye", name = "Test Şantiyesi", inviteCode = "INV-TEST", creatorEmail = "")
                IosDatabase.workspaces.add(defaultWs)
                onResult(defaultWs, null)
            } else {
                onResult(ws, if (ws != null) null else "Workspace not found")
            }
        },
        observeWorkspaces = { onUpdate ->
            onUpdate(IosDatabase.workspaces)
        },
        deleteWorkspace = { id, name, onDone ->
            IosDatabase.workspaces.removeAll { it.id == id }
            onDone(true, "")
        },
        updateWorkspace = { id, name, inviteCode, onDone ->
            val index = IosDatabase.workspaces.indexOfFirst { it.id == id }
            if (index != -1) {
                IosDatabase.workspaces[index] = IosDatabase.workspaces[index].copy(name = name, inviteCode = inviteCode)
            }
            onDone(true, null)
        },
        setWorkspaceMaintenance = { workspaceId, active, message, until, _, onDone ->
            val index = IosDatabase.workspaces.indexOfFirst { it.id == workspaceId }
            if (index != -1) {
                IosDatabase.workspaces[index] = IosDatabase.workspaces[index].copy(
                    maintenanceActive = active,
                    maintenanceMessage = message,
                    maintenanceUntil = until
                )
            }
            onDone(true, null)
        }
    )
}
