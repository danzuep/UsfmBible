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

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import kotlinx.coroutines.asExecutor
import io.github.danzuep.usfmbible.Screen
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.provider.CoroutineDispatcherProvider
import io.github.danzuep.usfmbible.databinding.ActivitySearchBinding
import io.github.danzuep.usfmbible.infra.BaseActivity
import io.github.danzuep.usfmbible.reading.ReadingActivity
import io.github.danzuep.usfmbible.ui.dialog
import io.github.danzuep.usfmbible.ui.fadeIn
import io.github.danzuep.usfmbible.ui.hideKeyboard
import io.github.danzuep.usfmbible.ui.listDialog
import io.github.danzuep.usfmbible.ui.toast
import io.github.danzuep.usfmbible.preview.Preview
import io.github.danzuep.usfmbible.preview.PreviewAdapter
import io.github.danzuep.usfmbible.infra.viewModelOf
import io.github.danzuep.usfmbible.container

class SearchActivity : BaseActivity<ActivitySearchBinding, SearchViewModel.ViewAction, SearchViewModel.ViewState, SearchViewModel>() {
    val coroutineDispatcherProvider: CoroutineDispatcherProvider
        get() = container.coroutineDispatcherProvider

    private lateinit var adapter: SearchAdapter

    override val viewModel: SearchViewModel by viewModelOf()

    override val viewBinding: ActivitySearchBinding by lazy(LazyThreadSafetyMode.NONE) { ActivitySearchBinding.inflate(layoutInflater) }

