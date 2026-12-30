package com.example.domain.evaluation

import com.example.domain.model.EvaluationMode
import com.example.domain.model.EvaluationResult
import com.example.domain.model.EvaluationRubricData
import com.example.domain.model.QuestionType
import kotlin.math.max
import kotlin.math.min

/**
 * Modular evaluation contract enabling seamless switching between deterministic
 * offline evaluation, online AI semantic evaluation, or future on-device LLMs.
 */
interface AnswerEvaluator {
    suspend fun evaluate(
        questionPrompt: String,
        referenceAnswer: String,
        questionType: QuestionType,
        mcqOptions: List<String>,
        correctOptionIndex: Int,
        rubric: EvaluationRubricData,
        userAnswer: String,
        thresholdOverride: Double? = null,
    ): EvaluationResult
}

/**
 * Pure-Kotlin multilingual text & math normalizer supporting English, Persian (RTL),
 * Arabic letter folding, ZWNJ handling, Persian/Arabic numerals, and formula normalization.
 */
object TextNormalizer {
    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val ARABIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    private val STOP_WORDS = setOf(
        "the", "a", "an", "is", "are", "was", "were", "be", "been", "to", "of", "in",
        "on", "at", "by", "for", "with", "as", "and", "or", "that", "this", "it", "from",
        "است", "هست", "بود", "باشد", "در", "به", "از", "با", "برای", "که", "این", "آن", "و", "یا", "را", "یک",
    )

    fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '\u200C' || ch == '\u200B' || ch == '\uFEFF' -> sb.append(' ') // ZWNJ -> space
                ch == '\u0640' -> continue // Tatweel
                ch == '\u064A' || ch == '\u0649' -> sb.append('\u06CC') // Arabic Yeh -> Persian Yeh
                ch == '\u0643' -> sb.append('\u06A9') // Arabic Kaf -> Persian Kaf
                ch == '\u0629' -> sb.append('\u0647') // Teh Marbuta -> Heh
                ch in '\u064B'..'\u065F' || ch == '\u0670' -> continue // Arabic diacritics
                ch == '×' || ch == '⋅' -> sb.append('*')
                ch == '÷' -> sb.append('/')
                ch == '−' || ch == '–' || ch == '—' -> sb.append('-')
                ch == '²' -> sb.append("^2")
                ch == '³' -> sb.append("^3")
                ch in PERSIAN_DIGITS -> sb.append(('0' + PERSIAN_DIGITS.indexOf(ch)))
                ch in ARABIC_DIGITS -> sb.append(('0' + ARABIC_DIGITS.indexOf(ch)))
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
            .replace(Regex("[.,;:!?\"'`()\\[\\]{}،؛؟«»]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeMathCompact(input: String): String =
        normalize(input)
            .replace(Regex("\\s+"), "")
            .replace("|", "")
            .lowercase()

    fun tokenize(input: String): List<String> =
        normalize(input)
            .split(" ")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }

    /**
     * Extract deterministic baseline concepts from a reference answer when no AI rubric is cached yet.
     */
    fun extractBasicConcepts(referenceAnswer: String, maxConcepts: Int = 8): List<String> {
        val tokens = tokenize(referenceAnswer)
        return tokens
            .filter { it.length >= 3 || it.any { c -> c.isDigit() } }
            .distinct()
            .take(maxConcepts)
    }
}

/**
 * Transparent offline deterministic answer evaluator.
 * Combines exact MCQ/math checks, accepted-alternative fuzzy matching,
 * required-concept recall, common-mistake penalties, and anti-keyword-stuffing guards.
 */
class LocalDeterministicEvaluator : AnswerEvaluator {

