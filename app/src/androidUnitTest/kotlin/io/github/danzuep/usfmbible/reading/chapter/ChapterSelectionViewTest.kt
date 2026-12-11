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
import androidx.test.core.app.ApplicationProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.databinding.InnerChapterSelectionViewBinding
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.getProperty
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChapterSelectionViewTest : BaseUnitTest() {
    @BeforeTest
    override fun setup() {
        super.setup()
        ApplicationProvider.getApplicationContext<Context>().setTheme(R.style.AppTheme)
    }

    @Test
    fun `test OT NT selection`() {
        val chapterSelectionView = ChapterSelectionView(ApplicationProvider.getApplicationContext())
        chapterSelectionView.initialize { fail() }
        chapterSelectionView.setCurrentChapter(currentBookIndex = 0, currentChapterIndex = 0)
        chapterSelectionView.setChapterSelectionItems(
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            }
        )

        val viewBinding: InnerChapterSelectionViewBinding = chapterSelectionView.getProperty("viewBinding")
        assertTrue(viewBinding.chapterSelectionOldTestament.isSelected)
        assertFalse(viewBinding.chapterSelectionNewTestament.isSelected)

        viewBinding.chapterSelectionNewTestament.performClick()
        assertFalse(viewBinding.chapterSelectionOldTestament.isSelected)
        assertTrue(viewBinding.chapterSelectionNewTestament.isSelected)
    }

    @Test
    fun `test showBookNavigation`() {
        val chapterSelectionView = ChapterSelectionView(ApplicationProvider.getApplicationContext())
        chapterSelectionView.initialize { fail() }
        chapterSelectionView.setCurrentChapter(currentBookIndex = 0, currentChapterIndex = 0)
        chapterSelectionView.setChapterSelectionItems(
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            }
        )
        chapterSelectionView.expandCurrentBook()
        chapterSelectionView.showVerses(bookIndex = 0, chapterIndex = 0, verseCount = 31)
        assertTrue(chapterSelectionView.isShowingVerses())

        chapterSelectionView.showBookNavigation()
        assertFalse(chapterSelectionView.isShowingVerses())

        val viewBinding: InnerChapterSelectionViewBinding = chapterSelectionView.getProperty("viewBinding")
        repeat(Bible.BOOK_COUNT) { index -> assertFalse(viewBinding.chapterListView.isGroupExpanded(index)) }
    }

    @Test
    fun `test showChapters`() {
        val chapterSelectionView = ChapterSelectionView(ApplicationProvider.getApplicationContext())
        chapterSelectionView.initialize { fail() }
        chapterSelectionView.setCurrentChapter(currentBookIndex = 1, currentChapterIndex = 2)
        chapterSelectionView.setChapterSelectionItems(
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            }
        )
        chapterSelectionView.showVerses(bookIndex = 1, chapterIndex = 2, verseCount = 25)
        assertTrue(chapterSelectionView.isShowingVerses())

        // The book name in the title goes back to the chapters of the book being read.
        chapterSelectionView.showChapters()
        assertFalse(chapterSelectionView.isShowingVerses())

        val viewBinding: InnerChapterSelectionViewBinding = chapterSelectionView.getProperty("viewBinding")
        assertTrue(viewBinding.chapterListView.isGroupExpanded(1))
    }
}