    override fun initializeView() {
        viewBinding.toolbar.setNavigationOnClickListener { navigator.goBack() }
        viewBinding.toolbar.initialize(
            onSearchByReferenceChanged = viewModel::searchByReference,
            onIncludeOldTestamentChanged = viewModel::includeOldTestament,
            onIncludeNewTestamentChanged = viewModel::includeNewTestament,
            onIncludeBookmarksChanged = viewModel::includeBookmarks,
            onIncludeHighlightsChanged = viewModel::includeHighlights,
            onIncludeNotesChanged = viewModel::includeNotes,
            onWholeWordsChanged = viewModel::includeWholeWords,
            onQueryTextListener = object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String): Boolean {
                    viewModel.search(query, false)
                    viewBinding.toolbar.hideKeyboard()

                    // so that the system can close the search suggestion
                    return false
                }

                override fun onQueryTextChange(newText: String): Boolean {
                    viewModel.search(newText, true)
                    return true
                }
            },
            clearHistory = viewModel::clearSearchHistory,
        )

        // It's possible that the system has no SearchManager available, and on some devices getSearchableInfo() could return null.
        (applicationContext.getSystemService(Context.SEARCH_SERVICE) as? SearchManager)
            ?.getSearchableInfo(componentName)?.let { viewBinding.toolbar.setSearchableInfo(it) }

        adapter = SearchAdapter(
            inflater = layoutInflater,
            executor = coroutineDispatcherProvider.default.asExecutor()
        ) { viewEvent ->
            when (viewEvent) {
                is SearchAdapter.ViewEvent.OpenVerse -> viewModel.openVerse(viewEvent.verseToOpen)
                is SearchAdapter.ViewEvent.OpenBook -> viewModel.openBook(viewEvent.bookIndex)
                is SearchAdapter.ViewEvent.ShowPreview -> viewModel.loadPreview(viewEvent.verseToPreview)
            }
        }
        viewBinding.searchResult.adapter = adapter

        handleSearchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSearchIntent(intent)
    }

    /** Voice input (launchRecognizer) returns the recognised text as an ACTION_SEARCH intent carrying SearchManager.QUERY. */
    private fun handleSearchIntent(intent: Intent) {
        val extra = when (intent.action) {
            Intent.ACTION_SEARCH -> SearchManager.QUERY
            Intent.ACTION_PROCESS_TEXT -> Intent.EXTRA_PROCESS_TEXT
            else -> return
        }
        val query = intent.getCharSequenceExtra(extra)?.toString()?.trim()
        if (query.isNullOrEmpty()) return

        viewBinding.toolbar.setQuery(query)
        viewModel.search(query, false)
        intent.removeExtra(extra)
    }

    override fun onViewActionEmitted(viewAction: SearchViewModel.ViewAction) = when (viewAction) {
        is SearchViewModel.ViewAction.OpenReadingScreen -> navigator.navigate(
            Screen.READING,
            mapOf(
                ReadingActivity.KEY_OPEN_VERSE to intArrayOf(
                    viewAction.verseToOpen.bookIndex,
                    viewAction.verseToOpen.chapterIndex,
                    viewAction.verseToOpen.verseIndex,
                ),
                ReadingActivity.KEY_SELECT_VERSE to true,
            ),
        )
        is SearchViewModel.ViewAction.OpenBook -> navigator.navigate(
            Screen.READING, mapOf(ReadingActivity.KEY_OPEN_BOOK to viewAction.bookIndex))
    }

    override fun onViewStateUpdated(viewState: SearchViewModel.ViewState): Unit = with(viewBinding) {
        if (viewState.loading) {
            loadingSpinner.fadeIn()
            searchResult.isVisible = false
        } else {
            if (viewState.instantSearch) {
                searchResult.isVisible = true
            } else {
                searchResult.fadeIn()
            }

            loadingSpinner.isVisible = false
        }

        viewState.searchConfig?.let { searchConfig ->
            toolbar.setSearchConfiguration(
                searchByReference = searchConfig.searchByReference,
                includeOldTestament = searchConfig.includeOldTestament,
                includeNewTestament = searchConfig.includeNewTestament,
                includeBookmarks = searchConfig.includeBookmarks,
                includeHighlights = searchConfig.includeHighlights,
                includeNotes = searchConfig.includeNotes,
                wholeWords = searchConfig.wholeWords,
            )
        }

        adapter.submitList(viewState.items)
        if (viewState.scrollItemsToPosition >= 0) {
            searchResult.scrollToPosition(viewState.scrollItemsToPosition)
            viewModel.markItemsAsScrolled()
        }

        viewState.searchResultSummary?.let { summary ->
            toast(getString(
                if (summary.truncated) R.string.toast_search_result_truncated else R.string.toast_search_result,
                summary.count,
            ))
            viewModel.markSearchResultSummaryAsShown()
        }

        viewState.preview?.let { preview ->
            if (preview !== presentedPreview) {
                presentedPreview = preview
                preview.handle()
            }
        } ?: run { presentedPreview = null }
        viewState.error?.let { error ->
            if (error !== presentedError) {
                presentedError = error
                error.handle()
            }
        } ?: run { presentedError = null }
    }

    /** The preview dialog and error dialog are shown once per state, otherwise every state update stacks another one. */
    private var presentedPreview: Preview? = null
    private var presentedError: SearchViewModel.ViewState.Error? = null

    private fun Preview.handle() {
        val previewAdapter = PreviewAdapter(
            inflater = layoutInflater,
            executor = coroutineDispatcherProvider.default.asExecutor()
        ) { viewEvent ->
            when (viewEvent) {
                is PreviewAdapter.ViewEvent.OpenVerse -> viewModel.openVerse(viewEvent.verseToOpen)
            }
        }
        listDialog(
            title = title,
            adapter = previewAdapter,
            scrollToPosition = currentPosition,
            onDismiss = viewModel::markPreviewAsClosed,
        )
        previewAdapter.submitList(items)
    }

    private fun SearchViewModel.ViewState.Error.handle() = when (this) {
        is SearchViewModel.ViewState.Error.PreviewLoadingError -> {
            viewModel.markErrorAsShown(this)

            // Very unlikely to fail, so just falls back to open the verse.
            viewModel.openVerse(verseToPreview)
        }
        is SearchViewModel.ViewState.Error.SearchConfigUpdatingError -> {
            toast(R.string.toast_unknown_error)
            viewModel.markErrorAsShown(this)
        }
        is SearchViewModel.ViewState.Error.VerseOpeningError -> {
            dialog(
                cancelable = true,
                title = R.string.dialog_title_error,
                message = R.string.dialog_message_failed_to_select_verse,
                onPositive = { _, _ -> viewModel.openVerse(verseToOpen) },
                onDismiss = { viewModel.markErrorAsShown(this) }
            )
        }
        is SearchViewModel.ViewState.Error.VerseSearchingError -> {
            dialog(
                cancelable = false,
                title = R.string.dialog_title_error,
                message = R.string.dialog_message_failed_to_search,
                onPositive = { _, _ -> viewModel.retrySearch() },
                onNegative = { _, _ -> navigator.goBack() },
                onDismiss = { viewModel.markErrorAsShown(this) }
            )
        }
    }
}
