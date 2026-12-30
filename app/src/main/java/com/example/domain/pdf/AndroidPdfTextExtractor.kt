package com.example.domain.pdf

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.example.domain.model.PdfExtractionResult
import com.example.domain.model.PdfExtractionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream

/**
 * Zero-permission on-device PDF extractor using Android's PdfRenderer for authoritative
 * page counts plus pure-Kotlin FlateDecode/content-stream text extraction.
 * Strictly reports EMPTY_OR_SCANNED or FAILED when selectable text cannot be verified.
 */
class AndroidPdfTextExtractor(private val context: Context) {

    suspend fun extract(uri: Uri): PdfExtractionResult = withContext(Dispatchers.IO) {
        try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return@withContext PdfExtractionResult(
                    pageCount = 0,
                    extractedText = "",
                    status = PdfExtractionStatus.FAILED,
                    errorMessage = "Could not open PDF document.",
                )

            val pageCount = pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer -> renderer.pageCount }
            }

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                val maxBytes = 16 * 1024 * 1024 // 16 MB safety cap
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) break
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: ByteArray(0)

            val extracted = extractTextStreams(rawBytes)
            val cleaned = extracted.replace(Regex("\\s+"), " ").trim()

            if (cleaned.length < 25) {
                PdfExtractionResult(
                    pageCount = pageCount,
                    extractedText = "",
                    status = PdfExtractionStatus.EMPTY_OR_SCANNED,
                    errorMessage = "No selectable text found. This PDF may be scanned or use custom font encoding.",
                )
            } else {
                PdfExtractionResult(
                    pageCount = pageCount,
                    extractedText = cleaned,
                    status = PdfExtractionStatus.READY,
                )
            }
        } catch (e: Exception) {
            PdfExtractionResult(
                pageCount = 0,
                extractedText = "",
                status = PdfExtractionStatus.FAILED,
                errorMessage = e.localizedMessage ?: "PDF extraction error",
            )
        }
    }

    private fun extractTextStreams(pdfBytes: ByteArray): String {
        val sb = StringBuilder()
        val rawLatin = String(pdfBytes, Charsets.ISO_8859_1)

        // Extract plain text operators first (uncompressed PDFs)
        appendPdfTextOperators(rawLatin, sb)

        // Decompress FlateDecode streams
        var searchIdx = 0
        val streamMarker = "stream"
        val endStreamMarker = "endstream"
        while (searchIdx < pdfBytes.size) {
            val sIdx = rawLatin.indexOf(streamMarker, searchIdx)
            if (sIdx == -1) break
            var dataStart = sIdx + streamMarker.length
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++

            val eIdx = rawLatin.indexOf(endStreamMarker, dataStart)
            if (eIdx == -1) break

            val headerStart = (sIdx - 200).coerceAtLeast(0)
            val header = rawLatin.substring(headerStart, sIdx)
            if (header.contains("FlateDecode", ignoreCase = true) && eIdx > dataStart) {
                val slice = pdfBytes.copyOfRange(dataStart, eIdx)
                runCatching {
                    InflaterInputStream(slice.inputStream()).use { inf ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        var count = 0
                        while (count < 512 * 1024) {
                            val r = inf.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            count += r
                        }
                        val decoded = String(out.toByteArray(), Charsets.ISO_8859_1)
                        appendPdfTextOperators(decoded, sb)
                    }
                }
            }
            searchIdx = eIdx + endStreamMarker.length
        }

        return sb.toString()
    }

    private fun appendPdfTextOperators(content: String, out: StringBuilder) {
        if (!content.contains("BT") && !content.contains("Tj") && !content.contains("TJ")) return
        val tjRegex = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*Tj")
        tjRegex.findAll(content).forEach { match ->
            val piece = decodePdfLiteral(match.groupValues[1])
            if (piece.isNotBlank()) out.append(piece).append(' ')
        }

        val tjArrayRegex = Regex("\\[(.*?)\\]\\s*TJ", setOf(RegexOption.DOT_MATCHES_ALL))
        val innerParen = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")
        tjArrayRegex.findAll(content).forEach { arrMatch ->
            val chunk = StringBuilder()
            innerParen.findAll(arrMatch.groupValues[1]).forEach { pMatch ->
                chunk.append(decodePdfLiteral(pMatch.groupValues[1]))
            }
            if (chunk.isNotBlank()) out.append(chunk).append(' ')
        }
    }

    private fun decodePdfLiteral(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                i++
                when (raw[i]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append(' ')
                    't' -> sb.append(' ')
                    '(', ')', '\\' -> sb.append(raw[i])
                    else -> sb.append(raw[i])
                }
            } else if (ch.code in 32..126 || ch.code > 160) {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    fun sliceByPageRange(fullText: String, totalPages: Int, pageRange: String): String {
        if (totalPages <= 1 || pageRange.isBlank()) return fullText
        val match = Regex("(\\d+)\\s*-\\s*(\\d+)").find(pageRange.trim()) ?: return fullText
        val startPage = match.groupValues[1].toIntOrNull()?.coerceIn(1, totalPages) ?: 1
        val endPage = match.groupValues[2].toIntOrNull()?.coerceIn(startPage, totalPages) ?: totalPages
        val startFrac = (startPage - 1).toDouble() / totalPages
        val endFrac = endPage.toDouble() / totalPages
        val sIdx = (fullText.length * startFrac).toInt().coerceIn(0, fullText.length)
        val eIdx = (fullText.length * endFrac).toInt().coerceIn(sIdx, fullText.length)
        return fullText.substring(sIdx, eIdx).ifBlank { fullText }
    }
}
