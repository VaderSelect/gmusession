package com.example.raspisanie

import android.content.Context
import android.net.Uri
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipInputStream

/**
 * Minimal XLSX reader for the app's documented timetable columns:
 * week, day, date, start, end, subject, room/note.
 * Reads the first worksheet and supports shared strings, inline strings,
 * ISO dates/times, and Excel serial date/time values.
 */
internal object XlsxScheduleImporter {
    fun read(context: Context, uri: Uri, fallbackMonday: LocalDate): List<ScheduleItem> {
        val entries = mutableMapOf<String, String>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && (
                        entry.name == "xl/sharedStrings.xml" ||
                        entry.name.matches(Regex("xl/worksheets/sheet[0-9]+\\.xml"))
                    )) {
                        entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: return emptyList()

        val sheet = entries["xl/worksheets/sheet1.xml"] ?: return emptyList()
        val shared = parseSharedStrings(entries["xl/sharedStrings.xml"].orEmpty())

        val rowRegex = Regex("<row\\b[^>]*>(.*?)</row>", setOf(RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("<c\\b([^>]*)>(.*?)</c>", setOf(RegexOption.DOT_MATCHES_ALL))
        val attrType = Regex("""t="([^"]+)"""")
        val valueRegex = Regex("<v>(.*?)</v>", setOf(RegexOption.DOT_MATCHES_ALL))
        val inlineRegex = Regex("<t[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL))

        return rowRegex.findAll(sheet).mapNotNull { rowMatch ->
            val cells = mutableMapOf<Int, String>()
            cellRegex.findAll(rowMatch.groupValues[1]).forEach { cell ->
                val attrs = cell.groupValues[1]
                val ref = Regex("""\\br="([A-Z]+)[0-9]+"""").find(attrs)?.groupValues?.get(1) ?: return@forEach
                val col = columnIndex(ref)
                val type = attrType.find(attrs)?.groupValues?.get(1)
                val body = cell.groupValues[2]
                val raw = when (type) {
                    "s" -> valueRegex.find(body)?.groupValues?.get(1)?.toIntOrNull()?.let(shared::getOrNull).orEmpty()
                    "inlineStr" -> inlineRegex.find(body)?.groupValues?.get(1)?.let(::xmlDecode).orEmpty()
                    else -> valueRegex.find(body)?.groupValues?.get(1)?.let(::xmlDecode).orEmpty()
                }
                cells[col] = raw.trim()
            }

            val week = cells[0]?.toIntOrNull()?.takeIf { it in 1..2 } ?: return@mapNotNull null
            val day = parseDay(cells[1].orEmpty())
            val date = parseExcelDate(cells[2].orEmpty())
                ?: fallbackMonday.plusWeeks((week - 1).toLong()).with(day)
            val start = parseExcelTime(cells[3].orEmpty()) ?: return@mapNotNull null
            val end = parseExcelTime(cells[4].orEmpty()) ?: return@mapNotNull null
            val title = cells[5].orEmpty()
            if (title.isBlank() || end <= start) return@mapNotNull null

            ScheduleItem(
                id = System.nanoTime(),
                weekType = week,
                dayOfWeek = date.dayOfWeek,
                date = date,
                startTime = start,
                endTime = end,
                title = title,
                roomOrNote = cells[6].orEmpty(),
                type = ScheduleEntryType.LESSON
            )
        }.toList()
    }

    private fun parseDay(raw: String): DayOfWeek = when (raw.trim().lowercase()) {
        "пн", "понедельник", "mon", "monday" -> DayOfWeek.MONDAY
        "вт", "вторник", "tue", "tuesday" -> DayOfWeek.TUESDAY
        "ср", "среда", "wed", "wednesday" -> DayOfWeek.WEDNESDAY
        "чт", "четверг", "thu", "thursday" -> DayOfWeek.THURSDAY
        "пт", "пятница", "fri", "friday" -> DayOfWeek.FRIDAY
        "сб", "суббота", "sat", "saturday" -> DayOfWeek.SATURDAY
        "вс", "воскресенье", "sun", "sunday" -> DayOfWeek.SUNDAY
        else -> DayOfWeek.MONDAY
    }

    private fun parseSharedStrings(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        val si = Regex("<si\\b[^>]*>(.*?)</si>", setOf(RegexOption.DOT_MATCHES_ALL))
        val text = Regex("<t[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL))
        return si.findAll(xml).map { item ->
            text.findAll(item.groupValues[1]).joinToString("") { xmlDecode(it.groupValues[1]) }
        }.toList()
    }

    private fun parseExcelDate(raw: String): LocalDate? {
        runCatching { LocalDate.parse(raw.trim()) }.getOrNull()?.let { return it }
        val serial = raw.toDoubleOrNull() ?: return null
        if (serial < 1.0 || serial > 100000.0) return null
        return LocalDate.of(1899, 12, 30).plusDays(serial.toLong())
    }

    private fun parseExcelTime(raw: String): LocalTime? {
        runCatching { LocalTime.parse(raw.trim()) }.getOrNull()?.let { return it }
        val fraction = raw.toDoubleOrNull() ?: return null
        if (fraction < 0.0 || fraction >= 1.0) return null
        val seconds = (fraction * 86400.0).toLong().coerceIn(0, 86399)
        return LocalTime.ofSecondOfDay(seconds)
    }

    private fun columnIndex(ref: String): Int {
        var result = 0
        ref.forEach { result = result * 26 + (it - 'A' + 1) }
        return result - 1
    }

    private fun xmlDecode(value: String): String =
        value.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'")
}
