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

package io.github.danzuep.usfmbible.core

import kotlinx.coroutines.*
import io.github.danzuep.usfmbible.core.repository.ReadingProgressRepositoryOperations
import io.github.danzuep.usfmbible.core.repository.VerseAnnotationRepositoryOperations
import io.github.danzuep.usfmbible.utils.OpenForMokkery
import io.github.danzuep.usfmbible.utils.mergeSort

@OpenForMokkery
class BackupManager(private val serializer: Serializer,
                    private val bookmarkRepository: VerseAnnotationRepositoryOperations<Bookmark>,
                    private val highlightRepository: VerseAnnotationRepositoryOperations<Highlight>,
                    private val noteRepository: VerseAnnotationRepositoryOperations<Note>,
                    private val readingProgressRepository: ReadingProgressRepositoryOperations) {
    interface Serializer {
        fun serialize(data: Data): String

        fun deserialize(content: String): Data
    }

    data class Data(val bookmarks: List<Bookmark>, val highlights: List<Highlight>,
                    val notes: List<Note>, val readingProgress: ReadingProgress)

    /** The backup as JSON text, for the platform to write to wherever the user chose. */
    suspend fun prepareForBackup(): String = withContext(Dispatchers.Default) {
        val bookmarksAsync = async { bookmarkRepository.read(Constants.SORT_BY_BOOK) }
        val highlightsAsync = async { highlightRepository.read(Constants.SORT_BY_BOOK) }
        val notesAsync = async { noteRepository.read(Constants.SORT_BY_BOOK) }
        val readingProgressAsync = async { readingProgressRepository.read() }
        return@withContext serializer.serialize(
                Data(bookmarksAsync.await(), highlightsAsync.await(), notesAsync.await(), readingProgressAsync.await()))
    }

    /** Merges the backup [content], as written by [prepareForBackup], into what is stored. */
    suspend fun restore(content: String) = withContext(Dispatchers.Default) {
        val data = serializer.deserialize(content)
        arrayOf(loadAndMergeBookmarksAsync(data.bookmarks), loadAndMergeHighlightsAsync(data.highlights),
                loadAndMergeNotesAsync(data.notes), loadAndMergeReadingProgressAsync(data.readingProgress)
        ).forEach { it.await() }
    }

    private fun CoroutineScope.loadAndMergeBookmarksAsync(backupBookmarks: List<Bookmark>): Deferred<Unit> = async {
        bookmarkRepository.save(mergeSort(bookmarkRepository.read(Constants.SORT_BY_BOOK), backupBookmarks.sortedBy { it.verseIndex.toComparableValue() },
                { left, right -> left.verseIndex.toComparableValue() - right.verseIndex.toComparableValue() },
                { left, right -> if (left.timestamp > right.timestamp) left else right }))
    }

    private fun CoroutineScope.loadAndMergeHighlightsAsync(backupHighlights: List<Highlight>): Deferred<Unit> = async {
        highlightRepository.save(mergeSort(highlightRepository.read(Constants.SORT_BY_BOOK), backupHighlights.sortedBy { it.verseIndex.toComparableValue() },
                { left, right -> left.verseIndex.toComparableValue() - right.verseIndex.toComparableValue() },
                { left, right -> if (left.timestamp > right.timestamp) left else right }))
    }

    private fun CoroutineScope.loadAndMergeNotesAsync(backupNotes: List<Note>): Deferred<Unit> = async {
        noteRepository.save(mergeSort(noteRepository.read(Constants.SORT_BY_BOOK), backupNotes.sortedBy { it.verseIndex.toComparableValue() },
                { left, right -> left.verseIndex.toComparableValue() - right.verseIndex.toComparableValue() },
                { left, right -> if (left.timestamp > right.timestamp) left else right }))
    }

    private fun VerseIndex.toComparableValue() = bookIndex * 1000000 + chapterIndex * 1000 + verseIndex

    private fun CoroutineScope.loadAndMergeReadingProgressAsync(backupReadingProgress: ReadingProgress): Deferred<Unit> = async {
        val currentReadingProgress = readingProgressRepository.read()
        val continuousReadingDays: Int
        val lastReadingTimestamp: Long
        if (currentReadingProgress.lastReadingTimestamp >= backupReadingProgress.lastReadingTimestamp) {
            continuousReadingDays = currentReadingProgress.continuousReadingDays
            lastReadingTimestamp = currentReadingProgress.lastReadingTimestamp
        } else {
            continuousReadingDays = backupReadingProgress.continuousReadingDays
            lastReadingTimestamp = backupReadingProgress.lastReadingTimestamp
        }

        val chapterReadingStatus = mergeSort(currentReadingProgress.chapterReadingStatus,
                backupReadingProgress.chapterReadingStatus.sortedBy { it.bookIndex * 1000 + it.chapterIndex },
                { left, right -> left.bookIndex * 1000 + left.chapterIndex - (right.bookIndex * 1000 + right.chapterIndex) },
                { left, right -> if (left.lastReadingTimestamp > right.lastReadingTimestamp) left else right })

        readingProgressRepository.save(ReadingProgress(continuousReadingDays, lastReadingTimestamp, chapterReadingStatus))
    }
}
