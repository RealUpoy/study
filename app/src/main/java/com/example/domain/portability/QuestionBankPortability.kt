package com.example.domain.portability

import com.example.data.local.QuestionWithRubric
import com.example.domain.model.Difficulty
import com.example.domain.model.QuestionType
import com.example.domain.util.JsonListCodec
import org.json.JSONArray
import org.json.JSONObject

data class PortableQuestion(
    val prompt: String,
    val referenceAnswer: String,
    val chapter: String = "",
    val topic: String = "",
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val questionType: QuestionType = QuestionType.SHORT_ANSWER,
    val mcqOptions: List<String> = emptyList(),
    val correctOptionIndex: Int = -1,
    val alternativeAnswers: List<String> = emptyList(),
    val requiredConcepts: List<String> = emptyList(),
    val commonMistakes: List<String> = emptyList(),
    val minimumScore: Double = 0.70,
    val language: String = "en",
)

data class PortableImportResult(
    val questions: List<PortableQuestion>,
    val skippedRows: Int,
    val formatLabel: String,
)

/**
 * Full-fidelity JSON and RFC-4180 UTF-8 CSV (with BOM for Excel Persian/RTL compatibility)
 * serializer and parser for question banks.
 */
object QuestionBankPortability {

    private const val UTF8_BOM = "\uFEFF"
    private val CSV_HEADERS = listOf(
        "prompt",
        "reference_answer",
        "chapter",
        "topic",
        "difficulty",
        "question_type",
        "alternative_answers",
        "required_concepts",
        "mcq_options",
        "correct_option_index",
        "common_mistakes",
        "minimum_score",
        "language",
    )

    fun exportToJson(
        subjectName: String,
        bankTitle: String,
        items: List<QuestionWithRubric>,
    ): String {
        val arr = JSONArray()
        items.forEach { item ->
            val q = item.question
            val r = item.rubric
            val reqConcepts = JsonListCodec.decodeStringList(r?.requiredConceptsJson)
                .ifEmpty { JsonListCodec.decodeStringList(q.requiredConceptsJson) }
            val alts = (JsonListCodec.decodeStringList(q.alternativeAnswersJson) +
                JsonListCodec.decodeStringList(r?.acceptedAlternativesJson)).distinct()
            arr.put(
                JSONObject().apply {
                    put("prompt", q.prompt)
                    put("reference_answer", q.referenceAnswer)
                    put("chapter", q.chapter)
                    put("topic", q.topic)
                    put("difficulty", q.difficulty)
                    put("question_type", q.questionType)
                    put("mcq_options", JSONArray(JsonListCodec.decodeStringList(q.mcqOptionsJson)))
                    put("correct_option_index", q.correctOptionIndex)
                    put("alternative_answers", JSONArray(alts))
                    put("required_concepts", JSONArray(reqConcepts))
                    put("common_mistakes", JSONArray(JsonListCodec.decodeStringList(r?.commonMistakesJson)))
                    put("minimum_score", r?.minimumScore ?: 0.70)
                    put("language", r?.language ?: "en")
                }
            )
        }
        return JSONObject().apply {
            put("format", "focus_study_question_bank")
            put("version", 2)
            put("subject", subjectName)
            put("bank_title", bankTitle)
            put("exported_at", System.currentTimeMillis())
            put("questions", arr)
        }.toString(2)
    }

    fun exportToCsv(items: List<QuestionWithRubric>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.append(CSV_HEADERS.joinToString(",")).append('\n')
        items.forEach { item ->
            val q = item.question
            val r = item.rubric
            val reqConcepts = JsonListCodec.decodeStringList(r?.requiredConceptsJson)
                .ifEmpty { JsonListCodec.decodeStringList(q.requiredConceptsJson) }
            val alts = (JsonListCodec.decodeStringList(q.alternativeAnswersJson) +
                JsonListCodec.decodeStringList(r?.acceptedAlternativesJson)).distinct()
            val row = listOf(
                q.prompt,
                q.referenceAnswer,
                q.chapter,
                q.topic,
                q.difficulty,
                q.questionType,
                alts.joinToString("; "),
                reqConcepts.joinToString("; "),
                JsonListCodec.decodeStringList(q.mcqOptionsJson).joinToString(" | "),
                q.correctOptionIndex.toString(),
                JsonListCodec.decodeStringList(r?.commonMistakesJson).joinToString("; "),
                (r?.minimumScore ?: 0.70).toString(),
                r?.language ?: "en",
            )
            sb.append(row.joinToString(",") { csvEscape(it) }).append('\n')
        }
        return sb.toString()
    }

