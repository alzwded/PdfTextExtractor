PdfTextExtractor
================

**Problem Statement**: [OpenAudioBookify](https://github.com/alzwded/OpenAudioBookify) cannot parse PDFs. But I have PDFs. And I download blog posts by way of "Print" from the browser to remove website navigation containers and whatnot. I need to process PDFs.

*PdfTextExtractor* is a very simple pure Kotlin/Java Android app which extracts text from desktop published PDFs by matching Font based glyph renders to unicode characters. It uses pdfbox-android by Tom Roush, which was stripped of unnecessary functionality. It does not attempt any OCR as the goal is to feed the resulting TXT file straight into OpenAudioBookify, however, OCR is not a fool proof process, and it generally requires proof reading and editing to fixup the text, which is out of scope for this app. This app is completely offline.

*PdfTextExtractor* nominally lives at https://github.com/alzwded/PdfTextExtractor

Usage
-----

Open a PDF file (or share one into the app), review how successful it was with a per-page preview of the extracted text, then hit *Export .TXT*.

There are some minimal options available:
- *Headings*: inserts `--- Page N ---` at the start of each page
- *Fix Hyphens*: un-hyphenates words after line breaks
- *Clean Spaces*: removes a lot of unnecessary whitespace

Screenshots
-----------

![main activity](./screenshots/Main.jpg)

![processing text extraction](./screenshots/Processing.jpg)

![extraction finished, stats](./screenshots/ExtractedStats.jpg)

![extraction finished, per page preview](./screenshots/ExtractedPagePreview.jpg)

Install
-------

You can fetch release build from [GitHub Releases](https://github.com/alzwded/PdfTextExtractor/releases).

Alternatively, you can build from source.
