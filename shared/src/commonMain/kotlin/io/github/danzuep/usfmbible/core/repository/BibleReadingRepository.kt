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

import io.github.danzuep.usfmbible.utils.LruCache
import io.github.danzuep.usfmbible.utils.maxCacheBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.github.danzuep.usfmbible.core.ReadingTimeline
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.VerseSearchQuery
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingStorage
import io.github.danzuep.usfmbible.core.repository.remote.BOOK_CODES
import co.touchlab.kermit.Logger

/** Book names saved before the deuterocanon was added only cover the canon, so the rest are named by their USFM code. */
private fun List<String>.withAllBooks(): List<String> =
        if (isEmpty() || size >= BOOK_CODES.size) this else this + BOOK_CODES.drop(size)

interface BibleReadingRepositoryOperations {
    val currentVerseIndex: Flow<VerseIndex>
    val currentTranslation: Flow<String>
    val parallelTranslations: Flow<List<String>>

    fun beginBrowsing()
    suspend fun endBrowsing()
    suspend fun saveCurrentVerseIndex(verseIndex: VerseIndex)
    suspend fun addToTimeline(verseIndex: VerseIndex)
    suspend fun readTimeline(): List<VerseIndex>
    suspend fun removeTimelineVerses(verses: Set<VerseIndex>)
    suspend fun readTimelineLimit(): Int
    suspend fun saveTimelineLimit(limit: Int)
    suspend fun saveCurrentTranslation(translationShortName: String)
    suspend fun requestParallelTranslation(translationShortName: String)
    suspend fun removeParallelTranslation(translationShortName: String)
    suspend fun clearParallelTranslation()
    suspend fun saveParallelTranslations(parallelTranslations: List<String>)
    suspend fun readBookNames(translationShortName: String): List<String>
    suspend fun readBookShortNames(translationShortName: String): List<String>
    suspend fun readBookIndicesWithVerses(translationShortName: String): Set<Int>
    suspend fun readVerses(translationShortName: String, bookIndex: Int, chapterIndex: Int): List<Verse>
    suspend fun readVerses(
        translationShortName: String,
        parallelTranslations: List<String>,
        bookIndex: Int,
        chapterIndex: Int
    ): List<Verse>
    suspend fun readVerses(translationShortName: String, verseIndexes: List<VerseIndex>): Map<VerseIndex, Verse>
    suspend fun search(query: VerseSearchQuery): List<Verse>
}

