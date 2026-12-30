package com.example

import com.example.domain.evaluation.LocalDeterministicEvaluator
import com.example.domain.evaluation.TextNormalizer
import com.example.domain.model.EvaluationMode
import com.example.domain.model.EvaluationRubricData
import com.example.domain.model.QuestionType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalDeterministicEvaluatorTest {

    private val evaluator = LocalDeterministicEvaluator()

    @Test
    fun normalizer_foldsPersianArabicVariantsAndDigits() {
        val raw = "شدت جريان معادل ۱۲ آمپر و كد V = I × R است"
        val normalized = TextNormalizer.normalize(raw)
        assertTrue(normalized.contains("جریان"))
        assertTrue(normalized.contains("12"))
        assertTrue(normalized.contains("کد"))
        assertTrue(normalized.contains("i * r"))
    }

    @Test
    fun evaluatesCoulombsLawParaphraseCorrectlyOffline() = runTest {
        val rubric = EvaluationRubricData(
            requiredConcepts = listOf("electrostatic force", "charges", "product", "inversely proportional", "square", "distance"),
            acceptedAlternatives = listOf("F = k*q1*q2/r^2"),
            commonMistakes = listOf("linearly with distance"),
            minimumScore = 0.65,
        )
        val result = evaluator.evaluate(
            questionPrompt = "What is Coulomb's law?",
            referenceAnswer = "The electrostatic force between two point charges is directly proportional to the product of the charges and inversely proportional to the square of the distance.",
            questionType = QuestionType.CONCEPTUAL,
            mcqOptions = emptyList(),
            correctOptionIndex = -1,
            rubric = rubric,
            userAnswer = "F = k * q1 * q2 / r^2",
        )
        assertTrue(result.isCorrect)
        assertEquals(EvaluationMode.OFFLINE_DETERMINISTIC, result.evaluationMode)
        assertTrue(result.score >= 0.9)
    }

    @Test
    fun rejectsCommonMisconceptionEvenWithMatchingKeywords() = runTest {
        val rubric = EvaluationRubricData(
            requiredConcepts = listOf("electrostatic force", "charges", "distance"),
            commonMistakes = listOf("linearly with distance"),
            minimumScore = 0.65,
        )
        val result = evaluator.evaluate(
            questionPrompt = "What is Coulomb's law?",
            referenceAnswer = "Electrostatic force is inversely proportional to the square of the distance between charges.",
            questionType = QuestionType.CONCEPTUAL,
            mcqOptions = emptyList(),
            correctOptionIndex = -1,
            rubric = rubric,
            userAnswer = "The electrostatic force between charges changes linearly with distance.",
        )
        assertFalse(result.isCorrect)
        assertTrue(result.mistakesDetected.isNotEmpty())
    }

    @Test
    fun evaluatesPersianAnswerOfflineWithArabicLetters() = runTest {
        val rubric = EvaluationRubricData(
            requiredConcepts = listOf("جریان", "اختلاف پتانسیل", "مقاومت"),
            acceptedAlternatives = listOf("V = I * R"),
            minimumScore = 0.6,
            language = "fa",
        )
        val result = evaluator.evaluate(
            questionPrompt = "قانون اهم چیست؟",
            referenceAnswer = "شدت جریان با اختلاف پتانسیل نسبت مستقیم و با مقاومت نسبت معکوس دارد.",
            questionType = QuestionType.SHORT_ANSWER,
            mcqOptions = emptyList(),
            correctOptionIndex = -1,
            rubric = rubric,
            userAnswer = "جريان با اختلاف پتانسيل نسبت مستقيم و با مقاومت نسبت معكوس دارد",
        )
        assertTrue(result.isCorrect)
        assertEquals(EvaluationMode.OFFLINE_DETERMINISTIC, result.evaluationMode)
    }

    @Test
    fun evaluatesMcqStrictly() = runTest {
        val options = listOf("Ampere (A)", "Coulomb (C)", "Volt (V)", "Ohm (Ω)")
        val right = evaluator.evaluate(
            questionPrompt = "SI unit of electric charge?",
            referenceAnswer = "Coulomb (C)",
            questionType = QuestionType.MCQ,
            mcqOptions = options,
            correctOptionIndex = 1,
            rubric = EvaluationRubricData(),
            userAnswer = "1",
        )
        val wrong = evaluator.evaluate(
            questionPrompt = "SI unit of electric charge?",
            referenceAnswer = "Coulomb (C)",
            questionType = QuestionType.MCQ,
            mcqOptions = options,
            correctOptionIndex = 1,
            rubric = EvaluationRubricData(),
            userAnswer = "2",
        )
        assertTrue(right.isCorrect)
        assertFalse(wrong.isCorrect)
    }
}
