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

package alzwded.pdftextextractor

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import alzwded.pdftextextractor.engine.PdfExtractorEngine
import alzwded.pdftextextractor.model.DocumentMetadata
import alzwded.pdftextextractor.model.ExtractionUiState
import alzwded.pdftextextractor.model.PageData
import alzwded.pdftextextractor.ui.ExtractionViewModel
import alzwded.pdftextextractor.ui.theme.DevicesPreview
import alzwded.pdftextextractor.ui.theme.PdfTextExtractorTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ExtractionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PdfTextExtractorTheme {
                MainScreen(viewModel = viewModel)
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val sharedUri = extractSharedPdfUri(intent) ?: return
        viewModel.processPdfUri(this, sharedUri)
    }

    companion object {
        /**
         * Returns the PDF Uri from an ACTION_SEND share intent, or null if the
         * intent is not a share of a single PDF.
         */
        fun extractSharedPdfUri(intent: Intent?): Uri? {
            if (intent == null) return null
            if (intent.action != Intent.ACTION_SEND) return null
            if (intent.type != "application/pdf") return null
            return IntentCompat.getParcelableExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: ExtractionViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    val includePageHeaders by viewModel.includePageHeaders.collectAsState()
    val fixHyphens by viewModel.fixHyphens.collectAsState()
    val cleanWhitespace by viewModel.cleanWhitespace.collectAsState()

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.processPdfUri(context, it) }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        uri?.let { viewModel.exportProcessedText(context, it) }
    }

    MainScreenContent(
        uiState = uiState,
        includePageHeaders = includePageHeaders,
        fixHyphens = fixHyphens,
        cleanWhitespace = cleanWhitespace,
        onOpenPdf = { openDocumentLauncher.launch(arrayOf("application/pdf")) },
        onExport = { fileName -> createDocumentLauncher.launch(fileName) },
        onReset = { viewModel.resetState() },
        onTogglePageHeaders = {
            viewModel.setIncludePageHeaders(it)
            viewModel.reprocessCurrentPdf(context)
        },
        onToggleFixHyphens = {
            viewModel.setFixHyphens(it)
            viewModel.reprocessCurrentPdf(context)
        },
        onToggleCleanWhitespace = {
            viewModel.setCleanWhitespace(it)
            viewModel.reprocessCurrentPdf(context)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenContent(
    uiState: ExtractionUiState,
    includePageHeaders: Boolean,
    fixHyphens: Boolean,
    cleanWhitespace: Boolean,
    onOpenPdf: () -> Unit,
    onExport: (String) -> Unit,
    onReset: () -> Unit,
    onTogglePageHeaders: (Boolean) -> Unit,
    onToggleFixHyphens: (Boolean) -> Unit,
    onToggleCleanWhitespace: (Boolean) -> Unit
) {
    val context = LocalContext.current

    // Reflect the app state in the window title (e.g. "processing", "ready to export").
    // TalkBack announces this when it changes, giving non-visual feedback on state transitions.
    val windowTitle = stringResource(
        when (uiState) {
            is ExtractionUiState.Idle -> R.string.app_name
            is ExtractionUiState.Processing -> R.string.window_title_processing
            is ExtractionUiState.Success -> R.string.window_title_done
            is ExtractionUiState.Error -> R.string.window_title_error
        }
    )
    SideEffect {
        (context as? Activity)?.title = windowTitle
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (uiState is ExtractionUiState.Success) {
                            val successState = uiState as ExtractionUiState.Success
                            Text(
                                text = successState.metadata.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (uiState is ExtractionUiState.Success) {
                        IconButton(onClick = onReset) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear PDF"
                            )
                        }
                    }
                    IconButton(onClick = {
                        val intent = Intent(context, AboutActivity::class.java)
                        context.startActivity(intent)
                    }) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = stringResource(R.string.about_title)
                        )
                    }
                }
            )
        },
        bottomBar = {
            when (uiState) {
                is ExtractionUiState.Idle -> {
                    Surface(
                        tonalElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Button(
                                onClick = onOpenPdf,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.open_another_pdf))
                            }
                        }
                    }
                }
                is ExtractionUiState.Processing -> {
                    Surface(
                        tonalElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = onReset,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }
                }
                is ExtractionUiState.Success -> {
                    val state = uiState as ExtractionUiState.Success
                    Surface(
                        tonalElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onOpenPdf,
                                colors = ButtonDefaults.outlinedButtonColors()
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.open_another_pdf))
                            }

                            Button(
                                onClick = {
                                    val exportFileName = state.metadata.fileName
                                        .removeSuffix(".pdf") + "_extracted.txt"
                                    onExport(exportFileName)
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.export_txt))
                            }
                        }
                    }
                }
                else -> {}
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.Center
        ) {
            when (val state = uiState) {
                is ExtractionUiState.Idle -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            modifier = Modifier.size(72.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.idle_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.idle_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is ExtractionUiState.Processing -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        CircularProgressIndicator(
                            progress = { if (state.totalPages > 0) state.percent / 100f else 0f },
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.extracting_text),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${state.currentPage} / ${state.totalPages} (${state.percent}%)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is ExtractionUiState.Success -> {
                    val isScanned = PdfExtractorEngine.checkForScannedPdf(state.pages)
                    val windowInfo = LocalWindowInfo.current
                    val density = LocalDensity.current
                    val isTwoPane = with(density) { windowInfo.containerSize.width.toDp() } >= 600.dp
                    var selectedPageIndex by remember { mutableIntStateOf(0) }

                    val pages = state.pages
                    val safePageIndex = selectedPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                    val selectedPage = pages.getOrNull(safePageIndex)

                    if (isTwoPane) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Left Pane: Scrollable container with Stats, Switches, and Page List
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                )
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isScanned) {
                                        item {
                                            Card(
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.Warning,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = stringResource(R.string.scanned_pdf_warning),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Stats Summary Item
                                    item {
                                        StatsCard(metadata = state.metadata)
                                    }

                                    // Formatting Options Switches Item
                                    item {
                                        FormattingOptionsCard(
                                            includePageHeaders = includePageHeaders,
                                            fixHyphens = fixHyphens,
                                            cleanWhitespace = cleanWhitespace,
                                            onHeaderChange = onTogglePageHeaders,
                                            onHyphenChange = onToggleFixHyphens,
                                            onWhitespaceChange = onToggleCleanWhitespace
                                        )
                                    }

                                    item {
                                        Text(
                                            text = stringResource(R.string.pages),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        )
                                    }

                                    items(pages) { page ->
                                        val isSelected = page.pageNumber - 1 == safePageIndex
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedPageIndex = page.pageNumber - 1 },
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surface
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Page ${page.pageNumber}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${page.wordCount} w | ${page.charCount} c",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Right Pane: Selected Page Detail View
                            Card(
                                modifier = Modifier
                                    .weight(2f)
                                    .fillMaxHeight(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                )
                            ) {
                                if (selectedPage != null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Page ${selectedPage.pageNumber}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${selectedPage.wordCount} words | ${selectedPage.charCount} chars",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        HorizontalDivider()
                                        Spacer(Modifier.height(8.dp))
                                        SelectionContainer(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState())
                                        ) {
                                            Text(
                                                text = selectedPage.rawText,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Select a page to view content",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Single Pane layout for phones: Everything scrollable together in LazyColumn
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isScanned) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.scanned_pdf_warning),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }

                            // Stats Summary Item
                            item {
                                StatsCard(metadata = state.metadata)
                            }

                            // Formatting Options Switches Item
                            item {
                                FormattingOptionsCard(
                                    includePageHeaders = includePageHeaders,
                                    fixHyphens = fixHyphens,
                                    cleanWhitespace = cleanWhitespace,
                                    onHeaderChange = onTogglePageHeaders,
                                    onHyphenChange = onToggleFixHyphens,
                                    onWhitespaceChange = onToggleCleanWhitespace
                                )
                            }

                            item {
                                Spacer(Modifier.height(4.dp))
                            }

                            items(pages) { page ->
                                PageItemRow(
                                    page = page,
                                    isSelected = page.pageNumber - 1 == safePageIndex,
                                    onClick = { selectedPageIndex = page.pageNumber - 1 }
                                )
                            }
                        }
                    }
                }

                is ExtractionUiState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.error_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = onReset) {
                            Text(stringResource(R.string.try_again))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatsCard(metadata: DocumentMetadata) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${metadata.pageCount} ${stringResource(R.string.pages)}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.basicMarquee(),
                maxLines = 1
            )
            Text(
                text = "${metadata.totalWords} ${stringResource(R.string.words)}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.basicMarquee(),
                maxLines = 1
            )
            Text(
                text = "${metadata.totalChars} ${stringResource(R.string.chars)}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.basicMarquee(),
                maxLines = 1
            )
        }
    }
}

