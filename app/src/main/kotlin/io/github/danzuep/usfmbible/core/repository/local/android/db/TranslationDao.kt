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

import kotlinx.coroutines.runBlocking
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.VerseSearchQuery
import io.github.danzuep.usfmbible.core.repository.local.db.SqlDelightStorage

/** Compatibility entry points backed by the common storage implementation. */
class TranslationDao(private val storage: SqlDelightStorage) {
    fun read(translationShortName: String, bookIndex: Int, chapterIndex: Int): List<Verse> =
        runBlocking { storage.reading.readVerses(translationShortName, bookIndex, chapterIndex) }

    fun readBookIndicesWithVerses(translationShortName: String): Set<Int> =
        runBlocking { storage.reading.readBookIndicesWithVerses(translationShortName) }

    fun read(
        translationShortName: String,
        parallelTranslations: List<String>,
        bookIndex: Int,
        chapterIndex: Int,
    ): List<Verse> = runBlocking {
        storage.reading.readVerses(translationShortName, parallelTranslations, bookIndex, chapterIndex)
    }

    fun read(translationShortName: String, verseIndexes: List<VerseIndex>): Map<VerseIndex, Verse> =
        runBlocking { storage.reading.readVerses(translationShortName, verseIndexes) }

    fun search(query: VerseSearchQuery): List<Verse> = runBlocking { storage.reading.search(query) }

    fun save(translationShortName: String, verses: Map<Pair<Int, Int>, List<String>>) = runBlocking {
        val translation = storage.translations.readTranslations().firstOrNull { it.shortName == translationShortName }
            ?: TranslationInfo(translationShortName, translationShortName, "", 0L, downloaded = true)
        storage.translations.saveTranslation(translation, emptyList(), emptyList(), verses)
    }

    fun remove(translationShortName: String) = runBlocking {
        val translation = storage.translations.readTranslations().firstOrNull { it.shortName == translationShortName }
            ?: TranslationInfo(translationShortName, translationShortName, "", 0L, downloaded = false)
        storage.translations.removeTranslation(translation)
    }
}
