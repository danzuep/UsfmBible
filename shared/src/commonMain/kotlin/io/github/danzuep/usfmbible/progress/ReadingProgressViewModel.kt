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

package io.github.danzuep.usfmbible.progress

import co.touchlab.kermit.Logger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.BibleReadingOperations
import io.github.danzuep.usfmbible.core.ReadingProgress
import io.github.danzuep.usfmbible.core.ReadingProgressOperations
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.SettingsOperations
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.provider.CoroutineDispatcherProvider
import io.github.danzuep.usfmbible.infra.BaseViewModel
import io.github.danzuep.usfmbible.utils.OpenForMokkery
import io.github.danzuep.usfmbible.utils.firstNotEmpty

@OpenForMokkery
class ReadingProgressViewModel(
    private val bibleReadingManager: BibleReadingOperations,
    private val readingProgressManager: ReadingProgressOperations,
    private val settingsManager: SettingsOperations,
    private val coroutineDispatcherProvider: CoroutineDispatcherProvider
) : BaseViewModel<ReadingProgressViewModel.ViewAction, ReadingProgressViewModel.ViewState>(
    initialViewState = ViewState(
        loading = false,
        items = emptyList(),
        error = null,
    )
) {
    sealed class ViewAction {
        object OpenReadingScreen : ViewAction()
    }

    data class ViewState(
        val loading: Boolean,
        val items: List<ReadingProgressItem>,
        val error: Error?,
    ) {
        sealed class Error {
            object ReadingProgressLoadingError : Error()
            data class VerseOpeningError(val verseToOpen: VerseIndex) : Error()
        }
    }

    private val expanded: Array<Boolean> = Array(Bible.BOOK_COUNT) { false }

    fun loadReadingProgress() {
        viewModelScope.launch(coroutineDispatcherProvider.default) {
            runCatching {
                updateViewState { it.copy(loading = true, items = emptyList()) }

                val currentBookIndex = bibleReadingManager.currentVerseIndex().first { it.isValid() }.bookIndex
                expanded.fill(false)
                expanded[currentBookIndex] = true

                val items = buildReadingProgressItems(
                    settings = settingsManager.settings().first(),
                    readingProgress = readingProgressManager.read(),
                    bookNames = bibleReadingManager.readBookNames(bibleReadingManager.currentTranslation().firstNotEmpty()),
                    currentBookIndex = currentBookIndex,
                )
                updateViewState { it.copy(loading = false, items = items) }
            }.onFailure { e ->
                Logger.withTag(tag).e(e) { "Error occurred while loading reading progress" }
                updateViewState { it.copy(loading = false, error = ViewState.Error.ReadingProgressLoadingError) }
            }
        }
    }

    private fun buildReadingProgressItems(
        settings: Settings,
        readingProgress: ReadingProgress,
        bookNames: List<String>,
        currentBookIndex: Int,
    ): List<ReadingProgressItem> {
        val items = ArrayList<ReadingProgressItem>(1 + Bible.BOOK_COUNT)
        items.add(ReadingProgressItem.Summary(settings, 0, 0, 0, 0, 0))

        var totalChaptersRead = 0
        val chaptersReadPerBook = Array(Bible.BOOK_COUNT) { i ->
            val chapterCount = Bible.getChapterCount(i)
            ArrayList<Boolean>(chapterCount).apply { repeat(chapterCount) { add(false) } }
        }
        val chaptersReadCountPerBook = Array(Bible.BOOK_COUNT) { 0 }
        for (chapter in readingProgress.chapterReadingStatus) {
            if (chapter.readCount > 0) {
                chaptersReadPerBook[chapter.bookIndex][chapter.chapterIndex] = true
                chaptersReadCountPerBook[chapter.bookIndex]++
                ++totalChaptersRead
            }
        }

        // The deuterocanon is only listed once a chapter of it was read, so that it does not clutter translations without it.
        val bookCount = if (chaptersReadCountPerBook.drop(Bible.CANON_BOOK_COUNT).any { it > 0 }) Bible.BOOK_COUNT else Bible.CANON_BOOK_COUNT
        var finishedBooks = 0
        var finishedOldTestament = 0
        var finishedNewTestament = 0
        for ((bookIndex, chaptersRead) in chaptersReadPerBook.take(bookCount).withIndex()) {
            val chaptersReadCount = chaptersReadCountPerBook[bookIndex]
            if (chaptersReadCount == Bible.getChapterCount(bookIndex)) {
                ++finishedBooks
                if (bookIndex < Bible.OLD_TESTAMENT_COUNT) {
                    ++finishedOldTestament
                } else if (bookIndex < Bible.CANON_BOOK_COUNT) {
                    ++finishedNewTestament
                }
            }
            items.add(ReadingProgressItem.Book(
                settings = settings,
                bookName = bookNames[bookIndex],
                bookIndex = bookIndex,
                isCurrentBook = bookIndex == currentBookIndex,
                chaptersRead = chaptersRead,
                chaptersReadCount = chaptersReadCount,
                expanded = expanded[bookIndex]
            ))
        }

        items[0] = ReadingProgressItem.Summary(
            settings, readingProgress.continuousReadingDays, totalChaptersRead, finishedBooks, finishedOldTestament, finishedNewTestament
        )

        return items
    }

    fun expandOrCollapseBook(bookIndex: Int) {
        updateViewState { current ->
            (current.items.getOrNull(bookIndex + 1) as? ReadingProgressItem.Book)?.let { bookItem ->
                val expanded = bookItem.expanded.not()
                this.expanded[bookIndex] = expanded
                val newBookItem = bookItem.copy(expanded = expanded)
                current.copy(items = ArrayList(current.items).apply { set(bookIndex + 1, newBookItem) })
            }
        }
    }

    fun openVerse(verseToOpen: VerseIndex) {
        viewModelScope.launch(coroutineDispatcherProvider.default) {
            runCatching {
                bibleReadingManager.saveCurrentVerseIndex(verseToOpen)
                emitViewAction(ViewAction.OpenReadingScreen)
            }.onFailure { e ->
                Logger.withTag(tag).e(e) { "Failed to save current verse" }
                updateViewState { it.copy(error = ViewState.Error.VerseOpeningError(verseToOpen)) }
            }
        }
    }

    fun markErrorAsShown(error: ViewState.Error) {
        updateViewState { current -> if (current.error == error) current.copy(error = null) else null }
    }
}

sealed class ReadingProgressItem {
    data class Summary(
        val settings: Settings,
        val continuousReadingDays: Int,
        val chaptersRead: Int,
        val finishedBooks: Int,
        val finishedOldTestament: Int,
        val finishedNewTestament: Int
    ) : ReadingProgressItem()

    data class Book(
        val settings: Settings,
        val bookName: String,
        val bookIndex: Int,
        val chaptersRead: List<Boolean>,
        val chaptersReadCount: Int,
        val expanded: Boolean,
        val isCurrentBook: Boolean = false,
    ) : ReadingProgressItem()
}
