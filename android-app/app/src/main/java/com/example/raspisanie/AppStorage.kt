package com.example.raspisanie

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Small local persistence layer. Data stays in the app's private preferences;
 * no account, network access, or third-party storage is involved.
 */
internal object AppStorage {
    private const val PREFS = "raspisanie_local_data"
    private const val KEY_SCHEDULE = "schedule"
    private const val KEY_HOMEWORK = "homework"
    private const val KEY_SEMESTER_START = "semester_start"
    private const val KEY_SELECTED_WEEK = "selected_week"
    private const val KEY_SESSION_MODE = "session_mode"
    private const val KEY_IMPORTED_FILES = "imported_files"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadSchedule(context: Context): List<ScheduleItem> = runCatching {
        val raw = prefs(context).getString(KEY_SCHEDULE, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val eventId = if (o.isNull("calendarEventId")) null
                    else o.optLong("calendarEventId").takeIf { it > 0L }
                add(
                    ScheduleItem(
                        id = o.getLong("id"),
                        weekType = o.getInt("weekType"),
                        dayOfWeek = DayOfWeek.valueOf(o.getString("dayOfWeek")),
                        date = LocalDate.parse(o.getString("date")),
                        startTime = LocalTime.parse(o.getString("startTime")),
                        endTime = LocalTime.parse(o.getString("endTime")),
                        title = o.getString("title"),
                        roomOrNote = o.optString("roomOrNote", ""),
                        type = ScheduleEntryType.valueOf(o.optString("type", "LESSON")),
                        calendarEventId = eventId,
                        groupName = o.optString("groupName", "ГМУ-О-23/1"),
                        assessmentType = runCatching { AssessmentType.valueOf(o.optString("assessmentType", "EXAM")) }.getOrDefault(AssessmentType.EXAM),
                        result = o.optString("result", "").takeIf { it.isNotBlank() },
                        source = o.optString("source", "EXCEL")
                    )
                )
            }
        }
    }.getOrElse { emptyList() }

    fun saveSchedule(context: Context, items: List<ScheduleItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("weekType", item.weekType)
                put("dayOfWeek", item.dayOfWeek.name)
                put("date", item.date.toString())
                put("startTime", item.startTime.toString())
                put("endTime", item.endTime.toString())
                put("title", item.title)
                put("roomOrNote", item.roomOrNote)
                put("type", item.type.name)
                if (item.calendarEventId == null) put("calendarEventId", JSONObject.NULL)
                else put("calendarEventId", item.calendarEventId)
                put("groupName", item.groupName)
                put("assessmentType", item.assessmentType.name)
                put("result", item.result ?: "")
                put("source", item.source)
            })
        }
        prefs(context).edit().putString(KEY_SCHEDULE, array.toString()).apply()
    }

    fun loadHomework(context: Context): List<HomeworkTask> = runCatching {
        val raw = prefs(context).getString(KEY_HOMEWORK, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                add(
                    HomeworkTask(
                        id = o.getLong("id"),
                        subject = o.getString("subject"),
                        description = o.getString("description"),
                        details = o.optString("details", ""),
                        groupName = o.optString("groupName", ""),
                        dueDate = LocalDate.parse(o.getString("dueDate")),
                        isDone = o.optBoolean("isDone", false),
                        attachmentName = o.optString("attachmentName", "").takeIf { it.isNotBlank() },
                        attachmentPath = o.optString("attachmentPath", "").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }.getOrElse { emptyList() }

    fun saveHomework(context: Context, tasks: List<HomeworkTask>) {
        val array = JSONArray()
        tasks.forEach { task ->
            array.put(JSONObject().apply {
                put("id", task.id)
                put("subject", task.subject)
                put("description", task.description)
                put("details", task.details)
                put("groupName", task.groupName)
                put("dueDate", task.dueDate.toString())
                put("isDone", task.isDone)
                put("attachmentName", task.attachmentName ?: "")
                put("attachmentPath", task.attachmentPath ?: "")
            })
        }
        prefs(context).edit().putString(KEY_HOMEWORK, array.toString()).apply()
    }

    fun loadSemesterStart(context: Context): LocalDate? =
        prefs(context).getString(KEY_SEMESTER_START, null)?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }

    fun saveSemesterStart(context: Context, date: LocalDate) {
        prefs(context).edit().putString(KEY_SEMESTER_START, date.toString()).apply()
    }

    fun loadSelectedWeek(context: Context): Int =
        prefs(context).getInt(KEY_SELECTED_WEEK, 1).coerceIn(1, 2)

    fun saveSelectedWeek(context: Context, week: Int) {
        prefs(context).edit().putInt(KEY_SELECTED_WEEK, week.coerceIn(1, 2)).apply()
    }

    fun loadSessionMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SESSION_MODE, false)

    fun saveSessionMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SESSION_MODE, enabled).apply()
    }

    fun loadImportedFilesCount(context: Context): Int =
        prefs(context).getInt(KEY_IMPORTED_FILES, 0).coerceAtLeast(0)

    fun saveImportedFilesCount(context: Context, count: Int) {
        prefs(context).edit().putInt(KEY_IMPORTED_FILES, count.coerceAtLeast(0)).apply()
    }

    private const val KEY_SELECTED_GROUP = "selected_group"
    private const val KEY_AVAILABLE_GROUPS = "available_groups"
    private const val KEY_THEME_COLOR = "theme_color"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    private const val KEY_REMINDER_MINUTES = "reminder_minutes"

    fun loadSelectedGroup(context: Context): String =
        prefs(context).getString(KEY_SELECTED_GROUP, "").orEmpty()

    fun saveSelectedGroup(context: Context, group: String) {
        prefs(context).edit().putString(KEY_SELECTED_GROUP, group).apply()
    }

    fun loadGroups(context: Context): List<String> = runCatching {
        val raw = prefs(context).getString(KEY_AVAILABLE_GROUPS, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList { for (i in 0 until array.length()) add(array.getString(i)) }
    }.getOrElse { emptyList() }

    fun saveGroups(context: Context, groups: List<String>) {
        val array = JSONArray()
        groups.distinct().forEach(array::put)
        prefs(context).edit().putString(KEY_AVAILABLE_GROUPS, array.toString()).apply()
    }

    fun loadThemeColor(context: Context): Int =
        prefs(context).getInt(KEY_THEME_COLOR, 0xFF38BDF8.toInt())

    fun saveThemeColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_THEME_COLOR, color).apply()
    }

    fun loadDarkTheme(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_THEME, true)

    fun saveDarkTheme(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_THEME, enabled).apply()
    }

    fun loadNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_ENABLED, false)

    fun saveNotificationsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun loadReminderMinutes(context: Context): Int =
        prefs(context).getInt(KEY_REMINDER_MINUTES, 15).coerceIn(5, 60)

    fun saveReminderMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_REMINDER_MINUTES, minutes.coerceIn(5, 60)).apply()
    }

}
