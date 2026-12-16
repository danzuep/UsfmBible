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

package io.github.danzuep.usfmbible.translations

import android.app.Application
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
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
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.databinding.ActivityTranslationsBinding
import io.github.danzuep.usfmbible.tests.BaseActivityTest
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.TestContainer
import io.github.danzuep.usfmbible.tests.getProperty
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class TranslationsActivityTest : BaseActivityTest() {
    private val mockNavigator: Navigator = mock()

    val viewModel: TranslationsViewModel = mock(MockMode.autofill)

    override fun createContainer(application: Application) = TestContainer(application, mockNavigator, viewModel)

    @Test
    fun `test adapter viewEvent, SelectTranslation`() {
        withActivity<TranslationsActivity> { activity ->
            val adapter: TranslationsAdapter = activity.getProperty("adapter")
            val onViewEvent: (TranslationsAdapter.ViewEvent) -> Unit = adapter.getProperty("onViewEvent")
            onViewEvent(TranslationsAdapter.ViewEvent.SelectTranslation(MockContents.kjvDownloadedTranslationInfo))

            verify(exactly(1)) { viewModel.selectTranslation(MockContents.kjvDownloadedTranslationInfo) }
        }
    }

    @Test
    fun `download links dialog displays selectable zip filenames`() {
        val links = listOf("https://example.org/grc_sbl-nt.zip")
        every { viewModel.readDownloadLinks(any()) } calls { (onLinks: (List<String>) -> Unit) -> onLinks(links) }

        withActivity<TranslationsActivity> { activity ->
            val method = TranslationsActivity::class.java.getDeclaredMethod("showDownloadLinksDialog")
            method.isAccessible = true
            method.invoke(activity)

            val list = (ShadowDialog.getLatestDialog() as AlertDialog).listView
            assertEquals(1, list.adapter.count)
            assertEquals(
                "grc_sbl-nt.zip",
                list.adapter.getView(0, null, list).findViewById<TextView>(android.R.id.text1).text.toString(),
            )
        }
    }

    @Test
    fun `test onViewActionEmitted(), GoBack`() {
        every { viewModel.viewAction() } returns flowOf(TranslationsViewModel.ViewAction.GoBack)
        every { mockNavigator.goBack() } returns Unit

        withActivity<TranslationsActivity> {
            verify(exactly(1)) { mockNavigator.goBack() }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with null error`() {
        every { viewModel.viewState() } returns flowOf(TranslationsViewModel.ViewState(
            loading = true,
            items = emptyList(),
            translationDownloadingState = TranslationsViewModel.ViewState.TranslationDownloadingState.Idle,
            translationRemovalState = TranslationsViewModel.ViewState.TranslationRemovalState.Idle,
            error = null,
        ))

        withActivity<TranslationsActivity> { activity ->
            val viewBinding: ActivityTranslationsBinding = activity.getProperty("viewBinding")
            assertTrue(viewBinding.swipeRefresher.isRefreshing)
            assertFalse(viewBinding.translationList.isVisible)
            assertEquals(0, viewBinding.translationList.adapter!!.itemCount)
        }
    }

    @Test
    fun `test onViewStateUpdated(), with completed downloading state, and TranslationDownloadingError error`() {
        every { viewModel.viewState() } returns flowOf(TranslationsViewModel.ViewState(
            loading = false,
            items = listOf(
                TranslationsItem.Header(Settings.DEFAULT, "title", false)
            ),
            translationDownloadingState = TranslationsViewModel.ViewState.TranslationDownloadingState.Completed(successful = false),
            translationRemovalState = TranslationsViewModel.ViewState.TranslationRemovalState.Idle,
            error = TranslationsViewModel.ViewState.Error.TranslationDownloadingError(MockContents.kjvTranslationInfo),
        ))

        withActivity<TranslationsActivity> { activity ->
            val viewBinding: ActivityTranslationsBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.swipeRefresher.isRefreshing)
            assertTrue(viewBinding.translationList.isVisible)
            assertEquals(1, viewBinding.translationList.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content

            verify(exactly(1)) { viewModel.markTranslationDownloadingStateAsIdle() }
        }
    }

    @Test
    fun `test onViewStateUpdated(), with completed removal state, and TranslationRemovalError error`() {
        every { viewModel.viewState() } returns flowOf(TranslationsViewModel.ViewState(
            loading = false,
            items = listOf(
                TranslationsItem.Header(Settings.DEFAULT, "title", false)
            ),
            translationDownloadingState = TranslationsViewModel.ViewState.TranslationDownloadingState.Idle,
            translationRemovalState = TranslationsViewModel.ViewState.TranslationRemovalState.Completed(successful = false),
            error = TranslationsViewModel.ViewState.Error.TranslationRemovalError(MockContents.kjvDownloadedTranslationInfo),
        ))

        withActivity<TranslationsActivity> { activity ->
            val viewBinding: ActivityTranslationsBinding = activity.getProperty("viewBinding")
            assertFalse(viewBinding.swipeRefresher.isRefreshing)
            assertTrue(viewBinding.translationList.isVisible)
            assertEquals(1, viewBinding.translationList.adapter!!.itemCount)

            assertTrue(ShadowDialog.getLatestDialog().isShowing) // TODO test dialog content

            verify(exactly(1)) { viewModel.markTranslationRemovalStateAsIdle() }
        }
    }
}