    override suspend fun evaluate(
        questionPrompt: String,
        referenceAnswer: String,
        questionType: QuestionType,
        mcqOptions: List<String>,
        correctOptionIndex: Int,
        rubric: EvaluationRubricData,
        userAnswer: String,
        thresholdOverride: Double?,
    ): EvaluationResult {
        val trimmed = userAnswer.trim()
        if (trimmed.isEmpty()) {
            return EvaluationResult(
                isCorrect = false,
                score = 0.0,
                evaluationMode = EvaluationMode.OFFLINE_DETERMINISTIC,
                missingConcepts = rubric.requiredConcepts,
                feedback = "Please enter an answer before evaluating.",
            )
        }

        // 1. Multiple-choice exact evaluation
        if (questionType == QuestionType.MCQ && correctOptionIndex in mcqOptions.indices) {
            val expected = mcqOptions[correctOptionIndex]
            val userNorm = TextNormalizer.normalize(trimmed)
            val expectedNorm = TextNormalizer.normalize(expected)
            val selectedIndex = trimmed.toIntOrNull()
            val matched = (selectedIndex != null && selectedIndex == correctOptionIndex) ||
                userNorm == expectedNorm ||
                (expectedNorm.isNotEmpty() && similarity(userNorm, expectedNorm) >= 0.88)
            return EvaluationResult(
                isCorrect = matched,
                score = if (matched) 1.0 else 0.0,
                evaluationMode = EvaluationMode.OFFLINE_DETERMINISTIC,
                matchedConcepts = if (matched) listOf(expected) else emptyList(),
                missingConcepts = if (matched) emptyList() else listOf(expected),
                feedback = if (matched) "Exact MCQ match." else "Selected option does not match the reference answer.",
            )
        }

        val threshold = (thresholdOverride ?: rubric.minimumScore).coerceIn(0.45, 0.95)
        val userNorm = TextNormalizer.normalize(trimmed)
        val refNorm = TextNormalizer.normalize(referenceAnswer)
        val userMath = TextNormalizer.normalizeMathCompact(trimmed)
        val refMath = TextNormalizer.normalizeMathCompact(referenceAnswer)

        // 2. Direct reference or compact math match
        if (refNorm.isNotEmpty() && (userNorm == refNorm || (userMath.length >= 2 && userMath == refMath))) {
            return EvaluationResult(
                isCorrect = true,
                score = 1.0,
                evaluationMode = EvaluationMode.OFFLINE_DETERMINISTIC,
                matchedConcepts = rubric.requiredConcepts.ifEmpty { listOf(referenceAnswer) },
                feedback = "Matches the cached reference answer.",
            )
        }

        // 3. Accepted alternatives check (fuzzy spelling tolerance + compact math)
        val alternatives = rubric.acceptedAlternatives.map { it.trim() }.filter { it.isNotEmpty() }
        val bestAltScore = alternatives.maxOfOrNull { alt ->
            val altNorm = TextNormalizer.normalize(alt)
            val altMath = TextNormalizer.normalizeMathCompact(alt)
            when {
                altNorm.isNotEmpty() && userNorm == altNorm -> 1.0
                altMath.length >= 2 && userMath == altMath -> 1.0
                else -> max(similarity(userNorm, altNorm), tokenOverlapRatio(userNorm, altNorm))
            }
        } ?: 0.0

        // 4. Common mistake penalty check
        val mistakesHit = rubric.commonMistakes.filter { mistake ->
            val mNorm = TextNormalizer.normalize(mistake)
            mNorm.isNotEmpty() && containsFuzzyPhrase(userNorm, mNorm, maxRatio = 0.85)
        }

        // 5. Required concept recall (with fallback extraction from referenceAnswer)
        val concepts = rubric.requiredConcepts
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { TextNormalizer.extractBasicConcepts(referenceAnswer) }

        val matchedConcepts = mutableListOf<String>()
        val missingConcepts = mutableListOf<String>()
        concepts.forEach { concept ->
            val cNorm = TextNormalizer.normalize(concept)
            if (cNorm.isNotEmpty() && containsFuzzyPhrase(userNorm, cNorm, maxRatio = 0.78)) {
                matchedConcepts.add(concept)
            } else {
                missingConcepts.add(concept)
            }
        }

        val conceptRecall = if (concepts.isEmpty()) 0.0 else matchedConcepts.size.toDouble() / concepts.size
        val refSimilarity = similarity(userNorm, refNorm)
        val tokenOverlap = tokenOverlapRatio(userNorm, refNorm)

        // Guard against unrelated keyword stuffing: penalize very low precision when user writes many extraneous words
        val userTokens = TextNormalizer.tokenize(userNorm)
        val conceptTokens = concepts.flatMap { TextNormalizer.tokenize(it) }.toSet()
        val refTokens = TextNormalizer.tokenize(refNorm).toSet()
        val relevantSet = conceptTokens + refTokens
        val precision = if (userTokens.isEmpty()) {
            0.0
        } else {
            userTokens.count { t -> relevantSet.any { r -> similarity(t, r) >= 0.78 } }.toDouble() / userTokens.size
        }
        val stuffingPenalty = if (userTokens.size >= 10 && precision < 0.25) 0.30 else 0.0
        val mistakePenalty = if (mistakesHit.isNotEmpty()) 0.35 else 0.0

        val composite = max(
            bestAltScore,
            (conceptRecall * 0.65) + (max(tokenOverlap, refSimilarity) * 0.35),
        )
        val finalScore = (composite - mistakePenalty - stuffingPenalty).coerceIn(0.0, 1.0)
        val isCorrect = finalScore >= threshold && mistakesHit.isEmpty()

        val feedback = buildString {
            when {
                mistakesHit.isNotEmpty() -> append("Contains a known misconception: ${mistakesHit.joinToString(", ")}. ")
                stuffingPenalty > 0 -> append("Answer includes too many unrelated terms. ")
                isCorrect -> append("Covered the essential points (offline rubric match).")
                else -> append("Missing key concepts needed to reach ${(threshold * 100).toInt()}%.")
            }
        }.trim()

        return EvaluationResult(
            isCorrect = isCorrect,
            score = finalScore,
            evaluationMode = EvaluationMode.OFFLINE_DETERMINISTIC,
            matchedConcepts = matchedConcepts,
            missingConcepts = missingConcepts,
            mistakesDetected = mistakesHit,
            feedback = feedback,
        )
    }

    private fun containsFuzzyPhrase(textNorm: String, phraseNorm: String, maxRatio: Double): Boolean {
        if (textNorm.contains(phraseNorm)) return true
        val textTokens = textNorm.split(" ").filter { it.isNotEmpty() }
        val phraseTokens = phraseNorm.split(" ").filter { it.isNotEmpty() }
        if (phraseTokens.isEmpty() || textTokens.isEmpty()) return false
        return phraseTokens.all { pt ->
            textTokens.any { tt ->
                tt == pt || tt.contains(pt) || (pt.length >= 4 && similarity(tt, pt) >= maxRatio)
            }
        }
    }

    private fun tokenOverlapRatio(aNorm: String, bNorm: String): Double {
        val aTokens = TextNormalizer.tokenize(aNorm).toSet()
        val bTokens = TextNormalizer.tokenize(bNorm).toSet()
        if (aTokens.isEmpty() || bTokens.isEmpty()) return 0.0
        val matched = bTokens.count { bt -> aTokens.any { at -> similarity(at, bt) >= 0.80 } }
        return matched.toDouble() / bTokens.size.toDouble()
    }

    private fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val maxLen = max(a.length, b.length)
        val dist = levenshtein(a, b)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val prev = IntArray(n + 1) { it }
        val curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            for (j in 0..n) prev[j] = curr[j]
        }
        return prev[n]
    }
}
