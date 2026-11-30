# AGENTS.md — PdfTextExtractor

Offline Android PDF → text extraction app (Kotlin, Jetpack Compose). Package: `alzwded.pdftextextractor`.

This file consolidates the documents in `specs/` (the original technical spec, the PDFBox vendoring spec, and the usage/pruning report). `specs/` is kept for historical detail; where they disagree with the actual code, the code wins.

## The constitution (non-negotiable project decisions)

1. **Text extraction only.** The app extracts embedded digital text from PDFs. It does **not** render pages, fill forms, edit/merge/split PDFs, or perform OCR. Scanned/image-only PDFs are detected (`< 10` total words across the document → warning banner) and reported as unextractable — never OCR'd.
2. **100% offline.** No network access, ever. The manifest requests **no permissions at all** (no `INTERNET`, no storage). All file I/O goes through the Storage Access Framework (`ActivityResultContracts.OpenDocument` / `CreateDocument`). All processing is local CPU.
3. **Minimal third-party dependencies.** No network libs, no image decoders, no TTS, no DI frameworks. The only "heavy" dependency — PDFBox — is vendored into the repo as a deliberately pruned fork (see below). Everything else is AndroidX/Compose/Material plus kotlinx-coroutines.

## Repository layout

```
app/                          # The application (namespace alzwded.pdftextextractor)
└── src/main/java/alzwded/pdftextextractor/
    ├── MainActivity.kt       # Single Compose screen (MainScreenContent) + AboutActivity entry
    ├── AboutActivity.kt      # About screen (mentions PDFBox, see ATTRIBUTIONS)
    ├── engine/
    │   ├── PdfExtractorEngine.kt          # Only bridge to pdfbox-lite: load, page loop, progress
    │   ├── SpatialLayoutTextStripper.kt   # Custom PDFTextStripper: 2D spatial line reconstruction
    │   └── TextSanitizer.kt               # Regex cleaning pipeline (has unit tests)
    ├── model/
    │   ├── ExtractionUiState.kt           # Sealed: Idle / Processing / Success / Error
    │   ├── PageData.kt                    # pageNumber, rawText, wordCount, charCount
    │   └── DocumentMetadata.kt            # fileName, fileSize, pageCount, totals
    └── ui/
        ├── ExtractionViewModel.kt         # StateFlow-driven ViewModel, extraction job mgmt
        └── theme/                         # Compose theme + preview annotations
lib/pdfbox-lite/              # Vendored, pruned PDFBox (namespace alzwded.pdfbox.lite)
specs/                        # Original design docs (consolidated into this file)
.scripts/                     # generate_icons.sh, make_release.sh
.github/workflows/            # build-debug-apk.yml, check-reproducible.yml
ATTRIBUTIONS                  # PDFBox Android (Tom Roush) Apache-2.0 attribution
```

## Architecture & data flow

Unidirectional: SAF URI → ViewModel → engine → immutable state → Compose.

```
ActivityResultContracts.OpenDocument (SAF URI)
  → ExtractionViewModel.processPdfUri()        (cancels any prior extraction job, launches in viewModelScope)
  → PdfExtractorEngine.extractBuffered()       (withContext(Dispatchers.IO))
      PDDocument.load(inputStream).use { }
      per page i in 1..totalPages:
        coroutineContext.ensureActive()        # cooperative cancellation, per-page granularity
        SpatialLayoutTextStripper.getText()    # Y-tolerance (4.0pt) row bucketing, X left→right sort
        TextSanitizer.sanitize()               # hyphen repair, control chars, spaces, \n{3,}→\n\n
        onProgress(current, total)             # only emitted while the job is still active
  → ExtractionUiState via MutableStateFlow     (Idle / Processing / Success / Error)
  → Compose UI (Material 3, single-pane LazyColumn on phones, two-pane ≥600dp) 
  → export via ActivityResultContracts.CreateDocument("text/plain") — plain .txt write of fullText
```

Key invariants:

