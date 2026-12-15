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

package io.github.danzuep.usfmbible.core.repository.local.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.VerseSearchQuery
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingStorage
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase

class AndroidReadingStorage(private val androidDatabase: AndroidDatabase) : LocalReadingStorage {
    private val storage get() = androidDatabase.storage.reading

    override suspend fun readCurrentVerseIndex(): VerseIndex = withContext(Dispatchers.IO) { storage.readCurrentVerseIndex() }

    override suspend fun saveCurrentVerseIndex(verseIndex: VerseIndex) {
        withContext(Dispatchers.IO) { storage.saveCurrentVerseIndex(verseIndex) }
    }

    override suspend fun readTimeline(): List<VerseIndex> = withContext(Dispatchers.IO) { storage.readTimeline() }

    override suspend fun saveTimeline(timeline: List<VerseIndex>) {
        withContext(Dispatchers.IO) { storage.saveTimeline(timeline) }
    }

    override suspend fun readTimelineLimit(): Int = withContext(Dispatchers.IO) { storage.readTimelineLimit() }

    override suspend fun saveTimelineLimit(limit: Int) {
        withContext(Dispatchers.IO) { storage.saveTimelineLimit(limit) }
    }

    override suspend fun readCurrentTranslation(): String = withContext(Dispatchers.IO) { storage.readCurrentTranslation() }

    override suspend fun saveCurrentTranslation(translationShortName: String) {
        withContext(Dispatchers.IO) { storage.saveCurrentTranslation(translationShortName) }
    }

    override suspend fun readParallelTranslations(): List<String> = withContext(Dispatchers.IO) { storage.readParallelTranslations() }

    override suspend fun saveParallelTranslations(parallelTranslations: List<String>) {
        withContext(Dispatchers.IO) { storage.saveParallelTranslations(parallelTranslations) }
    }

    override suspend fun readBookNames(translationShortName: String): List<String> =
        withContext(Dispatchers.IO) { storage.readBookNames(translationShortName) }

    override suspend fun readBookShortNames(translationShortName: String): List<String> =
        withContext(Dispatchers.IO) { storage.readBookShortNames(translationShortName) }

    override suspend fun readBookIndicesWithVerses(translationShortName: String): Set<Int> =
        withContext(Dispatchers.IO) { storage.readBookIndicesWithVerses(translationShortName) }

    override suspend fun readVerses(translationShortName: String, bookIndex: Int, chapterIndex: Int): List<Verse> =
        withContext(Dispatchers.IO) { storage.readVerses(translationShortName, bookIndex, chapterIndex) }

    override suspend fun readVerses(
        translationShortName: String,
        parallelTranslations: List<String>,
        bookIndex: Int,
        chapterIndex: Int,
    ): List<Verse> = withContext(Dispatchers.IO) {
        storage.readVerses(translationShortName, parallelTranslations, bookIndex, chapterIndex)
    }

    override suspend fun readVerses(translationShortName: String, verseIndexes: List<VerseIndex>): Map<VerseIndex, Verse> =
        withContext(Dispatchers.IO) { storage.readVerses(translationShortName, verseIndexes) }

    override suspend fun search(query: VerseSearchQuery): List<Verse> =
        withContext(Dispatchers.IO) { storage.search(query) }
}
