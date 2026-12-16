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

package io.github.danzuep.usfmbible.search

import android.app.Application
import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlinx.coroutines.flow.flowOf
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog
import io.github.danzuep.usfmbible.Navigator
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.Screen
import io.github.danzuep.usfmbible.core.SearchConfiguration
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.databinding.ActivitySearchBinding
import io.github.danzuep.usfmbible.preview.Preview
import io.github.danzuep.usfmbible.preview.PreviewItem
import io.github.danzuep.usfmbible.reading.ReadingActivity
import io.github.danzuep.usfmbible.tests.BaseActivityTest
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.TestContainer
import io.github.danzuep.usfmbible.tests.getProperty
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class SearchActivityTest : BaseActivityTest() {
    private val mockNavigator: Navigator = mock()

    val viewModel: SearchViewModel = mock(MockMode.autofill)

    override fun createContainer(application: Application) = TestContainer(application, mockNavigator, viewModel)

    @Test
    fun `test adapter viewEvent, OpenVerse`() {
        withActivity<SearchActivity> { activity ->
            val adapter: SearchAdapter = activity.getProperty("adapter")
            val onViewEvent: (SearchAdapter.ViewEvent) -> Unit = adapter.getProperty("onViewEvent")
            onViewEvent(SearchAdapter.ViewEvent.OpenVerse(VerseIndex(1, 2, 3)))

            verify(exactly(1)) { viewModel.openVerse(VerseIndex(1, 2, 3)) }
        }
    }

    @Test
    fun `test adapter viewEvent, ShowPreview`() {
        withActivity<SearchActivity> { activity ->
            val adapter: SearchAdapter = activity.getProperty("adapter")
            val onViewEvent: (SearchAdapter.ViewEvent) -> Unit = adapter.getProperty("onViewEvent")
            onViewEvent(SearchAdapter.ViewEvent.ShowPreview(VerseIndex(1, 2, 3)))

            verify(exactly(1)) { viewModel.loadPreview(VerseIndex(1, 2, 3)) }
        }
    }

    @Test
    fun `test ACTION_SEARCH intent searches once without submitting again`() {
        val launchIntent = Intent.makeMainActivity(ComponentName(ApplicationProvider.getApplicationContext(), SearchActivity::class.java))
        var searchCount = 0
        var searchedQuery: String? = null
        every { viewModel.search(any(), any()) } calls { (query: String, _: Boolean) ->
            searchCount++
            searchedQuery = query
            Unit
        }
        ActivityScenario.launch<SearchActivity>(launchIntent).use { scenario ->
            scenario.onActivity { activity ->
                InstrumentationRegistry.getInstrumentation()
                    .callActivityOnNewIntent(activity, Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, " jhn1 "))

                assertEquals(1, searchCount)
                assertEquals("jhn1", searchedQuery)
                val searchView = activity.getProperty<SearchActivity, ActivitySearchBinding>("viewBinding")
                    .toolbar.searchView
                assertEquals("jhn1", searchView.query.toString())
            }
        }
    }

    @Test
    fun `test onViewActionEmitted(), OpenReadingScreen`() {
        val verseIndex = VerseIndex(18, 97, 8)
        val extras = Capture.slot<Map<String, Any?>>()
        every { viewModel.viewAction() } returns flowOf(SearchViewModel.ViewAction.OpenReadingScreen(verseIndex))
        every { mockNavigator.navigate(Screen.READING, capture(extras)) } returns Unit

        withActivity<SearchActivity> { activity ->
            verify(exactly(1)) { mockNavigator.navigate(Screen.READING, any()) }
            assertContentEquals(
                intArrayOf(verseIndex.bookIndex, verseIndex.chapterIndex, verseIndex.verseIndex),
                extras.get()[ReadingActivity.KEY_OPEN_VERSE] as IntArray,
            )
            assertEquals(true, extras.get()[ReadingActivity.KEY_SELECT_VERSE])
        }
    }

    @Test
    fun `test onViewStateUpdated(), with searchConfig, null searchResultSummary, null preview, and null error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = true,
            searchConfig = SearchConfiguration(
                includeOldTestament = true,
                includeNewTestament = true,
                includeBookmarks = true,
                includeHighlights = true,
                includeNotes = true,
            ),
            instantSearch = false,
            items = emptyList(),
            scrollItemsToPosition = -1,
            searchResultSummary = null,
            preview = null,
            error = null,
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertTrue(viewBinding.loadingSpinner.isVisible)
            assertFalse(viewBinding.searchResult.isVisible)
            assertTrue(viewBinding.toolbar.menu.findItem(R.id.action_search_include_old_testament).isChecked)
            assertTrue(viewBinding.toolbar.menu.findItem(R.id.action_search_include_new_testament).isChecked)
            assertTrue(viewBinding.toolbar.menu.findItem(R.id.action_search_include_bookmarks).isChecked)
            assertTrue(viewBinding.toolbar.menu.findItem(R.id.action_search_include_highlights).isChecked)
            assertTrue(viewBinding.toolbar.menu.findItem(R.id.action_search_include_notes).isChecked)
            assertEquals(0, viewBinding.searchResult.adapter!!.itemCount)
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null searchConfig, searchResultSummary, null preview, and null error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = false,
            searchConfig = null,
            instantSearch = false,
            items = listOf(SearchItem.Header(Settings.DEFAULT, "text")),
            scrollItemsToPosition = 0,
            searchResultSummary = SearchViewModel.SearchResultSummary(1, truncated = false),
            preview = null,
            error = null,
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.searchResult.isVisible)
            assertEquals(1, viewBinding.searchResult.adapter!!.itemCount)
            verify(exactly(1)) {
                viewModel.markItemsAsScrolled()
                viewModel.markSearchResultSummaryAsShown()
            }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null searchConfig, null searchResultSummary, preview, and null error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = false,
            searchConfig = null,
            instantSearch = false,
            items = emptyList(),
            scrollItemsToPosition = -1,
            searchResultSummary = null,
            preview = Preview(
                title = "preview_title",
                items = listOf(PreviewItem.Verse(
                    settings = Settings.DEFAULT,
                    verseIndex = VerseIndex(0, 0, 0),
                    verseText = MockContents.kjvVerses[0].text.text,
                    followingEmptyVerseCount = 0,
                )),
                currentPosition = 0,
            ),
            error = null,
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.searchResult.isVisible)
            assertEquals(0, viewBinding.searchResult.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null searchConfig, null searchResultSummary, null preview, and PreviewLoadingError error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = false,
            searchConfig = null,
            instantSearch = true,
            items = emptyList(),
            scrollItemsToPosition = -1,
            searchResultSummary = null,
            preview = null,
            error = SearchViewModel.ViewState.Error.PreviewLoadingError(VerseIndex(1, 2, 3)),
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.searchResult.isVisible)
            assertEquals(0, viewBinding.searchResult.adapter!!.itemCount)
            verify(exactly(1)) {
                viewModel.markErrorAsShown(SearchViewModel.ViewState.Error.PreviewLoadingError(VerseIndex(1, 2, 3)))
                viewModel.openVerse(VerseIndex(1, 2, 3))
            }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null searchConfig, null searchResultSummary, null preview, and SearchConfigUpdatingError error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = false,
            searchConfig = null,
            instantSearch = true,
            items = emptyList(),
            scrollItemsToPosition = -1,
            searchResultSummary = null,
            preview = null,
            error = SearchViewModel.ViewState.Error.SearchConfigUpdatingError,
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.searchResult.isVisible)
            assertEquals(0, viewBinding.searchResult.adapter!!.itemCount)
            verify(exactly(1)) { viewModel.markErrorAsShown(SearchViewModel.ViewState.Error.SearchConfigUpdatingError) }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null searchConfig, null searchResultSummary, null preview, and VerseOpeningError error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = false,
            searchConfig = null,
            instantSearch = true,
            items = emptyList(),
            scrollItemsToPosition = -1,
            searchResultSummary = null,
            preview = null,
            error = SearchViewModel.ViewState.Error.VerseOpeningError(VerseIndex(1, 2, 3)),
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.searchResult.isVisible)
            assertEquals(0, viewBinding.searchResult.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content and click events
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null searchConfig, null searchResultSummary, null preview, and VerseSearchingError error`() {
        every { viewModel.viewState() } returns flowOf(SearchViewModel.ViewState(
            loading = false,
            searchConfig = null,
            instantSearch = true,
            items = emptyList(),
            scrollItemsToPosition = -1,
            searchResultSummary = null,
            preview = null,
            error = SearchViewModel.ViewState.Error.VerseSearchingError,
        ))

        withActivity<SearchActivity> { activity ->
            val viewBinding: ActivitySearchBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.loadingSpinner.isVisible)
            assertTrue(viewBinding.searchResult.isVisible)
            assertEquals(0, viewBinding.searchResult.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content and click events
        }
    }
}
