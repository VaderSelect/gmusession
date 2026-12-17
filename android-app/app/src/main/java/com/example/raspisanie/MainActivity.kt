package com.example.raspisanie

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.content.FileProvider
import android.os.Build
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

/**
 * Единый файл проекта Android-приложения «Расписание» (Jetpack Compose).
 * Включает:
 * 1. Поддержку 1-й и 2-й учебной недели, дат, чисел и времени пар.
 * 2. Загрузку таблиц расписания из CSV и XLSX.
 * 3. Задачи/ДЗ («что задали, что сделать») с отметкой выполнения.
 * 4. Режим сессии и добавление экзаменов с указанием даты, числа и времени.
 * 5. Синхронизацию пар и экзаменов с системным календарём Android (CalendarContract).
 */

enum class ScheduleEntryType {
    LESSON,
    EXAM
}

enum class AssessmentType {
    EXAM,
    CREDIT
}

data class ScheduleItem(
    val id: Long,
    val weekType: Int, // 1 или 2 неделя
    val dayOfWeek: DayOfWeek,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val title: String,
    val roomOrNote: String = "",
    val type: ScheduleEntryType = ScheduleEntryType.LESSON,
    val calendarEventId: Long? = null,
    val groupName: String = "",
    val assessmentType: AssessmentType = AssessmentType.EXAM,
    val result: String? = null,
    val source: String = "EXCEL"
)

data class HomeworkTask(
    val id: Long,
    val subject: String,
    val description: String,
    val dueDate: LocalDate,
    val details: String = "",
    val groupName: String = "",
    val isDone: Boolean = false,
    val attachmentName: String? = null,
    val attachmentPath: String? = null
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var themeColor by remember { mutableIntStateOf(AppStorage.loadThemeColor(this@MainActivity)) }
            var darkTheme by remember { mutableStateOf(AppStorage.loadDarkTheme(this@MainActivity)) }
            RaspisanieTheme(themeColor = themeColor, darkTheme = darkTheme) {
                var showSplash by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(1200)
                    showSplash = false
                }
                if (showSplash) {
                    RaspisanieSplashScreen()
                } else RaspisanieApp(
                    themeColor = themeColor,
                    onThemeColorChange = {
                        themeColor = it
                        AppStorage.saveThemeColor(this@MainActivity, it)
                    },
                    darkTheme = darkTheme,
                    onDarkThemeChange = {
                        darkTheme = it
                        AppStorage.saveDarkTheme(this@MainActivity, it)
                    }
                )
            }
        }
    }
}

@Composable
private fun RaspisanieSplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF9AD65D),
                        Color(0xFF27B8D0),
                        Color(0xFF287BE6),
                        Color(0xFFFFC45A),
                        Color(0xFFEF5B76)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Card(
                modifier = Modifier.size(184.dp),
                shape = RoundedCornerShape(42.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F9FF)),
                elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(126.dp),
                        tint = Color(0xFF287BE6)
                    )
                }
            }
            Text("Palantir", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text("Твой учебный день под контролем", style = MaterialTheme.typography.bodyMedium, color = Color.White)
        }
    }
}

