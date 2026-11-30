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

import alzwded.pdfbox.lite.text.PDFTextStripper
import alzwded.pdfbox.lite.text.TextPosition
import kotlin.math.abs

data class TextToken(
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
)

class SpatialLayoutTextStripper : PDFTextStripper() {
    private val yTolerance = 4.0f
    val extractedRows = mutableListOf<List<TextToken>>()

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        val tokens = textPositions.map { pos ->
            TextToken(
                text = pos.unicode,
                x = pos.xDirAdj,
                y = pos.yDirAdj,
                width = pos.widthDirAdj,
                height = pos.heightDir
            )
        }
        bucketAndSortTokens(tokens)
    }

    private fun bucketAndSortTokens(tokens: List<TextToken>) {
        val currentRows = mutableListOf<MutableList<TextToken>>()

        for (token in tokens) {
            val matchingRow = currentRows.find { row ->
                row.isNotEmpty() && abs(row.first().y - token.y) <= yTolerance
            }

            if (matchingRow != null) {
                matchingRow.add(token)
            } else {
                currentRows.add(mutableListOf(token))
            }
        }

        // Sort rows vertically (Top -> Bottom), then tokens horizontally (Left -> Right)
        val sortedPageRows = currentRows.sortedBy { it.first().y }.map { row ->
            row.sortedBy { it.x }
        }

        extractedRows.addAll(sortedPageRows)
    }

    fun getReconstructedText(): String {
        return extractedRows.joinToString("\n") { row ->
            row.joinToString("") { it.text }
        }
    }

    fun clearExtractedRows() {
        extractedRows.clear()
    }
}
