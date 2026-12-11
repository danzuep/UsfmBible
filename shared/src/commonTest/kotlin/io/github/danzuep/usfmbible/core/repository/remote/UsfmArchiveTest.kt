/*
 * Copyright (C) 2026 Daniel Collingwood
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.danzuep.usfmbible.core.repository.remote

import kotlin.test.Test
import kotlin.test.assertEquals

class UsfmArchiveTest {
    @Test
    fun parsesUsfmAndPrefersHtmlCopyrightOverLicence() {
        val archive = readUsfmArchive(
            sequenceOf(
                UsfmArchiveEntry("root/GEN.usfm", "\\id GEN\n\\h Genesis\n\\c 1\n\\v 1 Beginning".encodeToByteArray()),
                UsfmArchiveEntry("LICENCE.md", "Fallback licence".encodeToByteArray()),
                UsfmArchiveEntry("root/copr.htm", "<p>Copyright &amp; use</p>".encodeToByteArray()),
            )
        )

        assertEquals("Genesis", archive.books.getValue("GEN").name)
        assertEquals("Copyright & use", archive.copyright)
    }

    @Test
    fun ignoresDirectoriesAndNonUsfmFiles() {
        val archive = readUsfmArchive(
            sequenceOf(
                UsfmArchiveEntry("GEN/", ByteArray(0), isDirectory = true),
                UsfmArchiveEntry("readme.txt", "not scripture".encodeToByteArray()),
            )
        )

        assertEquals(emptyMap(), archive.books)
        assertEquals(null, archive.copyright)
    }
}