@Composable
fun RaspisanieTheme(
    themeColor: Int,
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val primary = Color(themeColor)
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = primary,
            secondary = Color(0xFF34D399),
            tertiary = Color(0xFFFBBF24),
            background = Color(0xFF090D16),
            surface = Color(0xFF111827),
            onPrimary = Color(0xFF04131E),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF8FAFC)
        )
    } else {
        lightColorScheme(
            primary = primary,
            secondary = Color(0xFF087F5B),
            tertiary = Color(0xFF9A6700),
            background = Color(0xFFF5F7FB),
            surface = Color.White
        )
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaspisanieApp(
    themeColor: Int,
    onThemeColorChange: (Int) -> Unit,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }

    // Опорный понедельник семестра для определения 1-й / 2-й недели
    var semesterStartMonday by remember {
        mutableStateOf(AppStorage.loadSemesterStart(context) ?: today.with(DayOfWeek.MONDAY))
    }

    var selectedWeek by remember { mutableStateOf(AppStorage.loadSelectedWeek(context)) }
    var selectedGroup by remember { mutableStateOf(AppStorage.loadSelectedGroup(context)) }
    var availableGroups by remember { mutableStateOf(AppStorage.loadGroups(context)) }
    var showGroupPicker by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var editingResultFor by remember { mutableStateOf<ScheduleItem?>(null) }
    var showScheduleCodeDialog by remember { mutableStateOf(false) }
    var scheduleCodeText by remember { mutableStateOf("") }
    var importedCodePreview by remember { mutableStateOf<List<ScheduleItem>?>(null) }
    var scheduleCodeError by remember { mutableStateOf<String?>(null) }
    var sessionMode by remember { mutableStateOf(AppStorage.loadSessionMode(context)) }
    var selectedTab by remember { mutableStateOf(0) } // 0: Расписание, 1: Задания/ДЗ, 2: Экзамены/Сессия

    var scheduleItems by remember {
        mutableStateOf(AppStorage.loadSchedule(context))
    }

    var homeworkTasks by remember {
        mutableStateOf(AppStorage.loadHomework(context))
    }

    LaunchedEffect(scheduleItems) { AppStorage.saveSchedule(context, scheduleItems) }
    LaunchedEffect(homeworkTasks) { AppStorage.saveHomework(context, homeworkTasks) }
    LaunchedEffect(semesterStartMonday) { AppStorage.saveSemesterStart(context, semesterStartMonday) }
    LaunchedEffect(selectedWeek) { AppStorage.saveSelectedWeek(context, selectedWeek) }
    LaunchedEffect(sessionMode) { AppStorage.saveSessionMode(context, sessionMode) }
    LaunchedEffect(selectedGroup) { AppStorage.saveSelectedGroup(context, selectedGroup) }
    LaunchedEffect(availableGroups) { AppStorage.saveGroups(context, availableGroups) }

    var showAddExamDialog by remember { mutableStateOf(false) }
    var showAddLessonDialog by remember { mutableStateOf(false) }
    var editingLesson by remember { mutableStateOf<ScheduleItem?>(null) }
    var deletingLesson by remember { mutableStateOf<ScheduleItem?>(null) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showResetScheduleDialog by remember { mutableStateOf(false) }
    var importedFilesCount by remember { mutableStateOf(AppStorage.loadImportedFilesCount(context)) }
    LaunchedEffect(importedFilesCount) { AppStorage.saveImportedFilesCount(context, importedFilesCount) }

    var pendingHomeworkAttachment by remember { mutableStateOf<Pair<String, String>?>(null) }
    val homeworkAttachmentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val displayName = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: "Вложение"
                val folder = File(context.filesDir, "homework_attachments").apply { mkdirs() }
                val safeName = displayName.replace(Regex("[^A-Za-zА-Яа-я0-9._ -]"), "_")
                val target = File(folder, "${System.currentTimeMillis()}_$safeName")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                } ?: error("Не удалось прочитать файл")
                pendingHomeworkAttachment = displayName to target.absolutePath
                Toast.makeText(context, "Файл сохранён в приложении для офлайн-доступа", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Не удалось прикрепить файл: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    var notificationsEnabled by remember { mutableStateOf(AppStorage.loadNotificationsEnabled(context)) }
    var reminderMinutes by remember { mutableIntStateOf(AppStorage.loadReminderMinutes(context)) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted
        AppStorage.saveNotificationsEnabled(context, granted)
        Toast.makeText(
            context,
            if (granted) "Уведомления включены" else "Разрешение на уведомления не выдано",
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(scheduleItems, selectedGroup, notificationsEnabled, reminderMinutes) {
        if (notificationsEnabled) {
            val currentGroupItems = scheduleItems.filter { it.groupName.isBlank() || it.groupName == selectedGroup }
            NotificationHelper.scheduleUpcoming(context, currentGroupItems, reminderMinutes)
        } else {
            NotificationHelper.cancelScheduled(context)
        }
    }

    // Запрос разрешений на чтение/запись календаря Android
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.WRITE_CALENDAR] == true &&
            grants[Manifest.permission.READ_CALENDAR] == true
        if (granted) {
            val currentGroupItems = scheduleItems.filter { it.groupName.isBlank() || it.groupName == selectedGroup }
            val synced = syncScheduleWithAndroidCalendar(context, currentGroupItems)
            scheduleItems = scheduleItems.filterNot { it.groupName.isBlank() || it.groupName == selectedGroup } + synced
            Toast.makeText(context, "Расписание группы $selectedGroup синхронизировано с календарём телефона", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Нужен доступ к календарю для синхронизации", Toast.LENGTH_SHORT).show()
        }
    }

    fun importScheduleForGroup(uri: Uri, group: String) {
        val xlsxParsed = XlsxScheduleImporter.read(
            context, uri, semesterStartMonday, groupName = group, selectedWeek = selectedWeek
        )
        val parsed = if (xlsxParsed.isNotEmpty()) xlsxParsed
            else parseScheduleCsvFromUri(context, uri, semesterStartMonday).map { it.copy(groupName = group) }
        if (parsed.isNotEmpty()) {
            val importingExams = parsed.all { it.type == ScheduleEntryType.EXAM }
            val importedParsed = parsed.map { it.copy(source = "EXCEL") }
            val replaced = scheduleItems.filterNot {
                it.groupName == group && it.source == "EXCEL" && (
                    if (importingExams) it.type == ScheduleEntryType.EXAM
                    else it.type == ScheduleEntryType.LESSON && it.weekType == selectedWeek
                )
            }
            scheduleItems = (replaced + importedParsed).distinctBy { "${it.groupName}_${it.id}" }
            importedFilesCount += 1
            Toast.makeText(context, "Группа $group: загружено записей: ${parsed.size}", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Не удалось найти занятия для группы $group в выбранном файле.", Toast.LENGTH_LONG).show()
        }
    }

    // Выбор файла расписания (CSV / XLSX); список групп берётся из заголовков Excel.
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val groups = XlsxScheduleImporter.availableGroups(context, uri)
            if (groups.isNotEmpty()) {
                availableGroups = (availableGroups + groups).distinct().sorted()
                if (selectedGroup !in groups) {
                    pendingImportUri = uri
                    showGroupPicker = true
                } else {
                    importScheduleForGroup(uri, selectedGroup)
                }
            } else {
                importScheduleForGroup(uri, selectedGroup)
            }
        }
    }

    fun triggerCalendarSync() {
        val hasRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val hasWrite = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        if (hasRead && hasWrite) {
            val currentGroupItems = scheduleItems.filter { it.groupName.isBlank() || it.groupName == selectedGroup }
            val synced = syncScheduleWithAndroidCalendar(context, currentGroupItems)
            scheduleItems = scheduleItems.filterNot { it.groupName.isBlank() || it.groupName == selectedGroup } + synced
            Toast.makeText(context, "Группа $selectedGroup синхронизирована с календарём Android", Toast.LENGTH_SHORT).show()
        } else {
            calendarPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
        }
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy (EE)") }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Расписание", fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Группа $selectedGroup • " +
                                (if (sessionMode) "Сессия" else "Неделя $selectedWeek") +
                                " • Таблиц: $importedFilesCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { filePickerLauncher.launch(arrayOf(
                            "text/*",
                            "application/vnd.ms-excel",
                            "application/csv",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        )) }) {
                        Icon(Icons.Default.FileUpload, contentDescription = "Загрузить таблицу расписания")
                    }
                    IconButton(onClick = { triggerCalendarSync() }) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = "Синхронизировать с календарём")
                    }
                    TextButton(onClick = { showResetScheduleDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Сброс")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(onClick = { showAddLessonDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить занятие")
                }
            } else if (selectedTab == 1) {
                FloatingActionButton(onClick = { showAddTaskDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить задание")
                }
            } else if (selectedTab == 2 || sessionMode) {
                FloatingActionButton(onClick = { showAddExamDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить экзамен")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    label = { Text("Пары") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                    label = { Text("Что задали") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    label = { Text("Сессия") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Настройки") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Панель выбора 1 / 2 недели и режима сессии
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !sessionMode && selectedWeek == 1,
                    onClick = { sessionMode = false; selectedWeek = 1 },
                    label = { Text("1-я неделя") }
                )
                FilterChip(
                    selected = !sessionMode && selectedWeek == 2,
                    onClick = { sessionMode = false; selectedWeek = 2 },
                    label = { Text("2-я неделя") }
                )
                FilterChip(
                    selected = sessionMode,
                    onClick = {
                        sessionMode = !sessionMode
                        if (sessionMode) selectedTab = 2
                    },
                    label = { Text("Экзаменационная неделя") }
                )
            }

            when (selectedTab) {
                0 -> {
                    val filtered = scheduleItems
                        .filter { (it.groupName.isBlank() || it.groupName == selectedGroup) && it.type == ScheduleEntryType.LESSON && it.weekType == selectedWeek }
                        .sortedWith(compareBy({ it.date }, { it.startTime }))

                    val nextClass = filtered.firstOrNull {
                        it.date.isAfter(today) ||
                            (it.date == today && it.endTime.isAfter(LocalTime.now()))
                    }

                    Button(
                        onClick = { triggerCalendarSync() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Синхронизировать расписание с календарём телефона")
                    }

                    nextClass?.let { next ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Ближайшая пара", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(next.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    next.date.format(dateFormatter) + " • " +
                                        next.startTime.format(timeFormatter) + "–" +
                                        next.endTime.format(timeFormatter)
                                )
                                if (next.roomOrNote.isNotBlank()) Text("Аудитория: " + next.roomOrNote)
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyHintCard("На выбранной неделе записей пока нет. Нажмите иконку загрузки сверху, чтобы добавить файл таблицы.")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                ScheduleCard(
                                    item = item,
                                    dateText = item.date.format(dateFormatter),
                                    timeText = "${item.startTime.format(timeFormatter)} – ${item.endTime.format(timeFormatter)}",
                                    onEdit = { editingLesson = item },
                                    onDelete = { deletingLesson = item }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    Text(
                        text = "Что задали и что нужно сделать:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(homeworkTasks.filter { it.groupName.isBlank() || it.groupName == selectedGroup }, key = { it.id }) { task ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            homeworkTasks = homeworkTasks.map {
                                                if (it.id == task.id) it.copy(isDone = !it.isDone) else it
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = if (task.isDone) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                        contentDescription = null,
                                        tint = if (task.isDone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text(
                                            text = task.subject,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        Text(
                                            text = task.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        if (task.details.isNotBlank()) Text(task.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "Срок: ${task.dueDate.format(dateFormatter)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                        if (task.attachmentName != null && task.attachmentPath != null) {
                                            Text(
                                                text = "Прикреплён файл: ${task.attachmentName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            TextButton(onClick = {
                                                runCatching {
                                                    val file = File(task.attachmentPath)
                                                    require(file.exists()) { "Файл не найден в памяти приложения" }
                                                    val contentUri = FileProvider.getUriForFile(
                                                        context, "${context.packageName}.fileprovider", file
                                                    )
                                                    val mime = android.webkit.MimeTypeMap.getSingleton()
                                                        .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
                                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(contentUri, mime)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(intent)
                                                }.onFailure {
                                                    Toast.makeText(context, "Не удалось открыть файл. Возможно, нет подходящего приложения.", Toast.LENGTH_LONG).show()
                                                }
                                            }) { Text("Открыть файл офлайн") }
                                        }
                                    }
                                    IconButton(onClick = {
                                        homeworkTasks = homeworkTasks.filterNot { it.id == task.id }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить задание")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val exams = scheduleItems
                        .filter { (it.groupName.isBlank() || it.groupName == selectedGroup) && it.type == ScheduleEntryType.EXAM }
                        .sortedWith(compareBy({ it.date }, { it.startTime }))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Экзамены и сессия",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Button(onClick = { showAddExamDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Добавить экзамен")
                        }
                    }

                    val gradedExams = exams.filter { it.assessmentType == AssessmentType.EXAM }
                        .mapNotNull { it.result?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { score -> score in 2.0..5.0 } }
                    val average = gradedExams.takeIf { it.isNotEmpty() }?.average()
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Средний балл за экзамены", style = MaterialTheme.typography.labelLarge)
                            Text(average?.let { String.format(java.util.Locale("ru", "RU"), "%.2f", it) } ?: "Пока нет оценок", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("Учтено оценок: ${gradedExams.size}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (exams.isEmpty()) {
                        EmptyHintCard("Экзамены пока не добавлены. Нажмите «Добавить экзамен», чтобы указать дату, число и время прихода.")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(exams, key = { it.id }) { exam ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ScheduleCard(
                                        item = exam,
                                        dateText = exam.date.format(dateFormatter),
                                        timeText = "Приходить к ${exam.startTime.format(timeFormatter)} (до ${exam.endTime.format(timeFormatter)})",
                                        isExam = true
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when {
                                                exam.result.isNullOrBlank() -> "Результат не указан"
                                                else -> "Результат: ${exam.result}"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        OutlinedButton(onClick = { editingResultFor = exam }) {
                                            Text(if (exam.result.isNullOrBlank()) "Внести результат" else "Изменить результат")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = {
                                val own = scheduleItems.filter { it.groupName.isBlank() || it.groupName == selectedGroup }
                                val payload = JSONObject().apply {
                                    put("version", 1); put("group", selectedGroup)
                                    put("entries", JSONArray().apply { own.forEach { item -> put(JSONObject().apply {
                                        put("id", item.id); put("week", item.weekType); put("day", item.dayOfWeek.name)
                                        put("date", item.date.toString()); put("start", item.startTime.toString()); put("end", item.endTime.toString())
                                        put("title", item.title); put("room", item.roomOrNote); put("type", item.type.name)
                                        put("assessment", item.assessmentType.name); put("result", item.result ?: "")
                                    }) } })
                                }.toString()
                                val code = "PALANTIR1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(Charsets.UTF_8))
                                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Моё расписание Palantir"); putExtra(Intent.EXTRA_TEXT, "Код расписания Palantir:\\n\\n$code") }
                                context.startActivity(Intent.createChooser(send, "Поделиться расписанием"))
                            }, modifier = Modifier.weight(1f)) { Text("Поделиться кодом") }
                            OutlinedButton(onClick = { scheduleCodeText = ""; importedCodePreview = null; scheduleCodeError = null; showScheduleCodeDialog = true }, modifier = Modifier.weight(1f)) { Text("Ввести код") }
                        }
                        SettingsPanel(
                        modifier = Modifier.weight(1f),
                        themeColor = themeColor,
                        onThemeColorChange = onThemeColorChange,
                        selectedGroup = selectedGroup,
                        availableGroups = availableGroups,
                        onSelectGroup = { selectedGroup = it },
                        onCreateGroup = { group ->
                            availableGroups = (availableGroups + group).distinct().sorted()
                            selectedGroup = group
                        },
                        darkTheme = darkTheme,
                        onDarkThemeChange = onDarkThemeChange,
                        notificationsEnabled = notificationsEnabled,
                        onNotificationsChange = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                notificationsEnabled = enabled
                                AppStorage.saveNotificationsEnabled(context, enabled)
                            }
                        },
                        reminderMinutes = reminderMinutes,
                        onReminderMinutesChange = {
                            reminderMinutes = it
                            AppStorage.saveReminderMinutes(context, it)
                        },
                        onTestNotification = {
                            val shown = NotificationHelper.showTest(context)
                            Toast.makeText(
                                context,
                                if (shown) "Тестовое уведомление отправлено" else "Разрешите уведомления в настройках Android",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onTestScheduledReminder = {
                            NotificationHelper.scheduleTestReminder(context)
                            Toast.makeText(context, "Тестовое напоминание запланировано примерно через 2 минуты", Toast.LENGTH_LONG).show()
                        }
                    )
                    }
                }
            }
        }
    }

    if (showScheduleCodeDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleCodeDialog = false },
            title = { Text("Импорт расписания по коду") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = scheduleCodeText, onValueChange = { scheduleCodeText = it; importedCodePreview = null; scheduleCodeError = null }, label = { Text("Вставьте код Palantir") }, minLines = 3, maxLines = 5)
                    scheduleCodeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    importedCodePreview?.let { Text("Найдено записей: ${it.size}. Они будут добавлены в группу «$selectedGroup» после подтверждения.") }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        runCatching {
                            val raw = scheduleCodeText.trim().substringAfter("PALANTIR1:")
                            require(raw != scheduleCodeText.trim()) { "Код должен начинаться с PALANTIR1:" }
                            val json = JSONObject(String(Base64.getUrlDecoder().decode(raw), Charsets.UTF_8))
                            require(json.optInt("version") == 1) { "Версия кода не поддерживается" }
                            val array = json.getJSONArray("entries")
                            val parsed = buildList {
                                for (i in 0 until array.length()) {
                                    val o = array.getJSONObject(i); val date = LocalDate.parse(o.getString("date"))
                                    add(ScheduleItem(id = System.currentTimeMillis() + i, weekType = o.optInt("week", 1).coerceIn(1, 2), dayOfWeek = DayOfWeek.valueOf(o.getString("day")), date = date, startTime = LocalTime.parse(o.getString("start")), endTime = LocalTime.parse(o.getString("end")), title = o.getString("title"), roomOrNote = o.optString("room", ""), type = ScheduleEntryType.valueOf(o.optString("type", "LESSON")), groupName = selectedGroup, assessmentType = runCatching { AssessmentType.valueOf(o.optString("assessment", "EXAM")) }.getOrDefault(AssessmentType.EXAM), result = o.optString("result", "").takeIf { it.isNotBlank() }))
                                }
                            }
                            require(parsed.isNotEmpty()) { "В коде нет записей расписания" }
                            importedCodePreview = parsed; scheduleCodeError = null
                        }.onFailure { scheduleCodeError = it.localizedMessage ?: "Не удалось прочитать код" }
                    }) { Text("Проверить") }
                    Button(enabled = importedCodePreview != null, onClick = {
                        val incoming = importedCodePreview.orEmpty()
                        val existingKeys = scheduleItems.map { "${it.groupName}|${it.date}|${it.startTime}|${it.title}|${it.type}" }.toSet()
                        val fresh = incoming.filter { "$selectedGroup|${it.date}|${it.startTime}|${it.title}|${it.type}" !in existingKeys }
                        scheduleItems = scheduleItems + fresh
                        availableGroups = (availableGroups + selectedGroup).distinct().sorted()
                        showScheduleCodeDialog = false
                        Toast.makeText(context, "Добавлено записей: ${fresh.size}", Toast.LENGTH_LONG).show()
                    }) { Text("Импортировать") }
                }
            },
            dismissButton = { TextButton(onClick = { showScheduleCodeDialog = false }) { Text("Отмена") } }
        )
    }

    if (showGroupPicker) {
        AlertDialog(
            onDismissRequest = { showGroupPicker = false; pendingImportUri = null },
            title = { Text("Выберите учебную группу") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("В таблице найдены группы. Выберите свою — расписание будет загружено именно для неё.")
                    availableGroups.take(18).forEach { group ->
                        TextButton(
                            onClick = {
                                selectedGroup = group
                                showGroupPicker = false
                                pendingImportUri?.let { importScheduleForGroup(it, group) }
                                pendingImportUri = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(group) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showGroupPicker = false; pendingImportUri = null }) { Text("Отмена") } }
        )
    }

    if (editingResultFor != null) {
        val item = editingResultFor!!
        ExamResultDialog(
            isCredit = item.assessmentType == AssessmentType.CREDIT,
            currentResult = item.result,
            onDismiss = { editingResultFor = null },
            onSave = { result ->
                scheduleItems = scheduleItems.map { if (it.id == item.id && it.groupName == item.groupName) it.copy(result = result) else it }
                editingResultFor = null
            }
        )
    }

    if (showResetScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showResetScheduleDialog = false },
            title = { Text("Сбросить расписание?") },
            text = { Text("Будут удалены только занятия и экзамены внутри приложения. Домашние задания останутся. События в календаре телефона не удаляются.") },
            confirmButton = {
                TextButton(onClick = {
                    scheduleItems = emptyList()
                    importedFilesCount = 0
                    showResetScheduleDialog = false
                }) { Text("Сбросить") }
            },
            dismissButton = {
                TextButton(onClick = { showResetScheduleDialog = false }) { Text("Отмена") }
            }
        )
    }

    if (showAddLessonDialog || editingLesson != null) {
        val editing = editingLesson
        AddLessonDialog(
            defaultDate = today.with(DayOfWeek.MONDAY),
            initialItem = editing,
            onDismiss = { showAddLessonDialog = false; editingLesson = null },
            onSave = { title, room, date, start, end, week ->
                if (editing != null) {
                    scheduleItems = scheduleItems.map { item ->
                        if (item.id == editing.id && item.groupName == editing.groupName) item.copy(
                            weekType = week, dayOfWeek = date.dayOfWeek, date = date,
                            startTime = start, endTime = end, title = title, roomOrNote = room, source = "MANUAL"
                        ) else item
                    }
                } else {
                    val nextId = (scheduleItems.maxOfOrNull { it.id } ?: 0L) + 1L
                    scheduleItems = scheduleItems + ScheduleItem(
                        id = nextId, weekType = week, dayOfWeek = date.dayOfWeek, date = date,
                        startTime = start, endTime = end, title = title, roomOrNote = room,
                        type = ScheduleEntryType.LESSON, groupName = selectedGroup, source = "MANUAL"
                    )
                }
                showAddLessonDialog = false
                editingLesson = null
            }
        )
    }

    if (deletingLesson != null) {
        val deleting = deletingLesson!!
        AlertDialog(
            onDismissRequest = { deletingLesson = null },
            title = { Text("Удалить занятие?") },
            text = { Text("«${deleting.title}» будет удалено из расписания Palantir. События в календаре телефона автоматически не удаляются.") },
            confirmButton = { TextButton(onClick = {
                scheduleItems = scheduleItems.filterNot { it.id == deleting.id && it.groupName == deleting.groupName }
                deletingLesson = null
            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingLesson = null }) { Text("Отмена") } }
        )
    }

    if (showAddTaskDialog) {
        AddHomeworkDialog(
            defaultDate = today.plusDays(1),
            subjects = scheduleItems.filter { it.groupName.isBlank() || it.groupName == selectedGroup }
                .filter { it.type == ScheduleEntryType.LESSON }
                .map { it.title }.distinct().sorted(),
            attachmentName = pendingHomeworkAttachment?.first,
            onPickAttachment = { homeworkAttachmentPicker.launch(arrayOf("*/*")) },
            onRemoveAttachment = { pendingHomeworkAttachment = null },
            onDismiss = { showAddTaskDialog = false; pendingHomeworkAttachment = null },
            onSave = { subject, desc, date, details ->
                val nextId = (homeworkTasks.maxOfOrNull { it.id } ?: 0L) + 1L
                homeworkTasks = homeworkTasks + HomeworkTask(
                    id = nextId, subject = subject, description = desc, dueDate = date, details = details, groupName = selectedGroup,
                    attachmentName = pendingHomeworkAttachment?.first,
                    attachmentPath = pendingHomeworkAttachment?.second
                )
                pendingHomeworkAttachment = null
                showAddTaskDialog = false
            }
        )
    }

    if (showAddExamDialog) {
        AddExamDialog(
            defaultDate = today.plusDays(7),
            onDismiss = { showAddExamDialog = false },
            onSave = { title, room, date, startTime, endTime ->
                val nextId = (scheduleItems.maxOfOrNull { it.id } ?: 0L) + 1L
                val weekNum = (((ChronoUnit.WEEKS.between(semesterStartMonday, date).toInt()) % 2) + 2) % 2 + 1
                scheduleItems = scheduleItems + ScheduleItem(
                    id = nextId,
                    weekType = weekNum,
                    dayOfWeek = date.dayOfWeek,
                    date = date,
                    startTime = startTime,
                    endTime = endTime,
                    title = title,
                    roomOrNote = room,
                    type = ScheduleEntryType.EXAM,
                    groupName = selectedGroup,
                    source = "MANUAL"
                )
                showAddExamDialog = false
            }
        )
    }
}


