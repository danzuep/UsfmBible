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

import kotlinx.coroutines.runBlocking
import io.github.danzuep.usfmbible.core.VerseAnnotation
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.repository.local.LocalVerseAnnotationStorage

abstract class VerseAnnotationDao<T : VerseAnnotation>(
    private val storage: LocalVerseAnnotationStorage<T>,
) {
    fun read(sortOrder: Int): List<T> = runBlocking { storage.read(sortOrder) }

    fun read(bookIndex: Int, chapterIndex: Int): List<T> = runBlocking { storage.read(bookIndex, chapterIndex) }

    fun read(verseIndex: VerseIndex): T = runBlocking { storage.read(verseIndex) }

    fun search(query: String): List<T> = runBlocking { storage.search(query) }

    fun save(verseAnnotation: T) {
        runBlocking { storage.save(verseAnnotation) }
    }

    fun save(verseAnnotations: List<T>) {
        runBlocking { storage.save(verseAnnotations) }
    }

    fun remove(verseIndex: VerseIndex) {
        runBlocking { storage.remove(verseIndex) }
    }
}
