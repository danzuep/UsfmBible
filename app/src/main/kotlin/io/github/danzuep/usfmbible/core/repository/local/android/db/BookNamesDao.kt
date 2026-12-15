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

class BookNamesDao(private val database: BibleDatabase) {
    fun read(translationShortName: String): List<String> =
        database.bibleQueries.selectBookNames(translationShortName).executeAsList().map { it.bookName }

    fun readShortName(translationShortName: String): List<String> =
        database.bibleQueries.selectBookNames(translationShortName).executeAsList().map { it.bookShortName }

    fun save(translationShortName: String, bookNames: List<String>, bookShortNames: List<String>) {
        database.transaction {
            database.bibleQueries.deleteBookNames(translationShortName)
            bookNames.zip(bookShortNames).forEachIndexed { index, (name, shortName) ->
                database.bibleQueries.insertBookName(translationShortName, index.toLong(), name, shortName)
            }
        }
    }

    fun remove(translationShortName: String) {
        database.bibleQueries.deleteBookNames(translationShortName)
    }
}
