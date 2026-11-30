/*
 * Copyright (c) 2026 Vlad Meșco
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL_SECTION, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 * PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR
 * BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER
 * IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 */

package alzwded.pdftextextractor.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import alzwded.pdftextextractor.model.DocumentMetadata
import alzwded.pdftextextractor.model.PageData
import alzwded.pdfbox.lite.android.PDFBoxResourceLoader
import alzwded.pdfbox.lite.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object PdfExtractorEngine {

    fun init(context: Context) {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    suspend fun extractBuffered(
        context: Context,
        uri: Uri,
        includePageHeaders: Boolean = false,
        fixHyphens: Boolean = true,
        cleanWhitespace: Boolean = true,
        onProgress: (Int, Int) -> Unit
    ): Pair<DocumentMetadata, List<PageData>> = withContext(Dispatchers.IO) {
        init(context)

        val pages = mutableListOf<PageData>()
        val fileName = getFileName(context, uri) ?: "Document.pdf"
        val fileSize = getFileSize(context, uri)

        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            PDDocument.load(inputStream).use { pdfDocument ->
                val totalPages = pdfDocument.numberOfPages
                val stripper = SpatialLayoutTextStripper()

                for (i in 1..totalPages) {
                    coroutineContext.ensureActive()

                    stripper.clearExtractedRows()
                    stripper.startPage = i
                    stripper.endPage = i

                    val pageRawText = stripper.getText(pdfDocument)
                    val rawTextToUse = if (stripper.extractedRows.isNotEmpty()) {
                        stripper.getReconstructedText()
                    } else {
                        pageRawText
                    }

                    var cleanText = TextSanitizer.sanitize(
                        input = rawTextToUse,
                        fixHyphens = fixHyphens,
                        cleanWhitespace = cleanWhitespace
                    )

                    if (includePageHeaders) {
                        cleanText = "--- Page $i ---\n$cleanText"
                    }

                    val wordCount = cleanText.split(Regex("\\s+")).filter { it.isNotBlank() }.size
                    val charCount = cleanText.length

                    pages.add(
                        PageData(
                            pageNumber = i,
                            rawText = cleanText,
                            wordCount = wordCount,
                            charCount = charCount
                        )
                    )

                    onProgress(i, totalPages)
                }
            }
        } ?: throw IllegalArgumentException("Unable to open input stream for provided URI")

        val totalWords = pages.sumOf { it.wordCount }
        val totalChars = pages.sumOf { it.charCount }
        val metadata = DocumentMetadata(
            fileName = fileName,
            fileSize = fileSize,
            pageCount = pages.size,
            totalWords = totalWords,
            totalChars = totalChars
        )

        return@withContext Pair(metadata, pages)
    }

    fun checkForScannedPdf(pages: List<PageData>): Boolean {
        if (pages.isEmpty()) return true
        val totalExtractedWords = pages.sumOf { it.wordCount }
        return totalExtractedWords < 10
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex)
                    }
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/') ?: -1
            if (cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result
    }

    private fun getFileSize(context: Context, uri: Uri): Long {
        var size: Long = 0L
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex != -1) {
                        size = cursor.getLong(sizeIndex)
                    }
                }
            }
        }
        return size
    }
}
