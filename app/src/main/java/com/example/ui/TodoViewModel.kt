package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.utils.TodoNotificationHelper
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

class TodoViewModel(application: Application) : AndroidViewModel(application) {
    private val database = TodoDatabase.getDatabase(application)
    private val repository = TodoRepository(database.todoDao())

    private val sharedPrefs = application.getSharedPreferences("todo_prefs", Context.MODE_PRIVATE)

    // Theme Mode
    private val _themeMode = MutableStateFlow(getSavedThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    // Filters and Search query
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<TodoCategory?>(null)
    val selectedCategoryFilter: StateFlow<TodoCategory?> = _selectedCategoryFilter.asStateFlow()

    // Combined filtered todos state flow
    val allTodos: StateFlow<List<TodoItem>> = repository.allTodos.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val uiState: StateFlow<List<TodoItem>> = combine(
        repository.allTodos,
        _searchQuery,
        _selectedCategoryFilter
    ) { todos, query, category ->
        todos.filter { item ->
            val matchesSearch = item.title.contains(query, ignoreCase = true) ||
                    item.description.contains(query, ignoreCase = true)
            val matchesCategory = category == null || item.category == category.name
            matchesSearch && matchesCategory
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCategoryFilter(category: TodoCategory?) {
        _selectedCategoryFilter.value = category
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        sharedPrefs.edit().putString("theme_mode", mode.name).apply()
    }

    private fun getSavedThemeMode(): ThemeMode {
        val saved = sharedPrefs.getString("theme_mode", ThemeMode.LIGHT.name)
        return try {
            ThemeMode.valueOf(saved ?: ThemeMode.LIGHT.name)
        } catch (e: Exception) {
            ThemeMode.LIGHT
        }
    }

    // Task Actions
    fun addTodo(
        title: String,
        description: String,
        category: TodoCategory,
        recurrence: RecurrenceInterval,
        priority: TodoPriority,
        reminderTime: Long?
    ) {
        viewModelScope.launch {
            val currentTodos = repository.allTodos.firstOrNull() ?: emptyList()
            val maxOrder = currentTodos.maxOfOrNull { it.customOrder } ?: 0
            val item = TodoItem(
                title = title,
                description = description,
                category = category.name,
                recurrence = recurrence.name,
                priority = priority.name,
                customOrder = maxOrder + 1,
                reminderTime = reminderTime
            )
            val generatedId = repository.insertTodo(item)
            if (reminderTime != null) {
                val scheduledItem = item.copy(id = generatedId.toInt())
                TodoNotificationHelper.scheduleReminder(getApplication(), scheduledItem)
            }
        }
    }

    fun toggleTodoPinned(item: TodoItem) {
        viewModelScope.launch {
            val updated = item.copy(isPinned = !item.isPinned)
            repository.updateTodo(updated)
        }
    }

    fun reorderTodos(todosList: List<TodoItem>, fromIndex: Int, toIndex: Int) {
        if (fromIndex !in todosList.indices || toIndex !in todosList.indices) return
        viewModelScope.launch {
            val list = todosList.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            // Re-assign customOrder to match their position in the relative list
            list.forEachIndexed { index, todoItem ->
                if (todoItem.customOrder != index) {
                    repository.updateTodo(todoItem.copy(customOrder = index))
                }
            }
        }
    }

    private fun calculateNextOccurrence(time: Long, recurrence: RecurrenceInterval): Long {
        val calendar = java.util.Calendar.getInstance().apply {
            timeInMillis = time
        }
        when (recurrence) {
            RecurrenceInterval.DAILY -> calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
            RecurrenceInterval.WEEKLY -> calendar.add(java.util.Calendar.WEEK_OF_YEAR, 1)
            else -> {}
        }
        return calendar.timeInMillis
    }

    fun toggleTodoCompleted(item: TodoItem) {
        viewModelScope.launch {
            val updated = item.copy(isCompleted = !item.isCompleted)
            repository.updateTodo(updated)
            if (updated.isCompleted) {
                TodoNotificationHelper.cancelReminder(getApplication(), updated)

                // Recurrence: auto-recreate a new identical task for the next recurrence interval!
                if (updated.recurrenceEnum != RecurrenceInterval.NONE) {
                    val nextDueDate = updated.dueDate?.let { calculateNextOccurrence(it, updated.recurrenceEnum) }
                    val nextReminderTime = updated.reminderTime?.let { calculateNextOccurrence(it, updated.recurrenceEnum) }

                    val recurringNewTodo = TodoItem(
                        title = updated.title,
                        description = updated.description,
                        category = updated.category,
                        dueDate = nextDueDate,
                        reminderTime = nextReminderTime,
                        recurrence = updated.recurrence,
                        priority = updated.priority
                    )
                    val newId = repository.insertTodo(recurringNewTodo)
                    if (nextReminderTime != null) {
                        TodoNotificationHelper.scheduleReminder(
                            getApplication(),
                            recurringNewTodo.copy(id = newId.toInt())
                        )
                    }
                }
            } else {
                if (updated.reminderTime != null && updated.reminderTime > System.currentTimeMillis()) {
                    TodoNotificationHelper.scheduleReminder(getApplication(), updated)
                }
            }
        }
    }

    fun deleteTodo(item: TodoItem) {
        viewModelScope.launch {
            TodoNotificationHelper.cancelReminder(getApplication(), item)
            repository.deleteTodo(item)
        }
    }

    fun clearCompletedTodos() {
        viewModelScope.launch {
            val list = repository.allTodos.firstOrNull() ?: emptyList()
            list.filter { it.isCompleted }.forEach { item ->
                TodoNotificationHelper.cancelReminder(getApplication(), item)
                repository.deleteTodo(item)
            }
        }
    }

    fun resetAllTodos() {
        viewModelScope.launch {
            val list = repository.allTodos.firstOrNull() ?: emptyList()
            list.forEach { item ->
                TodoNotificationHelper.cancelReminder(getApplication(), item)
                repository.deleteTodo(item)
            }
        }
    }

    fun updateTodo(
        id: Int,
        title: String,
        description: String,
        category: TodoCategory,
        recurrence: RecurrenceInterval,
        priority: TodoPriority,
        reminderTime: Long?
    ) {
        viewModelScope.launch {
            val currentList = repository.allTodos.firstOrNull() ?: emptyList()
            val existing = currentList.find { it.id == id } ?: return@launch
            
            if (existing.reminderTime != reminderTime) {
                TodoNotificationHelper.cancelReminder(getApplication(), existing)
            }
            
            val updated = existing.copy(
                title = title,
                description = description,
                category = category.name,
                recurrence = recurrence.name,
                priority = priority.name,
                reminderTime = reminderTime
            )
            repository.updateTodo(updated)
            
            if (reminderTime != null && reminderTime > System.currentTimeMillis() && !updated.isCompleted) {
                TodoNotificationHelper.scheduleReminder(getApplication(), updated)
            }
        }
    }
}
