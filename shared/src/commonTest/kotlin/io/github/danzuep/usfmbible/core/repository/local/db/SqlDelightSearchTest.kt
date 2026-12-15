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

package io.github.danzuep.usfmbible.core.repository.local.db

import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.VerseSearchQuery
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlDelightSearchTest {
    @Test
    fun searchStripsStructureAndAppliesWholeWordAndTestamentFilters() {
        val candidates = listOf(
            verse(0, "\u2028Light in a hidden heading\u2028The light shines in the darkness."),
            verse(1, "The lightning flashed."),
            verse(Bible.OLD_TESTAMENT_COUNT, "Light shines in the world."),
        )

        val results = filterVerseSearchCandidates(
            candidates,
            VerseSearchQuery("KJV", "light", includeOldTestament = true, includeNewTestament = false, wholeWords = true),
        )

        assertEquals(listOf(VerseIndex(0, 0, 0)), results.map { it.verseIndex })
        assertEquals("The light shines in the darkness.", results.single().text.text)
    }

    @Test
    fun searchReturnsOneMoreThanRequestedLimitAfterFiltering() {
        val candidates = listOf(verse(0, "light", 0), verse(0, "bright light", 1), verse(0, "lightning", 2))

        val results = filterVerseSearchCandidates(
            candidates,
            VerseSearchQuery("KJV", "light", includeOldTestament = true, includeNewTestament = true, wholeWords = true, limit = 1),
        )

        assertEquals(2, results.size)
        assertEquals(listOf(0, 1), results.map { it.verseIndex.verseIndex })
    }

    private fun verse(bookIndex: Int, text: String, verseIndex: Int = 0) = Verse(
        VerseIndex(bookIndex, 0, verseIndex),
        Verse.Text("KJV", text),
        emptyList(),
    )
}