class BibleReadingRepository(
    private val localReadingStorage: LocalReadingStorage,
    appScope: CoroutineScope
) : BibleReadingRepositoryOperations {
    companion object {
        private val TAG = "BibleReadingRepository"
    }

    private val cache: BibleReadingCache = BibleReadingCache()

    private val _currentVerseIndex = MutableStateFlow<VerseIndex?>(null)
    override val currentVerseIndex: Flow<VerseIndex> = _currentVerseIndex.filterNotNull()

    private val _currentTranslation = MutableStateFlow<String?>(null)
    override val currentTranslation: Flow<String> = _currentTranslation.filterNotNull()

    private val _parallelTranslations = MutableStateFlow<List<String>?>(null)
    override val parallelTranslations: Flow<List<String>> = _parallelTranslations.filterNotNull()

    init {
        appScope.launch {
            try {
                _currentVerseIndex.value = localReadingStorage.readCurrentVerseIndex()
            } catch (e: Exception) {
                Logger.withTag(TAG).e(e) { "Failed to initialize current verse index" }
                _currentVerseIndex.value = VerseIndex.INVALID
            }
            try {
                _currentTranslation.value = localReadingStorage.readCurrentTranslation()
            } catch (e: Exception) {
                Logger.withTag(TAG).e(e) { "Failed to initialize current translation" }
                _currentTranslation.value = ""
            }
            try {
                _parallelTranslations.value = localReadingStorage.readParallelTranslations()
            } catch (e: Exception) {
                Logger.withTag(TAG).e(e) { "Failed to initialize parallel translations" }
                _parallelTranslations.value = emptyList()
            }
        }
    }

    private val timelineMutex = Mutex()
    private var timeline: List<VerseIndex>? = null

    private var browsingFrom: VerseIndex? = null
    private var browsing = false

    /** While the navigation menu is open every pick is a step towards the final one, so none of them go to the timeline. */
    override fun beginBrowsing() {
        if (browsing) return
        browsing = true
        browsingFrom = _currentVerseIndex.value
    }

    /**
     * Once the reader is back in focus, records the place the menu was opened from (if the chapter changed) and then what the
     * reader now shows, so only the start and the final selection are kept. Nothing is recorded if the menu left it where it was.
     */
    override suspend fun endBrowsing() {
        if (!browsing) return
        browsing = false
        val selected = _currentVerseIndex.value
        val from = browsingFrom
        if (selected != null && selected != from) {
            if (from != null && ReadingTimeline.isJump(from, selected)) addToTimeline(from)
            addToTimeline(selected)
        }
        browsingFrom = null
    }

    override suspend fun saveCurrentVerseIndex(verseIndex: VerseIndex) {
        val previous = _currentVerseIndex.value
        _currentVerseIndex.value = verseIndex
        localReadingStorage.saveCurrentVerseIndex(verseIndex)
        if (!browsing && previous != null && ReadingTimeline.isJump(previous, verseIndex)) addToTimeline(previous)
    }

    // The timeline is a convenience, so it must never stop the reader from navigating.
    override suspend fun addToTimeline(verseIndex: VerseIndex) {
        if (!verseIndex.isValid()) return
        try {
            timelineMutex.withLock {
                val updated = ReadingTimeline.push(timeline ?: localReadingStorage.readTimeline(), verseIndex)
                localReadingStorage.saveTimeline(updated)
                timeline = updated
            }
        } catch (e: Exception) {
            Logger.withTag(TAG).e(e) { "Failed to add to the reading timeline" }
        }
    }

    override suspend fun readTimeline(): List<VerseIndex> = timelineMutex.withLock {
        timeline ?: localReadingStorage.readTimeline().also { timeline = it }
    }

    override suspend fun removeTimelineVerses(verses: Set<VerseIndex>) {
        if (verses.isEmpty()) return
        timelineMutex.withLock {
            val updated = (timeline ?: localReadingStorage.readTimeline()).filterNot { it in verses }
            localReadingStorage.saveTimeline(updated)
            timeline = updated
        }
    }

    override suspend fun readTimelineLimit(): Int =
        localReadingStorage.readTimelineLimit().takeIf { it in ReadingTimeline.LIMIT_OPTIONS } ?: ReadingTimeline.DEFAULT_LIMIT

    override suspend fun saveTimelineLimit(limit: Int) {
        localReadingStorage.saveTimelineLimit(limit.coerceIn(ReadingTimeline.MIN_LIMIT, ReadingTimeline.MAX_LIMIT))
    }

    override suspend fun saveCurrentTranslation(translationShortName: String) {
        _currentTranslation.value = translationShortName
        localReadingStorage.saveCurrentTranslation(translationShortName)
    }

    override suspend fun requestParallelTranslation(translationShortName: String) {
        (_parallelTranslations.value?.toMutableSet() ?: mutableSetOf()).run {
            if (add(translationShortName)) saveParallelTranslations(toList())
        }
    }

    override suspend fun removeParallelTranslation(translationShortName: String) {
        (_parallelTranslations.value?.toMutableSet() ?: mutableSetOf()).run {
            if (remove(translationShortName)) saveParallelTranslations(toList())
        }
    }

    override suspend fun clearParallelTranslation() {
        saveParallelTranslations(emptyList())
    }

    override suspend fun saveParallelTranslations(parallelTranslations: List<String>) {
        _parallelTranslations.value = parallelTranslations
        localReadingStorage.saveParallelTranslations(parallelTranslations)
    }

    override suspend fun readBookNames(translationShortName: String): List<String> {
        return cache.getBookNames(translationShortName)
                ?: localReadingStorage.readBookNames(translationShortName).withAllBooks().also {
                    if (it.isNotEmpty()) cache.putBookNames(translationShortName, it)
                }
    }

    override suspend fun readBookShortNames(translationShortName: String): List<String> {
        return cache.getBookShortNames(translationShortName)
                ?: localReadingStorage.readBookShortNames(translationShortName).withAllBooks().also {
                    if (it.isNotEmpty()) cache.putBookShortNames(translationShortName, it)
                }
    }

    override suspend fun readBookIndicesWithVerses(translationShortName: String): Set<Int> =
            localReadingStorage.readBookIndicesWithVerses(translationShortName)

    override suspend fun readVerses(translationShortName: String, bookIndex: Int, chapterIndex: Int): List<Verse> {
        val key = "$translationShortName-$bookIndex-$chapterIndex"
        return cache.getVerses(key)
                ?: localReadingStorage.readVerses(translationShortName, bookIndex, chapterIndex).also {
                    // don't cache empty results, the translation may not have been saved yet
                    if (it.isNotEmpty()) cache.putVerses(key, it)
                }
    }

    override suspend fun readVerses(
        translationShortName: String,
        parallelTranslations: List<String>,
        bookIndex: Int,
        chapterIndex: Int
    ): List<Verse> =
            localReadingStorage.readVerses(translationShortName, parallelTranslations, bookIndex, chapterIndex)

    override suspend fun readVerses(
        translationShortName: String,
        verseIndexes: List<VerseIndex>
    ): Map<VerseIndex, Verse> =
            localReadingStorage.readVerses(translationShortName, verseIndexes)

    override suspend fun search(query: VerseSearchQuery): List<Verse> = localReadingStorage.search(query)

    /** Drops cached verses and book names, e.g. when the system is low on memory. */
    fun clearCache() = cache.clear()
}

