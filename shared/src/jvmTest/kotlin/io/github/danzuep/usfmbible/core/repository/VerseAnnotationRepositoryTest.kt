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
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.Bookmark
import io.github.danzuep.usfmbible.core.Constants
import io.github.danzuep.usfmbible.core.repository.local.LocalVerseAnnotationStorage
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class VerseAnnotationRepositoryTest : BaseUnitTest() {
    private lateinit var localVerseAnnotationStorage: LocalVerseAnnotationStorage<Bookmark>

    @BeforeTest
    override fun setup() {
        super.setup()

        localVerseAnnotationStorage = mock()
    }

    @Test
    fun `test sortOrder from constructor`() = runTest {
        everySuspend { localVerseAnnotationStorage.readSortOrder() } returns Constants.SORT_BY_BOOK

        val verseAnnotationRepository = VerseAnnotationRepository(localVerseAnnotationStorage, testScope)
        assertEquals(Constants.SORT_BY_BOOK, verseAnnotationRepository.sortOrder.first())
    }

    @Test
    fun `test sortOrder from constructor with exception`() = runTest {
        everySuspend { localVerseAnnotationStorage.readSortOrder() } throws RuntimeException("Random exception")

        val verseAnnotationRepository = VerseAnnotationRepository(localVerseAnnotationStorage, testScope)
        assertEquals(Constants.DEFAULT_SORT_ORDER, verseAnnotationRepository.sortOrder.first())
    }

    @Test
    fun `test saveSortOrder()`() = runTest {
        everySuspend { localVerseAnnotationStorage.readSortOrder() } returns Constants.DEFAULT_SORT_ORDER
        everySuspend { localVerseAnnotationStorage.saveSortOrder(Constants.SORT_BY_BOOK) } returns Unit

        val verseAnnotationRepository = VerseAnnotationRepository(localVerseAnnotationStorage, testScope)
        assertEquals(Constants.DEFAULT_SORT_ORDER, verseAnnotationRepository.sortOrder.first())

        verseAnnotationRepository.saveSortOrder(Constants.SORT_BY_BOOK)
        verifySuspend(exactly(1)) { localVerseAnnotationStorage.saveSortOrder(Constants.SORT_BY_BOOK) }
        assertEquals(Constants.SORT_BY_BOOK, verseAnnotationRepository.sortOrder.first())
    }
}
