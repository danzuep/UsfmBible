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

package io.github.danzuep.usfmbible.core.repository.local.android.db

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.cash.sqldelight.db.SqlDriver
import io.github.danzuep.usfmbible.BuildConfig
import io.github.danzuep.usfmbible.core.repository.local.db.BibleDatabase
import io.github.danzuep.usfmbible.core.repository.local.db.SqlDelightStorage
import java.io.Closeable

/** Android supplies the driver; the schema and all persistence behavior live in `shared`. */
class AndroidDatabase(
    context: Context,
    name: String = DATABASE_NAME,
) : Closeable {
    companion object {
        /** A new filename intentionally resets databases created by the pre-release SQLiteOpenHelper schema. */
        const val DATABASE_NAME = "DATABASE_USFMBIBLE_KMP"
    }

    internal val context: Context = context.applicationContext
    private val isNewDatabase = !this.context.getDatabasePath(name).exists()

    val driver: SqlDriver = AndroidSqliteDriver(BibleDatabase.Schema, this.context, name)
    val database: BibleDatabase = BibleDatabase(driver)
    val storage: SqlDelightStorage = SqlDelightStorage(database, driver)
    val bookmarkDao = BookmarkDao(storage.bookmarks)
    val bookNamesDao = BookNamesDao(database)
    val highlightDao = HighlightDao(storage.highlights)
    val metadataDao = MetadataDao(database)
    val noteDao = NoteDao(storage.notes)
    val readingProgressDao = ReadingProgressDao(database)
    val translationDao = TranslationDao(storage)
    val translationInfoDao = TranslationInfoDao(database)

    init {
        if (isNewDatabase) {
            database.bibleQueries.insertMetadata(MetadataDao.KEY_CURRENT_BOOK_INDEX, BuildConfig.DEFAULT_BOOK_INDEX.toString())
        }
    }

    override fun close() {
        driver.close()
    }
}
