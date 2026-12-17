package com.example.raspisanie

import android.content.Context
import android.net.Uri
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipInputStream

/**
 * Reader for the faculty XLSX layouts:
 * weekly sheets: A=day, B=lesson slot, group columns start at C;
 * exam sheet: A=date, group columns start at B.
 */
internal object XlsxScheduleImporter {
    fun availableGroups(context: Context, uri: Uri): List<String> {
        val entries = mutableMapOf<String, String>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && (entry.name == "xl/sharedStrings.xml" ||
                        entry.name.matches(Regex("xl/worksheets/sheet[0-9]+\\.xml")))) {
                        entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: return emptyList()
        val sheet = entries["xl/worksheets/sheet1.xml"] ?: return emptyList()
        val rows = parseRows(sheet, parseSharedStrings(entries["xl/sharedStrings.xml"].orEmpty()))
        val header = rows.entries.firstOrNull { (_, cells) ->
            cells.values.any { it.equals("День", true) } && cells.values.any { it.contains("урок", true) }
        } ?: rows.entries.firstOrNull { (_, cells) ->
            cells.values.any { it.contains("групп", true) || it.contains("ГМУ", true) }
        } ?: return emptyList()
        return header.value.values.flatMap { cell ->
            cell.split(Regex("[;,\\n]")).map { it.trim() }
        }.filter { value ->
            value.isNotBlank() && value != "." &&
                (value.contains("-", true) || value.matches(Regex("(?i).*[А-ЯA-Z].*\\d.*")))
        }.distinct().sorted()
    }

    fun read(
        context: Context,
        uri: Uri,
        fallbackMonday: LocalDate,
        groupName: String = "ГМУ-О-23/1",
        selectedWeek: Int = 1
    ): List<ScheduleItem> {
        val entries = mutableMapOf<String, String>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && (entry.name == "xl/sharedStrings.xml" ||
                        entry.name.matches(Regex("xl/worksheets/sheet[0-9]+\\.xml")))) {
                        entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: return emptyList()

        val sheet = entries["xl/worksheets/sheet1.xml"] ?: return emptyList()
        val shared = parseSharedStrings(entries["xl/sharedStrings.xml"].orEmpty())
        val rows = parseRows(sheet, shared)
        if (rows.isEmpty()) return emptyList()

        val weeklyHeader = rows.entries.firstOrNull { (_, cells) ->
            cells.values.any { it.equals("День", true) } &&
                cells.values.any { it.contains("урок", true) }
        }
        return if (weeklyHeader != null) {
            parseWeekly(rows, weeklyHeader.key, fallbackMonday, groupName, selectedWeek)
        } else {
            parseExams(rows, groupName, fallbackMonday)
        }
    }

    private fun parseWeekly(
        rows: Map<Int, Map<Int, String>>,
        headerRow: Int,
        monday: LocalDate,
        groupName: String,
        selectedWeek: Int
    ): List<ScheduleItem> {
        val header = rows[headerRow].orEmpty()
        val groupCol = header.entries.firstOrNull { (_, value) ->
            value.split(Regex("[;,]")).any { it.trim().equals(groupName, true) }
        }?.key ?: return emptyList()

        var currentDay: DayOfWeek? = null
        return rows.filterKeys { it > headerRow }.toSortedMap().mapNotNull { (_, cells) ->
            cells[0]?.let { parseDay(it) }?.let { currentDay = it }
            val day = currentDay ?: return@mapNotNull null
            val slot = cells[1].orEmpty()
            val title = cells[groupCol].orEmpty().trim()
            if (title.isBlank() || title == "." || slot.isBlank()) return@mapNotNull null
            val times = Regex("(\\d{1,2}[:.]\\d{2})\\s*[-–—]\\s*(\\d{1,2}[:.]\\d{2})").find(slot)
                ?: return@mapNotNull null
            val start = parseTime(times.groupValues[1]) ?: return@mapNotNull null
            val end = parseTime(times.groupValues[2]) ?: return@mapNotNull null
            val date = monday.with(DayOfWeek.MONDAY)
                .plusWeeks((selectedWeek.coerceIn(1, 2) - 2).toLong())
                .with(day)
            ScheduleItem(
                id = stableId(date, start, title),
                weekType = selectedWeek.coerceIn(1, 2),
                dayOfWeek = day,
                date = date,
                startTime = start,
                endTime = end,
                title = title,
                roomOrNote = "",
                type = ScheduleEntryType.LESSON,
                groupName = groupName
            )
        }
    }

