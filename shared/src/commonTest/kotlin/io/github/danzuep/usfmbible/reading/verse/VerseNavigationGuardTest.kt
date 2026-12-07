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

package io.github.danzuep.usfmbible.reading.verse

import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.VerseIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VerseNavigationGuardTest {
    @Test
    fun `Luke 1 callback cannot undo a pending Luke 2 search`() {
        val lukeTwoVerse25 = VerseIndex(41, 1, 24)

        assertFalse(shouldHandlePageSelection(VerseIndex(41, 0, 0).toPagePosition(), lukeTwoVerse25))
        assertFalse(shouldApplyReadingStatus(VerseIndex(41, 0, 0), lukeTwoVerse25))
        assertEquals(
            lukeTwoVerse25,
            verseIndexAfterScroll(lukeTwoVerse25, VerseIndex(41, 1, 20)),
        )
    }

    @Test
    fun `explicit jump ignores pager callbacks until the target is applied`() {
        val target = VerseIndex(41, 1, 24)

        listOf(
            target.toPagePosition(),
            VerseIndex(41, 0, 0).toPagePosition(),
            VerseIndex(41, 2, 0).toPagePosition(),
            VerseIndex(42, 0, 0).toPagePosition(),
        ).forEach { position -> assertFalse(shouldHandlePageSelection(position, target)) }

        assertTrue(shouldHandlePageSelection(target.toPagePosition(), completePendingVerseJump(target, target)))
    }

    @Test
    fun `stale reading status cannot replace the requested verse`() {
        val target = VerseIndex(41, 1, 24)

        assertFalse(shouldApplyReadingStatus(VerseIndex(41, 1, 0), target))
        assertFalse(shouldApplyReadingStatus(VerseIndex(41, 0, 24), target))
        assertFalse(shouldApplyReadingStatus(VerseIndex(42, 1, 24), target))
        assertTrue(shouldApplyReadingStatus(target, target))
        assertTrue(shouldApplyReadingStatus(VerseIndex(41, 0, 0), null))
    }

    @Test
    fun `page callback that resumes after a jump cannot select its old chapter`() {
        val target = VerseIndex(41, 1, 24)

        assertFalse(shouldSelectChapterForPage(41, 0, target, target, 1, 1))
        assertFalse(shouldSelectChapterForPage(41, 1, target, target, 1, 1))
        assertFalse(shouldSelectChapterForPage(41, 1, target, null, 1, 1))
        assertFalse(shouldSelectChapterForPage(41, 0, target, null, 1, 2))
        assertTrue(shouldSelectChapterForPage(41, 0, target, null, 2, 2))
        assertTrue(shouldSelectChapterForPage(42, 0, target, null, 2, 2))
    }

    @Test
    fun `completion of an old jump does not clear a newer request`() {
        val oldTarget = VerseIndex(41, 1, 0)
        val newTarget = VerseIndex(42, 0, 0)

        assertEquals(newTarget, completePendingVerseJump(newTarget, oldTarget))
        assertEquals(null, completePendingVerseJump(newTarget, newTarget))
        assertEquals(null, completePendingVerseJump(null, oldTarget))
    }

    @Test
    fun `programmatic scroll preserves the requested verse rather than its paragraph start`() {
        val target = VerseIndex(41, 1, 24)
        val paragraphStart = VerseIndex(41, 1, 20)

        assertEquals(target, verseIndexAfterScroll(target, paragraphStart))
        assertEquals(paragraphStart, verseIndexAfterScroll(null, paragraphStart))
        assertEquals(null, verseIndexAfterScroll(null, null))
    }

    @Test
    fun `pager callbacks outside bible bounds are rejected`() {
        assertFalse(shouldHandlePageSelection(-1, null))
        assertTrue(shouldHandlePageSelection(0, null))
        assertTrue(shouldHandlePageSelection(Bible.TOTAL_CHAPTER_COUNT - 1, null))
        assertFalse(shouldHandlePageSelection(Bible.TOTAL_CHAPTER_COUNT, null))
    }
}