    fun parseAuto(rawContent: String, fileName: String? = null): PortableImportResult {
        val cleaned = rawContent.removePrefix(UTF8_BOM).trim()
        val looksLikeJson = cleaned.startsWith("{") || cleaned.startsWith("[") ||
            fileName?.endsWith(".json", ignoreCase = true) == true
        return if (looksLikeJson) parseJson(cleaned) else parseCsv(cleaned)
    }

    fun parseJson(raw: String): PortableImportResult {
        val cleaned = raw.removePrefix(UTF8_BOM).trim()
        val arr = if (cleaned.startsWith("[")) {
            JSONArray(cleaned)
        } else {
            JSONObject(cleaned).getJSONArray("questions")
        }
        val list = mutableListOf<PortableQuestion>()
        var skipped = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            val prompt = obj?.optString("prompt")?.trim().orEmpty()
            val ref = obj?.optString("reference_answer")?.trim()
                ?.ifBlank { obj.optString("referenceAnswer").trim() }.orEmpty()
            if (prompt.isEmpty() || ref.isEmpty()) {
                skipped++
                continue
            }
            list.add(
                PortableQuestion(
                    prompt = prompt,
                    referenceAnswer = ref,
                    chapter = obj!!.optString("chapter").trim(),
                    topic = obj.optString("topic").trim(),
                    difficulty = parseDifficulty(obj.optString("difficulty")),
                    questionType = parseType(obj.optString("question_type").ifBlank { obj.optString("questionType") }),
                    mcqOptions = obj.optJSONArray("mcq_options").toList(),
                    correctOptionIndex = obj.optInt("correct_option_index", -1),
                    alternativeAnswers = obj.optJSONArray("alternative_answers").toList(),
                    requiredConcepts = obj.optJSONArray("required_concepts").toList(),
                    commonMistakes = obj.optJSONArray("common_mistakes").toList(),
                    minimumScore = obj.optDouble("minimum_score", 0.70).coerceIn(0.45, 0.95),
                    language = obj.optString("language").ifBlank { "en" },
                )
            )
        }
        return PortableImportResult(list, skipped, "JSON")
    }

    fun parseCsv(raw: String): PortableImportResult {
        val rows = parseCsvRecords(raw.removePrefix(UTF8_BOM))
        if (rows.isEmpty()) return PortableImportResult(emptyList(), 0, "CSV")
        val header = rows.first().map { it.trim().lowercase() }
        fun col(row: List<String>, name: String, fallbackIdx: Int = -1): String {
            val idx = header.indexOf(name).takeIf { it >= 0 } ?: fallbackIdx
            return if (idx in row.indices) row[idx].trim() else ""
        }

        val dataRows = rows.drop(1)
        val parsed = mutableListOf<PortableQuestion>()
        var skipped = 0
        for (row in dataRows) {
            if (row.all { it.isBlank() }) continue
            val prompt = col(row, "prompt", 0)
            val ref = col(row, "reference_answer", 1)
            if (prompt.isEmpty() || ref.isEmpty()) {
                skipped++
                continue
            }
            parsed.add(
                PortableQuestion(
                    prompt = prompt,
                    referenceAnswer = ref,
                    chapter = col(row, "chapter", 2),
                    topic = col(row, "topic", 3),
                    difficulty = parseDifficulty(col(row, "difficulty", 4)),
                    questionType = parseType(col(row, "question_type", 5)),
                    alternativeAnswers = col(row, "alternative_answers", 6).split(";").map(String::trim).filter(String::isNotEmpty),
                    requiredConcepts = col(row, "required_concepts", 7).split(";").map(String::trim).filter(String::isNotEmpty),
                    mcqOptions = col(row, "mcq_options", 8).split("|").map(String::trim).filter(String::isNotEmpty),
                    correctOptionIndex = col(row, "correct_option_index", 9).toIntOrNull() ?: -1,
                    commonMistakes = col(row, "common_mistakes", 10).split(";").map(String::trim).filter(String::isNotEmpty),
                    minimumScore = col(row, "minimum_score", 11).toDoubleOrNull()?.coerceIn(0.45, 0.95) ?: 0.70,
                    language = col(row, "language", 12).ifBlank { "en" },
                )
            )
        }
        return PortableImportResult(parsed, skipped, "CSV")
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun parseCsvRecords(input: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                c == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    records.add(currentRow.toList())
                    currentRow.clear()
                }
                c == '\r' -> Unit
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            records.add(currentRow.toList())
        }
        return records
    }

    private fun parseDifficulty(raw: String): Difficulty =
        runCatching { Difficulty.valueOf(raw.trim().uppercase()) }.getOrDefault(Difficulty.MEDIUM)

    private fun parseType(raw: String): QuestionType =
        runCatching { QuestionType.valueOf(raw.trim().uppercase()) }.getOrDefault(QuestionType.SHORT_ANSWER)

    private fun JSONArray?.toList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it)?.trim()?.takeIf(String::isNotEmpty) }
    }
}