- **Memory:** page-by-page extraction loop bounds heap use for multi-hundred-page documents. Never load "the whole PDF's text" outside the page loop.
- **Concurrency:** all PDF/disk work on `Dispatchers.IO`; state published only via `StateFlow` from the main dispatcher. `PDDocument` and streams always wrapped in `.use { }`.
- **Cancellation:** `resetState()` (the Cancel button and "Clear PDF" X) cancels the extraction job. A cancelled job must never write to `_uiState` again — progress is gated on `extractionJob?.isActive`, and `ensureActive()` runs before the `Success` assignment and at the top of the engine's page loop. `CancellationException` is rethrown, never converted to the `Error` state.
- **Format toggles** (page headers / fix hyphens / clean whitespace) call `reprocessCurrentPdf()`, which re-runs the full extraction on the remembered URI.

## The vendored PDFBox (:lib:pdfbox-lite)

PDFBox was vendored from [TomRoush/PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (the Android 2.x port, itself Apache-2.0) and **pruned aggressively** — commit "begin vendoring pdfbox". Rationale: upstream ships rendering, forms, signatures, and raster-image subsystems (~1,200 classes) that a text-only, offline app never touches.

- Everything is **re-namespaced under `alzwded.pdfbox.lite`** (was `com.tom_roush.pdfbox`). Assets under `assets/alzwded/pdfbox/lite/`. It is *our* source tree now: edit it freely, don't try to update it from upstream mechanically.
- **Kept:** `cos`, `io`, `pdfparser`, `filter` (decompression only), `text` (PDFTextStripper), `pdmodel` core, `pdmodel/font` + `fontbox` (glyph→Unicode), `pdmodel/cmap`, `pdmodel/encryption` (StandardSecurityHandler for password-protected PDFs), `util` + `harmony/awt/geom` (matrices).
- **Deleted:** `rendering/` (PDFRenderer/PageDrawer), `multipdf/`, `pdmodel/fdf/`, `pdmodel/interactive/` (AcroForms, annotations, signatures), `pdmodel/graphics/image/`, shading/pattern painting, `pdfwriter/`, `PD*ContentStream` writers, image-only filters (DCT/CCITT/TIFF), `harmony/javax` imageio. Image operators (`Do`, inline images) are short-circuited to no-ops in `PDFStreamEngine` — raster payloads are skipped, text in Form XObjects is still extracted.
- The `app` module touches pdfbox-lite through exactly one surface: `PdfExtractorEngine` + `SpatialLayoutTextStripper` (`PDFBoxResourceLoader.init`, `PDDocument.load`, `PDFTextStripper.getText`, `TextPosition` fields). Keep it that way; don't sprinkle pdfbox types through the UI/ViewModel layers.
- Vendored assets total ~4.7 MB, dominated by `fontbox/resources/cmap/` (3.4 MB, needed for CJK/CID PDFs). If you ever need an APK-size win, that directory is the known candidate — but dropping it means losing CJK coverage.

## Building, testing, quirks

- Build/verify with `./gradlew compileDebugKotlin` (fast check) or `./gradlew assembleDebug`. Unit tests: `./gradlew test` (see `app/src/test/.../TextSanitizerTest.kt`).
- Toolchain: Kotlin 2.1.0, JVM target 11, compileSdk 37, **minSdk 29** (Android 10+), AGP via version catalog (`gradle/libs.versions.toml`).
- **Debug builds get applicationId suffix `.debug`** — a debug and release install can coexist on a device.
- Release signing happens only through env vars (`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`); there is no keystore in the repo.
- CI: `build-debug-apk.yml` builds debug APKs; `check-reproducible.yml` re-builds a release tag and verifies the APK is **bit-for-bit reproducible** (see `dist/app-release.apk.sha256`). Reproducibility matters: avoid adding anything that embeds timestamps/paths into the APK.
- UI strings live in `app/src/main/res/values/strings.xml` — user-facing text should go through `stringResource(...)`, not hard-coded strings.
