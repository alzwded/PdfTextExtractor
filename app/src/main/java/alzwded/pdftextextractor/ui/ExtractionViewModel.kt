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

package alzwded.pdftextextractor.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import alzwded.pdftextextractor.engine.PdfExtractorEngine
import alzwded.pdftextextractor.model.ExtractionUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExtractionViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<ExtractionUiState>(ExtractionUiState.Idle)
    val uiState: StateFlow<ExtractionUiState> = _uiState.asStateFlow()

    private val _includePageHeaders = MutableStateFlow(false)
    val includePageHeaders: StateFlow<Boolean> = _includePageHeaders.asStateFlow()

    private val _fixHyphens = MutableStateFlow(true)
    val fixHyphens: StateFlow<Boolean> = _fixHyphens.asStateFlow()

    private val _cleanWhitespace = MutableStateFlow(true)
    val cleanWhitespace: StateFlow<Boolean> = _cleanWhitespace.asStateFlow()

    private var currentUri: Uri? = null
    private var extractionJob: Job? = null

    fun setIncludePageHeaders(value: Boolean) {
        _includePageHeaders.value = value
    }

    fun setFixHyphens(value: Boolean) {
        _fixHyphens.value = value
    }

    fun setCleanWhitespace(value: Boolean) {
        _cleanWhitespace.value = value
    }

    fun processPdfUri(context: Context, uri: Uri) {
        currentUri = uri
        extractionJob?.cancel()
        extractionJob = viewModelScope.launch {
            _uiState.value = ExtractionUiState.Processing(0, 0, 0)
            try {
                val (metadata, pages) = PdfExtractorEngine.extractBuffered(
                    context = context,
                    uri = uri,
                    includePageHeaders = _includePageHeaders.value,
                    fixHyphens = _fixHyphens.value,
                    cleanWhitespace = _cleanWhitespace.value,
                    onProgress = { current, total ->
                        // A cancelled job must not overwrite the Idle state set by resetState()
                        if (extractionJob?.isActive == true) {
                            val percent = if (total > 0) (current * 100) / total else 0
                            _uiState.value = ExtractionUiState.Processing(current, total, percent)
                        }
                    }
                )

                ensureActive() // don't set Success if cancelled while extracting
                val fullText = pages.joinToString("\n\n") { it.rawText }
                _uiState.value = ExtractionUiState.Success(
                    metadata = metadata,
                    pages = pages,
                    fullText = fullText
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = ExtractionUiState.Error(
                    message = e.localizedMessage ?: "Failed to extract PDF text",
                    cause = e
                )
            }
        }
    }

    fun reprocessCurrentPdf(context: Context) {
        currentUri?.let { processPdfUri(context, it) }
    }

    fun exportProcessedText(context: Context, targetUri: Uri) {
        val currentState = _uiState.value
        if (currentState is ExtractionUiState.Success) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(targetUri)?.use { outputStream ->
                        outputStream.write(currentState.fullText.toByteArray(Charsets.UTF_8))
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        _uiState.value = ExtractionUiState.Error(
                            message = "Export failed: ${e.localizedMessage}",
                            cause = e
                        )
                    }
                }
            }
        }
    }

    fun resetState() {
        extractionJob?.cancel()
        extractionJob = null
        currentUri = null
        _uiState.value = ExtractionUiState.Idle
    }
}
