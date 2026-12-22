package com.kairos.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import java.util.Locale

internal data class NumberedExamChapter(val label: String, val title: String, val topic: SyllabusTopicEntity)

internal object ExamFolderAppearance {
    private val syllabusHeading = Regex("""^(Chapter|Unit)\s+(\d+)\s*[:.\-–—]\s*(\S.*)$""", RegexOption.IGNORE_CASE)
    private val subjectColors = mapOf(
        "physics" to Color(0xFF79B8FF),
        "chemistry" to Color(0xFF5EDBB1),
        "mathematics" to Color(0xFFFFCB69),
        "biology" to Color(0xFFF992B3),
        "english" to Color(0xFFC5AAFF),
        "history" to Color(0xFFFFA576),
        "computer science" to Color(0xFF64D9ED),
        "geography" to Color(0xFFB1D879)
    )

    fun colorsByPaper(papers: List<SubjectPaperEntity>): Map<String, Color> {
        val colorsBySubject = subjectColors.toMutableMap()
        val usedColors = subjectColors.values.toMutableSet()

        return papers.sortedWith(compareBy(SubjectPaperEntity::createdAtMs, SubjectPaperEntity::id))
            .associate { paper ->
                val subject = subjectKey(paper.name)
                paper.id to colorsBySubject.getOrPut(subject) {
                    // Start from the name's color and resolve clashes in creation order.
                    var index = Math.floorMod(subject.hashCode(), 24)
                    var candidate: Color
                    do {
                        candidate = Color.hsv(
                            (index * 137.508 % 360).toFloat(),
                            if (index % 2 == 0) .48f else .65f,
                            .97f
                        )
                        index++
                    } while (!usedColors.add(candidate))
                    candidate
                }
            }
    }

    private fun subjectKey(name: String): String {
        val normalized = name.trim().lowercase(Locale.ROOT)
        val base = normalized.substringBefore(" (")
        return when {
            base == "math" || base == "maths" -> "mathematics"
            base in subjectColors -> base
            else -> normalized
        }
    }

    fun numberedChapters(topics: List<SyllabusTopicEntity>): List<NumberedExamChapter> {
        val ordered = topics.filterNot { it.isDeleted }
            .sortedWith(compareBy(SyllabusTopicEntity::orderIndex, SyllabusTopicEntity::createdAtMs, SyllabusTopicEntity::id))
        val headings = ordered.map { syllabusHeading.matchEntire(it.title.trim()) }
        val reserved = headings.mapNotNull { heading ->
            heading?.takeIf { it.groupValues[1].equals("Chapter", ignoreCase = true) }
                ?.groupValues?.get(2)?.toIntOrNull()
        }.toSet()
        var nextChapter = 1
        return ordered.zip(headings).map { (topic, heading) ->
            if (heading == null) {
                while (nextChapter in reserved) nextChapter++
                val label = "Chapter ${nextChapter.toString().padStart(2, '0')}"
                nextChapter++
                NumberedExamChapter(label, topic.title, topic)
            } else {
                val (kind, number, title) = heading.destructured
                val label = if (kind.equals("Unit", ignoreCase = true)) "Unit" else "Chapter"
                NumberedExamChapter("$label ${number.padStart(2, '0')}", title, topic)
            }
        }
    }
}
