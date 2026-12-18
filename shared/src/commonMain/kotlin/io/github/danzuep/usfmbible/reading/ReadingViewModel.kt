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

package io.github.danzuep.usfmbible.reading

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.github.danzuep.usfmbible.core.BibleReadingManager
import io.github.danzuep.usfmbible.core.Bookmark
import io.github.danzuep.usfmbible.core.Highlight
import io.github.danzuep.usfmbible.core.Note
import io.github.danzuep.usfmbible.core.ReadingProgressManager
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.extractNotes
import io.github.danzuep.usfmbible.core.parseReference
import io.github.danzuep.usfmbible.core.SettingsManager
import io.github.danzuep.usfmbible.core.TranslationManager
import io.github.danzuep.usfmbible.core.provider.TimeProvider
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseAnnotationManager
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.infra.BaseViewModel
import io.github.danzuep.usfmbible.reading.detail.VerseTextData
import io.github.danzuep.usfmbible.reading.verse.Paragraph
import io.github.danzuep.usfmbible.reading.verse.toParagraphs
import io.github.danzuep.usfmbible.ui.TranslationInfoComparator
import io.github.danzuep.usfmbible.utils.filterIsValid
import io.github.danzuep.usfmbible.utils.filterNotEmpty
import io.github.danzuep.usfmbible.utils.firstNotEmpty

private const val INSTALLING_INDICATOR_DELAY_MILLIS = 300L

