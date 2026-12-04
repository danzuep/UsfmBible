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

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.databinding.FragmentChapterSelectionBinding
import io.github.danzuep.usfmbible.infra.BaseFragment
import io.github.danzuep.usfmbible.ui.dialog
import io.github.danzuep.usfmbible.infra.viewModelOf
import io.github.danzuep.usfmbible.container

class ChapterSelectionFragment : BaseFragment<FragmentChapterSelectionBinding, ChapterSelectionViewModel.ViewAction, ChapterSelectionViewModel.ViewState, ChapterSelectionViewModel>() {
    override val viewModel: ChapterSelectionViewModel by viewModelOf()

    override val viewBinding: FragmentChapterSelectionBinding by lazy(LazyThreadSafetyMode.NONE) { FragmentChapterSelectionBinding.inflate(layoutInflater) }

    private var versePickerRequest = 0

    override fun initializeView() {
        viewBinding.chapterSelectionView.initialize { viewEvent ->
            when (viewEvent) {
                is ChapterSelectionView.ViewEvent.SelectBook -> viewModel.selectChapter(bookToSelect = viewEvent.bookIndex, chapterToSelect = 0)
                is ChapterSelectionView.ViewEvent.SelectChapter -> selectChapterStart(viewEvent.bookIndex, viewEvent.chapterIndex)
                is ChapterSelectionView.ViewEvent.OpenVerses -> viewLifecycleOwner.lifecycleScope.launch {
                    // Like picking a book, the reader moves straight to the chapter while the drawer stays open.
                    viewModel.openChapter(viewEvent.bookIndex, viewEvent.chapterIndex)
                    val verseCount = viewModel.verseCount(viewEvent.bookIndex, viewEvent.chapterIndex)
                    viewBinding.chapterSelectionView.showVerses(viewEvent.bookIndex, viewEvent.chapterIndex, verseCount)
                }
                is ChapterSelectionView.ViewEvent.SelectVerse -> {
                    onVerseSelected?.invoke(VerseIndex(viewEvent.bookIndex, viewEvent.chapterIndex, viewEvent.verseIndex))
                    viewModel.selectChapter(viewEvent.bookIndex, viewEvent.chapterIndex, viewEvent.verseIndex)
                    onChapterSelected?.invoke()
                }
            }
        }
    }

    private fun selectChapterStart(bookIndex: Int, chapterIndex: Int) {
        // The host scrolls to the start itself when the chapter is already current, since the status won't change.
        onVerseSelected?.invoke(VerseIndex(bookIndex, chapterIndex, 0))
        viewModel.selectChapter(bookToSelect = bookIndex, chapterToSelect = chapterIndex)
        onChapterSelected?.invoke()
    }

    /** Invoked before the reader moves to a verse picked after long pressing a chapter, so the host can scroll to it. */
    var onVerseSelected: ((VerseIndex) -> Unit)? = null

    /** Invoked after the user picks a chapter, e.g. so the host can close the drawer. */
    var onChapterSelected: (() -> Unit)? = null

    override fun onViewActionEmitted(viewAction: ChapterSelectionViewModel.ViewAction) {}

    override fun onViewStateUpdated(viewState: ChapterSelectionViewModel.ViewState) {
        with(viewBinding.chapterSelectionView) {
            setChapterSelectionItems(chapterSelectionItems = viewState.chapterSelectionItems)
            setCurrentChapter(currentBookIndex = viewState.currentBookIndex, currentChapterIndex = viewState.currentChapterIndex)
        }

        viewState.error?.handle()
    }

    private fun ChapterSelectionViewModel.ViewState.Error.handle() = when (this) {
        is ChapterSelectionViewModel.ViewState.Error.ChapterSelectionError -> {
            requireActivity().dialog(
                cancelable = true,
                title = R.string.dialog_title_error,
                message = R.string.dialog_message_failed_to_select_chapter,
                onPositive = { _, _ -> viewModel.selectChapter(bookToSelect = bookToSelect, chapterToSelect = chapterToSelect) },
                onDismiss = { viewModel.markErrorAsShown(this) },
            )
        }
    }

    /** Shows the verses of the chapter being read, as when the reader taps the book and chapter in the toolbar. */
    fun showVersePicker(bookIndex: Int, chapterIndex: Int) {
        if (bookIndex < 0 || chapterIndex < 0) return
        val request = ++versePickerRequest
        viewLifecycleOwner.lifecycleScope.launch {
            val verseCount = viewModel.verseCount(bookIndex, chapterIndex)
            if (request != versePickerRequest) return@launch
            viewBinding.chapterSelectionView.showVerses(bookIndex, chapterIndex, verseCount)
        }
    }

    /** Shows the books with every book collapsed, as when the reader taps the navigation menu. */
    fun showBookNavigation() {
        versePickerRequest++
        viewBinding.chapterSelectionView.showBookNavigation()
    }

    /** Shows the chapters of the current book, as when the reader taps the book name. */
    fun showChapters() {
        versePickerRequest++
        viewBinding.chapterSelectionView.showChapters()
    }
}
