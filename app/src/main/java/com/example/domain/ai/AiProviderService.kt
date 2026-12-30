package com.example.domain.ai

import com.example.domain.model.Difficulty
import com.example.domain.model.EvaluationMode
import com.example.domain.model.EvaluationResult
import com.example.domain.model.EvaluationRubricData
import com.example.domain.model.GeneratedQuestionDraft
import com.example.domain.model.ProviderType
import com.example.domain.model.QuestionType
import com.example.domain.model.RubricSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ActiveAiCredentials(
    val providerType: ProviderType,
    val baseUrl: String,
    val modelName: String,
    val apiKey: String,
)

/**
 * Provider-independent AI service interface supporting BYO API keys across
 * Gemini REST, OpenAI-compatible (OpenAI, Groq, Together, etc.), and custom HTTPS servers.
 */
interface AiProviderService {
    suspend fun testConnection(creds: ActiveAiCredentials): Result<String>

    suspend fun generateRubric(
        creds: ActiveAiCredentials,
        question: String,
        referenceAnswer: String,
        language: String,
    ): Result<EvaluationRubricData>

    suspend fun generateQuestionsFromPdf(
        creds: ActiveAiCredentials,
        extractedText: String,
        chapterFocus: String,
        pageRange: String,
        count: Int,
        difficulty: Difficulty,
        types: List<QuestionType>,
        language: String,
    ): Result<List<GeneratedQuestionDraft>>

    suspend fun evaluateAnswerSemantically(
        creds: ActiveAiCredentials,
        question: String,
        referenceAnswer: String,
        rubric: EvaluationRubricData,
        userAnswer: String,
        threshold: Double,
    ): Result<EvaluationResult>
}

