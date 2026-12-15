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
import app.cash.sqldelight.db.QueryResult
import co.touchlab.kermit.Logger

/** Owns the optional SQLite-specific FTS5 schema and its per-translation readiness state. */
internal class SqlDelightFts5Index(
    private val queries: BibleQueries,
    private val driver: SqlDriver,
) {
    private companion object {
        const val TAG = "SqlDelightFts5Index"
    }

    private val readyThisSession = mutableSetOf<String>()
    private var unsupported = false

    fun markDirty(translationShortName: String) {
        readyThisSession.remove(translationShortName)
        queries.saveSearchIndexStatus(translationShortName, false)
    }

    fun ensureReady(translationShortName: String): Boolean {
        if (unsupported) return false
        return try {
            createSchema()
            val ready = queries.selectSearchIndexStatus(translationShortName).executeAsOneOrNull() ?: false
            if (!ready || translationShortName !in readyThisSession) {
                driver.execute(null, "INSERT INTO verses_fts(verses_fts) VALUES('rebuild')", 0)
                queries.saveSearchIndexStatus(translationShortName, true)
            }
            readyThisSession += translationShortName
            true
        } catch (error: Exception) {
            if (error.isExpectedUnsupportedFts()) {
                unsupported = true
                queries.saveSearchIndexStatus(translationShortName, false)
                false
            } else {
                Logger.withTag(TAG).e(error) { "FTS index initialization failed; falling back to canonical verse search" }
                recover(translationShortName)
            }
        }
    }

    fun searchCandidates(
        translationShortName: String,
        keywords: List<String>,
        includeOldTestament: Boolean,
        includeNewTestament: Boolean,
        oldTestamentCount: Int,
        canonBookCount: Int,
    ): List<Verses>? {
        if (unsupported || keywords.none { it.hasLiteralTrigram() }) return null
        if (!ensureReady(translationShortName)) return null
        return try {
            runSearchQuery(
                translationShortName, keywords, includeOldTestament, includeNewTestament,
                oldTestamentCount, canonBookCount,
            )
        } catch (error: Exception) {
            if (error.isExpectedUnsupportedFts()) {
                unsupported = true
                queries.saveSearchIndexStatus(translationShortName, false)
                null
            } else {
                Logger.withTag(TAG).e(error) { "FTS search failed; falling back to canonical verse search" }
                if (!recover(translationShortName)) {
                    null
                } else {
                    try {
                        runSearchQuery(
                            translationShortName, keywords, includeOldTestament, includeNewTestament,
                            oldTestamentCount, canonBookCount,
                        )
                    } catch (retryError: Exception) {
                        if (retryError.isExpectedUnsupportedFts()) {
                            unsupported = true
                            queries.saveSearchIndexStatus(translationShortName, false)
                            null
                        } else {
                            Logger.withTag(TAG).e(retryError) { "FTS retry failed; falling back to canonical verse search" }
                            recover(translationShortName)
                            null
                        }
                    }
                }
            }
        }
    }

    private fun runSearchQuery(
        translationShortName: String,
        keywords: List<String>,
        includeOldTestament: Boolean,
        includeNewTestament: Boolean,
        oldTestamentCount: Int,
        canonBookCount: Int,
    ): List<Verses> {
        val keywordClauses = keywords.joinToString(" AND ") { "verses_fts.searchableText LIKE ?" }
        val sql = """
            SELECT v.id, v.translationShortName, v.bookIndex, v.chapterIndex, v.verseIndex, v.rawText, v.searchableText
            FROM verses_fts
            JOIN verses AS v ON v.id = verses_fts.rowid
            WHERE v.translationShortName = ?
              AND ($keywordClauses)
              AND ((? = 1 AND v.bookIndex < ?)
                OR (? = 1 AND v.bookIndex >= ? AND v.bookIndex < ?))
            ORDER BY v.bookIndex, v.chapterIndex, v.verseIndex
        """.trimIndent()
        val parameters = keywords.size + 6
        return driver.executeQuery(null, sql, { cursor ->
            val rows = ArrayList<Verses>()
            while (cursor.next().value) {
                rows += Verses(
                    cursor.getLong(0)!!,
                    cursor.getString(1)!!,
                    cursor.getLong(2)!!,
                    cursor.getLong(3)!!,
                    cursor.getLong(4)!!,
                    cursor.getString(5)!!,
                    cursor.getString(6)!!,
                )
            }
            QueryResult.Value(rows)
        }, parameters) {
            bindString(0, translationShortName)
            keywords.forEachIndexed { index, keyword -> bindString(index + 1, "%$keyword%") }
            var index = keywords.size + 1
            bindLong(index++, if (includeOldTestament) 1L else 0L)
            bindLong(index++, oldTestamentCount.toLong())
            bindLong(index++, if (includeNewTestament) 1L else 0L)
            bindLong(index++, oldTestamentCount.toLong())
            bindLong(index, canonBookCount.toLong())
        }.value
    }

    private fun createSchema() {
        driver.execute(
            null,
            "CREATE VIRTUAL TABLE IF NOT EXISTS verses_fts USING fts5(searchableText, content='verses', content_rowid='id', tokenize='trigram')",
            0,
        )
        driver.execute(
            null,
            """CREATE TRIGGER IF NOT EXISTS verses_fts_insert AFTER INSERT ON verses BEGIN
                INSERT INTO verses_fts(rowid, searchableText) VALUES (new.id, new.searchableText);
                END""".trimIndent(),
            0,
        )
        driver.execute(
            null,
            """CREATE TRIGGER IF NOT EXISTS verses_fts_delete AFTER DELETE ON verses BEGIN
                INSERT INTO verses_fts(verses_fts, rowid, searchableText) VALUES ('delete', old.id, old.searchableText);
                END""".trimIndent(),
            0,
        )
        driver.execute(
            null,
            """CREATE TRIGGER IF NOT EXISTS verses_fts_update AFTER UPDATE ON verses BEGIN
                INSERT INTO verses_fts(verses_fts, rowid, searchableText) VALUES ('delete', old.id, old.searchableText);
                INSERT INTO verses_fts(rowid, searchableText) VALUES (new.id, new.searchableText);
                END""".trimIndent(),
            0,
        )
    }

    private fun recover(translationShortName: String): Boolean {
        try {
            driver.execute(null, "DROP TRIGGER IF EXISTS verses_fts_insert", 0)
            driver.execute(null, "DROP TRIGGER IF EXISTS verses_fts_delete", 0)
            driver.execute(null, "DROP TRIGGER IF EXISTS verses_fts_update", 0)
            driver.execute(null, "DROP TABLE IF EXISTS verses_fts", 0)
            createSchema()
            driver.execute(null, "INSERT INTO verses_fts(verses_fts) VALUES('rebuild')", 0)
            queries.saveSearchIndexStatus(translationShortName, true)
            readyThisSession += translationShortName
            return true
        } catch (recoveryError: Exception) {
            if (recoveryError.isExpectedUnsupportedFts()) {
                unsupported = true
                queries.saveSearchIndexStatus(translationShortName, false)
                return false
            }
            Logger.withTag(TAG).e(recoveryError) { "Unable to rebuild FTS index; canonical verse search remains available" }
            queries.saveSearchIndexStatus(translationShortName, false)
            return false
        }
    }

    private fun Exception.isExpectedUnsupportedFts(): Boolean {
        val message = message.orEmpty().lowercase()
        return (message.contains("no such module") && message.contains("fts5"))
            || (message.contains("no such tokenizer") && message.contains("trigram"))
            || (message.contains("fts5") && message.contains("not available"))
            || (message.contains("unsupported tokenizer") && message.contains("trigram"))
    }

    private fun String.hasLiteralTrigram(): Boolean {
        var consecutive = 0
        for (character in this) {
            if (character == '%' || character == '_') {
                consecutive = 0
            } else if (!character.isLowSurrogate()) {
                consecutive++
                if (consecutive >= 3) return true
            }
        }
        return false
    }
}
