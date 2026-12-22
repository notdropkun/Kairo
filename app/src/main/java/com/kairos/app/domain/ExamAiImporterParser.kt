package com.kairos.app.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedAiExamItem(
    val examGroup: String,
    val subjectName: String,
    val examDate: LocalDate,
    val maxMarks: Int,
    val priority: Int, // 1 = Low, 2 = Medium, 3 = High
    val targetHours: Float,
    val chapters: List<String>
) {
    fun examEpochMs(zoneId: ZoneId = ZoneId.systemDefault()): Long =
        examDate.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
}

/**
 * Self-contained parser for ChatGPT / AI-generated syllabus & date-sheet outputs.
 * Supports JSON arrays, wrapped objects (`{"exams":[...]}`), markdown code fences,
 * and pipe-delimited fallback lines on both Android and JVM unit tests.
 */
object ExamAiImporterParser {

    const val CHATGPT_PROMPT = """Read my uploaded school date sheet / syllabus PDF carefully and extract EVERY exam subject.
Output ONLY a JSON array in a single code block with this exact schema:
[
  {
    "exam": "Final Term Exams",
    "subject": "Physics",
    "date": "2027-02-16",
    "marks": 70,
    "priority": "High",
    "hours": 35,
    "chapters": ["Electrostatics", "Current Electricity", "Magnetism"]
  }
]
Rules:
- date must use YYYY-MM-DD format
- marks must be a number (default 100 if unspecified)
- priority must be "High", "Medium", or "Low"
- hours should estimate study hours needed
- chapters must list every chapter/topic for that subject"""

    fun parse(rawInput: String, fallbackDate: LocalDate = LocalDate.now().plusDays(21)): List<ParsedAiExamItem> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyList()

        val jsonCandidate = extractJsonPayload(trimmed)
        if (jsonCandidate != null) {
            val fromJson = parseJsonCandidate(jsonCandidate, fallbackDate)
            if (fromJson.isNotEmpty()) return fromJson
        }

