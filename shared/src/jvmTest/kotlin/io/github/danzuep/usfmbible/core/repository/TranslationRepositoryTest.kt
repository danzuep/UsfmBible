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

import java.io.IOException
import kotlin.test.assertFailsWith
import dev.mokkery.answering.returns
import dev.mokkery.answering.sequentiallyReturns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.verifySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.repository.local.LocalTranslationStorage
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslation
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslationInfo
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslationService
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.TestTimeProvider
import io.github.danzuep.usfmbible.tests.toMap

class TranslationRepositoryTest : BaseUnitTest() {
    private lateinit var localTranslationStorage: LocalTranslationStorage
    private lateinit var remoteTranslationService: RemoteTranslationService

    @BeforeTest
    override fun setup() {
        super.setup()

        localTranslationStorage = mock()
        everySuspend { localTranslationStorage.readTranslations() } returns emptyList()
        everySuspend { localTranslationStorage.installPrebuiltTranslations() } returns false
        everySuspend { localTranslationStorage.replaceTranslations(any()) } returns Unit
        everySuspend { localTranslationStorage.saveTranslationListRefreshTimestamp(any()) } returns Unit

        remoteTranslationService = mock()
        everySuspend { remoteTranslationService.fetchBundledTranslations() } returns emptyList()
    }

    @Test
    fun `test bundled translations are installed by constructor`() = runTest {
        val bundled = RemoteTranslation(
            RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
            MockContents.kjvBookNames, MockContents.kjvBookShortNames, MockContents.kjvVerses.toMap()
        )
        everySuspend { remoteTranslationService.fetchBundledTranslations() } returns listOf(bundled)
        everySuspend { localTranslationStorage.saveTranslation(any(), any(), any(), any()) } returns Unit
        everySuspend { localTranslationStorage.readTranslations() } sequentiallyReturns listOf(emptyList(), listOf(MockContents.kjvDownloadedTranslationInfo))

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
        verifySuspend(exactly(1)) {
            localTranslationStorage.saveTranslation(
                MockContents.kjvDownloadedTranslationInfo, MockContents.kjvBookNames, MockContents.kjvBookShortNames, any()
            )
        }
    }

