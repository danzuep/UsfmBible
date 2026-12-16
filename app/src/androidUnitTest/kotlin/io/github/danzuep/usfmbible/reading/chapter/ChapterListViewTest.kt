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

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import io.github.danzuep.usfmbible.tests.MockContents
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.fail

@RunWith(RobolectricTestRunner::class)
class ChapterListViewTest : BaseUnitTest() {
    @BeforeTest
    override fun setup() {
        super.setup()
        ApplicationProvider.getApplicationContext<Context>().setTheme(R.style.AppTheme)
    }

    @Test
    fun `test expand and collapse group`() {
        val selectedBooks = mutableListOf<Int>()
        val chapterListView = ChapterListView(ApplicationProvider.getApplicationContext())
        chapterListView.initialize { viewEvent ->
            when (viewEvent) {
                is ChapterSelectionView.ViewEvent.SelectBook -> selectedBooks.add(viewEvent.bookIndex)
                else -> fail()
            }
        }
        chapterListView.setCurrentChapter(currentBookIndex = 0, currentChapterIndex = 0)
        chapterListView.setChapterSelectionItems(
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            }
        )
        chapterListView.expandCurrentBook()
        repeat(Bible.BOOK_COUNT) { index ->
            assertEquals(index == 0, chapterListView.isGroupExpanded(index))
        }

        val itemView = View(ApplicationProvider.getApplicationContext<Context>())
        chapterListView.performItemClick(itemView, 0, 0L)
        repeat(Bible.BOOK_COUNT) { index ->
            assertFalse(chapterListView.isGroupExpanded(index))
        }

        chapterListView.performItemClick(itemView, 1, 0L)
        assertEquals(listOf(1), selectedBooks)
        repeat(Bible.BOOK_COUNT) { index ->
            assertEquals(index == 1, chapterListView.isGroupExpanded(index))
        }

        chapterListView.expandCurrentBook()
        repeat(Bible.BOOK_COUNT) { index ->
            assertEquals(index == 0, chapterListView.isGroupExpanded(index))
        }

        chapterListView.expandCurrentBook()
        repeat(Bible.BOOK_COUNT) { index ->
            assertEquals(index == 0, chapterListView.isGroupExpanded(index))
        }
    }

    @Test
    fun `test collapseAllBooks`() {
        val chapterListView = ChapterListView(ApplicationProvider.getApplicationContext())
        chapterListView.initialize { viewEvent -> fail("unexpected $viewEvent") }
        chapterListView.setCurrentChapter(currentBookIndex = 0, currentChapterIndex = 0)
        chapterListView.setChapterSelectionItems(
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            }
        )
        chapterListView.expandCurrentBook()
        assertEquals(true, chapterListView.isGroupExpanded(0))

        chapterListView.collapseAllBooks()
        repeat(Bible.BOOK_COUNT) { index -> assertFalse(chapterListView.isGroupExpanded(index)) }

        chapterListView.expandCurrentBook()
        assertEquals(true, chapterListView.isGroupExpanded(0))
    }

    @Test
    fun `test expandCurrentBook, before items are loaded`() {
        val chapterListView = ChapterListView(ApplicationProvider.getApplicationContext())
        chapterListView.initialize { fail() }
        chapterListView.setCurrentChapter(currentBookIndex = 0, currentChapterIndex = 0)
        chapterListView.expandCurrentBook()
        assertFalse(chapterListView.isGroupExpanded(0))

        chapterListView.setChapterSelectionItems(
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            }
        )
        chapterListView.expandCurrentBook()
        assertEquals(true, chapterListView.isGroupExpanded(0))
    }
}
