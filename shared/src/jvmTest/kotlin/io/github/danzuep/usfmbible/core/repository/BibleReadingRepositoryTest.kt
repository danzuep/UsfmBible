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

import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingStorage
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import io.github.danzuep.usfmbible.tests.MockContents
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BibleReadingRepositoryTest : BaseUnitTest() {
    private lateinit var localReadingStorage: LocalReadingStorage

    @BeforeTest
    override fun setup() {
        super.setup()
        localReadingStorage = mock()
    }

    @Test
    fun `test currentVerseIndex from constructor`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        assertEquals(VerseIndex(1, 2, 3), bibleReadingRepository.currentVerseIndex.first())
    }

    @Test
    fun `test currentVerseIndex from constructor with exception`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } throws RuntimeException("Random exception")
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        assertFalse(bibleReadingRepository.currentVerseIndex.first().isValid())
    }

    @Test
    fun `test saveCurrentVerseIndex()`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.saveCurrentVerseIndex(any()) } returns Unit
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        bibleReadingRepository.saveCurrentVerseIndex(VerseIndex(4, 5, 6))
        assertEquals(VerseIndex(4, 5, 6), bibleReadingRepository.currentVerseIndex.first())
    }

    @Test
    fun `test saveCurrentVerseIndex() adds the verse left behind to the timeline only when changing chapter`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.saveCurrentVerseIndex(any()) } returns Unit
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()
        everySuspend { localReadingStorage.readTimeline() } returns emptyList()
        everySuspend { localReadingStorage.saveTimeline(any()) } returns Unit

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        bibleReadingRepository.currentVerseIndex.first()
        bibleReadingRepository.saveCurrentVerseIndex(VerseIndex(1, 2, 9)) // same chapter
        bibleReadingRepository.saveCurrentVerseIndex(VerseIndex(4, 5, 6)) // jump
        bibleReadingRepository.saveCurrentVerseIndex(VerseIndex(1, 2, 3)) // jump back

        assertEquals(listOf(VerseIndex(4, 5, 6), VerseIndex(1, 2, 9)), bibleReadingRepository.readTimeline())
    }

    @Test
    fun `recording a user selected verse adds it without a chapter change`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()
        everySuspend { localReadingStorage.readTimeline() } returns emptyList()
        everySuspend { localReadingStorage.saveTimeline(any()) } returns Unit

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        bibleReadingRepository.currentVerseIndex.first()
        bibleReadingRepository.addToTimeline(VerseIndex(1, 2, 4))

        assertEquals(listOf(VerseIndex(1, 2, 4)), bibleReadingRepository.readTimeline())
        verifySuspend(exactly(1)) { localReadingStorage.saveTimeline(listOf(VerseIndex(1, 2, 4))) }
    }

    @Test
    fun `removeTimelineVerses persists the remaining history`() = runTest {
        val history = listOf(VerseIndex(0, 0, 1), VerseIndex(0, 1, 3), VerseIndex(1, 0, 2))
        everySuspend { localReadingStorage.readTimeline() } returns history
        everySuspend { localReadingStorage.saveTimeline(any()) } returns Unit

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        bibleReadingRepository.removeTimelineVerses(setOf(history[0], history[2]))

        assertEquals(listOf(history[1]), bibleReadingRepository.readTimeline())
        verifySuspend(exactly(1)) { localReadingStorage.saveTimeline(listOf(history[1])) }
    }

    @Test
    fun `legacy timeline limit falls back to the new default`() = runTest {
        everySuspend { localReadingStorage.readTimelineLimit() } returns 10

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)

        assertEquals(50, bibleReadingRepository.readTimelineLimit())
    }

    @Test
    fun `test currentTranslation from constructor`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        assertEquals(MockContents.kjvShortName, bibleReadingRepository.currentTranslation.first())
    }

    @Test
    fun `test currentTranslation from constructor with exception`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } throws RuntimeException("Random exception")
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        assertTrue(bibleReadingRepository.currentTranslation.first().isEmpty())
    }

    @Test
    fun `test saveCurrentTranslation()`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()
        everySuspend { localReadingStorage.saveCurrentTranslation(any()) } returns Unit

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        bibleReadingRepository.saveCurrentTranslation(MockContents.cuvShortName)
        assertEquals(MockContents.cuvShortName, bibleReadingRepository.currentTranslation.first())
    }

    @Test
    fun `test parallelTranslations from constructor`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns listOf(MockContents.cuvShortName)

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        assertEquals(listOf(MockContents.cuvShortName), bibleReadingRepository.parallelTranslations.first())
    }

    @Test
    fun `test parallelTranslations from constructor with exception`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } throws RuntimeException("Random exception")

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        assertTrue(bibleReadingRepository.parallelTranslations.first().isEmpty())
    }

    @Test
    fun `test requestParallelTranslation() and removeParallelTranslation()`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()
        everySuspend { localReadingStorage.saveParallelTranslations(any()) } returns Unit

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)

        // adds a parallel
        bibleReadingRepository.requestParallelTranslation(MockContents.kjvShortName)
        assertEquals(listOf(MockContents.kjvShortName), bibleReadingRepository.parallelTranslations.first())
        verifySuspend(exactly(1)) { localReadingStorage.saveParallelTranslations(listOf(MockContents.kjvShortName)) }

        // adds the same parallel, and also a new one
        bibleReadingRepository.requestParallelTranslation(MockContents.kjvShortName)
        bibleReadingRepository.requestParallelTranslation(MockContents.cuvShortName)
        assertEquals(setOf(MockContents.kjvShortName, MockContents.cuvShortName), bibleReadingRepository.parallelTranslations.first().toSet())
        verifySuspend(exactly(1)) { localReadingStorage.saveParallelTranslations(listOf(MockContents.kjvShortName, MockContents.cuvShortName)) }

        // removes a non-exist parallel
        bibleReadingRepository.removeParallelTranslation("not_exist")
        assertEquals(setOf(MockContents.kjvShortName, MockContents.cuvShortName), bibleReadingRepository.parallelTranslations.first().toSet())

        // removes a parallel
        bibleReadingRepository.removeParallelTranslation(MockContents.kjvShortName)
        assertEquals(listOf(MockContents.cuvShortName), bibleReadingRepository.parallelTranslations.first())
        verifySuspend(exactly(1)) { localReadingStorage.saveParallelTranslations(listOf(MockContents.cuvShortName)) }

        // removes another parallel
        bibleReadingRepository.removeParallelTranslation(MockContents.cuvShortName)
        assertTrue(bibleReadingRepository.parallelTranslations.first().isEmpty())
        verifySuspend(exactly(1)) { localReadingStorage.saveParallelTranslations(emptyList()) }
    }

    @Test
    fun `test clearParallelTranslation()`() = runTest {
        everySuspend { localReadingStorage.readCurrentVerseIndex() } returns VerseIndex(1, 2, 3)
        everySuspend { localReadingStorage.readCurrentTranslation() } returns MockContents.kjvShortName
        everySuspend { localReadingStorage.readParallelTranslations() } returns emptyList()
        everySuspend { localReadingStorage.saveParallelTranslations(any()) } returns Unit

        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)
        bibleReadingRepository.requestParallelTranslation(MockContents.kjvShortName)
        bibleReadingRepository.requestParallelTranslation(MockContents.cuvShortName)
        assertEquals(setOf(MockContents.kjvShortName, MockContents.cuvShortName), bibleReadingRepository.parallelTranslations.first().toSet())

        bibleReadingRepository.clearParallelTranslation()
        assertTrue(bibleReadingRepository.parallelTranslations.first().isEmpty())
    }

    @Test
    fun `test readBookNames()`() = runTest {
        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)

        // no cache yet, read from LocalReadingStorage
        everySuspend { localReadingStorage.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        assertEquals(MockContents.kjvBookNames, bibleReadingRepository.readBookNames(MockContents.kjvShortName).take(MockContents.kjvBookNames.size))

        // has cache now, read from there
        everySuspend { localReadingStorage.readBookNames(any()) } throws IllegalStateException("Should read from in-memory cache")
        assertEquals(MockContents.kjvBookNames, bibleReadingRepository.readBookNames(MockContents.kjvShortName).take(MockContents.kjvBookNames.size))
    }

    @Test
    fun `test readBookShortNames()`() = runTest {
        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)

        // no cache yet, read from LocalReadingStorage
        everySuspend { localReadingStorage.readBookShortNames(MockContents.kjvShortName) } returns MockContents.kjvBookShortNames
        assertEquals(MockContents.kjvBookShortNames, bibleReadingRepository.readBookShortNames(MockContents.kjvShortName).take(MockContents.kjvBookShortNames.size))

        // has cache now, read from there
        everySuspend { localReadingStorage.readBookShortNames(any()) } throws IllegalStateException("Should read from in-memory cache")
        assertEquals(MockContents.kjvBookShortNames, bibleReadingRepository.readBookShortNames(MockContents.kjvShortName).take(MockContents.kjvBookShortNames.size))
    }

    @Test
    fun `test readVerses()`() = runTest {
        val bibleReadingRepository = BibleReadingRepository(localReadingStorage, testScope)

        // no cache yet, read from LocalReadingStorage
        everySuspend { localReadingStorage.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        everySuspend { localReadingStorage.readBookShortNames(MockContents.kjvShortName) } returns MockContents.kjvBookShortNames
        everySuspend { localReadingStorage.readVerses(MockContents.kjvShortName, 0, 0) } returns MockContents.kjvVerses
        assertEquals(MockContents.kjvVerses, bibleReadingRepository.readVerses(MockContents.kjvShortName, 0, 0))

        // has cache now, read from there
        everySuspend { localReadingStorage.readBookNames(any()) } throws IllegalStateException("Should read from in-memory cache")
        everySuspend { localReadingStorage.readVerses(any(), any(), any()) } throws IllegalStateException("Should read from in-memory cache")
        assertEquals(MockContents.kjvVerses, bibleReadingRepository.readVerses(MockContents.kjvShortName, 0, 0))
    }
}
