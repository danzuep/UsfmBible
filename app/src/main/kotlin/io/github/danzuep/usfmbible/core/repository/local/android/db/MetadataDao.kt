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

package io.github.danzuep.usfmbible.core.repository.local.android.db

import io.github.danzuep.usfmbible.core.repository.local.db.BibleDatabase

class MetadataDao(private val database: BibleDatabase) {
    companion object {
        const val KEY_CURRENT_TRANSLATION = "currentTranslation"
        const val KEY_PARALLEL_TRANSLATIONS = "parallelTranslations"
        const val KEY_CURRENT_BOOK_INDEX = "currentBookIndex"
        const val KEY_CURRENT_CHAPTER_INDEX = "currentChapterIndex"
        const val KEY_CURRENT_VERSE_INDEX = "currentVerseIndex"
        const val KEY_CONTINUOUS_READING_DAYS = "continuousReadingDays"
        const val KEY_LAST_READING_TIMESTAMP = "lastReadingTimestamp"
        const val KEY_FONT_SIZE_SCALE = "fontSizeScale"
        const val KEY_SCREEN_ON = "screenOn"
        const val KEY_NIGHT_MODE = "nightMode"
        const val KEY_SIMPLE_READING_MODE_ON = "simpleReadingModeOn"
        const val KEY_SHOW_SEARCH_BUTTON = "showSearchButton"
        const val KEY_DEFAULT_HIGHLIGHT_COLOR = "defaultHighlightColor"
        const val KEY_RUBY_ON = "rubyOn"
        const val KEY_DATA_POLICY = "dataPolicy"
        const val KEY_TRANSLATION_LIST_REFRESH_TIMESTAMP = "translationListRefreshTimestamp"
        const val KEY_DOWNLOAD_LINKS = "downloadLinks"
        const val KEY_BOOKMARKS_SORT_ORDER = "bookmarksSortOrder"
        const val KEY_HIGHLIGHTS_SORT_ORDER = "highlightsSortOrder"
        const val KEY_NOTES_SORT_ORDER = "notesSortOrder"
        const val KEY_READING_TIMELINE = "readingTimeline"
        const val KEY_READING_TIMELINE_LIMIT = "readingTimelineLimit"
    }

    fun read(key: String, defaultValue: String): String =
        database.bibleQueries.selectMetadata(key).executeAsOneOrNull() ?: defaultValue

    fun read(keys: List<Pair<String, String>>): Map<String, String> = buildMap {
        keys.forEach { (key, defaultValue) -> put(key, read(key, defaultValue)) }
    }

    fun save(key: String, value: String) {
        database.bibleQueries.insertMetadata(key, value)
    }

    fun save(entries: List<Pair<String, String>>) {
        database.transaction {
            entries.forEach { (key, value) -> database.bibleQueries.insertMetadata(key, value) }
        }
    }
}