    private fun parseExams(
        rows: Map<Int, Map<Int, String>>,
        groupName: String,
        fallbackMonday: LocalDate
    ): List<ScheduleItem> {
        val header = rows.entries.firstOrNull { (_, cells) ->
            cells.values.any { value ->
                value.split(Regex("[;,]")).any { it.trim().equals(groupName, true) }
            }
        } ?: return emptyList()
        val groupCol = header.value.entries.firstOrNull { (_, value) ->
            value.split(Regex("[;,]")).any { it.trim().equals(groupName, true) }
        }?.key ?: return emptyList()

        return rows.filterKeys { it > header.key }.toSortedMap().mapNotNull { (_, cells) ->
            val rawDate = cells[0].orEmpty()
            val dateMatch = Regex("(\\d{2})[.](\\d{2})[.](\\d{4})").find(rawDate)
                ?: return@mapNotNull null
            val day = dateMatch.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val month = dateMatch.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            var year = dateMatch.groupValues[3].toIntOrNull() ?: return@mapNotNull null
            // Faculty file labels the 2026/27 first semester but mistakenly prints 2026.
            if (year == 2026 && month in 1..2) year = 2027
            val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return@mapNotNull null
            val text = cells[groupCol].orEmpty().trim()
            if (text.isBlank() || text == "." || text == "-") return@mapNotNull null
            val timeMatch = Regex("(\\d{1,2})[.:](\\d{2})").find(text)
            val start = timeMatch?.let { parseTime(it.value) } ?: LocalTime.of(9, 0)
            val end = start.plusHours(1)
            val title = text
                .replaceFirst(Regex("^\\s*\\d{1,2}[.:]\\d{2}\\s*"), "")
                .ifBlank { "Экзаменационное мероприятие" }
            ScheduleItem(
                id = stableId(date, start, title),
                weekType = 1,
                dayOfWeek = date.dayOfWeek,
                date = date,
                startTime = start,
                endTime = end,
                title = title,
                roomOrNote = "",
                type = ScheduleEntryType.EXAM,
                groupName = groupName,
                assessmentType = if (title.contains("зач", true)) AssessmentType.CREDIT else AssessmentType.EXAM
            )
        }
    }

    private fun parseRows(xml: String, shared: List<String>): Map<Int, Map<Int, String>> {
        val result = linkedMapOf<Int, Map<Int, String>>()
        val rowRegex = Regex("<row\\b[^>]*>(.*?)</row>", setOf(RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("<c\\b([^>]*?)(?:/>|>(.*?)</c>)", setOf(RegexOption.DOT_MATCHES_ALL))
        val valueRegex = Regex("<v>(.*?)</v>", setOf(RegexOption.DOT_MATCHES_ALL))
        val inlineRegex = Regex("<t[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL))
        val refRegex = Regex("""\br="([A-Z]+)([0-9]+)"""")
        val typeRegex = Regex("""t="([^"]+)"""")
        rowRegex.findAll(xml).forEach { row ->
            val cells = mutableMapOf<Int, String>()
            cellRegex.findAll(row.groupValues[1]).forEach { cell ->
                val attrs = cell.groupValues[1]
                val ref = refRegex.find(attrs) ?: return@forEach
                val col = columnIndex(ref.groupValues[1])
                val type = typeRegex.find(attrs)?.groupValues?.get(1)
                val body = cell.groupValues.getOrElse(2) { "" }
                val raw = when (type) {
                    "s" -> valueRegex.find(body)?.groupValues?.get(1)?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                    "inlineStr" -> inlineRegex.findAll(body).joinToString("") { xmlDecode(it.groupValues[1]) }
                    else -> valueRegex.find(body)?.groupValues?.get(1)?.let(::xmlDecode).orEmpty()
                }
                cells[col] = raw.trim()
            }
            val rowNumber = rowRegexRowNumber(row.groupValues[0]) ?: return@forEach
            result[rowNumber] = cells
        }
        return result
    }

    private fun rowRegexRowNumber(row: String): Int? =
        Regex("""<row\b[^>]*\br="?(\d+)"""").find(row)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""<c\b[^>]*\br="[A-Z]+(\d+)"""").find(row)?.groupValues?.get(1)?.toIntOrNull()

    private fun parseSharedStrings(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        val si = Regex("<si\\b[^>]*>(.*?)</si>", setOf(RegexOption.DOT_MATCHES_ALL))
        val text = Regex("<t[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL))
        return si.findAll(xml).map { item ->
            text.findAll(item.groupValues[1]).joinToString("") { xmlDecode(it.groupValues[1]) }
        }.toList()
    }

    private fun parseDay(raw: String): DayOfWeek? = when (raw.trim().lowercase()) {
        "пн", "понедельник" -> DayOfWeek.MONDAY
        "вт", "вторник" -> DayOfWeek.TUESDAY
        "ср", "среда" -> DayOfWeek.WEDNESDAY
        "чт", "четверг" -> DayOfWeek.THURSDAY
        "пт", "пятница" -> DayOfWeek.FRIDAY
        "сб", "суббота" -> DayOfWeek.SATURDAY
        "вс", "воскресенье" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun parseTime(raw: String): LocalTime? {
        val parts = raw.replace('.', ':').split(":")
        if (parts.size != 2) return null
        return runCatching { LocalTime.of(parts[0].toInt(), parts[1].toInt()) }.getOrNull()
    }

    private fun columnIndex(ref: String): Int {
        var result = 0
        ref.forEach { result = result * 26 + (it - 'A' + 1) }
        return result - 1
    }

    private fun stableId(date: LocalDate, time: LocalTime, title: String): Long =
        ("$date|$time|$title").hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) }

    private fun xmlDecode(value: String): String =
        value.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'")
}
