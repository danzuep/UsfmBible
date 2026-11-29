package io.github.danzuep.usfmbible.reading.detail

import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex

data class VerseTextData(
    val verseIndex: VerseIndex,
    val followingEmptyVerseCount: Int,
    val verseText: Verse.Text,
    val bookName: String,
    val isReorderable: Boolean = false,
)