@Composable
fun FormattingOptionsCard(
    includePageHeaders: Boolean,
    fixHyphens: Boolean,
    cleanWhitespace: Boolean,
    onHeaderChange: (Boolean) -> Unit,
    onHyphenChange: (Boolean) -> Unit,
    onWhitespaceChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.formatting_options),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))

            // Each row is one toggleable group: TalkBack reads label, role and toggle
            // state as a single node ("Headers, switch, on") instead of two separate nodes.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = includePageHeaders,
                        role = Role.Switch,
                        onValueChange = onHeaderChange
                    )
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.page_headers), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = includePageHeaders,
                    // The row above handles the toggle; null keeps the switch from being
                    // a separate focusable node with its own (unlabelled) action.
                    onCheckedChange = null
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = fixHyphens,
                        role = Role.Switch,
                        onValueChange = onHyphenChange
                    )
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.fix_hyphens), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = fixHyphens,
                    onCheckedChange = null
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = cleanWhitespace,
                        role = Role.Switch,
                        onValueChange = onWhitespaceChange
                    )
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.clean_whitespace), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = cleanWhitespace,
                    onCheckedChange = null
                )
            }
        }
    }
}

@Composable
fun PageItemRow(
    page: PageData,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(isSelected) }

    // A11y: hint that the card is tappable to expand, describe its current
    // expansion state, and mark the revealed text as a live region so
    // TalkBack announces that more content is available.
    val toggleLabel = stringResource(
        if (expanded) R.string.a11y_collapse_page else R.string.a11y_expand_page
    )
    val expansionState = stringResource(
        if (expanded) R.string.a11y_state_expanded else R.string.a11y_state_collapsed
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClickLabel = toggleLabel) {
                onClick()
                expanded = !expanded
            }
            .semantics { stateDescription = expansionState },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Page ${page.pageNumber}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${page.wordCount} words | ${page.charCount} chars",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = page.rawText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
}

