package io.github.danzuep.usfmbible.reading.verse

import io.github.danzuep.usfmbible.core.Bookmark
import io.github.danzuep.usfmbible.core.Highlight
import io.github.danzuep.usfmbible.core.HEADING
import io.github.danzuep.usfmbible.core.Note
import io.github.danzuep.usfmbible.core.PARAGRAPH
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.hasNotes
import io.github.danzuep.usfmbible.core.removeNotes
import io.github.danzuep.usfmbible.utils.localized

private val STRUCTURE = Regex("$HEADING([^$HEADING]*)$HEADING|$PARAGRAPH")

/** Builds display paragraphs from structured verses; Android rendering is handled by the app. */
fun List<Verse>.toParagraphs(
    bookmarks: List<Bookmark>,
    highlights: List<Highlight>,
    notes: List<Note>,
): List<Paragraph> {
    val bookmarkSet = bookmarks.mapTo(mutableSetOf()) { it.verseIndex.verseIndex }
    val highlightMap = highlights.filter { it.color != Highlight.COLOR_NONE }
        .associateTo(mutableMapOf()) { it.verseIndex.verseIndex to it.color }
    val noteSet = notes.mapTo(mutableSetOf()) { it.verseIndex.verseIndex }
    val footnoteSet = filter { it.text.text.hasNotes() }.mapTo(mutableSetOf()) { it.verseIndex.verseIndex }
    val selected = mutableSetOf<Int>()

    val items = ArrayList<Paragraph>()
    var previousSegment: Paragraph.Segment? = null
    var heading: String? = null
    var segments = ArrayList<Paragraph.Segment>()
    fun flush() {
        if (segments.isNotEmpty()) {
            items.add(Paragraph(heading, segments, bookmarkSet, highlightMap, noteSet, selected, footnoteSet))
            heading = null
            segments = ArrayList()
        }
    }

    forEachIndexed { index, verse ->
        val text = verse.text.text
        if (text.isEmpty()) return@forEachIndexed

        var followingEmptyVerseCount = 0
        while (index + followingEmptyVerseCount + 1 < size
            && this[index + followingEmptyVerseCount + 1].text.text.isEmpty()) {
            followingEmptyVerseCount++
        }
        if (index + followingEmptyVerseCount + 1 >= size) followingEmptyVerseCount = 0

        val verseNumber = verse.verseIndex.verseIndex + 1
        var label: String? = if (followingEmptyVerseCount > 0) {
            "${verseNumber.localized()}-${(verseNumber + followingEmptyVerseCount).localized()}"
        } else {
            verseNumber.localized()
        }

        fun addSegment(part: String) {
            val trimmed = (if (segments.isEmpty()) part.trimStart('\n') else part).removeNotes()
            if (trimmed.isNotBlank()) {
                val chapterNumber = if (label != null && verseNumber == 1) verse.verseIndex.chapterIndex + 1 else null
                val segment = Paragraph.Segment(verse, trimmed.trimEnd(), label, chapterNumber)
                if (previousSegment?.verse === verse) previousSegment?.endsVerse = false
                previousSegment = segment
                segments.add(segment)
                label = null
            }
        }

        var cursor = 0
        for (match in STRUCTURE.findAll(text)) {
            addSegment(text.substring(cursor, match.range.first))
            flush()
            if (match.value.first() == HEADING) heading = match.groupValues[1]
            cursor = match.range.last + 1
        }
        addSegment(text.substring(cursor))
    }
    flush()
    return items
}