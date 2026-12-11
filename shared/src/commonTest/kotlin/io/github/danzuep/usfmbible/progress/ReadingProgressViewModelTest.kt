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

import app.cash.turbine.test
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import io.github.danzuep.usfmbible.core.BibleReadingOperations
import io.github.danzuep.usfmbible.core.ReadingProgress
import io.github.danzuep.usfmbible.core.ReadingProgressOperations
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.SettingsOperations
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.provider.CoroutineDispatcherProvider
import io.github.danzuep.usfmbible.tests.MockContents
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingProgressViewModelTest {
    private lateinit var readingProgressManager: ReadingProgressOperations
    private lateinit var bibleReadingManager: BibleReadingOperations
    private lateinit var settingsManager: SettingsOperations

    private lateinit var readingProgressViewModel: ReadingProgressViewModel
    private lateinit var testDispatcher: CoroutineDispatcher
    private lateinit var testCoroutineDispatcherProvider: CoroutineDispatcherProvider

    @BeforeTest
    fun setup() {
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        testCoroutineDispatcherProvider = object : CoroutineDispatcherProvider {
            override val main: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val io: CoroutineDispatcher = testDispatcher
            override val unconfined: CoroutineDispatcher = testDispatcher
        }

        readingProgressManager = mock()
        bibleReadingManager = mock()
        settingsManager = mock<SettingsOperations>().apply { every { settings() } returns flowOf(Settings.DEFAULT) }

        readingProgressViewModel = ReadingProgressViewModel(bibleReadingManager, readingProgressManager, settingsManager, testCoroutineDispatcherProvider)
    }

    @AfterTest
    fun tearDown() {
        readingProgressViewModel.clear()
        Dispatchers.resetMain()
    }

    private suspend fun assertViewState(expected: ReadingProgressViewModel.ViewState) {
        readingProgressViewModel.viewState().test {
            assertEquals(expected, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `test loadReadingProgress, with exception`() = runTest {
        every { bibleReadingManager.currentVerseIndex() } returns flowOf(VerseIndex(0, 0, 0))
        everySuspend { readingProgressManager.read() } throws RuntimeException("random exception")

        readingProgressViewModel.loadReadingProgress()
        assertViewState(
            ReadingProgressViewModel.ViewState(
                loading = false,
                items = emptyList(),
                error = ReadingProgressViewModel.ViewState.Error.ReadingProgressLoadingError
            )
        )

        readingProgressViewModel.markErrorAsShown(ReadingProgressViewModel.ViewState.Error.VerseOpeningError(VerseIndex(0, 0, 0)))
        assertViewState(
            ReadingProgressViewModel.ViewState(
                loading = false,
                items = emptyList(),
                error = ReadingProgressViewModel.ViewState.Error.ReadingProgressLoadingError
            )
        )

        readingProgressViewModel.markErrorAsShown(ReadingProgressViewModel.ViewState.Error.ReadingProgressLoadingError)
        assertViewState(
            ReadingProgressViewModel.ViewState(
                loading = false,
                items = emptyList(),
                error = null
            )
        )
    }

    @Test
    fun `test loadReadingProgress`() = runTest {
        every { bibleReadingManager.currentTranslation() } returns flowOf(MockContents.kjvShortName)
        every { bibleReadingManager.currentVerseIndex() } returns flowOf(VerseIndex(12, 0, 0))
        everySuspend { bibleReadingManager.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        everySuspend { readingProgressManager.read() } returns ReadingProgress(
            continuousReadingDays = 2,
            lastReadingTimestamp = 12345L,
            chapterReadingStatus = listOf(
                ReadingProgress.ChapterReadingStatus(bookIndex = 0, chapterIndex = 0, readCount = 1, timeSpentInMillis = 2L, lastReadingTimestamp = 123L),
                ReadingProgress.ChapterReadingStatus(bookIndex = 0, chapterIndex = 1, readCount = 1, timeSpentInMillis = 2L, lastReadingTimestamp = 123L),
                ReadingProgress.ChapterReadingStatus(bookIndex = 0, chapterIndex = 2, readCount = 0, timeSpentInMillis = 2L, lastReadingTimestamp = 123L),
                ReadingProgress.ChapterReadingStatus(bookIndex = 1, chapterIndex = 1, readCount = 1, timeSpentInMillis = 2L, lastReadingTimestamp = 123L),
                ReadingProgress.ChapterReadingStatus(bookIndex = 30, chapterIndex = 0, readCount = 1, timeSpentInMillis = 2L, lastReadingTimestamp = 123L),
                ReadingProgress.ChapterReadingStatus(bookIndex = 62, chapterIndex = 0, readCount = 1, timeSpentInMillis = 2L, lastReadingTimestamp = 123L),
            )
        )

        readingProgressViewModel.loadReadingProgress()

        readingProgressViewModel.viewState().test {
            val loadedState = awaitItem()
            assertFalse(loadedState.loading)
            assertEquals(67, loadedState.items.size)
            assertEquals(
                ReadingProgressItem.Summary(
                    settings = Settings.DEFAULT,
                    continuousReadingDays = 2,
                    chaptersRead = 5,
                    finishedBooks = 2,
                    finishedOldTestament = 1,
                    finishedNewTestament = 1
                ),
                loadedState.items[0]
            )
            loadedState.items.subList(1, loadedState.items.size).forEachIndexed { book, item ->
                assertTrue(item is ReadingProgressItem.Book)
                assertEquals(Settings.DEFAULT, item.settings)
                assertEquals(book, item.bookIndex)
                assertEquals(book == 12, item.isCurrentBook)
                assertEquals(book == 12, item.expanded)
                when (book) {
                    0 -> {
                        item.chaptersRead.forEachIndexed { chapter, read -> assertEquals(chapter == 0 || chapter == 1, read) }
                        assertEquals(2, item.chaptersReadCount)
                    }
                    1 -> {
                        item.chaptersRead.forEachIndexed { chapter, read -> assertEquals(chapter == 1, read) }
                        assertEquals(1, item.chaptersReadCount)
                    }
                    30 -> {
                        item.chaptersRead.forEach { assertTrue(it) }
                        assertEquals(1, item.chaptersReadCount)
                    }
                    62 -> {
                        item.chaptersRead.forEach { assertTrue(it) }
                        assertEquals(1, item.chaptersReadCount)
                    }
                    else -> {
                        item.chaptersRead.forEach { assertFalse(it) }
                        assertEquals(0, item.chaptersReadCount)
                    }
                }
            }
            assertNull(loadedState.error)

            readingProgressViewModel.expandOrCollapseBook(bookIndex = 1)
            with(awaitItem().items.subList(1, loadedState.items.size)) {
                forEachIndexed { book, item ->
                    assertTrue(item is ReadingProgressItem.Book)
                    assertEquals(book == 12 || book == 1, item.expanded)
                }
            }

            readingProgressViewModel.expandOrCollapseBook(bookIndex = 1)
            with(awaitItem().items.subList(1, loadedState.items.size)) {
                forEachIndexed { book, item ->
                    assertTrue(item is ReadingProgressItem.Book)
                    assertEquals(book == 12, item.expanded)
                }
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `test expandOrCollapseBook(), with no items`() = runTest {
        readingProgressViewModel.expandOrCollapseBook(bookIndex = 0)

        assertViewState(
            ReadingProgressViewModel.ViewState(
                loading = false,
                items = emptyList(),
                error = null
            )
        )
    }

    @Test
    fun `test openVerse(), with exception`() = runTest {
        everySuspend { bibleReadingManager.saveCurrentVerseIndex(VerseIndex(0, 0, 0)) } throws RuntimeException("random exception")

        readingProgressViewModel.openVerse(VerseIndex(0, 0, 0))

        assertViewState(
            ReadingProgressViewModel.ViewState(
                loading = false,
                items = emptyList(),
                error = ReadingProgressViewModel.ViewState.Error.VerseOpeningError(VerseIndex(0, 0, 0))
            )
        )
    }

    @Test
    fun `test openVerse()`() = runTest {
        everySuspend { bibleReadingManager.saveCurrentVerseIndex(VerseIndex(0, 0, 0)) } returns Unit
        readingProgressViewModel.markErrorAsShown(ReadingProgressViewModel.ViewState.Error.ReadingProgressLoadingError)
        readingProgressViewModel.viewAction().test {
            readingProgressViewModel.openVerse(VerseIndex(0, 0, 0))
            assertEquals(ReadingProgressViewModel.ViewAction.OpenReadingScreen, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertViewState(ReadingProgressViewModel.ViewState(loading = false, items = emptyList(), error = null))
    }
}