class ReadingViewModel(
    private val bibleReadingManager: BibleReadingManager,
    private val readingProgressManager: ReadingProgressManager,
    private val translationManager: TranslationManager,
    private val bookmarkManager: VerseAnnotationManager<Bookmark>,
    private val highlightManager: VerseAnnotationManager<Highlight>,
    private val noteManager: VerseAnnotationManager<Note>,
    private val settingsManager: SettingsManager,
    private val timeProvider: TimeProvider,
) : BaseViewModel<ReadingViewModel.ViewAction, ReadingViewModel.ViewState>(
    initialViewState = ViewState(
        settings = Settings.DEFAULT,
        currentReadingStatus = null,
        error = null,
    )
) {
    data class ReferenceTarget(val verseIndex: VerseIndex, val translationToSelect: String?)

    sealed class ViewAction {
        data class ShowVerses(val translation: String, val bookIndex: Int, val chapterIndex: Int, val items: List<Paragraph>) : ViewAction()
        data class ShowVerseDetail(val verseDetail: VerseDetailViewData, val content: Int) : ViewAction()
        data class UpdateVerse(val update: VerseUpdate) : ViewAction()
        data class BookmarkSaved(val bookmarked: Boolean) : ViewAction()
        data class HighlightSaved(@Highlight.Companion.AvailableColor val color: Int) : ViewAction()
        data class NoteSaved(val note: String) : ViewAction()
    }

    data class ViewState(
        val settings: Settings,
        val currentReadingStatus: CurrentReadingStatus?,
        val error: Error?,
        val translationNames: Map<String, String> = emptyMap(),
        val installingTranslation: Boolean = false,
    ) {
        data class CurrentReadingStatus(
            val currentTranslation: String,
            val parallelTranslations: List<String>,
            val currentVerseIndex: VerseIndex,
            val bookNames: List<String>,
        )

        sealed class Error {
            object NoTranslationDownloadedError : Error()
            data class TranslationSelectionError(val translationToSelect: String) : Error()
            data class ChapterSelectionError(val bookIndex: Int, val chapterIndex: Int) : Error()
            data class VerseSelectionError(val verseToSelect: VerseIndex) : Error()
            data class VersesLoadingError(val bookIndex: Int, val chapterIndex: Int) : Error()
            data class VerseDetailLoadingError(val verseIndex: VerseIndex, val content: Int) : Error()
            object BookmarkSavingError : Error()
            object HighlightSavingError : Error()
            object NoteSavingError : Error()
        }
    }

    init {
        settingsManager.settings()
            .onEach { settings -> updateViewState { it.copy(settings = settings) } }
            .launchIn(viewModelScope)

        translationManager.downloadedTranslations()
            .onEach { translations ->
                updateViewState { it.copy(translationNames = translations.associate { t -> t.shortName to t.name }) }
            }
            .launchIn(viewModelScope)

        combine(
            bibleReadingManager.currentTranslation().filterNotEmpty(),
            bibleReadingManager.parallelTranslations(),
            bibleReadingManager.currentVerseIndex().filterIsValid(),
        ) { currentTranslation, parallelTranslations, currentVerseIndex ->
            val bookNames = try {
                bibleReadingManager.readBookNames(currentTranslation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.withTag(tag).e(e) { "Failed to read book names of $currentTranslation" }
                emptyList()
            }
            val currentReadingStatus = ViewState.CurrentReadingStatus(
                currentTranslation = currentTranslation,
                parallelTranslations = parallelTranslations,
                currentVerseIndex = currentVerseIndex,
                bookNames = bookNames,
            )
            updateViewState { it.copy(currentReadingStatus = currentReadingStatus) }
        }.launchIn(viewModelScope)
    }

    fun markErrorAsShown(error: ViewState.Error) {
        updateViewState { current -> if (current.error == error) current.copy(error = null) else null }
    }

    private fun showError(error: ViewState.Error, e: Throwable, message: String) {
        Logger.withTag(tag).e(e) { message }
        updateViewState { it.copy(error = error) }
    }

    fun checkDownloadedTranslation() {
        viewModelScope.launch {
            val downloaded = withTimeoutOrNull(INSTALLING_INDICATOR_DELAY_MILLIS) { translationManager.downloadedTranslations().first() }
                ?: run {
                    updateViewState { it.copy(installingTranslation = true) }
                    try {
                        translationManager.downloadedTranslations().first()
                    } finally {
                        updateViewState { it.copy(installingTranslation = false) }
                    }
                }
            if (downloaded.isNotEmpty()) return@launch
            updateViewState { it.copy(error = ViewState.Error.NoTranslationDownloadedError) }
        }
    }

    fun selectTranslation(translationToSelect: String) {
        viewModelScope.launch {
            runCatching {
                bibleReadingManager.saveCurrentTranslation(translationToSelect)
                try {
                    bibleReadingManager.removeParallelTranslation(translationToSelect)
                } catch (e: Exception) {
                    Logger.withTag(tag).e(e) { "Failed to remove the selected translation from parallel" }
                }
            }.onFailure { e ->
                showError(ViewState.Error.TranslationSelectionError(translationToSelect), e, "Failed to select translation")
            }
        }
    }

    suspend fun currentVerseIndex(): VerseIndex = bibleReadingManager.currentVerseIndex().first { it.isValid() }

    fun openBook(bookIndex: Int) {
        viewModelScope.launch {
            bibleReadingManager.currentVerseIndex().first()
            selectChapter(bookIndex, 0)
        }
    }

    suspend fun resolveReference(reference: String, version: String? = null): ReferenceTarget? {
        val requested = version?.let { v ->
            translationManager.downloadedTranslations().first().firstOrNull { it.shortName.equals(v, ignoreCase = true) }?.shortName
        }
        val translation = requested ?: bibleReadingManager.currentTranslation().firstNotEmpty()
        val parsed = parseReference(
            reference, bibleReadingManager.readBookNames(translation), bibleReadingManager.readBookShortNames(translation)
        ) ?: return null
        val verseIndex = VerseIndex(parsed.bookIndex, parsed.chapterIndex, parsed.verseIndexes?.first ?: 0)
        if (!verseIndex.isValid()) return null
        bibleReadingManager.currentVerseIndex().first()
        return ReferenceTarget(verseIndex, requested)
    }

    suspend fun openReference(target: ReferenceTarget) {
        try {
            target.translationToSelect?.let { bibleReadingManager.saveCurrentTranslation(it) }
            bibleReadingManager.saveCurrentVerseIndex(target.verseIndex)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showError(ViewState.Error.VerseSelectionError(target.verseIndex), e, "Failed to open reference")
        }
    }

    fun selectChapter(bookIndex: Int, chapterIndex: Int) {
        viewModelScope.launch {
            runCatching {
                bibleReadingManager.saveCurrentVerseIndex(VerseIndex(bookIndex, chapterIndex, 0))
            }.onFailure { e ->
                showError(ViewState.Error.ChapterSelectionError(bookIndex, chapterIndex), e, "Failed to select chapter")
            }
        }
    }

    fun selectVerse(verseIndex: VerseIndex) {
        viewModelScope.launch {
            runCatching {
                bibleReadingManager.saveCurrentVerseIndex(verseIndex)
            }.onFailure { e ->
                showError(ViewState.Error.VerseSelectionError(verseIndex), e, "Failed to select verse index")
            }
        }
    }

    fun beginMenuBrowsing() = bibleReadingManager.beginMenuBrowsing()

    fun endMenuBrowsing() {
        viewModelScope.launch { bibleReadingManager.endMenuBrowsing() }
    }

    fun recordUserSelectedVerse(verseIndex: VerseIndex) {
        viewModelScope.launch { bibleReadingManager.recordUserSelectedVerse(verseIndex) }
    }

    fun updateCurrentVerse(verseIndex: VerseIndex) {
        viewModelScope.launch {
            runCatching { bibleReadingManager.saveCurrentVerseIndex(verseIndex) }
                .onFailure { e -> Logger.withTag(tag).e(e) { "Failed to update current verse index" } }
        }
    }

    suspend fun bookName(translationShortName: String, bookIndex: Int): String =
        bibleReadingManager.readBookNames(translationShortName)[bookIndex]

    suspend fun versesInRange(start: VerseIndex, endVerse: Int): List<Verse> {
        val translation = bibleReadingManager.currentTranslation().firstNotEmpty()
        return bibleReadingManager.readStructuredVerses(translation, start.bookIndex, start.chapterIndex)
            .filter { it.verseIndex.verseIndex in start.verseIndex..endVerse && it.text.text.isNotEmpty() }
    }

    suspend fun speechChapter(bookIndex: Int, chapterIndex: Int): SpeechChapter {
        val translation = bibleReadingManager.currentTranslation().firstNotEmpty()
        val language = translationManager.downloadedTranslations().first().firstOrNull { it.shortName == translation }?.language.orEmpty()
        val verses = bibleReadingManager.readVerses(translation, bookIndex, chapterIndex).filter { it.text.text.isNotBlank() }
        return SpeechChapter(language, verses)
    }

    class SpeechChapter(val language: String, val verses: List<Verse>)

    fun loadVerses(bookIndex: Int, chapterIndex: Int) {
        viewModelScope.launch {
            runCatching {
                var translation = ""
                val items = coroutineScope {
                    val highlights = async { highlightManager.read(bookIndex, chapterIndex) }
                    val bookmarks = async { bookmarkManager.read(bookIndex, chapterIndex) }
                    val notes = async { noteManager.read(bookIndex, chapterIndex) }

                    val currentTranslation = bibleReadingManager.currentTranslation().firstNotEmpty()
                    translation = currentTranslation
                    val verses = bibleReadingManager.readStructuredVerses(currentTranslation, bookIndex, chapterIndex)
                    verses.toParagraphs(bookmarks.await(), highlights.await(), notes.await())
                }
                emitViewAction(ViewAction.ShowVerses(translation, bookIndex, chapterIndex, items))
            }.onFailure { e ->
                showError(ViewState.Error.VersesLoadingError(bookIndex, chapterIndex), e, "Failed to load verses")
            }
        }
    }

    fun loadVerseDetail(verseIndex: VerseIndex, content: Int) {
        viewModelScope.launch {
            runCatching {
                val verseDetail = readVerseDetail(verseIndex)
                emitViewAction(ViewAction.ShowVerseDetail(verseDetail, content))
                emitViewAction(ViewAction.UpdateVerse(VerseUpdate(verseIndex, VerseUpdate.VERSE_SELECTED)))
            }.onFailure { e ->
                showError(ViewState.Error.VerseDetailLoadingError(verseIndex, content), e, "Failed to load verse detail")
            }
        }
    }

    fun reorderTranslations(translationShortNames: List<String>) {
        viewModelScope.launch {
            runCatching { bibleReadingManager.reorderTranslations(translationShortNames) }
                .onFailure { e -> Logger.withTag(tag).e(e) { "Failed to reorder translations" } }
        }
    }

    private suspend fun readVerseDetail(verseIndex: VerseIndex): VerseDetailViewData = coroutineScope {
        val bookmarked = async { bookmarkManager.read(verseIndex).isValid() }
        val highlightColor = async { highlightManager.read(verseIndex).takeIf { it.isValid() }?.color ?: Highlight.COLOR_NONE }
        val note = async { noteManager.read(verseIndex).takeIf { it.isValid() }?.note ?: "" }

        val currentTranslation = bibleReadingManager.currentTranslation().firstNotEmpty()
        val downloadedTranslations = translationManager.downloadedTranslations().first()
        val currentTranslationInfo = downloadedTranslations.firstOrNull { it.shortName == currentTranslation }
        val downloadedShortNames = downloadedTranslations.map { it.shortName }.toSet()
        val selectedParallelTranslations = bibleReadingManager.parallelTranslations().first()
            .filter { it != currentTranslation && it in downloadedShortNames }
            .distinct()
        val parallelTranslations = selectedParallelTranslations + downloadedTranslations
            .filter { it.shortName != currentTranslation && it.shortName !in selectedParallelTranslations }
            .sortedWith(TranslationInfoComparator(TranslationInfoComparator.SORT_ORDER_LANGUAGE_THEN_SHORT_NAME))
            .map { it.shortName }
        val isReorderable = selectedParallelTranslations.isNotEmpty()
        val verses = bibleReadingManager.readVerses(currentTranslation, parallelTranslations,
            verseIndex.bookIndex, verseIndex.chapterIndex)

        var start: VerseIndex? = null
        for (verse in verses) {
            if (verse.text.text.isNotEmpty()) start = verse.verseIndex
            if (verse.verseIndex.verseIndex >= verseIndex.verseIndex) break
        }

        val verseIterator = verses.iterator()
        var verse: Verse? = null
        while (verseIterator.hasNext()) {
            val current = verseIterator.next()
            if (current.verseIndex == start) {
                verse = current
                break
            }
        }
        if (verse == null) throw IllegalStateException("Failed to find verse '$verseIndex' for translation '$currentTranslation'")

        val primaryIndex = verse.verseIndex
        val primaryText = bibleReadingManager.readStructuredVerses(currentTranslation, verseIndex.bookIndex, verseIndex.chapterIndex)
            .firstOrNull { it.verseIndex == primaryIndex }?.text?.text ?: ""
        val verseNotes = primaryText.extractNotes()

        val parallel = Array(parallelTranslations.size) { StringBuilder() }
        val parallelBuilder: (index: Int, Verse.Text) -> Unit = { index, text ->
            with(parallel[index]) {
                if (isNotEmpty()) append(' ')
                append(text.text)
            }
        }
        verse.parallel.forEachIndexed(parallelBuilder)

        var followingEmptyVerseCount = 0
        while (verseIterator.hasNext()) {
            val current = verseIterator.next()
            if (current.text.text.isNotEmpty()) break
            current.parallel.forEachIndexed(parallelBuilder)
            followingEmptyVerseCount++
        }

        val verseTextItems = ArrayList<VerseTextData>(parallelTranslations.size + 1)
        verseTextItems.add(VerseTextData(
            verseIndex = verseIndex,
            followingEmptyVerseCount = followingEmptyVerseCount,
            verseText = verse.text,
            bookName = bibleReadingManager.readBookShortNames(verse.text.translationShortName)[verse.verseIndex.bookIndex],
            isReorderable = isReorderable,
        ))
        parallelTranslations.forEachIndexed { index, translation ->
            verseTextItems.add(VerseTextData(
                verseIndex = verseIndex,
                followingEmptyVerseCount = followingEmptyVerseCount,
                verseText = Verse.Text(translation, parallel[index].toString()),
                bookName = bibleReadingManager.readBookShortNames(translation)[verse.verseIndex.bookIndex],
                isReorderable = index < selectedParallelTranslations.size && isReorderable,
            ))
        }

        VerseDetailViewData(
            verseIndex = verseIndex,
            verseTextItems = verseTextItems,
            bookmarked = bookmarked.await(),
            highlightColor = highlightColor.await(),
            note = note.await(),
            footnotes = verseNotes.filter { !it.isCrossReference }.map { it.text },
            crossReferences = verseNotes.filter { it.isCrossReference }.map { it.text },
            translationName = currentTranslationInfo?.name,
            translationShortName = currentTranslationInfo?.shortName,
            translationLanguage = currentTranslationInfo?.language,
            downloadedTranslationCount = downloadedTranslations.size,
            bookNames = bibleReadingManager.readBookNames(verse.text.translationShortName),
        )
    }

    fun updateVerse(update: VerseUpdate) {
        emitViewAction(ViewAction.UpdateVerse(update))
    }

    fun toggleBookmarks(verseIndexes: List<VerseIndex>) {
        viewModelScope.launch {
            val allBookmarked = runCatching { verseIndexes.all { bookmarkManager.read(it).isValid() } }.getOrDefault(false)
            verseIndexes.forEach { saveBookmark(it, !allBookmarked) }
        }
    }

    fun saveBookmark(verseIndex: VerseIndex, toBeBookmarked: Boolean) {
        viewModelScope.launch {
            runCatching {
                if (toBeBookmarked) {
                    bookmarkManager.save(Bookmark(verseIndex, timeProvider.currentTimeMillis))
                    emitViewAction(ViewAction.UpdateVerse(VerseUpdate(verseIndex, VerseUpdate.BOOKMARK_ADDED)))
                } else {
                    bookmarkManager.remove(verseIndex)
                    emitViewAction(ViewAction.UpdateVerse(VerseUpdate(verseIndex, VerseUpdate.BOOKMARK_REMOVED)))
                }
                emitViewAction(ViewAction.BookmarkSaved(toBeBookmarked))
            }.onFailure { e -> showError(ViewState.Error.BookmarkSavingError, e, "Failed to update bookmark") }
        }
    }

    fun saveHighlight(verseIndex: VerseIndex, @Highlight.Companion.AvailableColor color: Int) {
        viewModelScope.launch {
            runCatching {
                if (color == Highlight.COLOR_NONE) {
                    highlightManager.remove(verseIndex)
                } else {
                    highlightManager.save(Highlight(verseIndex, color, timeProvider.currentTimeMillis))
                }
                emitViewAction(ViewAction.UpdateVerse(VerseUpdate(verseIndex, VerseUpdate.HIGHLIGHT_UPDATED, color)))
                emitViewAction(ViewAction.HighlightSaved(color))
            }.onFailure { e -> showError(ViewState.Error.HighlightSavingError, e, "Failed to update highlight") }
        }
    }

    fun saveNote(verseIndex: VerseIndex, note: String) {
        viewModelScope.launch {
            runCatching {
                if (note.isEmpty()) {
                    noteManager.remove(verseIndex)
                    emitViewAction(ViewAction.UpdateVerse(VerseUpdate(verseIndex, VerseUpdate.NOTE_REMOVED)))
                } else {
                    noteManager.save(Note(verseIndex, note, timeProvider.currentTimeMillis))
                    emitViewAction(ViewAction.UpdateVerse(VerseUpdate(verseIndex, VerseUpdate.NOTE_ADDED)))
                }
                emitViewAction(ViewAction.NoteSaved(note))
            }.onFailure { e -> showError(ViewState.Error.NoteSavingError, e, "Failed to update note") }
        }
    }

    fun startTrackingReadingProgress() {
        readingProgressManager.startTracking()
    }

    fun stopTrackingReadingProgress() {
        readingProgressManager.stopTracking()
    }
}