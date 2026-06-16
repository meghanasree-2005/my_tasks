package com.example.data

import kotlinx.coroutines.flow.Flow

class TodoRepository(private val todoDao: TodoDao) {
    val allTodos: Flow<List<TodoItem>> = todoDao.getAllTodos()

    suspend fun getTodoById(id: Int): TodoItem? {
        return todoDao.getTodoById(id)
    }

    suspend fun insertTodo(item: TodoItem): Long {
        return todoDao.insertTodo(item)
    }

    suspend fun updateTodo(item: TodoItem) {
        todoDao.updateTodo(item)
    }

    suspend fun deleteTodo(item: TodoItem) {
        todoDao.deleteTodo(item)
    }

    suspend fun deleteTodoById(id: Int) {
        todoDao.deleteTodoById(id)
    }
}
