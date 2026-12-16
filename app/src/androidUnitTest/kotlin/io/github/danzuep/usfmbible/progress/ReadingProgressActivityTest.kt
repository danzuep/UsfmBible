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

import android.app.Application
import androidx.core.view.isVisible
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlinx.coroutines.flow.flowOf
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog
import io.github.danzuep.usfmbible.Navigator
import io.github.danzuep.usfmbible.Screen
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.databinding.ActivityReadingProgressBinding
import io.github.danzuep.usfmbible.tests.BaseActivityTest
import io.github.danzuep.usfmbible.tests.TestContainer
import io.github.danzuep.usfmbible.tests.getProperty
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class ReadingProgressActivityTest : BaseActivityTest() {
    private val mockNavigator: Navigator = mock()

    val viewModel: ReadingProgressViewModel = mock(MockMode.autofill)

    override fun createContainer(application: Application) = TestContainer(application, mockNavigator, viewModel)

    @Test
    fun `test adapter viewEvent, ExpandOrCollapseBook`() {
        withActivity<ReadingProgressActivity> { activity ->
            val adapter: ReadingProgressAdapter = activity.getProperty("adapter")
            val onViewEvent: (ReadingProgressAdapter.ViewEvent) -> Unit = adapter.getProperty("onViewEvent")
            onViewEvent(ReadingProgressAdapter.ViewEvent.ExpandOrCollapseBook(bookIndex = 1))

            verify(exactly(1)) { viewModel.expandOrCollapseBook(bookIndex = 1) }
        }
    }

    @Test
    fun `test adapter viewEvent, OpenVerse`() {
        withActivity<ReadingProgressActivity> { activity ->
            val adapter: ReadingProgressAdapter = activity.getProperty("adapter")
            val onViewEvent: (ReadingProgressAdapter.ViewEvent) -> Unit = adapter.getProperty("onViewEvent")
            onViewEvent(ReadingProgressAdapter.ViewEvent.OpenVerse(VerseIndex(1, 2, 3)))

            verify(exactly(1)) { viewModel.openVerse(VerseIndex(1, 2, 3)) }
        }
    }

    @Test
    fun `test onViewActionEmitted(), OpenReadingScreen`() {
        every { viewModel.viewAction() } returns flowOf(ReadingProgressViewModel.ViewAction.OpenReadingScreen)
        every { mockNavigator.navigate(Screen.READING, any()) } returns Unit

        withActivity<ReadingProgressActivity> { activity ->
            verify(exactly(1)) { mockNavigator.navigate(Screen.READING, any()) }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null error`() {
        every { viewModel.viewState() } returns flowOf(ReadingProgressViewModel.ViewState(
            loading = true,
            items = emptyList(),
            error = null,
        ))

        withActivity<ReadingProgressActivity> { activity ->
            val viewBinding: ActivityReadingProgressBinding = activity.getProperty("viewBinding")
            assertTrue(viewBinding.loadingSpinner.isVisible)
            assertFalse(viewBinding.readingProgressList.isVisible)
            assertEquals(0, viewBinding.readingProgressList.adapter!!.itemCount)
        }
    }

    @Test
    fun `test onViewStateUpdated(), with ReadingProgressLoadingError error`() {
        every { viewModel.viewState() } returns flowOf(ReadingProgressViewModel.ViewState(
            loading = false,
            items = listOf(ReadingProgressItem.Summary(Settings.DEFAULT, 0, 0, 0, 0, 0)),
            error = ReadingProgressViewModel.ViewState.Error.ReadingProgressLoadingError,
        ))

        withActivity<ReadingProgressActivity> { activity ->
            val viewBinding: ActivityReadingProgressBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.readingProgressList.isVisible)
            assertEquals(1, viewBinding.readingProgressList.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content and click events
        }
    }

    @Test
    fun `test onViewStateUpdated(), with VerseOpeningError error`() {
        every { viewModel.viewState() } returns flowOf(ReadingProgressViewModel.ViewState(
            loading = false,
            items = listOf(ReadingProgressItem.Summary(Settings.DEFAULT, 0, 0, 0, 0, 0)),
            error = ReadingProgressViewModel.ViewState.Error.VerseOpeningError(VerseIndex(1, 2, 3)),
        ))

        withActivity<ReadingProgressActivity> { activity ->
            val viewBinding: ActivityReadingProgressBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.readingProgressList.isVisible)
            assertEquals(1, viewBinding.readingProgressList.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content and click events
        }
    }
}
