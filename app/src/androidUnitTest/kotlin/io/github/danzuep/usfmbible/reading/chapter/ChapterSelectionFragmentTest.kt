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

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import kotlinx.coroutines.flow.flowOf
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowDialog
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.databinding.FragmentChapterSelectionBinding
import io.github.danzuep.usfmbible.reading.ReadingActivity
import io.github.danzuep.usfmbible.tests.BaseFragmentTest
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.TestContainer
import io.github.danzuep.usfmbible.tests.getProperty
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ChapterSelectionFragmentTest : BaseFragmentTest() {
    val viewModel: ChapterSelectionViewModel = mock(MockMode.autofill)

    override fun createContainer(application: Application) = TestContainer(application, null, viewModel)

    @Test
    fun `test onViewStateUpdated(), with null error`() {
        every { viewModel.viewState() } returns flowOf(ChapterSelectionViewModel.ViewState(
            currentBookIndex = 1,
            currentChapterIndex = 2,
            chapterSelectionItems = MockContents.kjvBookNames.mapIndexed { index, bookName ->
                ChapterSelectionItem(bookIndex = index, bookName = bookName, chapterCount = Bible.getChapterCount(index))
            },
            error = null,
        ))
        withFragment<ChapterSelectionFragment, ReadingActivity> { fragment ->
            val viewBinding: FragmentChapterSelectionBinding = fragment.getProperty("viewBinding")
            val chapterListView: ChapterListView = viewBinding.chapterSelectionView.findViewById(R.id.chapter_list_view)
            val adapter: ChapterListAdapter = chapterListView.getProperty("adapter")
            assertEquals(66, adapter.groupCount)
            // The book list starts collapsed, so a book has to be picked before its chapters are shown.
            repeat(66) { i -> assertFalse(chapterListView.isGroupExpanded(i)) }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with ChapterSelectionError error`() {
        every { viewModel.viewState() } returns flowOf(ChapterSelectionViewModel.ViewState(
            currentBookIndex = -1,
            currentChapterIndex = -1,
            chapterSelectionItems = emptyList(),
            error = ChapterSelectionViewModel.ViewState.Error.ChapterSelectionError(1, 2),
        ))
        withFragment<ChapterSelectionFragment, ReadingActivity> {
            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content and click events
        }
    }
}
