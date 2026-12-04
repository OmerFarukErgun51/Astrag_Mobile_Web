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

@Composable
actual fun rememberActivityRepository(): ActivityRepository = remember {
    requireNotNull(IosRepositoryRegistry.activityRepository) {
        "iOS Firebase bağlantısı başlatılmadı: ActivityRepository"
    }
}

@Composable
actual fun rememberLeavesRepository(): LeavesRepository = remember {
    requireNotNull(IosRepositoryRegistry.leavesRepository) {
        "iOS Firebase bağlantısı başlatılmadı: LeavesRepository"
    }
}

@Composable
actual fun rememberReceiptsRepository(): ReceiptsRepository = remember {
    requireNotNull(IosRepositoryRegistry.receiptsRepository) {
        "iOS Firebase bağlantısı başlatılmadı: ReceiptsRepository"
    }
}

@Composable
actual fun rememberTasksRepository(): TasksRepository = remember {
    requireNotNull(IosRepositoryRegistry.tasksRepository) {
        "iOS Firebase bağlantısı başlatılmadı: TasksRepository"
    }
}

@Composable
actual fun rememberUsersRepository(): UsersRepository = remember {
    requireNotNull(IosRepositoryRegistry.usersRepository) {
        "iOS Firebase bağlantısı başlatılmadı: UsersRepository"
    }
}

@Composable
actual fun rememberWorkspaceRepository(): WorkspaceRepository = remember {
    requireNotNull(IosRepositoryRegistry.workspaceRepository) {
        "iOS Firebase bağlantısı başlatılmadı: WorkspaceRepository"
    }
}
