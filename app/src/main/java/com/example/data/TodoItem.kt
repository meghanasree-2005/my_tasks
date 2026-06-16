package com.example.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TodoCategory(
    val label: String,
    val colorHex: Long,
    val iconName: String
) {
    WORK("Work", 0xFF6366F1, "Work"),             // Indigo
    PERSONAL("Personal", 0xFF14B8A6, "Person"),       // Teal
    SHOPPING("Shopping", 0xFFEC4899, "ShoppingCart"), // Pink
    HEALTH("Health", 0xFF10B981, "Favorite"),         // Emerald
    URGENT("Urgent", 0xFFEF4444, "Warning"),          // Red
    LEARNING("Learning", 0xFFF59E0B, "Book"),         // Amber
    NONE("General", 0xFF6B7280, "Label");             // Grey

    fun getColor() = Color(colorHex)
    
    fun getIcon(): ImageVector {
        return when (iconName) {
            "Work" -> Icons.Default.Work
            "Person" -> Icons.Default.Person
            "ShoppingCart" -> Icons.Default.ShoppingCart
            "Favorite" -> Icons.Default.Favorite
            "Warning" -> Icons.Default.Warning
            "Book" -> Icons.Default.Book
            else -> Icons.Default.Label
        }
    }
}

enum class RecurrenceInterval(val label: String) {
    NONE("None"),
    DAILY("Daily"),
    WEEKLY("Weekly")
}

enum class TodoPriority(val label: String, val colorHex: Long) {
    LOW("Low", 0xFF9CA3AF),      // Gray
    MEDIUM("Medium", 0xFFF59E0B),  // Amber/Yellow
    HIGH("High", 0xFFEF4444);    // Red

    fun getColor() = Color(colorHex)
}

@Entity(tableName = "todo_items")
data class TodoItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String = "",
    val isCompleted: Boolean = false,
    val category: String = TodoCategory.NONE.name,
    val dueDate: Long? = null,
    val reminderTime: Long? = null,
    val recurrence: String = RecurrenceInterval.NONE.name,
    val priority: String = TodoPriority.MEDIUM.name,
    val isPinned: Boolean = false,
    val customOrder: Int = 0,
    val createdDate: Long = System.currentTimeMillis()
) {
    val categoryEnum: TodoCategory
        get() = try {
            TodoCategory.valueOf(category)
        } catch (e: Exception) {
            TodoCategory.NONE
        }

    val recurrenceEnum: RecurrenceInterval
        get() = try {
            RecurrenceInterval.valueOf(recurrence)
        } catch (e: Exception) {
            RecurrenceInterval.NONE
        }

    val priorityEnum: TodoPriority
        get() = try {
            TodoPriority.valueOf(priority)
        } catch (e: Exception) {
            TodoPriority.MEDIUM
        }
}
