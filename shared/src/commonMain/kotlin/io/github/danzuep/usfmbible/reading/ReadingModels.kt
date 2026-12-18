package io.github.danzuep.usfmbible.reading

import io.github.danzuep.usfmbible.core.Highlight
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.reading.detail.VerseTextData

object VerseDetailContent {
    const val VERSES = 0
    const val NOTE = 1
}

class VerseDetailViewData(
    val verseIndex: VerseIndex,
    val verseTextItems: List<VerseTextData>,
    var bookmarked: Boolean,
    @Highlight.Companion.AvailableColor var highlightColor: Int,
    var note: String,
    val footnotes: List<String> = emptyList(),
    val crossReferences: List<String> = emptyList(),
    val translationName: String? = null,
    val translationShortName: String? = null,
    val translationLanguage: String? = null,
    val downloadedTranslationCount: Int = 1,
    val bookNames: List<String> = emptyList(),
) {
    val hasParallel: Boolean get() = downloadedTranslationCount > 1
    val hasParatext: Boolean get() = footnotes.isNotEmpty() || crossReferences.isNotEmpty()
        || translationName.isNotNull() || translationShortName.isNotNull()
}

class VerseUpdate(val verseIndex: VerseIndex, val operation: Int, val data: Any? = null) {
    companion object {
        const val VERSE_SELECTED = 1
        const val VERSE_DESELECTED = 2
        const val NOTE_ADDED = 3
        const val NOTE_REMOVED = 4
        const val BOOKMARK_ADDED = 5
        const val BOOKMARK_REMOVED = 6
        const val HIGHLIGHT_UPDATED = 7
    }
}

