package com.example

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.RecurrenceInterval
import com.example.data.TodoCategory
import com.example.data.TodoItem
import com.example.data.TodoPriority
import com.example.ui.ThemeMode
import com.example.ui.TodoViewModel
import com.example.ui.theme.MyApplicationTheme
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    private val viewModel: TodoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeModeState by viewModel.themeMode.collectAsStateWithLifecycle()
            
            // Check dynamic dark theme preferences
            val darkTheme = when (themeModeState) {
                ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Using our curated palette by setting dynamicColor to false
            MyApplicationTheme(darkTheme = darkTheme, dynamicColor = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TodoMainScreen(viewModel = viewModel, activeThemeMode = themeModeState)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodoMainScreen(
    viewModel: TodoViewModel,
    activeThemeMode: ThemeMode
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    
    val todos by viewModel.uiState.collectAsStateWithLifecycle()
    val allTodos by viewModel.allTodos.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    
    var isAddDialogOpen by remember { mutableStateOf(false) }
    var editingTodo by remember { mutableStateOf<TodoItem?>(null) }
    var currentTab by remember { mutableStateOf(0) }

    // Alert Permission State for Android 13+
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            Toast.makeText(context, "Notification permission enabled!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Notifications disabled. Reminders will only show in-app.", Toast.LENGTH_LONG).show()
        }
    }

    // Identify the next soonest upcoming uncompleted todo with a reminder
    val upcomingTodo = remember(todos) {
        todos.filter { !it.isCompleted && it.reminderTime != null && it.reminderTime!! > System.currentTimeMillis() }
            .minByOrNull { it.reminderTime!! }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("main_screen_scaffold"),
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            ) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = "Tasks"
                        )
                    },
                    label = { Text("Tasks") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Planner"
                        )
                    },
                    label = { Text("Planner") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Tag,
                            contentDescription = "Tags"
                        )
                    },
                    label = { Text("Tags") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Config"
                        )
                    },
                    label = { Text("Config") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isAddDialogOpen = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("add_todo_fab"),
                shape = RoundedCornerShape(16.dp) // Premium rounded-2xl style from HTML
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Task",
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        floatingActionButtonPosition = FabPosition.End
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            
            val headerTitle = when (currentTab) {
                0 -> "My Tasks"
                1 -> "Planner"
                2 -> "Tags View"
                else -> "Settings"
            }

            // Header with Theme Toggle & "FOCUS" tag
            HeaderSection(
                title = headerTitle,
                activeThemeMode = activeThemeMode,
                uncompletedCount = todos.count { !it.isCompleted },
                onThemeSelected = { viewModel.setThemeMode(it) }
            )

            when (currentTab) {
                0 -> {
                    // Integrated Push Notifications & Reminder Banner matching HTML
                    UpcomingReminderBanner(
                        upcomingTodo = upcomingTodo,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )

                    // Search Bar Component
                    SearchBarComponent(
                        searchQuery = searchQuery,
                        onQueryChanged = { viewModel.setSearchQuery(it) },
                        focusManager = focusManager
                    )

                    // Category Filter Pills Component
                    CategoryFilterPills(
                        selectedCategory = selectedCategory,
                        onCategorySelected = { viewModel.setCategoryFilter(it) }
                    )

                    // Real-time task completion & category statistics section
                    TaskStatisticsSection(allTodos = allTodos)

                    // Todo List Section
                    TaskListSection(
                        todos = todos,
                        onToggleComplete = { viewModel.toggleTodoCompleted(it) },
                        onTogglePinned = { viewModel.toggleTodoPinned(it) },
                        onReorder = { list, from, to -> viewModel.reorderTodos(list, from, to) },
                        onDelete = { viewModel.deleteTodo(it) },
                        onEditTask = { editingTodo = it }
                    )
                }
                1 -> {
                    PlannerSection(
                        todos = allTodos,
                        onToggleComplete = { viewModel.toggleTodoCompleted(it) },
                        onTogglePinned = { viewModel.toggleTodoPinned(it) },
                        onDelete = { viewModel.deleteTodo(it) },
                        onEditTask = { editingTodo = it }
                    )
                }
                2 -> {
                    TagsViewSection(
                        todos = allTodos,
                        onToggleComplete = { viewModel.toggleTodoCompleted(it) },
                        onTogglePinned = { viewModel.toggleTodoPinned(it) },
                        onDelete = { viewModel.deleteTodo(it) },
                        onEditTask = { editingTodo = it }
                    )
                }
                3 -> {
                    ConfigSection(
                        todos = allTodos,
                        activeThemeMode = activeThemeMode,
                        onThemeSelected = { viewModel.setThemeMode(it) },
                        onClearCompleted = { viewModel.clearCompletedTodos() },
                        onResetAll = { viewModel.resetAllTodos() }
                    )
                }
            }
        }

        // Add Task Dialog Form
        if (isAddDialogOpen) {
            AddTaskDialog(
                onDismiss = { isAddDialogOpen = false },
                onTaskCreated = { title, desc, category, recurrence, priority, reminder ->
                    viewModel.addTodo(title, desc, category, recurrence, priority, reminder)
                    isAddDialogOpen = false
                    Toast.makeText(context, "Task created successfully!", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Edit Task Dialog Form
        editingTodo?.let { item ->
            EditTaskDialog(
                item = item,
                onDismiss = { editingTodo = null },
                onTaskUpdated = { title, desc, category, recurrence, priority, reminder ->
                    viewModel.updateTodo(item.id, title, desc, category, recurrence, priority, reminder)
                    editingTodo = null
                    Toast.makeText(context, "Task updated successfully!", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
fun HeaderSection(
    title: String = "My Tasks",
    activeThemeMode: ThemeMode,
    uncompletedCount: Int,
    onThemeSelected: (ThemeMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FOCUS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Theme toggle container styled beautifully
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(4.dp)
                ) {
                    IconButton(
                        onClick = { onThemeSelected(ThemeMode.LIGHT) },
                        modifier = Modifier
                            .size(32.dp)
                            .background(
                                if (activeThemeMode == ThemeMode.LIGHT) MaterialTheme.colorScheme.primary else Color.Transparent,
                                CircleShape
                            )
                            .testTag("theme_btn_light")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LightMode,
                            contentDescription = "Light Mode",
                            tint = if (activeThemeMode == ThemeMode.LIGHT) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { onThemeSelected(ThemeMode.DARK) },
                        modifier = Modifier
                            .size(32.dp)
                            .background(
                                if (activeThemeMode == ThemeMode.DARK) MaterialTheme.colorScheme.primary else Color.Transparent,
                                CircleShape
                            )
                            .testTag("theme_btn_dark")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DarkMode,
                            contentDescription = "Dark Mode",
                            tint = if (activeThemeMode == ThemeMode.DARK) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Profile JD Initial Badge
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "JD",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (uncompletedCount == 1) "1 pending task" else "$uncompletedCount pending tasks",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun UpcomingReminderBanner(
    upcomingTodo: TodoItem?,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    val bg = MaterialTheme.colorScheme.primaryContainer
    val borderCol = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    val iconBg = MaterialTheme.colorScheme.primary
    val iconTint = MaterialTheme.colorScheme.onPrimary
    val textColor = MaterialTheme.colorScheme.onPrimaryContainer
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .testTag("upcoming_reminder_banner"),
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderCol),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (!hasNotificationPermission) Icons.Default.NotificationsActive else if (upcomingTodo != null) Icons.Default.Bolt else Icons.Default.Lightbulb,
                        contentDescription = "Notification Icon",
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
                
                Column {
                    Text(
                        text = if (!hasNotificationPermission) "Enable Push Alerts" else if (upcomingTodo != null) "Upcoming Reminder" else "Productivity Tip",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = textColor
                    )
                    Text(
                        text = if (!hasNotificationPermission) {
                            "Get notified for your scheduled tasks."
                        } else if (upcomingTodo != null) {
                            "${upcomingTodo.title} - ${formatReminder(upcomingTodo.reminderTime!!)}"
                        } else {
                            "Schedule your tasks to stay organized & complete them!"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            
            if (!hasNotificationPermission) {
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = textColor,
                        contentColor = iconTint
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("ENABLE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else if (upcomingTodo != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(textColor)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("ACTIVE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = iconTint)
                }
            }
        }
    }
}

@Composable
fun SearchBarComponent(
    searchQuery: String,
    onQueryChanged: (String) -> Unit,
    focusManager: androidx.compose.ui.focus.FocusManager
) {
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onQueryChanged,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("search_bar"),
        placeholder = { Text("Search tasks...") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search"
            )
        },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onQueryChanged("") }) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear Search"
                    )
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
fun CategoryFilterPills(
    selectedCategory: TodoCategory?,
    onCategorySelected: (TodoCategory?) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategorySelected(null) },
                label = { Text("All") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.List,
                        contentDescription = "All categories",
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("category_pill_all")
            )
        }

        items(TodoCategory.values()) { category ->
            val isSelected = selectedCategory == category
            FilterChip(
                selected = isSelected,
                onClick = { onCategorySelected(if (isSelected) null else category) },
                label = { Text(category.label) },
                leadingIcon = {
                    Icon(
                        imageVector = category.getIcon(),
                        contentDescription = category.label,
                        modifier = Modifier.size(16.dp),
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else category.getColor()
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = category.getColor(),
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("category_pill_${category.name.lowercase()}")
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ColumnScope.TaskListSection(
    todos: List<TodoItem>,
    onToggleComplete: (TodoItem) -> Unit,
    onTogglePinned: (TodoItem) -> Unit,
    onReorder: (List<TodoItem>, Int, Int) -> Unit,
    onDelete: (TodoItem) -> Unit,
    onEditTask: (TodoItem) -> Unit
) {
    if (todos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                     imageVector = Icons.Default.CheckCircle,
                     contentDescription = "Empty",
                     tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                     modifier = Modifier.size(80.dp)
                )
                Text(
                     text = "All clear!",
                     style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                     color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                     text = "Create a task with category tags and push reminders to stay on top of things.",
                     style = MaterialTheme.typography.bodyMedium,
                     color = MaterialTheme.colorScheme.onSurfaceVariant,
                     lineHeight = 20.sp,
                     modifier = Modifier.padding(horizontal = 16.dp),
                     textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    } else {
        val pending = remember(todos) { todos.filter { !it.isCompleted } }
        val completed = remember(todos) { todos.filter { it.isCompleted } }
        var isDoneExpanded by remember { mutableStateOf(true) }

        var draggedItemId by remember { mutableStateOf<Int?>(null) }
        var dragAccumulatedOffset by remember { mutableStateOf(0f) }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("task_lazy_column"),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Pending Section Header
            if (pending.isNotEmpty()) {
                item {
                    Text(
                        text = "TODAY (${pending.size})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp, top = 8.dp)
                    )
                }

                // 2. Pending Items with animateItem() and dragging support
                items(pending, key = { item -> item.id }) { item ->
                    val dragModifier = Modifier.pointerInput(item.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggedItemId = item.id
                                dragAccumulatedOffset = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumulatedOffset += dragAmount.y
                                val threshold = 80.dp.toPx()
                                if (dragAccumulatedOffset > threshold) {
                                    val currentIndex = pending.indexOfFirst { it.id == item.id }
                                    if (currentIndex != -1 && currentIndex < pending.size - 1) {
                                        val fromIdx = todos.indexOfFirst { it.id == pending[currentIndex].id }
                                        val toIdx = todos.indexOfFirst { it.id == pending[currentIndex + 1].id }
                                        if (fromIdx != -1 && toIdx != -1) {
                                            onReorder(todos, fromIdx, toIdx)
                                        }
                                        dragAccumulatedOffset = 0f
                                    }
                                } else if (dragAccumulatedOffset < -threshold) {
                                    val currentIndex = pending.indexOfFirst { it.id == item.id }
                                    if (currentIndex > 0) {
                                        val fromIdx = todos.indexOfFirst { it.id == pending[currentIndex].id }
                                        val toIdx = todos.indexOfFirst { it.id == pending[currentIndex - 1].id }
                                        if (fromIdx != -1 && toIdx != -1) {
                                            onReorder(todos, fromIdx, toIdx)
                                        }
                                        dragAccumulatedOffset = 0f
                                    }
                                }
                            },
                            onDragEnd = {
                                draggedItemId = null
                                dragAccumulatedOffset = 0f
                            },
                            onDragCancel = {
                                draggedItemId = null
                                dragAccumulatedOffset = 0f
                            }
                        )
                    }

                    val isDragged = draggedItemId == item.id
                     TaskCard(
                        item = item,
                        onToggleComplete = { onToggleComplete(item) },
                        onTogglePinned = { onTogglePinned(item) },
                        onDelete = { onDelete(item) },
                        onEdit = { onEditTask(item) },
                        dragModifier = dragModifier,
                        modifier = Modifier
                            .animateItem()
                            .graphicsLayer(
                                translationY = if (isDragged) dragAccumulatedOffset else 0f,
                                scaleX = if (isDragged) 1.04f else 1.0f,
                                scaleY = if (isDragged) 1.04f else 1.0f,
                                shadowElevation = if (isDragged) 24f else 0f
                            )
                    )
                }
            } else if (completed.isEmpty()) {
                // Should show today header even if empty if there's no completed either (unlikely since todos is not empty)
                item {
                    Text(
                        text = "TODAY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp, top = 8.dp)
                    )
                }
            }

            // 3. Completed Section Header
            if (completed.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isDoneExpanded = !isDoneExpanded }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isDoneExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Toggle Completed Section",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "COMPLETED (${completed.size})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        
                        HorizontalDivider(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                        )
                    }
                }

                // 4. Completed Items (visible only if expanded) with animateItem() and dragging support
                if (isDoneExpanded) {
                    items(completed, key = { item -> item.id }) { item ->
                        val dragModifier = Modifier.pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggedItemId = item.id
                                    dragAccumulatedOffset = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragAccumulatedOffset += dragAmount.y
                                    val threshold = 80.dp.toPx()
                                    if (dragAccumulatedOffset > threshold) {
                                        val currentIndex = completed.indexOfFirst { it.id == item.id }
                                        if (currentIndex != -1 && currentIndex < completed.size - 1) {
                                            val fromIdx = todos.indexOfFirst { it.id == completed[currentIndex].id }
                                            val toIdx = todos.indexOfFirst { it.id == completed[currentIndex + 1].id }
                                            if (fromIdx != -1 && toIdx != -1) {
                                                onReorder(todos, fromIdx, toIdx)
                                            }
                                            dragAccumulatedOffset = 0f
                                        }
                                    } else if (dragAccumulatedOffset < -threshold) {
                                        val currentIndex = completed.indexOfFirst { it.id == item.id }
                                        if (currentIndex > 0) {
                                            val fromIdx = todos.indexOfFirst { it.id == completed[currentIndex].id }
                                            val toIdx = todos.indexOfFirst { it.id == completed[currentIndex - 1].id }
                                            if (fromIdx != -1 && toIdx != -1) {
                                                onReorder(todos, fromIdx, toIdx)
                                            }
                                            dragAccumulatedOffset = 0f
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggedItemId = null
                                    dragAccumulatedOffset = 0f
                                },
                                onDragCancel = {
                                    draggedItemId = null
                                    dragAccumulatedOffset = 0f
                                }
                            )
                        }

                        val isDragged = draggedItemId == item.id
                        TaskCard(
                            item = item,
                            onToggleComplete = { onToggleComplete(item) },
                            onTogglePinned = { onTogglePinned(item) },
                            onDelete = { onDelete(item) },
                            onEdit = { onEditTask(item) },
                            dragModifier = dragModifier,
                            modifier = Modifier
                                .animateItem()
                                .graphicsLayer(
                                    translationY = if (isDragged) dragAccumulatedOffset else 0f,
                                    scaleX = if (isDragged) 1.04f else 1.0f,
                                    scaleY = if (isDragged) 1.04f else 1.0f,
                                    shadowElevation = if (isDragged) 24f else 0f
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TaskCard(
    item: TodoItem,
    onToggleComplete: () -> Unit,
    onTogglePinned: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    dragModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val category = item.categoryEnum
    val cardAlpha = if (item.isCompleted) 0.6f else 1.0f

    // Animated checkbox scale when completed
    val checkBoxScale by animateFloatAsState(
        targetValue = if (item.isCompleted) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "checkbox_scale"
    )

    // Animated strikethrough progress from left to right
    val strikethroughProgress by animateFloatAsState(
        targetValue = if (item.isCompleted) 1f else 0f,
        animationSpec = spring(stiffness = 250f),
        label = "strikethrough_progress"
    )

    val textColor = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("todo_item_${item.id}")
            .border(
                width = 1.dp,
                color = if (item.isCompleted) Color.Transparent else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isCompleted) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.4f) // bg-[#1C1B1F]/40
            } else {
                MaterialTheme.colorScheme.surface // bg-[#1C1B1F]
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Drag handle on the far left
            Icon(
                imageVector = Icons.Default.DragHandle,
                contentDescription = "Drag to reorder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = dragModifier
                    .padding(end = 8.dp)
                    .size(18.dp)
                    .testTag("drag_handle_${item.id}")
            )

            // Rounded custom checkbox target
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .scale(checkBoxScale)
                    .clip(CircleShape)
                    .background(
                        if (item.isCompleted) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        CircleShape
                    )
                    .clickable { onToggleComplete() }
                    .testTag("checkbox_${item.id}"),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = item.isCompleted,
                    enter = scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f)) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Completed",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Task info block
            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(cardAlpha)
            ) {
                // Outer box to draw an animated hand-drawn horizontal strikethrough line
                Box(
                    modifier = Modifier.drawBehind {
                        if (strikethroughProgress > 0f) {
                            val lineColor = textColor.copy(alpha = 0.5f)
                            val y = size.height / 2f
                            drawLine(
                                color = lineColor,
                                start = androidx.compose.ui.geometry.Offset(0f, y),
                                end = androidx.compose.ui.geometry.Offset(size.width * strikethroughProgress, y),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
                    }
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = textColor
                    )
                }
                
                if (item.description.isNotEmpty()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Category custom tag
                    Row(
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                CircleShape
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Category unique identity dot
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(category.getColor())
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = category.label.uppercase(),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.5.sp
                        )
                    }

                    // Priority Badge
                    val priority = item.priorityEnum
                    val prColor = priority.getColor()
                    Row(
                        modifier = Modifier
                            .background(
                                prColor.copy(alpha = 0.15f),
                                CircleShape
                            )
                            .border(
                                width = 0.75.dp,
                                color = prColor.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(prColor)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = priority.label.uppercase(),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = prColor,
                            letterSpacing = 0.5.sp
                        )
                    }

                    // Recurrence Badge
                    if (item.recurrenceEnum != RecurrenceInterval.NONE) {
                        Row(
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    CircleShape
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Recurrence Interval",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = item.recurrenceEnum.label.uppercase(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                    // Push alert reminder indicator
                    if (item.reminderTime != null) {
                        val isUpcomingValue = item.reminderTime > System.currentTimeMillis()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(
                                    if (isUpcomingValue) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
                                    },
                                    CircleShape
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Icon(
                                imageVector = if (isUpcomingValue) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                contentDescription = "Reminder",
                                tint = if (isUpcomingValue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = formatReminder(item.reminderTime),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isUpcomingValue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Edit action button styled elegantly
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("edit_btn_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Item",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Pin / Unpin action button styled elegantly with rotation effect
            IconButton(
                onClick = onTogglePinned,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pin_btn_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = if (item.isPinned) "Unpin task" else "Pin task",
                    tint = if (item.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp).graphicsLayer(
                        rotationZ = if (item.isPinned) 0f else -45f
                    )
                )
            }

            // Delete action button styled elegantly
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("delete_btn_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Item",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
fun AddTaskDialog(
    onDismiss: () -> Unit,
    onTaskCreated: (String, String, TodoCategory, RecurrenceInterval, TodoPriority, Long?) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(TodoCategory.NONE) }
    var selectedRecurrence by remember { mutableStateOf(RecurrenceInterval.NONE) }
    var selectedPriority by remember { mutableStateOf(TodoPriority.MEDIUM) }
    var reminderTime by remember { mutableStateOf<Long?>(null) }

    // Speech Recognition Launchers
    val titleVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val results = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.firstOrNull() ?: ""
            if (spokenText.isNotEmpty()) {
                title = spokenText
            }
        }
    }

    val descVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val results = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.firstOrNull() ?: ""
            if (spokenText.isNotEmpty()) {
                description = spokenText
            }
        }
    }

    val triggerVoiceInput = { launcher: androidx.activity.result.ActivityResultLauncher<Intent>, prompt: String ->
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            }
            launcher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Voice input not supported on this device.", Toast.LENGTH_LONG).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "New Todo Task",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("add_task_form"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Title Field
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title *") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_title"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { triggerVoiceInput(titleVoiceLauncher, "Speak your task title...") },
                            modifier = Modifier.testTag("voice_input_title")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Input Title",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )

                // Description Field
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_desc"),
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { triggerVoiceInput(descVoiceLauncher, "Speak your task description...") },
                            modifier = Modifier.testTag("voice_input_description")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Input Description",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )

                // Category Selection Box Title
                Text(
                    text = "Category Tagging",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                // Horizontal scroll list of categories inside dialog
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(TodoCategory.values()) { category ->
                        val isSelected = selectedCategory == category
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) category.getColor() else category.getColor().copy(alpha = 0.08f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) Color.Transparent else category.getColor().copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedCategory = category }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("dialog_tag_${category.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = category.getIcon(),
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else category.getColor(),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = category.label,
                                    color = if (isSelected) Color.White else category.getColor(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Recurrence Selection Title
                Text(
                    text = "Recurrence Period",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                // Row of recurrence options (None, Daily, Weekly)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecurrenceInterval.values().forEach { interval ->
                        val isSelected = selectedRecurrence == interval
                        val badgeBg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        val badgeColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        val borderAlpha = if (isSelected) 0f else 0.15f
                        
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeBg)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = borderAlpha),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedRecurrence = interval }
                                .padding(vertical = 8.dp)
                                .testTag("dialog_recurrence_${interval.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = interval.label,
                                color = badgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Priority Selection Title
                Text(
                    text = "Priority Level",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )

                // Row of priority options (Low, Medium, High)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TodoPriority.values().forEach { prio ->
                        val isSelected = selectedPriority == prio
                        val badgeBg = if (isSelected) prio.getColor() else prio.getColor().copy(alpha = 0.12f)
                        val badgeColor = if (isSelected) Color.White else prio.getColor()
                        val borderAlpha = if (isSelected) 0f else 0.25f
                        
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeBg)
                                .border(
                                    width = 1.dp,
                                    color = prio.getColor().copy(alpha = borderAlpha),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedPriority = prio }
                                .padding(vertical = 8.dp)
                                .testTag("dialog_priority_${prio.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = prio.label,
                                color = badgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Custom Push-Notification reminder picker trigger
                if (reminderTime == null) {
                    OutlinedButton(
                        onClick = {
                            val calendar = Calendar.getInstance()
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    calendar.set(Calendar.YEAR, year)
                                    calendar.set(Calendar.MONTH, month)
                                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                    
                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                                            calendar.set(Calendar.MINUTE, minute)
                                            calendar.set(Calendar.SECOND, 0)
                                            calendar.set(Calendar.MILLISECOND, 0)
                                            
                                            if (calendar.timeInMillis > System.currentTimeMillis()) {
                                                reminderTime = calendar.timeInMillis
                                            } else {
                                                Toast.makeText(context, "Cannot select past time for push reminder!", Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        calendar.get(Calendar.HOUR_OF_DAY),
                                        calendar.get(Calendar.MINUTE),
                                        false
                                    ).show()
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_set_reminder"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Push Reminder Notification")
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Active Reminder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatReminder(reminderTime!!),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { reminderTime = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove Reminder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onTaskCreated(title, description, selectedCategory, selectedRecurrence, selectedPriority, reminderTime) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("btn_save_task")
            ) {
                Text("Create Task")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_cancel_task")
            ) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EditTaskDialog(
    item: TodoItem,
    onDismiss: () -> Unit,
    onTaskUpdated: (String, String, TodoCategory, RecurrenceInterval, TodoPriority, Long?) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(item.title) }
    var description by remember { mutableStateOf(item.description) }
    var selectedCategory by remember { mutableStateOf(item.categoryEnum) }
    var selectedRecurrence by remember { mutableStateOf(item.recurrenceEnum) }
    var selectedPriority by remember { mutableStateOf(item.priorityEnum) }
    var reminderTime by remember { mutableStateOf<Long?>(item.reminderTime) }

    // Speech Recognition Launchers
    val titleVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val results = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.firstOrNull() ?: ""
            if (spokenText.isNotEmpty()) {
                title = spokenText
            }
        }
    }

    val descVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val results = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = results?.firstOrNull() ?: ""
            if (spokenText.isNotEmpty()) {
                description = spokenText
            }
        }
    }

    val triggerVoiceInput = { launcher: androidx.activity.result.ActivityResultLauncher<Intent>, prompt: String ->
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            }
            launcher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Voice input not supported on this device.", Toast.LENGTH_LONG).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Edit Task",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("edit_task_form"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Title Field
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_title_edit"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { triggerVoiceInput(titleVoiceLauncher, "Speak your task title") }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Input Title"
                            )
                        }
                    }
                )

                // Description Field
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_desc_edit"),
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { triggerVoiceInput(descVoiceLauncher, "Speak your task description") }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Input Description"
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Priority Selection
                Text("Priority Level", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TodoPriority.values().forEach { priority ->
                        val isSelected = selectedPriority == priority
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedPriority = priority },
                            label = { Text(priority.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = priority.getColor().copy(alpha = 0.2f),
                                selectedLabelColor = priority.getColor()
                            ),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Category Tag Selection
                Text("Category Tag", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TodoCategory.values().forEach { category ->
                        val isSelected = selectedCategory == category
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = category },
                            label = { Text(category.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = category.getIcon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Recurrence Selection
                Text("Repeat Recurrence", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecurrenceInterval.values().forEach { recurrence ->
                        val isSelected = selectedRecurrence == recurrence
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedRecurrence = recurrence },
                            label = { Text(recurrence.label) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Push Reminder Picker/Display Container
                if (reminderTime == null) {
                    Button(
                        onClick = {
                            val calendar = Calendar.getInstance()
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    calendar.set(Calendar.YEAR, year)
                                    calendar.set(Calendar.MONTH, month)
                                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                    
                                    android.app.TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                                            calendar.set(Calendar.MINUTE, minute)
                                            calendar.set(Calendar.SECOND, 0)
                                            calendar.set(Calendar.MILLISECOND, 0)
                                            
                                            if (calendar.timeInMillis > System.currentTimeMillis()) {
                                                reminderTime = calendar.timeInMillis
                                            } else {
                                                Toast.makeText(context, "Cannot select past time for push reminder!", Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        calendar.get(Calendar.HOUR_OF_DAY),
                                        calendar.get(Calendar.MINUTE),
                                        false
                                    ).show()
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                             ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_set_reminder_edit"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Push Reminder Notification")
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Active Reminder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatReminder(reminderTime!!),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { reminderTime = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove Reminder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onTaskUpdated(title, description, selectedCategory, selectedRecurrence, selectedPriority, reminderTime) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("btn_save_task_edit")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_cancel_task_edit")
            ) {
                Text("Cancel")
            }
        }
    )
}

// Simple Helper to format reminder timestamps
private fun formatReminder(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}

@Composable
fun TaskStatisticsSection(
    allTodos: List<TodoItem>,
    modifier: Modifier = Modifier
) {
    if (allTodos.isEmpty()) return

    val totalCount = allTodos.size
    val completedCount = allTodos.count { it.isCompleted }
    val pendingCount = totalCount - completedCount
    val completionRate = if (totalCount > 0) completedCount.toFloat() / totalCount else 0f
    val percentText = "${(completionRate * 100).toInt()}%"

    // Collapsible state
    var isExpanded by remember { mutableStateOf(false) }

    // Grouping by Category for details when expanded
    val categoryStatsList = remember(allTodos) {
        allTodos.groupBy { it.categoryEnum }.map { (cat, items) ->
            val catTotal = items.size
            val catCompleted = items.count { it.isCompleted }
            val catRate = if (catTotal > 0) catCompleted.toFloat() / catTotal else 0f
            CategoryStats(cat, catCompleted, catTotal, catRate)
        }.sortedByDescending { it.total }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .testTag("task_statistics_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isExpanded = !isExpanded }
                .padding(16.dp)
        ) {
            // Header Row (Visible Always)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = "Analytics",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "TASK METRICS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isExpanded) "Detailed Performance" else "Completion Rate: $percentText ($completedCount/$totalCount)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse/Expand Analytics" else "Expand Analytics",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Expanded Statistics View
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    // Main stats progress side-by-side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Circular Progress Indicator representing Completion Rate
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(72.dp)
                        ) {
                            CircularProgressIndicator(
                                progress = completionRate,
                                modifier = Modifier.size(72.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 6.dp,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                            )
                            Text(
                                text = percentText,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Text Stats Labels
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total Tasks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$totalCount",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Completed",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$completedCount",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Pending",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$pendingCount",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Category-wise Breakdown Header
                    if (categoryStatsList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "BY CATEGORY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // List of categories and linear progress bars
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            categoryStatsList.forEach { stat ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(stat.category.getColor())
                                            )
                                            Text(
                                                text = stat.category.label.uppercase(),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "${stat.completed}/${stat.total} Completed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    
                                    LinearProgressIndicator(
                                        progress = stat.rate,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = stat.category.getColor(),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

data class CategoryStats(
    val category: TodoCategory,
    val completed: Int,
    val total: Int,
    val rate: Float
)

@Composable
fun ColumnScope.PlannerSection(
    todos: List<TodoItem>,
    onToggleComplete: (TodoItem) -> Unit,
    onTogglePinned: (TodoItem) -> Unit,
    onDelete: (TodoItem) -> Unit,
    onEditTask: (TodoItem) -> Unit
) {
    val context = LocalContext.current
    
    // Grouping logic based on reminderTime
    val todayStart = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    
    val tomorrowStart = todayStart + (24 * 60 * 60 * 1000)
    val dayAfterTomorrowStart = tomorrowStart + (24 * 60 * 60 * 1000)

    val activeTodos = remember(todos) { todos.filter { !it.isCompleted } }

    val todayTasks = remember(activeTodos) {
        activeTodos.filter { 
            it.reminderTime != null && it.reminderTime < tomorrowStart
        }
    }
    
    val tomorrowTasks = remember(activeTodos) {
        activeTodos.filter {
            it.reminderTime != null && it.reminderTime >= tomorrowStart && it.reminderTime < dayAfterTomorrowStart
        }
    }
    
    val upcomingTasks = remember(activeTodos) {
        activeTodos.filter {
            it.reminderTime != null && it.reminderTime >= dayAfterTomorrowStart
        }
    }
    
    val unscheduledTasks = remember(activeTodos) {
        activeTodos.filter { it.reminderTime == null }
    }

    if (activeTodos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = "No Planned Tasks",
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    modifier = Modifier.size(80.dp)
                )
                Text(
                    text = "No pending tasks planned",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Any task you schedule with a reminder will appear here beautifully categorized.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("planner_column"),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (todayTasks.isNotEmpty()) {
                item {
                    Text(
                        text = "TODAY & OVERDUE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(todayTasks, key = { it.id }) { item ->
                    TaskCard(
                        item = item,
                        onToggleComplete = { onToggleComplete(item) },
                        onTogglePinned = { onTogglePinned(item) },
                        onDelete = { onDelete(item) },
                        onEdit = { onEditTask(item) }
                    )
                }
            }

            if (tomorrowTasks.isNotEmpty()) {
                item {
                    Text(
                        text = "TOMORROW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(tomorrowTasks, key = { it.id }) { item ->
                    TaskCard(
                        item = item,
                        onToggleComplete = { onToggleComplete(item) },
                        onTogglePinned = { onTogglePinned(item) },
                        onDelete = { onDelete(item) },
                        onEdit = { onEditTask(item) }
                    )
                }
            }

            if (upcomingTasks.isNotEmpty()) {
                item {
                    Text(
                        text = "UPCOMING",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(upcomingTasks, key = { it.id }) { item ->
                    TaskCard(
                        item = item,
                        onToggleComplete = { onToggleComplete(item) },
                        onTogglePinned = { onTogglePinned(item) },
                        onDelete = { onDelete(item) },
                        onEdit = { onEditTask(item) }
                    )
                }
            }

            if (unscheduledTasks.isNotEmpty()) {
                item {
                    Text(
                        text = "BACKLOG / SOMEDAY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(unscheduledTasks, key = { it.id }) { item ->
                    TaskCard(
                        item = item,
                        onToggleComplete = { onToggleComplete(item) },
                        onTogglePinned = { onTogglePinned(item) },
                        onDelete = { onDelete(item) },
                        onEdit = { onEditTask(item) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.TagsViewSection(
    todos: List<TodoItem>,
    onToggleComplete: (TodoItem) -> Unit,
    onTogglePinned: (TodoItem) -> Unit,
    onDelete: (TodoItem) -> Unit,
    onEditTask: (TodoItem) -> Unit
) {
    var selectedTagFilter by remember { mutableStateOf<TodoCategory?>(null) }
    
    val categoryCounts = remember(todos) {
        TodoCategory.entries.associateWith { category ->
            val list = todos.filter { it.category == category.name }
            val pendingCount = list.count { !it.isCompleted }
            val completedCount = list.count { it.isCompleted }
            Pair(pendingCount, completedCount)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 24.dp)
    ) {
        Text(
            text = "EXPLORE CATEGORIES",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TodoCategory.entries.forEach { category ->
                val counts = categoryCounts[category] ?: Pair(0, 0)
                val isSelected = selectedTagFilter == category
                
                Card(
                    modifier = Modifier
                        .widthIn(min = 100.dp, max = 160.dp)
                        .testTag("tag_card_${category.name}")
                        .clickable {
                            selectedTagFilter = if (isSelected) null else category
                        },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            category.getColor().copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        }
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) category.getColor() else Color.Transparent
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = category.getIcon(),
                                contentDescription = null,
                                tint = category.getColor(),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        
                        Text(
                            text = "${counts.first} Active · ${counts.second} Done",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val displayedTasks = remember(todos, selectedTagFilter) {
            if (selectedTagFilter == null) {
                todos
            } else {
                todos.filter { it.category == selectedTagFilter!!.name }
            }
        }

        Text(
            text = if (selectedTagFilter == null) "ALL TASKS" else "TASKS UNDER ${selectedTagFilter!!.label.uppercase()}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        if (displayedTasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No tasks in this category",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("tag_tasks_column"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(displayedTasks, key = { it.id }) { item ->
                    TaskCard(
                        item = item,
                        onToggleComplete = { onToggleComplete(item) },
                        onTogglePinned = { onTogglePinned(item) },
                        onDelete = { onDelete(item) },
                        onEdit = { onEditTask(item) }
                    )
                }
            }
        }
    }
}

@Composable
fun ColumnScope.ConfigSection(
    todos: List<TodoItem>,
    activeThemeMode: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit,
    onClearCompleted: () -> Unit,
    onResetAll: () -> Unit
) {
    val context = LocalContext.current
    var showConfirmClearCompleted by remember { mutableStateOf(false) }
    var showConfirmClearAll by remember { mutableStateOf(false) }

    // Dynamic stats calculations
    val totalCount = todos.size
    val completedCount = todos.count { it.isCompleted }
    val completionRate = if (totalCount > 0) (completedCount.toFloat() / totalCount) else 0f
    val streakCount = if (completedCount > 0) ((completedCount / 3) + 1) else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        // App Stats Banner Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("config_stats_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "YOUR STREAK",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "$streakCount Days Active 🔥",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Great job keeping focused!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { completionRate },
                        strokeWidth = 6.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        text = "${(completionRate * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Appearance Settings
        Text(
            text = "APPEARANCE",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Theme Preference",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Choose Light, Dark, or System Sync",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val isSelected = activeThemeMode == mode
                        FilterChip(
                            selected = isSelected,
                            onClick = { onThemeSelected(mode) },
                            label = { Text(mode.name) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Database Management
        Text(
            text = "DATABASE & STORAGE",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Clear Completed Tasks
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showConfirmClearCompleted = true }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Clear Completed Tasks",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Permanently remove all completed items from storage",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                // Reset Database
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showConfirmClearAll = true }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Column {
                            Text(
                                text = "Reset Database",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            )
                            Text(
                                text = "Wipe out all settings, tasks, and notifications",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Confirmation Dialog 1: Clear Completed Tasks
        if (showConfirmClearCompleted) {
            AlertDialog(
                onDismissRequest = { showConfirmClearCompleted = false },
                title = { Text("Clear Completed Tasks?", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
                text = { Text("Are you sure you want to delete all completed tasks? This action is irreversible.") },
                confirmButton = {
                    Button(
                        onClick = {
                            onClearCompleted()
                            showConfirmClearCompleted = false
                            Toast.makeText(context, "Completed tasks cleared", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Delete Done Tasks")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmClearCompleted = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Confirmation Dialog 2: Reset All
        if (showConfirmClearAll) {
            AlertDialog(
                onDismissRequest = { showConfirmClearAll = false },
                title = { Text("Wipe Database?", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)) },
                text = { Text("This will permanently delete all tasks, categories, and settings from this device. Are you absolutely sure?") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            onResetAll()
                            showConfirmClearAll = false
                            Toast.makeText(context, "Database was completely reset", Toast.LENGTH_LONG).show()
                        }
                    ) {
                        Text("Yes, Reset Everything", color = MaterialTheme.colorScheme.onError)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmClearAll = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
