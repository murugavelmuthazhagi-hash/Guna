package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FirestoreRepository
import com.example.data.PlannerTask
import com.example.data.TaskCategory
import com.example.data.TaskPriority
import com.example.data.UiState
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlannerViewModel(
    private val repository: FirestoreRepository
) : ViewModel() {

    val tasksState: StateFlow<UiState<List<PlannerTask>>> = repository.observeTasks()
        .map<List<PlannerTask>, UiState<List<PlannerTask>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(friendlyFirestoreMessage(root, "Could not load your daily tasks.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _selectedCategory = MutableStateFlow<TaskCategory?>(null)
    val selectedCategory: StateFlow<TaskCategory?> = _selectedCategory.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun selectCategory(category: TaskCategory?) {
        _selectedCategory.value = category
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun addTask(
        title: String,
        notes: String,
        category: TaskCategory,
        priority: TaskPriority,
        dueDateText: String,
        dueTimeText: String
    ) {
        if (title.trim().isEmpty()) {
            _actionMessage.value = "Please enter a task title."
            return
        }
        viewModelScope.launch {
            repository.addTask(title, notes, category, priority, dueDateText, dueTimeText)
                .onSuccess { _actionMessage.value = "Task added to your planner." }
                .onFailure { err ->
                    _actionMessage.value = friendlyFirestoreMessage(err, "Failed to save task.")
                }
        }
    }

    fun toggleTask(task: PlannerTask) {
        if (task.id.isBlank()) return
        viewModelScope.launch {
            repository.toggleTaskCompleted(task.id, !task.completed)
                .onFailure { err ->
                    _actionMessage.value = friendlyFirestoreMessage(err, "Could not update task.")
                }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        notes: String,
        category: TaskCategory,
        priority: TaskPriority,
        dueDateText: String,
        dueTimeText: String,
        completed: Boolean
    ) {
        viewModelScope.launch {
            repository.updateTask(
                taskId, title, notes, category, priority, dueDateText, dueTimeText, completed
            )
                .onSuccess { _actionMessage.value = "Task updated." }
                .onFailure { err ->
                    _actionMessage.value = friendlyFirestoreMessage(err, "Could not update task.")
                }
        }
    }

    fun deleteTask(taskId: String) {
        if (taskId.isBlank()) return
        viewModelScope.launch {
            repository.deleteTask(taskId)
                .onSuccess { _actionMessage.value = "Task removed." }
                .onFailure { err ->
                    _actionMessage.value = friendlyFirestoreMessage(err, "Could not delete task.")
                }
        }
    }

    companion object {
        fun provideFactory(repository: FirestoreRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { PlannerViewModel(repository) }
            }
    }
}