@Composable
private fun SettingsPanel(
    modifier: Modifier = Modifier,
    themeColor: Int,
    onThemeColorChange: (Int) -> Unit,
    selectedGroup: String,
    availableGroups: List<String>,
    onSelectGroup: (String) -> Unit,
    onCreateGroup: (String) -> Unit,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    notificationsEnabled: Boolean,
    onNotificationsChange: (Boolean) -> Unit,
    reminderMinutes: Int,
    onReminderMinutesChange: (Int) -> Unit,
    onTestNotification: () -> Unit,
    onTestScheduledReminder: () -> Unit
) {
    val palette = listOf(
        0xFF38BDF8.toInt() to "Голубая",
        0xFF8B5CF6.toInt() to "Фиолетовая",
        0xFF22C55E.toInt() to "Зелёная",
        0xFFF97316.toInt() to "Оранжевая",
        0xFFEC4899.toInt() to "Розовая",
        0xFF64748B.toInt() to "Графитовая"
    )
    var groupMenuExpanded by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Настройки приложения", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Профиль расписания", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Создайте отдельные профили — например, «Университет» и «Дополнительные занятия». Excel и занятия, добавленные вручную, будут объединяться внутри выбранного профиля.")
                    Box {
                        OutlinedButton(onClick = { groupMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedGroup.ifBlank { "Выбрать группу" })
                        }
                        DropdownMenu(expanded = groupMenuExpanded, onDismissRequest = { groupMenuExpanded = false }) {
                            availableGroups.forEach { group ->
                                DropdownMenuItem(
                                    text = { Text(group) },
                                    onClick = { onSelectGroup(group); groupMenuExpanded = false }
                                )
                            }
                        }
                    }
                    if (availableGroups.isEmpty()) {
                        Text("Можно создать профиль вручную или загрузить Excel — группы из таблицы появятся здесь автоматически.", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Название нового расписания") }
                    )
                    Button(
                        onClick = {
                            val group = newGroupName.trim()
                            if (group.isNotEmpty()) {
                                onCreateGroup(group)
                                newGroupName = ""
                            }
                        },
                        enabled = newGroupName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Создать и выбрать группу") }
                }
            }
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Оформление", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(if (darkTheme) "Тёмная тема" else "Светлая тема")
                        Switch(checked = darkTheme, onCheckedChange = onDarkThemeChange)
                    }
                    Text("Цвет акцента")
                    palette.chunked(3).forEach { rowColors ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowColors.forEach { (color, label) ->
                                Column(
                                    Modifier.weight(1f).clickable { onThemeColorChange(color) }.padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        Modifier.size(38.dp).background(Color(color), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (themeColor == color) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    Text(label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    var red by remember(themeColor) { mutableFloatStateOf(Color(themeColor).red) }
                    var green by remember(themeColor) { mutableFloatStateOf(Color(themeColor).green) }
                    var blue by remember(themeColor) { mutableFloatStateOf(Color(themeColor).blue) }
                    Text("Свой цвет")
                    Text("Красный", style = MaterialTheme.typography.labelSmall)
                    Slider(value = red, onValueChange = { red = it }, valueRange = 0f..1f)
                    Text("Зелёный", style = MaterialTheme.typography.labelSmall)
                    Slider(value = green, onValueChange = { green = it }, valueRange = 0f..1f)
                    Text("Синий", style = MaterialTheme.typography.labelSmall)
                    Slider(value = blue, onValueChange = { blue = it }, valueRange = 0f..1f)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(36.dp).background(Color(red, green, blue), CircleShape))
                        Button(onClick = { onThemeColorChange(Color(red, green, blue).toArgb()) }) {
                            Text("Применить свой цвет")
                        }
                    }
                }
            }
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Уведомления", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Напоминания о занятиях и экзаменах")
                            Text("Срабатывают до начала события", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = notificationsEnabled, onCheckedChange = onNotificationsChange)
                    }
                    Text("Напоминать за $reminderMinutes минут")
                    Slider(
                        value = reminderMinutes.toFloat(),
                        onValueChange = { onReminderMinutesChange((it / 5f).toInt() * 5) },
                        valueRange = 5f..60f,
                        steps = 10,
                        enabled = notificationsEnabled
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("5 минут", style = MaterialTheme.typography.labelSmall)
                        Text("60 минут", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(onClick = onTestNotification, modifier = Modifier.fillMaxWidth()) {
                        Text("Отправить тестовое уведомление")
                    }
                    OutlinedButton(
                        onClick = onTestScheduledReminder,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = notificationsEnabled
                    ) {
                        Text("Проверить напоминание через 2 минуты")
                    }
                    Text(
                        "Для доставки уведомлений Android должен разрешить их в системных настройках. На некоторых устройствах энергосбережение может задерживать напоминания.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("О приложении", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Активный профиль • $selectedGroup")
                    Text("Настройки сохраняются на этом устройстве.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ExamResultDialog(
    isCredit: Boolean,
    currentResult: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCredit) "Результат зачёта" else "Оценка за экзамен") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCredit) {
                    listOf("Зачёт", "Незачёт").forEach { value ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = currentResult == value, onClick = { onSave(value) })
                            Text(value)
                        }
                    }
                } else {
                    (2..5).reversed().forEach { value ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = currentResult == value.toString(), onClick = { onSave(value.toString()) })
                            Text(value.toString())
                        }
                    }
                }
                TextButton(onClick = { onSave(null) }) { Text("Очистить результат") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

@Composable
private fun ScheduleCard(
    item: ScheduleItem,
    dateText: String,
    timeText: String,
    isExam: Boolean = false,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isExam) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isExam) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (item.calendarEventId != null) "В календаре ✓" else "Не синхронизировано",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.calendarEventId != null) MaterialTheme.colorScheme.secondary else Color.Gray
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isExam) "Экзамен: ${item.title}" else item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Время: $timeText",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (item.roomOrNote.isNotBlank()) {
                Text(
                    text = "Аудитория / заметка: ${item.roomOrNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isExam) MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onEdit != null || onDelete != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (onEdit != null) TextButton(onClick = onEdit) { Text("Изменить") }
                    if (onDelete != null) TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Удалить") }
                }
            }
        }
    }
}

