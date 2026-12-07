/*
 * Copyright (C) 2023 Xizhi Zhu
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

fun VerseIndex.toPagePosition(): Int = indexToPagePosition(bookIndex, chapterIndex)

fun shouldHandlePageSelection(position: Int, pendingVerseJump: VerseIndex?): Boolean =
    pendingVerseJump == null && position in 0 until Bible.TOTAL_CHAPTER_COUNT

fun shouldApplyReadingStatus(currentVerseIndex: VerseIndex, pendingVerseJump: VerseIndex?): Boolean =
    pendingVerseJump == null || currentVerseIndex == pendingVerseJump

fun shouldSelectChapterForPage(
    selectedBookIndex: Int,
    selectedChapterIndex: Int,
    currentVerseIndex: VerseIndex,
    pendingVerseJump: VerseIndex?,
    selectionGeneration: Long,
    currentGeneration: Long,
): Boolean = pendingVerseJump == null &&
    selectionGeneration == currentGeneration &&
    (selectedBookIndex != currentVerseIndex.bookIndex || selectedChapterIndex != currentVerseIndex.chapterIndex)

fun completePendingVerseJump(pendingVerseJump: VerseIndex?, completedVerseJump: VerseIndex): VerseIndex? =
    pendingVerseJump.takeUnless { it == completedVerseJump }

fun verseIndexAfterScroll(pendingProgrammaticVerse: VerseIndex?, firstVisibleVerse: VerseIndex?): VerseIndex? =
    pendingProgrammaticVerse ?: firstVisibleVerse

fun indexToPagePosition(bookIndex: Int, chapterIndex: Int): Int {
    if (bookIndex < 0 || bookIndex >= Bible.BOOK_COUNT) {
        throw IllegalArgumentException("Invalid book index: $bookIndex")
    }
    if (chapterIndex < 0 || chapterIndex >= Bible.getChapterCount(bookIndex)) {
        throw IllegalArgumentException("Invalid chapter index: $chapterIndex")
    }

    var position = 0
    for (i in 0 until bookIndex) {
        position += Bible.getChapterCount(i)
    }
    return position + chapterIndex
}

fun Int.toBookIndex(): Int {
    var position = this
    if (position < 0 || position >= Bible.TOTAL_CHAPTER_COUNT) {
        throw IllegalArgumentException("Invalid position: $position")
    }

    for (bookIndex in 0 until Bible.BOOK_COUNT) {
        position -= Bible.getChapterCount(bookIndex)
        if (position < 0) {
            return bookIndex
        }
    }

    throw IllegalArgumentException("Invalid position: $position")
}

fun Int.toChapterIndex(): Int {
    var position = this
    if (position < 0 || position >= Bible.TOTAL_CHAPTER_COUNT) {
        throw IllegalArgumentException("Invalid position: $position")
    }

    for (bookIndex in 0 until Bible.BOOK_COUNT) {
        val chapterCount = Bible.getChapterCount(bookIndex)
        if (position < chapterCount) {
            return position
        }
        position -= chapterCount
    }

    throw IllegalArgumentException("Invalid position: $position")
}
