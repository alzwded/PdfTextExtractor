package alzwded.pdfbox.lite.api

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.Flow

data class ExtractedPage(
    val pageNumber: Int,
    val text: String,
    val wordCount: Int,
    val charCount: Int
)

data class PdfMetadata(
    val fileName: String,
    val pageCount: Int,
    val isEncrypted: Boolean
)

sealed interface ExtractionState {
    data class Progress(val currentPage: Int, val totalPages: Int) : ExtractionState
    data class Success(val metadata: PdfMetadata, val pages: List<ExtractedPage>) : ExtractionState
    data class Error(val throwable: Throwable) : ExtractionState
}

interface PdfTextExtractorEngine {
    fun extractTextStream(context: Context, uri: Uri): Flow<ExtractionState>
}