private class LruStringCache(maxSize: Int) : LruCache<String, List<String>>(maxSize) {
    // strings are UTF-16 encoded (with a length of one or two 16-bit code units)
    override fun sizeOf(key: String, value: List<String>): Int =
            key.length * 4 + value.sumOf { it.length * 4 }
}

private class LruVerseCache(maxSize: Int) : LruCache<String, List<Verse>>(maxSize) {
    // each Verse contains 3 integers and 2 strings (we don't cache parallel translations yet)
    // strings are UTF-16 encoded (with a length of one or two 16-bit code units)
    override fun sizeOf(key: String, value: List<Verse>): Int =
            key.length * 4 + value.sumOf { 12 + (it.text.translationShortName.length + it.text.text.length) * 4 }
}

private const val MAX_CACHE_BYTES = 32L * 1024L * 1024L

private class BibleReadingCache {
    // Capped so that large-heap devices don't hoard memory and small-heap devices keep room for the UI.
    private val maxMemory = minOf(maxCacheBytes(), MAX_CACHE_BYTES)
    private val bookNamesCache: LruStringCache = LruStringCache((maxMemory / 16L).toInt())
    private val bookShortNamesCache: LruStringCache = LruStringCache((maxMemory / 16L).toInt())
    private val versesCache: LruVerseCache = LruVerseCache((maxMemory / 8L).toInt())

    fun clear() {
        bookNamesCache.clear()
        bookShortNamesCache.clear()
        versesCache.clear()
    }

    fun getBookNames(key: String): List<String>? = bookNamesCache.get(key)

    fun putBookNames(key: String, bookNames: List<String>) {
        bookNamesCache.put(key, bookNames)
    }

    fun getBookShortNames(key: String): List<String>? = bookShortNamesCache.get(key)

    fun putBookShortNames(key: String, bookShortNames: List<String>) {
        bookShortNamesCache.put(key, bookShortNames)
    }

    fun getVerses(key: String): List<Verse>? = versesCache.get(key)

    fun putVerses(key: String, verses: List<Verse>) {
        versesCache.put(key, verses)
    }
}
