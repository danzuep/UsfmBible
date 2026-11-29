package io.github.danzuep.usfmbible.search

import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.VerseIndex

sealed class SearchItem {
    fun hasSameIdentityAs(other: SearchItem): Boolean = when {
        this is Header && other is Header -> text == other.text
        this is BookLink && other is BookLink -> bookIndex == other.bookIndex
        this is Note && other is Note -> verseIndex == other.verseIndex
        this is Verse && other is Verse -> verseIndex == other.verseIndex
        else -> false
    }

    data class Header(
        val settings: Settings,
        val text: String,
    ) : SearchItem()

    data class BookLink(
        val settings: Settings,
        val bookIndex: Int,
        val bookName: String,
    ) : SearchItem()

    data class Note(
        val settings: Settings,
        val verseIndex: VerseIndex,
        val bookShortName: String,
        val verseText: String,
        val query: String,
        val note: String,
    ) : SearchItem()

    data class Verse(
        val settings: Settings,
        val verseIndex: VerseIndex,
        val bookShortName: String,
        val verseText: String,
        val query: String,
        val highlightColor: Int,
    ) : SearchItem()
}