private val PreviewMetadata = DocumentMetadata(
    fileName = "sample-document.pdf",
    fileSize = 245760,
    pageCount = 3,
    totalWords = 1284,
    totalChars = 7913
)

private val PreviewPages = listOf(
    PageData(
        pageNumber = 1,
        rawText = "Chapter 1\n\nIt was a bright cold day in April, and the clocks were striking " +
            "thirteen. Winston Smith, his chin nuzzled into his breast in an effort to escape " +
            "the vile wind, slipped quickly through the glass doors of Victory Mansions.",
        wordCount = 43,
        charCount = 241
    ),
    PageData(
        pageNumber = 2,
        rawText = "The hallway smelt of boiled cabbage and old rag mats. At one end of it a " +
            "coloured poster, too large for indoor display, had been tacked to the wall.",
        wordCount = 28,
        charCount = 153
    ),
    PageData(
        pageNumber = 3,
        rawText = "In the far distance a helicopter skimmed down between the roofs, hovering " +
            "for an instant like a bluebottle, and darted away again with a curving flight.",
        wordCount = 26,
        charCount = 148
    )
)

@DevicesPreview
@Composable
private fun MainScreenIdlePreview() {
    PdfTextExtractorTheme {
        MainScreenContent(
            uiState = ExtractionUiState.Idle,
            includePageHeaders = false,
            fixHyphens = true,
            cleanWhitespace = true,
            onOpenPdf = {},
            onExport = {},
            onReset = {},
            onTogglePageHeaders = {},
            onToggleFixHyphens = {},
            onToggleCleanWhitespace = {}
        )
    }
}

@DevicesPreview
@Composable
private fun MainScreenProcessingPreview() {
    PdfTextExtractorTheme {
        MainScreenContent(
            uiState = ExtractionUiState.Processing(
                currentPage = 7,
                totalPages = 32,
                percent = 22
            ),
            includePageHeaders = false,
            fixHyphens = true,
            cleanWhitespace = true,
            onOpenPdf = {},
            onExport = {},
            onReset = {},
            onTogglePageHeaders = {},
            onToggleFixHyphens = {},
            onToggleCleanWhitespace = {}
        )
    }
}

@DevicesPreview
@Composable
private fun MainScreenSuccessPreview() {
    PdfTextExtractorTheme {
        MainScreenContent(
            uiState = ExtractionUiState.Success(
                metadata = PreviewMetadata,
                pages = PreviewPages,
                fullText = PreviewPages.joinToString("\n\n") { it.rawText }
            ),
            includePageHeaders = false,
            fixHyphens = true,
            cleanWhitespace = true,
            onOpenPdf = {},
            onExport = {},
            onReset = {},
            onTogglePageHeaders = {},
            onToggleFixHyphens = {},
            onToggleCleanWhitespace = {}
        )
    }
}
