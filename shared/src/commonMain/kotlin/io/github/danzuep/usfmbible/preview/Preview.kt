package io.github.danzuep.usfmbible.preview

import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex

data class Preview(val title: String, val items: List<PreviewItem>, val currentPosition: Int)

sealed class PreviewItem {
    data class Verse(
        val settings: Settings,
        val verseIndex: VerseIndex,
        val verseText: String,
        val followingEmptyVerseCount: Int,
    ) : PreviewItem()

    data class VerseWithQuery(
        val settings: Settings,
        val verseIndex: VerseIndex,
        val verseText: String,
        val query: String,
        val followingEmptyVerseCount: Int,
    ) : PreviewItem()
}

fun buildPreviewVerseItems(settings: Settings, verses: List<Verse>): List<PreviewItem> = verses.mapVerseItems { verse, emptyCount ->
    PreviewItem.Verse(settings, verse.verseIndex, verse.text.text, emptyCount)
}

fun buildPreviewVerseWithQueryItems(settings: Settings, query: String, verses: List<Verse>): List<PreviewItem> =
    verses.mapVerseItems { verse, emptyCount ->
    PreviewItem.VerseWithQuery(settings, verse.verseIndex, verse.text.text, query, emptyCount)
}

private inline fun List<Verse>.mapVerseItems(createItem: (Verse, Int) -> PreviewItem): List<PreviewItem> {
    val items = ArrayList<PreviewItem>(size)
    val verseIterator = iterator()
    var verse: Verse? = null
    while (verse != null || verseIterator.hasNext()) {
        verse = verse ?: verseIterator.next()
        val (nextVerse, followingEmptyVerseCount) = verseIterator.nextNonEmpty(verse)
        items.add(createItem(verse, followingEmptyVerseCount))
        verse = nextVerse
    }
    return items
}

private fun Iterator<Verse>.nextNonEmpty(current: Verse): Pair<Verse?, Int> {
    var nextVerse: Verse? = null
    while (hasNext()) {
        nextVerse = next()
        if (nextVerse.text.text.isEmpty()) nextVerse = null else break
    }
    val followingEmptyVerseCount = nextVerse
        ?.let { it.verseIndex.verseIndex - 1 - current.verseIndex.verseIndex }
        ?: 0
    return nextVerse to followingEmptyVerseCount
}