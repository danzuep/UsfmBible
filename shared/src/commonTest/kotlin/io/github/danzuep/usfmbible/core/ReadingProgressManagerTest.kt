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

package io.github.danzuep.usfmbible.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import io.github.danzuep.usfmbible.core.repository.ReadingProgressRepositoryOperations
import io.github.danzuep.usfmbible.tests.TestTimeProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingProgressManagerTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var scope: CoroutineScope
    private lateinit var bibleReadingManager: FakeBibleReadingManager
    private lateinit var readingProgressRepository: FakeReadingProgressRepository
    private lateinit var timeProvider: TestTimeProvider
    private lateinit var readingProgressManager: ReadingProgressManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(dispatcher)
        scope = CoroutineScope(SupervisorJob() + dispatcher)
        bibleReadingManager = FakeBibleReadingManager()
        readingProgressRepository = FakeReadingProgressRepository()
        timeProvider = TestTimeProvider()
        readingProgressManager = ReadingProgressManager(bibleReadingManager, readingProgressRepository, timeProvider, scope)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `does not record progress without a current verse`() = runTest(dispatcher) {
        readingProgressManager.startTracking()
        readingProgressManager.stopTracking()

        assertEquals(emptyList(), readingProgressRepository.tracked)
    }

    @Test
    fun `records progress after the minimum reading interval`() = runTest(dispatcher) {
        bibleReadingManager.verseIndex = flowOf(VerseIndex(1, 2, 3))
        bibleReadingManager.translation = flowOf("KJV")
        timeProvider.elapsedRealtime = 1L
        readingProgressManager.startTracking()

        timeProvider.elapsedRealtime = ReadingProgressManager.TIME_SPENT_THRESHOLD_IN_MILLIS + 2L
        readingProgressManager.stopTracking()

        assertEquals(
            listOf(
                TrackedProgress(
                    bookIndex = 1,
                    chapterIndex = 2,
                    timeSpentInMillis = ReadingProgressManager.TIME_SPENT_THRESHOLD_IN_MILLIS + 1L,
                    timestamp = ReadingProgressManager.TIME_SPENT_THRESHOLD_IN_MILLIS + 2L,
                )
            ),
            readingProgressRepository.tracked
        )
    }

    @Test
    fun `does not record progress below the minimum reading interval`() = runTest(dispatcher) {
        bibleReadingManager.verseIndex = flowOf(VerseIndex(1, 2, 3))
        bibleReadingManager.translation = flowOf("KJV")
        timeProvider.elapsedRealtime = 1L
        readingProgressManager.startTracking()

        timeProvider.elapsedRealtime = ReadingProgressManager.TIME_SPENT_THRESHOLD_IN_MILLIS
        readingProgressManager.stopTracking()

        assertEquals(emptyList(), readingProgressRepository.tracked)
    }

    @Test
    fun `does not record progress when no translation is selected`() = runTest(dispatcher) {
        bibleReadingManager.verseIndex = flowOf(VerseIndex(1, 2, 3))
        bibleReadingManager.translation = emptyFlow()
        timeProvider.elapsedRealtime = 1L
        readingProgressManager.startTracking()

        timeProvider.elapsedRealtime = ReadingProgressManager.TIME_SPENT_THRESHOLD_IN_MILLIS + 2L
        readingProgressManager.stopTracking()

        assertEquals(emptyList(), readingProgressRepository.tracked)
    }

    @Test
    fun `starting tracking more than once subscribes only once`() = runTest(dispatcher) {
        bibleReadingManager.verseIndex = flowOf(VerseIndex.INVALID)

        readingProgressManager.startTracking()
        readingProgressManager.startTracking()
        readingProgressManager.stopTracking()

        assertEquals(1, bibleReadingManager.verseIndexSubscriptions)
    }

    private class FakeBibleReadingManager : BibleReadingOperations {
        var verseIndex: Flow<VerseIndex> = emptyFlow()
        var translation: Flow<String> = emptyFlow()
        var verseIndexSubscriptions = 0

        override fun currentVerseIndex(): Flow<VerseIndex> {
            verseIndexSubscriptions++
            return verseIndex
        }

        override suspend fun saveCurrentVerseIndex(verseIndex: VerseIndex) = Unit

        override fun currentTranslation(): Flow<String> = translation

        override suspend fun readBookNames(translationShortName: String): List<String> = emptyList()

        override suspend fun readBookIndicesWithVerses(translationShortName: String): Set<Int> = emptySet()

        override suspend fun readVerses(translationShortName: String, bookIndex: Int, chapterIndex: Int): List<Verse> = emptyList()
    }

    private class FakeReadingProgressRepository : ReadingProgressRepositoryOperations {
        val tracked = mutableListOf<TrackedProgress>()

        override suspend fun trackReadingProgress(bookIndex: Int, chapterIndex: Int, timeSpentInMills: Long, timestamp: Long) {
            tracked += TrackedProgress(bookIndex, chapterIndex, timeSpentInMills, timestamp)
        }

        override suspend fun read(): ReadingProgress = ReadingProgress(0, 0L, emptyList())

        override suspend fun save(readingProgress: ReadingProgress) = Unit
    }

    private data class TrackedProgress(
        val bookIndex: Int,
        val chapterIndex: Int,
        val timeSpentInMillis: Long,
        val timestamp: Long,
    )
}
