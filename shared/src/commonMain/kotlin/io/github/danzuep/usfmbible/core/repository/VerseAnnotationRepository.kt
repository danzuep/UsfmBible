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

package io.github.danzuep.usfmbible.core.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import io.github.danzuep.usfmbible.core.Constants
import io.github.danzuep.usfmbible.core.VerseAnnotation
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.repository.local.LocalVerseAnnotationStorage
import co.touchlab.kermit.Logger

interface VerseAnnotationRepositoryOperations<T : VerseAnnotation> {
    val sortOrder: Flow<Int>

    suspend fun saveSortOrder(sortOrder: Int)
    suspend fun read(sortOrder: Int): List<T>
    suspend fun read(bookIndex: Int, chapterIndex: Int): List<T>
    suspend fun read(verseIndex: VerseIndex): T
    suspend fun search(query: String): List<T>
    suspend fun save(verseAnnotation: T)
    suspend fun save(verseAnnotations: List<T>)
    suspend fun remove(verseIndex: VerseIndex)
}

class VerseAnnotationRepository<T : VerseAnnotation>(
        private val localVerseAnnotationStorage: LocalVerseAnnotationStorage<T>,
        appScope: CoroutineScope
) : VerseAnnotationRepositoryOperations<T> {
    companion object {
        private val TAG = "VerseAnnotationRepository"
    }

    private val _sortOrder = MutableStateFlow<Int?>(null)
    override val sortOrder: Flow<Int> = _sortOrder.filterNotNull()

    init {
        appScope.launch {
            try {
                _sortOrder.value = localVerseAnnotationStorage.readSortOrder()
            } catch (e: Exception) {
                Logger.withTag(TAG).e(e) { "Failed to initialize sort order" }
                _sortOrder.value = Constants.DEFAULT_SORT_ORDER
            }
        }
    }

    override suspend fun saveSortOrder(@Constants.SortOrder sortOrder: Int) {
        localVerseAnnotationStorage.saveSortOrder(sortOrder)
        _sortOrder.value = sortOrder
    }

    override suspend fun read(@Constants.SortOrder sortOrder: Int): List<T> = localVerseAnnotationStorage.read(sortOrder)

    override suspend fun read(bookIndex: Int, chapterIndex: Int): List<T> = localVerseAnnotationStorage.read(bookIndex, chapterIndex)

    override suspend fun read(verseIndex: VerseIndex): T = localVerseAnnotationStorage.read(verseIndex)

    override suspend fun search(query: String): List<T> = localVerseAnnotationStorage.search(query)

    override suspend fun save(verseAnnotation: T) {
        localVerseAnnotationStorage.save(verseAnnotation)
    }

    override suspend fun save(verseAnnotations: List<T>) {
        localVerseAnnotationStorage.save(verseAnnotations)
    }

    override suspend fun remove(verseIndex: VerseIndex) {
        localVerseAnnotationStorage.remove(verseIndex)
    }
}