class MultiProviderAiService : AiProviderService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun validateHttpsUrl(url: String): String {
        val trimmed = url.trim()
        require(trimmed.startsWith("https://", ignoreCase = true)) {
            "API endpoint URL must start with https://"
        }
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    private suspend fun callRawCompletion(
        creds: ActiveAiCredentials,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(creds.apiKey.isNotBlank()) { "API key is missing. Add your key in Settings." }
            require(creds.modelName.isNotBlank()) { "Model name is missing." }
            val safeBase = validateHttpsUrl(creds.baseUrl)

            val request = when (creds.providerType) {
                ProviderType.GEMINI_REST -> {
                    val endpoint = "${safeBase}models/${creds.modelName}:generateContent?key=${creds.apiKey}"
                    val payload = JSONObject().apply {
                        put("systemInstruction", JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                        })
                        put("contents", JSONArray().put(JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                        }))
                        put("generationConfig", JSONObject().apply {
                            put("temperature", 0.2)
                            if (expectJson) put("responseMimeType", "application/json")
                        })
                    }
                    Request.Builder()
                        .url(endpoint)
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                }
                ProviderType.OPENAI_COMPATIBLE,
                ProviderType.GROQ_FREE_TIER,
                ProviderType.CUSTOM,
                -> {
                    val endpoint = "${safeBase}chat/completions"
                    val payload = JSONObject().apply {
                        put("model", creds.modelName)
                        put("temperature", 0.2)
                        put("messages", JSONArray().apply {
                            put(JSONObject().put("role", "system").put("content", systemPrompt))
                            put(JSONObject().put("role", "user").put("content", userPrompt))
                        })
                        if (expectJson) {
                            put("response_format", JSONObject().put("type", "json_object"))
                        }
                    }
                    Request.Builder()
                        .url(endpoint)
                        .header("Authorization", "Bearer ${creds.apiKey}")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                }
            }

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Provider returned HTTP ${response.code}: ${bodyStr.take(220)}")
                }
                extractCompletionText(creds.providerType, bodyStr)
            }
        }
    }

    private fun extractCompletionText(providerType: ProviderType, rawBody: String): String {
        val root = JSONObject(rawBody)
        return when (providerType) {
            ProviderType.GEMINI_REST -> {
                root.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            }
            else -> {
                root.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        }
    }

    private fun parseJsonObjectStrict(raw: String): JSONObject {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return JSONObject(cleaned)
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it)?.trim()?.takeIf(String::isNotEmpty) }
    }

    override suspend fun testConnection(creds: ActiveAiCredentials): Result<String> =
        callRawCompletion(
            creds = creds,
            systemPrompt = "Reply with OK only.",
            userPrompt = "Ping",
            expectJson = false,
        ).map { it.take(40).ifBlank { "OK" } }

    override suspend fun generateRubric(
        creds: ActiveAiCredentials,
        question: String,
        referenceAnswer: String,
        language: String,
    ): Result<EvaluationRubricData> {
        val system = """
            You are an academic evaluation rubric generator supporting English and Persian.
            Return ONLY valid JSON matching:
            {
              "required_concepts": [string],
              "accepted_alternatives": [string],
              "common_mistakes": [string],
              "evaluation_rubric": [string],
              "minimum_score": number (between 0.55 and 0.9)
            }
        """.trimIndent()
        val prompt = """
            Language: $language
            Question: $question
            Reference Answer: $referenceAnswer
        """.trimIndent()

        return callRawCompletion(creds, system, prompt, expectJson = true).mapCatching { raw ->
            val obj = parseJsonObjectStrict(raw)
            EvaluationRubricData(
                requiredConcepts = obj.optJSONArray("required_concepts").toStringList(),
                acceptedAlternatives = obj.optJSONArray("accepted_alternatives").toStringList(),
                commonMistakes = obj.optJSONArray("common_mistakes").toStringList(),
                rubricCriteria = obj.optJSONArray("evaluation_rubric").toStringList(),
                minimumScore = obj.optDouble("minimum_score", 0.72).coerceIn(0.50, 0.95),
                language = language,
                rubricSource = RubricSource.AI,
            )
        }
    }

    override suspend fun generateQuestionsFromPdf(
        creds: ActiveAiCredentials,
        extractedText: String,
        chapterFocus: String,
        pageRange: String,
        count: Int,
        difficulty: Difficulty,
        types: List<QuestionType>,
        language: String,
    ): Result<List<GeneratedQuestionDraft>> {
        require(extractedText.trim().length >= 30) {
            "Insufficient extracted PDF text to generate grounded questions."
        }
        val clampedCount = count.coerceIn(1, 20)
        val typeList = types.ifEmpty { QuestionType.entries }.joinToString(", ") { it.name }
        val system = """
            You are a rigorous educator generating study questions strictly from the provided source text.
            Never invent facts not supported by the source text. Support English and Persian faithfully.
            Return ONLY valid JSON matching:
            {
              "questions": [
                {
                  "prompt": string,
                  "reference_answer": string,
                  "chapter": string,
                  "difficulty": "EASY"|"MEDIUM"|"HARD",
                  "question_type": "CONCEPTUAL"|"DESCRIPTIVE"|"SHORT_ANSWER"|"MCQ",
                  "mcq_options": [string],
                  "correct_option_index": number (-1 if not MCQ),
                  "required_concepts": [string],
                  "accepted_alternatives": [string],
                  "common_mistakes": [string],
                  "evaluation_rubric": [string],
                  "minimum_score": number
                }
              ]
            }
        """.trimIndent()
        val trimmedSource = extractedText.take(18_000)
        val prompt = """
            Output language: $language
            Chapter/lesson focus: $chapterFocus
            Page range: $pageRange
            Generate exactly $clampedCount questions.
            Difficulty: ${difficulty.name}
            Allowed question types: $typeList

            Source text:
            $trimmedSource
        """.trimIndent()

        return callRawCompletion(creds, system, prompt, expectJson = true).mapCatching { raw ->
            val root = parseJsonObjectStrict(raw)
            val arr = root.getJSONArray("questions")
            (0 until arr.length()).mapNotNull { i ->
                val item = arr.optJSONObject(i) ?: return@mapNotNull null
                val qPrompt = item.optString("prompt").trim()
                val refAns = item.optString("reference_answer").trim()
                if (qPrompt.isEmpty() || refAns.isEmpty()) return@mapNotNull null
                val diff = runCatching { Difficulty.valueOf(item.optString("difficulty").uppercase()) }
                    .getOrDefault(difficulty)
                val qType = runCatching { QuestionType.valueOf(item.optString("question_type").uppercase()) }
                    .getOrDefault(QuestionType.SHORT_ANSWER)
                GeneratedQuestionDraft(
                    prompt = qPrompt,
                    referenceAnswer = refAns,
                    chapter = item.optString("chapter").ifBlank { chapterFocus },
                    difficulty = diff,
                    questionType = qType,
                    mcqOptions = item.optJSONArray("mcq_options").toStringList(),
                    correctOptionIndex = item.optInt("correct_option_index", -1),
                    requiredConcepts = item.optJSONArray("required_concepts").toStringList(),
                    acceptedAlternatives = item.optJSONArray("accepted_alternatives").toStringList(),
                    commonMistakes = item.optJSONArray("common_mistakes").toStringList(),
                    rubricCriteria = item.optJSONArray("evaluation_rubric").toStringList(),
                    minimumScore = item.optDouble("minimum_score", 0.72).coerceIn(0.50, 0.95),
                    selected = true,
                )
            }.also {
                require(it.isNotEmpty()) { "Provider returned malformed or empty question list." }
            }
        }
    }

    override suspend fun evaluateAnswerSemantically(
        creds: ActiveAiCredentials,
        question: String,
        referenceAnswer: String,
        rubric: EvaluationRubricData,
        userAnswer: String,
        threshold: Double,
    ): Result<EvaluationResult> {
        val system = """
            You are a strict, fair academic grader evaluating meaning (including Persian & math expressions).
            Accept semantically correct paraphrases and minor typos. Reject unrelated keyword stuffing.
            Return ONLY valid JSON:
            {
              "is_correct": boolean,
              "score": number (0.0 to 1.0),
              "matched_concepts": [string],
              "missing_concepts": [string],
              "mistakes_detected": [string],
              "feedback": string
            }
        """.trimIndent()
        val prompt = """
            Question: $question
            Reference Answer: $referenceAnswer
            Required Concepts: ${rubric.requiredConcepts.joinToString(", ")}
            Common Mistakes: ${rubric.commonMistakes.joinToString(", ")}
            Minimum Pass Score: $threshold
            Student Answer: $userAnswer
        """.trimIndent()

        return callRawCompletion(creds, system, prompt, expectJson = true).mapCatching { raw ->
            val obj = parseJsonObjectStrict(raw)
            require(obj.has("score") && obj.has("is_correct")) {
                "AI evaluation response missing required fields."
            }
            val score = obj.getDouble("score").coerceIn(0.0, 1.0)
            val declaredCorrect = obj.getBoolean("is_correct")
            // Never trust malformed or score-contradicting AI unlock signals
            val safeCorrect = declaredCorrect && score >= threshold
            EvaluationResult(
                isCorrect = safeCorrect,
                score = score,
                evaluationMode = EvaluationMode.ONLINE_AI,
                matchedConcepts = obj.optJSONArray("matched_concepts").toStringList(),
                missingConcepts = obj.optJSONArray("missing_concepts").toStringList(),
                mistakesDetected = obj.optJSONArray("mistakes_detected").toStringList(),
                feedback = obj.optString("feedback").trim(),
            )
        }
    }
}