    @Test
    fun `test loading translations by constructor`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(
                MockContents.kjvDownloadedTranslationInfo, MockContents.cuvTranslationInfo
        )
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
        assertEquals(listOf(MockContents.cuvTranslationInfo), translationRepository.availableTranslations.first())
    }

    @Test
    fun `test loading translations by constructor with exception`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } throws RuntimeException("Random exception")
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertTrue(translationRepository.availableTranslations.first().isEmpty())
    }

    @Test
    fun `test updateTranslations()`() = runTest {
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertTrue(translationRepository.availableTranslations.first().isEmpty())

        translationRepository.updateTranslations(listOf(
                MockContents.kjvTranslationInfo, MockContents.kjvDownloadedTranslationInfo, MockContents.kjvDownloadedTranslationInfo,
                MockContents.kjvTranslationInfo, MockContents.kjvTranslationInfo, MockContents.kjvDownloadedTranslationInfo
        ))

        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
        assertEquals(listOf(MockContents.kjvTranslationInfo), translationRepository.availableTranslations.first())
    }

    @Test
    fun `test reload() with force refresh`() = runTest {
        everySuspend { remoteTranslationService.fetchTranslations() } returns listOf(
            RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo)
        )
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        translationRepository.reload(true)
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertEquals(listOf(MockContents.kjvTranslationInfo), translationRepository.availableTranslations.first())

        verifySuspend(exactly(1)) { remoteTranslationService.fetchTranslations() }
    }

    @Test
    fun `test reload() with force refresh with empty translations list`(): Unit = runTest {
        everySuspend { remoteTranslationService.fetchTranslations() } returns emptyList()
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        translationRepository.reload(true)
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertTrue(translationRepository.availableTranslations.first().isEmpty())
    }

    @Test
    fun `test reload() with too old translations list`() = runTest {
        everySuspend { localTranslationStorage.readTranslationListRefreshTimestamp() } returns 0L
        everySuspend { remoteTranslationService.fetchTranslations() } returns listOf(
            RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo)
        )
        val timeProvider = TestTimeProvider(currentTimeMillis = TranslationRepository.TRANSLATION_LIST_REFRESH_INTERVAL_IN_MILLIS + 1L)
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, timeProvider, testScope)

        translationRepository.reload(false)
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertEquals(listOf(MockContents.kjvTranslationInfo), translationRepository.availableTranslations.first())

        verifySuspend(exactly(1)) { remoteTranslationService.fetchTranslations() }
    }

    @Test
    fun `test reload() with empty translations list and error from backend`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvDownloadedTranslationInfo)
        everySuspend { localTranslationStorage.readTranslationListRefreshTimestamp() } returns 0L
        everySuspend { remoteTranslationService.fetchTranslations() } throws RuntimeException("Random exception")
        val timeProvider = TestTimeProvider(currentTimeMillis = TranslationRepository.TRANSLATION_LIST_REFRESH_INTERVAL_IN_MILLIS + 1L)
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, timeProvider, testScope)

        translationRepository.reload(false)
        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
        assertTrue(translationRepository.availableTranslations.first().isEmpty())

        verifySuspend(exactly(1)) { remoteTranslationService.fetchTranslations() }
    }

    @Test
    fun `test reload() with refresh local translations list`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvTranslationInfo)
        everySuspend { localTranslationStorage.readTranslationListRefreshTimestamp() } returns 12345L
        val translationRepository = TranslationRepository(
            localTranslationStorage,
            remoteTranslationService,
            TestTimeProvider(currentTimeMillis = 12345L),
            testScope
        )

        translationRepository.reload(false)
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertEquals(listOf(MockContents.kjvTranslationInfo), translationRepository.availableTranslations.first())

        verifySuspend(exactly(0)) { remoteTranslationService.fetchTranslations() }
    }

    @Test
    fun `test reload() with refresh but empty translations list`() = runTest {
        everySuspend { localTranslationStorage.readTranslationListRefreshTimestamp() } returns 12345L
        everySuspend { remoteTranslationService.fetchTranslations() } returns listOf(
            RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo)
        )
        val translationRepository = TranslationRepository(
            localTranslationStorage,
            remoteTranslationService,
            TestTimeProvider(currentTimeMillis = 12345L),
            testScope
        )

        translationRepository.reload(false)
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertEquals(listOf(MockContents.kjvTranslationInfo), translationRepository.availableTranslations.first())

        verifySuspend(exactly(1)) { remoteTranslationService.fetchTranslations() }
    }

    @Test
    fun `test translationListTooOld()`() = runTest {
        everySuspend { localTranslationStorage.readTranslationListRefreshTimestamp() } returns 0L
        val testTimeProvider = TestTimeProvider(currentTimeMillis = 0L)

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, testTimeProvider, testScope)

        assertFalse(translationRepository.translationListTooOld())

        testTimeProvider.currentTimeMillis = TranslationRepository.TRANSLATION_LIST_REFRESH_INTERVAL_IN_MILLIS - 1L
        assertFalse(translationRepository.translationListTooOld())

        testTimeProvider.currentTimeMillis = TranslationRepository.TRANSLATION_LIST_REFRESH_INTERVAL_IN_MILLIS
        assertTrue(translationRepository.translationListTooOld())

        testTimeProvider.currentTimeMillis = TranslationRepository.TRANSLATION_LIST_REFRESH_INTERVAL_IN_MILLIS + 1L
        assertTrue(translationRepository.translationListTooOld())
    }

    @Test
    fun `test readTranslationsFromBackend()`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvDownloadedTranslationInfo)
        everySuspend { localTranslationStorage.replaceTranslations(any()) } returns Unit
        everySuspend { remoteTranslationService.fetchTranslations() } returns listOf(
                RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
                RemoteTranslationInfo.fromTranslationInfo(MockContents.cuvTranslationInfo)
        )

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(currentTimeMillis = 12345L), testScope)
        assertEquals(
                listOf(MockContents.kjvDownloadedTranslationInfo, MockContents.cuvTranslationInfo),
                translationRepository.readTranslationsFromBackend()
        )
        verifySuspend(exactly(1)) {
            localTranslationStorage.replaceTranslations(listOf(MockContents.kjvDownloadedTranslationInfo, MockContents.cuvTranslationInfo))
            localTranslationStorage.saveTranslationListRefreshTimestamp(12345L)

            remoteTranslationService.fetchTranslations()
        }
    }

    @Test
    fun `test readTranslationsFromBackend() with empty list`() = runTest {
        everySuspend { remoteTranslationService.fetchTranslations() } returns emptyList()

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(currentTimeMillis = 12345L), testScope)
        assertFailsWith<IOException> { translationRepository.readTranslationsFromBackend() }
        verifySuspend(exactly(0)) {
            localTranslationStorage.replaceTranslations(any())
            localTranslationStorage.saveTranslationListRefreshTimestamp(any())
        }
    }

    @Test
    fun `test readTranslationsFromBackend() keeps installed translations that are no longer listed`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvDownloadedTranslationInfo)
        everySuspend { localTranslationStorage.replaceTranslations(any()) } returns Unit
        everySuspend { localTranslationStorage.saveTranslationListRefreshTimestamp(any()) } returns Unit
        everySuspend { remoteTranslationService.fetchTranslations() } returns listOf(
                RemoteTranslationInfo.fromTranslationInfo(MockContents.cuvTranslationInfo)
        )

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(currentTimeMillis = 12345L), testScope)
        assertEquals(
                listOf(MockContents.cuvTranslationInfo, MockContents.kjvDownloadedTranslationInfo),
                translationRepository.readTranslationsFromBackend()
        )
    }

    @Test
    fun `test readTranslationsFromBackend() and failed to save refresh timestamp`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvDownloadedTranslationInfo)
        everySuspend {
            localTranslationStorage.replaceTranslations(listOf(MockContents.kjvDownloadedTranslationInfo, MockContents.cuvTranslationInfo))
        } returns Unit
        everySuspend { localTranslationStorage.saveTranslationListRefreshTimestamp(12345L) } throws RuntimeException("Random exception")
        everySuspend { remoteTranslationService.fetchTranslations() } returns listOf(
                RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
                RemoteTranslationInfo.fromTranslationInfo(MockContents.cuvTranslationInfo)
        )

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(currentTimeMillis = 12345L), testScope)
        assertEquals(
                listOf(MockContents.kjvDownloadedTranslationInfo, MockContents.cuvTranslationInfo),
                translationRepository.readTranslationsFromBackend()
        )
        verifySuspend(exactly(1)) {
            localTranslationStorage.replaceTranslations(listOf(MockContents.kjvDownloadedTranslationInfo, MockContents.cuvTranslationInfo))
            localTranslationStorage.saveTranslationListRefreshTimestamp(12345L)
        }
    }

    @Test
    fun `test downloadTranslation()`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.cuvTranslationInfo, MockContents.kjvTranslationInfo)
        everySuspend {
            remoteTranslationService.fetchTranslation(any(), RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo))
        } returns RemoteTranslation(
            RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap()
        )
        everySuspend { localTranslationStorage.saveTranslation(any(), any(), any(), any()) } returns Unit
        everySuspend { remoteTranslationService.removeTranslationCache(any()) } returns Unit

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertEquals(
                setOf(MockContents.cuvTranslationInfo, MockContents.kjvTranslationInfo),
                translationRepository.availableTranslations.first().toSet()
        )

        translationRepository.downloadTranslation(MockContents.kjvTranslationInfo).toList()
        assertEquals(listOf(MockContents.cuvTranslationInfo), translationRepository.availableTranslations.first())
        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
        verifySuspend(exactly(1)) {
            remoteTranslationService.fetchTranslation(any(), RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo))
        }
    }

    @Test
    fun `test downloadTranslation() does not duplicate an already downloaded translation`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvDownloadedTranslationInfo)
        everySuspend {
            remoteTranslationService.fetchTranslation(any(), RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo))
        } returns RemoteTranslation(
            RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap()
        )
        everySuspend { localTranslationStorage.saveTranslation(any(), any(), any(), any()) } returns Unit
        everySuspend { remoteTranslationService.removeTranslationCache(any()) } returns Unit

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)
        translationRepository.updateTranslations(listOf(MockContents.kjvDownloadedTranslationInfo))

        translationRepository.downloadTranslation(MockContents.kjvTranslationInfo).toList()
        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
    }

    @Test
    fun `test importTranslation()`() = runTest {
        val content = byteArrayOf(1, 2, 3)
        everySuspend { remoteTranslationService.readTranslation(RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo), content) } returns RemoteTranslation(
                RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
                MockContents.kjvBookNames, MockContents.kjvBookShortNames, MockContents.kjvVerses.toMap()
        )
        everySuspend { localTranslationStorage.saveTranslation(any(), any(), any(), any()) } returns Unit

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)
        translationRepository.importTranslation(MockContents.kjvTranslationInfo, content)

        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())
        verifySuspend(exactly(1)) {
            localTranslationStorage.saveTranslation(
                    MockContents.kjvDownloadedTranslationInfo, MockContents.kjvBookNames,
                    MockContents.kjvBookShortNames, MockContents.kjvVerses.toMap()
            )
        }
    }

    @Test
    fun `test downloadTranslation() internal`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.kjvDownloadedTranslationInfo)
        everySuspend {
            localTranslationStorage.saveTranslation(
                    MockContents.kjvDownloadedTranslationInfo, MockContents.kjvBookNames,
                    MockContents.kjvBookShortNames, MockContents.kjvVerses.toMap()
            )
        } returns Unit
        everySuspend { remoteTranslationService.removeTranslationCache(any()) } returns Unit

        val channel = Channel<Int>()
        everySuspend {
            remoteTranslationService.fetchTranslation(channel, RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo))
        } returns RemoteTranslation(
                RemoteTranslationInfo.fromTranslationInfo(MockContents.kjvTranslationInfo),
                MockContents.kjvBookNames, MockContents.kjvBookShortNames, MockContents.kjvVerses.toMap()
        )

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        launch {
            translationRepository.downloadTranslation(channel, MockContents.kjvTranslationInfo)
            channel.close()
        }

        var called = false
        channel.consumeEach { if (it == 100) called = true }
        assertTrue(called)
        verifySuspend(exactly(1)) {
            localTranslationStorage.saveTranslation(
                    MockContents.kjvDownloadedTranslationInfo, MockContents.kjvBookNames,
                    MockContents.kjvBookShortNames, MockContents.kjvVerses.toMap()
            )
        }
    }

    @Test
    fun `test removeTranslation() that does not exist`() = runTest {
        everySuspend { localTranslationStorage.removeTranslation(any()) } returns Unit
        everySuspend { remoteTranslationService.removeTranslationCache(any()) } returns Unit
        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)

        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
        assertTrue(translationRepository.availableTranslations.first().isEmpty())

        translationRepository.removeTranslation(TranslationInfo("non_exist", "name", "language", 12345L, false))
        assertTrue(translationRepository.availableTranslations.first().isEmpty())
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
    }

    @Test
    fun `test removeTranslation()`() = runTest {
        everySuspend { localTranslationStorage.readTranslations() } returns listOf(MockContents.cuvTranslationInfo, MockContents.kjvDownloadedTranslationInfo)
        everySuspend { localTranslationStorage.removeTranslation(MockContents.kjvDownloadedTranslationInfo) } returns Unit
        everySuspend { remoteTranslationService.removeTranslationCache(any()) } returns Unit

        val translationRepository = TranslationRepository(localTranslationStorage, remoteTranslationService, TestTimeProvider(), testScope)
        assertEquals(listOf(MockContents.cuvTranslationInfo), translationRepository.availableTranslations.first())
        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), translationRepository.downloadedTranslations.first())

        translationRepository.removeTranslation(MockContents.kjvDownloadedTranslationInfo)
        assertEquals(
                setOf(MockContents.kjvTranslationInfo, MockContents.cuvTranslationInfo),
                translationRepository.availableTranslations.first().toSet()
        )
        assertTrue(translationRepository.downloadedTranslations.first().isEmpty())
    }
}