        return parsePipeLines(trimmed, fallbackDate)
    }

    private fun extractJsonPayload(text: String): String? {
        val firstBracket = text.indexOf('[')
        val lastBracket = text.lastIndexOf(']')
        val firstBrace = text.indexOf('{')
        val lastBrace = text.lastIndexOf('}')

        return when {
            firstBracket >= 0 && lastBracket > firstBracket && (firstBrace < 0 || firstBracket < firstBrace) ->
                text.substring(firstBracket, lastBracket + 1)
            firstBrace >= 0 && lastBrace > firstBrace ->
                text.substring(firstBrace, lastBrace + 1)
            else -> null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonCandidate(jsonText: String, fallbackDate: LocalDate): List<ParsedAiExamItem> {
        val parsed = runCatching { MiniJsonParser(jsonText).parseValue() }.getOrNull() ?: return emptyList()
        val listRaw: List<*> = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                val nested = parsed["exams"] ?: parsed["subjects"] ?: parsed["items"]
                if (nested is List<*>) nested else listOf(parsed)
            }
            else -> emptyList<Any?>()
        }

        return listRaw.mapNotNull { entry ->
            val obj = entry as? Map<String, Any?> ?: return@mapNotNull null
            val subject = firstString(obj, "subject", "subjectName", "name", "title").ifBlank { return@mapNotNull null }
            val examGroup = firstString(obj, "exam", "examGroup", "examName", "category").ifBlank { "Imported Exams" }
            val dateStr = firstString(obj, "date", "examDate", "exam_date")
            val examDate = parseFlexibleDate(dateStr, fallbackDate)
            val marks = firstInt(obj, "marks", "maxMarks", "totalMarks")?.coerceIn(1, 2000) ?: 100
            val priority = parsePriority(
                firstString(obj, "priority", "importance"),
                firstInt(obj, "priority", "priorityLevel") ?: 2
            )
            val chapters = parseChaptersField(obj)
            val hoursNum = firstDouble(obj, "hours", "targetHours")
            val hours = if (hoursNum != null && hoursNum > 0.0) {
                hoursNum.toFloat()
            } else {
                (chapters.size * 2.5f).coerceAtLeast(15f)
            }
            ParsedAiExamItem(
                examGroup = examGroup,
                subjectName = subject,
                examDate = examDate,
                maxMarks = marks,
                priority = priority,
                targetHours = hours,
                chapters = chapters
            )
        }
    }

    private fun parseChaptersField(obj: Map<String, Any?>): List<String> {
        val raw = obj["chapters"] ?: obj["topics"] ?: obj["syllabus"]
        return when (raw) {
            is List<*> -> raw.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            is String -> StudyDayCalculator.parseBulkSyllabus(raw)
            else -> emptyList()
        }
    }

    private fun parsePipeLines(text: String, fallbackDate: LocalDate): List<ParsedAiExamItem> {
        return text.lines().mapNotNull { line ->
            val cleaned = line.trim().trimStart('-', '*', '•').trim()
            if (cleaned.isBlank() || cleaned.startsWith("```")) return@mapNotNull null
            val parts = cleaned.split('|').map { it.trim() }
            if (parts.size < 2 || parts[0].isBlank()) return@mapNotNull null
            val subject = parts[0]
            val date = parseFlexibleDate(parts.getOrNull(1).orEmpty(), fallbackDate)
            val marks = parts.getOrNull(2)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(1, 2000) ?: 100
            val priority = parsePriority(parts.getOrNull(3).orEmpty(), 2)
            val chapters = parts.getOrNull(4)?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            ParsedAiExamItem(
                examGroup = "Imported Exams",
                subjectName = subject,
                examDate = date,
                maxMarks = marks,
                priority = priority,
                targetHours = (chapters.size * 2.5f).coerceAtLeast(15f),
                chapters = chapters
            )
        }
    }

    private fun firstString(obj: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val v = obj[k] ?: continue
            val s = v.toString().trim()
            if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) return s
        }
        return ""
    }

    private fun firstInt(obj: Map<String, Any?>, vararg keys: String): Int? {
        for (k in keys) {
            when (val v = obj[k]) {
                is Number -> return v.toInt()
                is String -> v.trim().toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun firstDouble(obj: Map<String, Any?>, vararg keys: String): Double? {
        for (k in keys) {
            when (val v = obj[k]) {
                is Number -> return v.toDouble()
                is String -> v.trim().toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    fun parsePriority(raw: String, numericFallback: Int = 2): Int {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return when {
            lower.contains("high") || lower == "3" || lower.contains("urgent") -> 3
            lower.contains("low") || lower == "1" -> 1
            lower.contains("med") || lower == "2" -> 2
            else -> numericFallback.coerceIn(1, 3)
        }
    }

    fun parseFlexibleDate(raw: String, fallback: LocalDate): LocalDate {
        val clean = raw.trim()
        if (clean.isEmpty()) return fallback
        val formatters = listOf(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
        )
        for (fmt in formatters) {
            val parsed = runCatching { LocalDate.parse(clean, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        return fallback
    }
}

private class MiniJsonParser(private val src: String) {
    private var idx = 0

    fun parseValue(): Any? {
        skipWs()
        if (idx >= src.length) return null
        return when (src[idx]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> if (src.startsWith("true", idx)) { idx += 4; true } else null
            'f' -> if (src.startsWith("false", idx)) { idx += 5; false } else null
            'n' -> if (src.startsWith("null", idx)) { idx += 4; null } else null
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        idx++ // {
        skipWs()
        if (idx < src.length && src[idx] == '}') { idx++; return map }
        while (idx < src.length) {
            skipWs()
            if (idx >= src.length || src[idx] != '"') break
            val key = parseString()
            skipWs()
            if (idx >= src.length || src[idx] != ':') break
            idx++
            val value = parseValue()
            map[key] = value
            skipWs()
            if (idx < src.length && src[idx] == ',') { idx++; continue }
            if (idx < src.length && src[idx] == '}') { idx++; break }
            break
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        val list = mutableListOf<Any?>()
        idx++ // [
        skipWs()
        if (idx < src.length && src[idx] == ']') { idx++; return list }
        while (idx < src.length) {
            list += parseValue()
            skipWs()
            if (idx < src.length && src[idx] == ',') { idx++; continue }
            if (idx < src.length && src[idx] == ']') { idx++; break }
            break
        }
        return list
    }

    private fun parseString(): String {
        val sb = StringBuilder()
        idx++ // opening quote
        while (idx < src.length) {
            val c = src[idx++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> if (idx < src.length) {
                    val esc = src[idx++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (idx + 4 <= src.length) {
                            sb.append(src.substring(idx, idx + 4).toInt(16).toChar())
                            idx += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun parseNumber(): Number? {
        val start = idx
        while (idx < src.length && (src[idx].isDigit() || src[idx] in listOf('-', '+', '.', 'e', 'E'))) {
            idx++
        }
        val token = src.substring(start, idx)
        return token.toLongOrNull() ?: token.toDoubleOrNull()
    }

    private fun skipWs() {
        while (idx < src.length && src[idx].isWhitespace()) idx++
    }
}
