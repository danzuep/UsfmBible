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

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exhaustiveOrder
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.repository.BibleReadingRepositoryOperations
import io.github.danzuep.usfmbible.core.repository.DownloadedTranslationSource
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import io.github.danzuep.usfmbible.tests.MockContents
import kotlin.test.*

class BibleReadingManagerTest : BaseUnitTest() {
    private lateinit var bibleReadingRepository: BibleReadingRepositoryOperations
    private lateinit var translationRepository: DownloadedTranslationSource

    @BeforeTest
    override fun setup() {
        super.setup()

        bibleReadingRepository = mock()

        translationRepository = mock()
        every { translationRepository.downloadedTranslations } returns emptyFlow()
        everySuspend { bibleReadingRepository.readBookIndicesWithVerses(any()) } returns setOf(0)
        every { bibleReadingRepository.currentVerseIndex } returns flowOf(VerseIndex(0, 0, 0))
    }

    @Test
    fun `test updateDownloadedTranslations() with no translations downloaded`() = runTest {
        everySuspend { bibleReadingRepository.saveCurrentTranslation("") } returns Unit
        everySuspend { bibleReadingRepository.clearParallelTranslation() } returns Unit

        val bibleReadingManager = BibleReadingManager(bibleReadingRepository, translationRepository, testScope)
        bibleReadingManager.updateDownloadedTranslations(emptyList())
        verifySuspend(exhaustiveOrder) {
            bibleReadingRepository.saveCurrentTranslation("")
            bibleReadingRepository.clearParallelTranslation()
        }
    }

    @Test
    fun `test updateDownloadedTranslations() for first downloaded translation`() = runTest {
        everySuspend { bibleReadingRepository.saveCurrentTranslation(MockContents.cuvShortName) } returns Unit
        every { bibleReadingRepository.currentTranslation } returns flowOf("")
        every { bibleReadingRepository.parallelTranslations } returns flowOf(emptyList())

        val bibleReadingManager = BibleReadingManager(bibleReadingRepository, translationRepository, testScope)
        bibleReadingManager.updateDownloadedTranslations(listOf(MockContents.cuvTranslationInfo))
        verifySuspend(exhaustiveOrder) {
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.saveCurrentTranslation(MockContents.cuvShortName)
            bibleReadingRepository.readBookIndicesWithVerses(MockContents.cuvShortName)
            bibleReadingRepository.currentVerseIndex
            bibleReadingRepository.parallelTranslations
        }
    }

    @Test
    fun `test updateDownloadedTranslations() with translations already downloaded`() = runTest {
        every { bibleReadingRepository.currentTranslation } returns flowOf(MockContents.kjvShortName)
        every { bibleReadingRepository.parallelTranslations } returns flowOf(emptyList())

        val bibleReadingManager = BibleReadingManager(bibleReadingRepository, translationRepository, testScope)
        bibleReadingManager.updateDownloadedTranslations(listOf(MockContents.cuvDownloadedTranslationInfo, MockContents.kjvDownloadedTranslationInfo))
        verifySuspend(exhaustiveOrder) {
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.parallelTranslations
        }
    }

    @Test
    fun `test reorderTranslations()`() = runTest {
        everySuspend { bibleReadingRepository.saveCurrentTranslation(any()) } returns Unit
        everySuspend { bibleReadingRepository.saveParallelTranslations(any()) } returns Unit

        val bibleReadingManager = BibleReadingManager(bibleReadingRepository, translationRepository, testScope)
        bibleReadingManager.reorderTranslations(listOf(MockContents.cuvShortName, MockContents.kjvShortName, MockContents.cuvShortName))

        verifySuspend(exhaustiveOrder) {
            bibleReadingRepository.saveCurrentTranslation(MockContents.cuvShortName)
            bibleReadingRepository.readBookIndicesWithVerses(MockContents.cuvShortName)
            bibleReadingRepository.currentVerseIndex
            bibleReadingRepository.saveParallelTranslations(listOf(MockContents.kjvShortName))
        }
    }

    @Test
    fun `test updateDownloadedTranslations() with parallel translations`() = runTest {
        every { bibleReadingRepository.currentTranslation } returns flowOf(MockContents.kjvShortName)
        every { bibleReadingRepository.parallelTranslations } returns flowOf(listOf(MockContents.cuvShortName))
        everySuspend { bibleReadingRepository.saveParallelTranslations(any()) } returns Unit
        everySuspend { bibleReadingRepository.saveCurrentTranslation(any()) } returns Unit

        val bibleReadingManager = BibleReadingManager(bibleReadingRepository, translationRepository, testScope)
        bibleReadingManager.updateDownloadedTranslations(listOf(
                MockContents.cuvDownloadedTranslationInfo, MockContents.kjvDownloadedTranslationInfo
        ))
        // Two more translations are downloaded.
        bibleReadingManager.updateDownloadedTranslations(listOf(
                MockContents.cuvDownloadedTranslationInfo,
                MockContents.kjvDownloadedTranslationInfo,
                MockContents.bbeDownloadedTranslationInfo,
                MockContents.msgDownloadedTranslationInfo
        ))
        // One translation is removed.
        bibleReadingManager.updateDownloadedTranslations(listOf(
                MockContents.cuvDownloadedTranslationInfo, MockContents.kjvDownloadedTranslationInfo, MockContents.bbeDownloadedTranslationInfo
        ))
        // One translation, which is also a parallel, is removed. Should update the parallel.
        bibleReadingManager.updateDownloadedTranslations(listOf(
                MockContents.kjvDownloadedTranslationInfo, MockContents.bbeDownloadedTranslationInfo
        ))
        every { bibleReadingRepository.parallelTranslations } returns flowOf(emptyList())
        // One more translation installed, and current translation removed. Should update the current.
        bibleReadingManager.updateDownloadedTranslations(listOf(
                MockContents.bbeDownloadedTranslationInfo, MockContents.msgDownloadedTranslationInfo
        ))

        verifySuspend(exhaustiveOrder) {
            // Two translations are downloaded.
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.parallelTranslations

            // Two more translations are downloaded. The new one becomes current, the previous current moves to parallel.
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.saveCurrentTranslation(MockContents.bbeShortName)
            bibleReadingRepository.readBookIndicesWithVerses(MockContents.bbeShortName)
            bibleReadingRepository.currentVerseIndex
            bibleReadingRepository.parallelTranslations
            bibleReadingRepository.saveParallelTranslations(listOf(MockContents.kjvShortName, MockContents.cuvShortName))

            // One translation is removed.
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.parallelTranslations

            // One translation, which is also a parallel, is removed. Should update the parallel.
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.parallelTranslations
            bibleReadingRepository.saveParallelTranslations(emptyList())

            // One more translation installed, and current translation removed. Should update the current.
            bibleReadingRepository.currentTranslation
            bibleReadingRepository.saveCurrentTranslation(MockContents.msgShortName)
            bibleReadingRepository.readBookIndicesWithVerses(MockContents.msgShortName)
            bibleReadingRepository.currentVerseIndex
            bibleReadingRepository.parallelTranslations
        }
    }
}
