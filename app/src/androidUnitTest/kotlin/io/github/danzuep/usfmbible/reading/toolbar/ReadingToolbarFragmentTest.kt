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

package io.github.danzuep.usfmbible.reading.toolbar

import android.app.Application
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.appcompat.widget.Toolbar
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlinx.coroutines.flow.flowOf
import org.junit.runner.RunWith
import io.github.danzuep.usfmbible.Navigator
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.Screen
import io.github.danzuep.usfmbible.databinding.FragmentReadingToolbarBinding
import io.github.danzuep.usfmbible.reading.ReadingActivity
import io.github.danzuep.usfmbible.reading.chapter.ChapterSelectionViewModel
import io.github.danzuep.usfmbible.tests.BaseFragmentTest
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.TestContainer
import io.github.danzuep.usfmbible.tests.getProperty
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ReadingToolbarFragmentTest : BaseFragmentTest() {
    private val mockNavigator: Navigator = mock()

    val readingToolbarViewModel: ReadingToolbarViewModel = mock(MockMode.autofill)

    val chapterSelectionViewModel: ChapterSelectionViewModel = mock(MockMode.autofill)

    override fun createContainer(application: Application) = TestContainer(application, mockNavigator, readingToolbarViewModel, chapterSelectionViewModel)

    @Test
    fun `test toolbar ViewEvent`() {
        `verify toolbar ViewEvent`(R.id.action_bookmarks, Screen.BOOKMARKS)
        `verify toolbar ViewEvent`(R.id.action_highlights, Screen.HIGHLIGHTS)
        `verify toolbar ViewEvent`(R.id.action_notes, Screen.NOTES)
        `verify toolbar ViewEvent`(R.id.action_reading_progress, Screen.READING_PROGRESS)
        `verify toolbar ViewEvent`(R.id.action_search, Screen.SEARCH)
        `verify toolbar ViewEvent`(R.id.action_settings, Screen.SETTINGS)
        `verify toolbar ViewEvent`(R.id.action_timeline, Screen.TIMELINE)
    }

    private fun `verify toolbar ViewEvent`(@IdRes menuItemId: Int, screen: Screen) {
        every { mockNavigator.navigate(screen, any()) } returns Unit

        withFragment<ReadingToolbarFragment, ReadingActivity> { fragment ->
            val viewBinding: FragmentReadingToolbarBinding = fragment.getProperty("viewBinding")
            val onMenuItemClickListener: Toolbar.OnMenuItemClickListener = (viewBinding.toolbar as Toolbar).getProperty("mOnMenuItemClickListener")
            assertTrue(onMenuItemClickListener.onMenuItemClick(viewBinding.toolbar.menu.findItem(menuItemId)))
            verify(exactly(1)) { mockNavigator.navigate(screen, any()) }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null error`() {
        every { readingToolbarViewModel.viewState() } returns flowOf(ReadingToolbarViewModel.ViewState(
            title = "my title",
            translationItems = emptyList(),
            error = null
        ))
        withFragment<ReadingToolbarFragment, ReadingActivity> { fragment ->
            val viewBinding: FragmentReadingToolbarBinding = fragment.getProperty("viewBinding")
            assertEquals("my", viewBinding.toolbar.findViewById<TextView>(R.id.book_title).text.toString())
            assertEquals("title", viewBinding.toolbar.findViewById<TextView>(R.id.chapter_title).text.toString())
        }
    }

    @Test
    fun `test onViewStateUpdated(), with ParallelTranslationRequestingError error`() {
        every { readingToolbarViewModel.viewState() } returns flowOf(ReadingToolbarViewModel.ViewState(
            title = "my title",
            translationItems = emptyList(),
            error = ReadingToolbarViewModel.ViewState.Error.ParallelTranslationRequestingError(MockContents.kjvShortName)
        ))
        withFragment<ReadingToolbarFragment, ReadingActivity> { fragment ->
            val viewBinding: FragmentReadingToolbarBinding = fragment.getProperty("viewBinding")
            assertEquals("my", viewBinding.toolbar.findViewById<TextView>(R.id.book_title).text.toString())
            assertEquals("title", viewBinding.toolbar.findViewById<TextView>(R.id.chapter_title).text.toString())
            verify { readingToolbarViewModel.markErrorAsShown(ReadingToolbarViewModel.ViewState.Error.ParallelTranslationRequestingError("KJV")) }
        }
    }
}
