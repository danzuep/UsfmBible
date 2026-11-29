package io.github.danzuep.usfmbible.reading.verse

import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.reading.VerseUpdate

/** A paragraph of chapter data, independent of how the platform lays it out. */
class Paragraph(
    val heading: String?,
    val segments: List<Segment>,
    private val bookmarks: MutableSet<Int>,
    private val highlights: MutableMap<Int, Int>,
    private val notes: MutableSet<Int>,
    private val selected: MutableSet<Int> = mutableSetOf(),
    private val footnotes: Set<Int> = emptySet(),
) {
    class Segment(val verse: Verse, val text: String, val label: String?, val chapterNumber: Int? = null) {
        var endsVerse = true
    }

    val firstVerseIndex: Int get() = segments.first().verse.verseIndex.verseIndex
    val firstVerse: VerseIndex get() = segments.first().verse.verseIndex

    fun containsVerse(verseIndex: Int): Boolean = segments.any { it.verse.verseIndex.verseIndex == verseIndex }

    fun isBookmarked(verseIndex: Int): Boolean = bookmarks.contains(verseIndex)
    fun highlightColor(verseIndex: Int): Int? = highlights[verseIndex]
    fun hasNote(verseIndex: Int): Boolean = notes.contains(verseIndex)
    fun hasFootnote(verseIndex: Int): Boolean = footnotes.contains(verseIndex)
    fun isSelected(verseIndex: Int): Boolean = selected.contains(verseIndex)

    fun update(update: VerseUpdate) {
        val verseIndex = update.verseIndex.verseIndex
        when (update.operation) {
            VerseUpdate.VERSE_SELECTED -> selected.add(verseIndex)
            VerseUpdate.VERSE_DESELECTED -> selected.remove(verseIndex)
            VerseUpdate.NOTE_ADDED -> notes.add(verseIndex)
            VerseUpdate.NOTE_REMOVED -> notes.remove(verseIndex)
            VerseUpdate.BOOKMARK_ADDED -> bookmarks.add(verseIndex)
            VerseUpdate.BOOKMARK_REMOVED -> bookmarks.remove(verseIndex)
            VerseUpdate.HIGHLIGHT_UPDATED -> highlights[verseIndex] = update.data as Int
        }
    }
}