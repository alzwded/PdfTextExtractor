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

import alzwded.pdftextextractor.engine.TextSanitizer
import org.junit.Assert.assertEquals
import org.junit.Test

class TextSanitizerTest {

    @Test
    fun testHyphenationRepair() {
        val input = "This is a hyphen-\nated word test."
        val expected = "This is a hyphenated word test."
        val actual = TextSanitizer.sanitize(input, fixHyphens = true, cleanWhitespace = true)
        assertEquals(expected, actual)
    }

    @Test
    fun testWhitespaceNormalization() {
        val input = "Line  with   multiple    spaces.\n\n\n\nToo many newlines."
        val expected = "Line with multiple spaces.\n\nToo many newlines."
        val actual = TextSanitizer.sanitize(input, fixHyphens = true, cleanWhitespace = true)
        assertEquals(expected, actual)
    }

    @Test
    fun testControlCharacterFiltering() {
        val input = "Hello\u0007 World\u001F!"
        val expected = "Hello World!"
        val actual = TextSanitizer.sanitize(input, fixHyphens = true, cleanWhitespace = true)
        assertEquals(expected, actual)
    }
}
