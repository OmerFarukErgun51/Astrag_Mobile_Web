package com.astrag.mobile.web.presentation.tasks

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.User

data class TasksUiState(
    val tasks: List<Task> = emptyList(),
    val filteredTasks: List<Task> = emptyList(),
    val categories: List<String> = listOf("Tümü"),
    val selectedCategory: String = "Tümü",
    val tabIndex: Int = 0
)

class TasksViewModel(
    private val currentUser: User
) {
    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    fun updateTasks(newTasks: List<Task>) {
        _uiState.update { state ->
            val distinctCategories = newTasks.map { it.category }.filter { it.isNotBlank() }.distinct()
            val categoriesList = listOf("Tümü") + distinctCategories
            val updatedState = state.copy(
                tasks = newTasks,
                categories = categoriesList
            )
            updatedState.copy(filteredTasks = filterTasksList(updatedState))
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { state ->
            val updatedState = state.copy(selectedCategory = category)
            updatedState.copy(filteredTasks = filterTasksList(updatedState))
        }
    }

    fun selectTab(tab: Int) {
        _uiState.update { state ->
            val updatedState = state.copy(tabIndex = tab)
            updatedState.copy(filteredTasks = filterTasksList(updatedState))
        }
    }

    private fun filterTasksList(state: TasksUiState): List<Task> {
        val base = if (currentUser.role == "manager" || currentUser.role == "engineer" || currentUser.role == "foreman") {
            state.tasks
        } else {
            state.tasks.filter { it.assigneeEmail.equals(currentUser.email, ignoreCase = true) }
        }
        val catFiltered = if (state.selectedCategory == "Tümü") {
            base
        } else {
            base.filter { it.category.equals(state.selectedCategory, ignoreCase = true) }
        }
        return when (state.tabIndex) {
            0 -> catFiltered.filter { it.status != "completed" && it.status != "blocked" }
            1 -> catFiltered.filter { it.status == "blocked" }
            2 -> catFiltered.filter { it.status == "completed" }
            else -> catFiltered
        }
    }
}
