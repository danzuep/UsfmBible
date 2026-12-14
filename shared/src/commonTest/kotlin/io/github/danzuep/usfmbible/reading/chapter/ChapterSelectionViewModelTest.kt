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

package io.github.danzuep.usfmbible.reading.chapter

import app.cash.turbine.test
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verifySuspend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.BibleReadingOperations
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.tests.MockContents

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterSelectionViewModelTest {
    private lateinit var bibleReadingManager: BibleReadingOperations

    private lateinit var chapterSelectionViewModel: ChapterSelectionViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())

        bibleReadingManager = mock<BibleReadingOperations>().apply {
            every { currentTranslation() } returns emptyFlow()
            every { currentVerseIndex() } returns emptyFlow()
        }

        chapterSelectionViewModel = ChapterSelectionViewModel(bibleReadingManager)
    }

    @AfterTest
    fun tearDown() {
        chapterSelectionViewModel.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `test ViewState_currentBookIndex and currentChapterIndex, called in constructor`() = runTest {
        every { bibleReadingManager.currentVerseIndex() } returns flowOf(VerseIndex(1, 2, 3))

        chapterSelectionViewModel = ChapterSelectionViewModel(bibleReadingManager)
        chapterSelectionViewModel.viewState().test {
            assertEquals(
                ChapterSelectionViewModel.ViewState(
                currentBookIndex = 1,
                currentChapterIndex = 2,
                chapterSelectionItems = emptyList(),
                error = null,
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `test ViewState_chapterSelectionItems, called in constructor`() = runTest {
        every { bibleReadingManager.currentTranslation() } returns flowOf(MockContents.kjvShortName)
        everySuspend { bibleReadingManager.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        everySuspend { bibleReadingManager.readBookIndicesWithVerses(MockContents.kjvShortName) } returns MockContents.kjvBookNames.indices.toSet()

        chapterSelectionViewModel = ChapterSelectionViewModel(bibleReadingManager)
        chapterSelectionViewModel.viewState().test {
            assertEquals(
                ChapterSelectionViewModel.ViewState(
                currentBookIndex = -1,
                currentChapterIndex = -1,
                chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                    ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
                },
                error = null,
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `test ViewState_chapterSelectionItems, hides books without verses`() = runTest {
        every { bibleReadingManager.currentTranslation() } returns flowOf(MockContents.kjvShortName)
        everySuspend { bibleReadingManager.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        everySuspend { bibleReadingManager.readBookIndicesWithVerses(MockContents.kjvShortName) } returns setOf(39, 40)

        chapterSelectionViewModel = ChapterSelectionViewModel(bibleReadingManager)
        chapterSelectionViewModel.viewState().test {
            assertEquals(listOf(39, 40), awaitItem().chapterSelectionItems.map { it.bookIndex })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `test selectChapter(), with exception`() = runTest {
        everySuspend { bibleReadingManager.saveCurrentVerseIndex(any()) } throws RuntimeException("random exception")

        chapterSelectionViewModel.selectChapter(bookToSelect = 1, chapterToSelect = 2)
        chapterSelectionViewModel.viewState().test {
            assertEquals(
                ChapterSelectionViewModel.ViewState(
                currentBookIndex = -1,
                currentChapterIndex = -1,
                chapterSelectionItems = emptyList(),
                error = ChapterSelectionViewModel.ViewState.Error.ChapterSelectionError(bookToSelect = 1, chapterToSelect = 2),
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }

        chapterSelectionViewModel.markErrorAsShown(ChapterSelectionViewModel.ViewState.Error.ChapterSelectionError(bookToSelect = 0, chapterToSelect = 0))
        chapterSelectionViewModel.viewState().test {
            assertEquals(
                ChapterSelectionViewModel.ViewState(
                currentBookIndex = -1,
                currentChapterIndex = -1,
                chapterSelectionItems = emptyList(),
                error = ChapterSelectionViewModel.ViewState.Error.ChapterSelectionError(bookToSelect = 1, chapterToSelect = 2),
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }

        chapterSelectionViewModel.markErrorAsShown(ChapterSelectionViewModel.ViewState.Error.ChapterSelectionError(bookToSelect = 1, chapterToSelect = 2))
        chapterSelectionViewModel.viewState().test {
            assertEquals(
                ChapterSelectionViewModel.ViewState(
                currentBookIndex = -1,
                currentChapterIndex = -1,
                chapterSelectionItems = emptyList(),
                error = null,
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `test selectChapter()`() = runTest {
        everySuspend { bibleReadingManager.saveCurrentVerseIndex(VerseIndex(1, 2, 0)) } returns Unit

        chapterSelectionViewModel.selectChapter(bookToSelect = 1, chapterToSelect = 2)

        chapterSelectionViewModel.viewState().test {
            assertEquals(
                ChapterSelectionViewModel.ViewState(
                currentBookIndex = -1,
                currentChapterIndex = -1,
                chapterSelectionItems = emptyList(),
                error = null,
                ),
                awaitItem()
            )
            cancelAndIgnoreRemainingEvents()
        }
        verifySuspend { bibleReadingManager.saveCurrentVerseIndex(VerseIndex(1, 2, 0)) }
    }
}
