package alzwded.pdfbox.lite.internal

import android.content.Context
import android.net.Uri
import alzwded.pdfbox.lite.android.PDFBoxResourceLoader
import alzwded.pdfbox.lite.api.ExtractedPage
import alzwded.pdfbox.lite.api.ExtractionState
import alzwded.pdfbox.lite.api.PdfMetadata
import alzwded.pdfbox.lite.api.PdfTextExtractorEngine
import alzwded.pdfbox.lite.pdmodel.PDDocument
import alzwded.pdfbox.lite.text.PDFTextStripper
import alzwded.pdfbox.lite.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.math.abs

internal class PdfBoxLiteEngine : PdfTextExtractorEngine {

    override fun extractTextStream(context: Context, uri: Uri): Flow<ExtractionState> = flow {
        PDFBoxResourceLoader.init(context.applicationContext)
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            PDDocument.load(inputStream).use { document ->
                val totalPages = document.numberOfPages
                val metadata = PdfMetadata(
                    fileName = uri.lastPathSegment ?: "document.pdf",
                    pageCount = totalPages,
                    isEncrypted = document.isEncrypted
                )

                val pagesList = mutableListOf<ExtractedPage>()
                val stripper = Spatial2DTextStripper()

                for (pageIdx in 1..totalPages) {
                    emit(ExtractionState.Progress(currentPage = pageIdx, totalPages = totalPages))

                    stripper.startPage = pageIdx
                    stripper.endPage = pageIdx

                    val rawPageText = stripper.getText(document)
                    val sanitizedText = sanitizeText(rawPageText)

                    val words = sanitizedText.split(Regex("\\s+")).filter { it.isNotBlank() }.size
                    val pageData = ExtractedPage(
                        pageNumber = pageIdx,
                        text = sanitizedText,
                        wordCount = words,
                        charCount = sanitizedText.length
                    )
                    pagesList.add(pageData)
                }

                emit(ExtractionState.Success(metadata, pagesList))
            }
        } ?: emit(ExtractionState.Error(IllegalArgumentException("Unable to open URI stream")))
    }.flowOn(Dispatchers.IO)

    private fun sanitizeText(input: String): String {
        return input
            .replace(Regex("([a-zA-Z0-9])-\\s*\\n\\s*([a-zA-Z0-9])"), "$1$2") // Fix hyphenation
            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]"), "")     // Strip control chars
            .replace(Regex("[ \\t]+"), " ")                                     // Clean duplicate spaces
            .replace(Regex("\\n{3,}"), "\n\n")                                  // Cap blank lines
            .trim()
    }
}

/**
 * Custom PDFTextStripper implementing 2D spatial layout reconstruction.
 */
private class Spatial2DTextStripper : PDFTextStripper() {

    private val yTolerance = 4.0f
    private data class Token(val text: String, val x: Float, val y: Float)

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        if (textPositions.isEmpty()) return

        val tokens = textPositions.map { pos ->
            Token(text = pos.unicode, x = pos.xDirAdj, y = pos.yDirAdj)
        }

        // Group into rows within Y_TOLERANCE window
        val rows = mutableListOf<MutableList<Token>>()
        for (token in tokens) {
            val row = rows.find { abs(it.first().y - token.y) <= yTolerance }
            if (row != null) {
                row.add(token)
            } else {
                rows.add(mutableListOf(token))
            }
        }

        // Sort rows vertically (Top -> Bottom), then tokens horizontally (Left -> Right)
        rows.sortBy { it.first().y }
        for (row in rows) {
            row.sortBy { it.x }
            val line = row.joinToString("") { it.text }
            output.write(line)
            output.write("\n")
        }
    }
}