@Composable
private fun EmptyHintCard(text: String) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun AddLessonDialog(
    defaultDate: LocalDate,
    initialItem: ScheduleItem? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, LocalDate, LocalTime, LocalTime, Int) -> Unit
) {
    var title by remember(initialItem) { mutableStateOf(initialItem?.title.orEmpty()) }
    var room by remember(initialItem) { mutableStateOf(initialItem?.roomOrNote.orEmpty()) }
    var dateText by remember(initialItem) { mutableStateOf((initialItem?.date ?: defaultDate).toString()) }
    var startText by remember(initialItem) { mutableStateOf((initialItem?.startTime ?: LocalTime.of(9, 0)).toString()) }
    var endText by remember(initialItem) { mutableStateOf((initialItem?.endTime ?: LocalTime.of(10, 20)).toString()) }
    var week by remember(initialItem) { mutableIntStateOf(initialItem?.weekType ?: 1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialItem == null) "Добавить занятие" else "Редактировать занятие") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Предмет") }, singleLine = true)
                OutlinedTextField(room, { room = it }, label = { Text("Аудитория / заметка") }, singleLine = true)
                OutlinedTextField(dateText, { dateText = it }, label = { Text("Дата: ГГГГ-ММ-ДД") }, singleLine = true)
                OutlinedTextField(startText, { startText = it }, label = { Text("Начало: ЧЧ:ММ") }, singleLine = true)
                OutlinedTextField(endText, { endText = it }, label = { Text("Окончание: ЧЧ:ММ") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Неделя:")
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = week == 1, onClick = { week = 1 }, label = { Text("1") })
                    Spacer(Modifier.width(6.dp))
                    FilterChip(selected = week == 2, onClick = { week = 2 }, label = { Text("2") })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                val start = runCatching { LocalTime.parse(startText.trim()) }.getOrNull()
                val end = runCatching { LocalTime.parse(endText.trim()) }.getOrNull()
                if (title.isNotBlank() && date != null && start != null && end != null && end.isAfter(start)) {
                    onSave(title.trim(), room.trim(), date, start, end, week)
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun AddHomeworkDialog(
    defaultDate: LocalDate,
    subjects: List<String>,
    attachmentName: String?,
    onPickAttachment: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, LocalDate, String) -> Unit
) {
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf(defaultDate.toString()) }
    var subjectMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Что задали / что сделать") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Предмет или свой вариант") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            if (subjects.isNotEmpty()) TextButton(onClick = { subjectMenuExpanded = true }) { Text("Выбрать") }
                        }
                    )
                    DropdownMenu(expanded = subjectMenuExpanded, onDismissRequest = { subjectMenuExpanded = false }) {
                        subjects.forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = {
                                subject = option
                                subjectMenuExpanded = false
                            })
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Текст задания") },
                    minLines = 2,
                    maxLines = 4
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Подробное описание / требования (необязательно)") },
                    minLines = 2,
                    maxLines = 5
                )
                OutlinedTextField(
                    value = dateStr,
                    onValueChange = { dateStr = it },
                    label = { Text("Срок: ГГГГ-ММ-ДД") },
                    singleLine = true
                )
                OutlinedButton(onClick = onPickAttachment, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileUpload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (attachmentName == null) "Прикрепить файл" else "Заменить файл")
                }
                if (attachmentName != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(attachmentName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onRemoveAttachment) { Text("Убрать") }
                    }
                    Text("Файл будет скопирован в память приложения и доступен без интернета.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (subject.isNotBlank() && description.isNotBlank()) {
                    val parsedDate = runCatching { LocalDate.parse(dateStr.trim()) }.getOrDefault(defaultDate)
                    onSave(subject.trim(), description.trim(), parsedDate, details.trim())
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun AddExamDialog(
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (String, String, LocalDate, LocalTime, LocalTime) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf(defaultDate.toString()) }
    var startStr by remember { mutableStateOf("09:00") }
    var endStr by remember { mutableStateOf("12:00") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить экзамен (сессия)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название экзамена") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Аудитория / к скольки приходить") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = dateStr,
                    onValueChange = { dateStr = it },
                    label = { Text("Дата и число (ГГГГ-ММ-ДД)") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startStr,
                        onValueChange = { startStr = it },
                        label = { Text("Начало (ЧЧ:ММ)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endStr,
                        onValueChange = { endStr = it },
                        label = { Text("Конец (ЧЧ:ММ)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (title.isNotBlank()) {
                    val d = runCatching { LocalDate.parse(dateStr.trim()) }.getOrDefault(defaultDate)
                    val s = runCatching { LocalTime.parse(startStr.trim()) }.getOrDefault(LocalTime.of(9, 0))
                    val e = runCatching { LocalTime.parse(endStr.trim()) }.getOrDefault(LocalTime.of(12, 0))
                    onSave(title.trim(), room.trim(), d, s, e)
                }
            }) { Text("Добавить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun createSampleSchedule(baseDate: LocalDate): List<ScheduleItem> {
    val monday = baseDate.with(DayOfWeek.MONDAY)
    return listOf(
        ScheduleItem(1, 1, DayOfWeek.MONDAY, monday, LocalTime.of(9, 0), LocalTime.of(10, 35), "Математический анализ", "Ауд. 302"),
        ScheduleItem(2, 1, DayOfWeek.MONDAY, monday, LocalTime.of(10, 50), LocalTime.of(12, 25), "Базы данных", "Ауд. 114"),
        ScheduleItem(3, 1, DayOfWeek.WEDNESDAY, monday.plusDays(2), LocalTime.of(13, 0), LocalTime.of(14, 35), "Английский язык", "Ауд. 205"),
        ScheduleItem(4, 2, DayOfWeek.MONDAY, monday.plusWeeks(1), LocalTime.of(9, 0), LocalTime.of(10, 35), "Операционные системы", "Ауд. 410"),
        ScheduleItem(5, 2, DayOfWeek.FRIDAY, monday.plusWeeks(1).plusDays(4), LocalTime.of(10, 50), LocalTime.of(12, 25), "Проектный практикум", "Лаб. 12")
    )
}

/**
 * Парсит табличный CSV-файл (сохранённый из Excel) с колонками:
 * Неделя(1/2);День(ПН-ВС);Дата(ГГГГ-ММ-ДД);Начало(ЧЧ:ММ);Конец(ЧЧ:ММ);Предмет;Аудитория
 */
private fun parseScheduleCsvFromUri(
    context: Context,
    uri: Uri,
    fallbackMonday: LocalDate
): List<ScheduleItem> {
    return try {
        val stream = context.contentResolver.openInputStream(uri) ?: return emptyList()
        BufferedReader(InputStreamReader(stream)).useLines { lines ->
            lines.mapNotNull { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("Неделя", ignoreCase = true)) return@mapNotNull null
                val parts = line.split(";", ",").map { it.trim() }
                if (parts.size < 6) return@mapNotNull null

                val week = parts[0].toIntOrNull()?.coerceIn(1, 2) ?: 1
                val day = parseRussianDayOfWeek(parts[1])
                val date = runCatching { LocalDate.parse(parts[2]) }.getOrElse {
                    fallbackMonday.plusWeeks((week - 1).toLong()).with(day)
                }
                val startTime = runCatching { LocalTime.parse(parts[3]) }.getOrElse { LocalTime.of(9, 0) }
                val endTime = runCatching { LocalTime.parse(parts[4]) }.getOrElse { LocalTime.of(10, 35) }
                val title = parts[5]
                val room = parts.getOrElse(6) { "" }

                ScheduleItem(
                    id = System.nanoTime(),
                    weekType = week,
                    dayOfWeek = date.dayOfWeek,
                    date = date,
                    startTime = startTime,
                    endTime = endTime,
                    title = title,
                    roomOrNote = room,
                    type = ScheduleEntryType.LESSON
                )
            }.toList()
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun parseRussianDayOfWeek(raw: String): DayOfWeek {
    return when (raw.lowercase()) {
        "пн", "понедельник", "mon" -> DayOfWeek.MONDAY
        "вт", "вторник", "tue" -> DayOfWeek.TUESDAY
        "ср", "среда", "wed" -> DayOfWeek.WEDNESDAY
        "чт", "четверг", "thu" -> DayOfWeek.THURSDAY
        "пт", "пятница", "fri" -> DayOfWeek.FRIDAY
        "сб", "суббота", "sat" -> DayOfWeek.SATURDAY
        "вс", "воскресенье", "sun" -> DayOfWeek.SUNDAY
        else -> DayOfWeek.MONDAY
    }
}

/**
 * Создаёт или обновляет события в системном календаре Android через CalendarContract.
 */
private fun syncScheduleWithAndroidCalendar(
    context: Context,
    items: List<ScheduleItem>
): List<ScheduleItem> {
    val calendarId = findWritableCalendarId(context) ?: return items
    val zone = ZoneId.systemDefault()

    return items.map { item ->
        val startMillis = LocalDateTime.of(item.date, item.startTime).atZone(zone).toInstant().toEpochMilli()
        val endMillis = LocalDateTime.of(item.date, item.endTime).atZone(zone).toInstant().toEpochMilli()
        val prefix = if (item.type == ScheduleEntryType.EXAM) "[Экзамен] " else "[Нед. ${item.weekType}] "

        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, "$prefix${item.title}")
            put(CalendarContract.Events.DESCRIPTION, "Расписание • Неделя ${item.weekType}")
            put(CalendarContract.Events.EVENT_LOCATION, item.roomOrNote)
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
            put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
        }

        val existingId = item.calendarEventId
        val updatedEventId = if (existingId != null) {
            val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingId)
            val rows = context.contentResolver.update(updateUri, values, null, null)
            if (rows > 0) existingId else insertCalendarEvent(context, values)
        } else {
            insertCalendarEvent(context, values)
        }

        item.copy(calendarEventId = updatedEventId)
    }
}

private fun findWritableCalendarId(context: Context): Long? {
    val projection = arrayOf(
        CalendarContract.Calendars._ID,
        CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
    )
    context.contentResolver.query(
        CalendarContract.Calendars.CONTENT_URI,
        projection,
        "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
        arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
        null
    )?.use { cursor ->
        val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
        while (cursor.moveToNext()) {
            if (idIdx >= 0) return cursor.getLong(idIdx)
        }
    }
    return null
}

private fun insertCalendarEvent(context: Context, values: ContentValues): Long? {
    val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) ?: return null
    return ContentUris.parseId(uri)
}