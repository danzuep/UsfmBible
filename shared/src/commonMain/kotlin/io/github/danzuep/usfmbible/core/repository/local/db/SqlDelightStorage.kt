/*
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

package io.github.danzuep.usfmbible.core.repository.local.db

import app.cash.sqldelight.db.SqlDriver
import io.github.danzuep.usfmbible.core.Bookmark
import io.github.danzuep.usfmbible.core.Highlight
import io.github.danzuep.usfmbible.core.Note
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingProgressStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalSettingsStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalTranslationStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalVerseAnnotationStorage

/**
 * SQLDelight-backed storage adapters. Drivers remain platform supplied; pass the same driver used to create
 * [database] to enable the optional FTS5 trigram index.
 */
class SqlDelightStorage(
    database: BibleDatabase,
    driver: SqlDriver? = null,
) {
    private val ftsIndex = driver?.let { SqlDelightFts5Index(database.bibleQueries, it) }

    val reading: LocalReadingStorage = SqlDelightReadingStorage(database.bibleQueries, ftsIndex)
    val translations: LocalTranslationStorage = SqlDelightTranslationStorage(database, ftsIndex)
    val settings: LocalSettingsStorage = SqlDelightSettingsStorage(database.bibleQueries)
    val progress: LocalReadingProgressStorage = SqlDelightReadingProgressStorage(database)
    val bookmarks: LocalVerseAnnotationStorage<Bookmark> = SqlDelightBookmarkStorage(database)
    val highlights: LocalVerseAnnotationStorage<Highlight> = SqlDelightHighlightStorage(database)
    val notes: LocalVerseAnnotationStorage<Note> = SqlDelightNoteStorage(database)

    /** Builds (or rebuilds) the FTS5 index for a translation so it's ready for search. */
    public fun buildFtsIndex(translationShortName: String) {
        ftsIndex?.ensureReady(translationShortName)
    }
}

/** Source-compatible name for callers that prefer to include "Local" in the composition-root name. */
typealias SqlDelightLocalStorage = SqlDelightStorage
