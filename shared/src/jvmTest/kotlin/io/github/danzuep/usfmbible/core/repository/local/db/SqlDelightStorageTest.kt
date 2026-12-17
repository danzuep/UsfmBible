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

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.Bookmark
import io.github.danzuep.usfmbible.core.Note
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.VerseSearchQuery
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SqlDelightStorageTest {
    @Test
    fun persistsTranslationsAnnotationsAndProgressAndSearchesStrippedText() = runBlocking {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            BibleDatabase.Schema.create(driver)
            val database = BibleDatabase(driver)
            val storage = SqlDelightStorage(database, driver)
            val translation = TranslationInfo("KJV", "King James Version", "en", 3, downloaded = false)
            storage.translations.replaceTranslations(listOf(translation))
            storage.translations.saveTranslation(
                translation,
                listOf("Genesis"),
                listOf("Gen"),
                mapOf(
                    (0 to 0) to listOf("\u2028Hidden heading\u2028The light shines."),
                    (0 to 1) to listOf("A lightning storm."),
                ),
            )

            val matches = storage.reading.search(
                VerseSearchQuery("KJV", "light", includeOldTestament = true, includeNewTestament = false, wholeWords = true),
            )
            assertEquals(listOf(VerseIndex(0, 0, 0)), matches.map { it.verseIndex })
            assertEquals("The light shines.", matches.single().text.text)
            assertEquals(true, database.bibleQueries.selectSearchIndexStatus("KJV").executeAsOneOrNull())

            val index = VerseIndex(0, 0, 0)
            storage.bookmarks.save(Bookmark(index, 100L))
            storage.notes.save(Note(index, "read this later", 101L))
            assertEquals(Bookmark(index, 100L), storage.bookmarks.read(index))
            assertEquals(listOf(Note(index, "read this later", 101L)), storage.notes.search("read later"))

            storage.progress.trackReadingProgress(0, 0, 50L, 200L)
            assertEquals(1, storage.progress.read().chapterReadingStatus.single().readCount)
        } finally {
            driver.close()
        }

    }

    @Test
    fun indexedAndLikeFallbackSearchesReturnEquivalentValidatedResults() = runBlocking {
        val indexedDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val fallbackDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            BibleDatabase.Schema.create(indexedDriver)
            BibleDatabase.Schema.create(fallbackDriver)
            val indexedDatabase = BibleDatabase(indexedDriver)
            val fallbackDatabase = BibleDatabase(fallbackDriver)
            val indexed = SqlDelightStorage(indexedDatabase, indexedDriver)
            val fallback = SqlDelightStorage(fallbackDatabase)
            val translation = TranslationInfo("KJV", "King James Version", "en", 3, true)
            val chapters = mapOf(
                (0 to 0) to listOf(
                    "\u2028Creation in a hidden heading\u2028The light begins to shine.",
                    "Lightning fills the sky.",
                ),
                (Bible.OLD_TESTAMENT_COUNT to 0) to listOf("The light shines again."),
            )
            listOf(indexed, fallback).forEach { storage ->
                storage.translations.replaceTranslations(listOf(translation))
                storage.translations.saveTranslation(
                    translation,
                    listOf("Genesis"),
                    listOf("Gen"),
                    chapters,
                )
            }
            // FTS index is built lazily on first search: status is false until then.
            assertEquals(false, indexedDatabase.bibleQueries.selectSearchIndexStatus("KJV").executeAsOneOrNull())
            assertNull(fallbackDatabase.bibleQueries.selectSearchIndexStatus("KJV").executeAsOneOrNull())

            val queries = listOf(
                VerseSearchQuery("KJV", "light", true, true, wholeWords = true),
                VerseSearchQuery("KJV", "LIGHT", true, true, wholeWords = true),
                VerseSearchQuery("KJV", "light", true, false, wholeWords = true),
                VerseSearchQuery("KJV", "ning", true, true),
                VerseSearchQuery("KJV", "li", true, true),
                VerseSearchQuery("KJV", "light begins", true, true),
                VerseSearchQuery("KJV", "light", true, true, wholeWords = true, limit = 1),
            )
            // First search builds the FTS index lazily.
            indexed.reading.search(queries.first())
            assertEquals(true, indexedDatabase.bibleQueries.selectSearchIndexStatus("KJV").executeAsOneOrNull())
            queries.forEach { query ->
                assertEquals(fallback.reading.search(query), indexed.reading.search(query), "search parity for ${query.keyword}")
            }
            assertEquals(
                listOf(VerseIndex(0, 0, 0), VerseIndex(Bible.OLD_TESTAMENT_COUNT, 0, 0)),
                indexed.reading.search(queries.last()).map { it.verseIndex },
            )
            assertEquals(
                emptyList(),
                indexed.reading.search(VerseSearchQuery("KJV", "Creation", true, true)),
            )

            indexed.translations.saveTranslation(
                translation,
                listOf("Genesis"),
                listOf("Gen"),
                mapOf((0 to 0) to listOf("A sunset approaches.")),
            )
            assertEquals(emptyList(), indexed.reading.search(VerseSearchQuery("KJV", "begins", true, true)))
            assertEquals(1, indexed.reading.search(VerseSearchQuery("KJV", "sunset", true, true)).size)
            indexed.translations.removeTranslation(translation)
            assertEquals(emptyList(), indexed.reading.search(VerseSearchQuery("KJV", "sunset", true, true)))
        } finally {
            indexedDriver.close()
            fallbackDriver.close()
        }
    }
}
