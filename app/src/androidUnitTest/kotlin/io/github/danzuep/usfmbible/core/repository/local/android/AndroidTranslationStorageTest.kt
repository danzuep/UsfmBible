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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import io.github.danzuep.usfmbible.tests.MockContents
import io.github.danzuep.usfmbible.tests.toMap
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class AndroidTranslationStorageTest : BaseSqliteTest() {
    private lateinit var androidTranslationStorage: AndroidTranslationStorage

    @BeforeTest
    override fun setup() {
        super.setup()
        androidTranslationStorage = AndroidTranslationStorage(androidDatabase)
    }

    @Test
    fun testReadEmpty() = runTest {
        assertTrue(androidTranslationStorage.readTranslations().isEmpty())
        assertEquals(0L, androidTranslationStorage.readTranslationListRefreshTimestamp())
    }

    @Test
    fun testTranslationMetadataRoundTrips() = runTest {
        androidTranslationStorage.saveTranslationListRefreshTimestamp(12345678L)
        androidTranslationStorage.saveDownloadLinks(listOf("https://example.com/resource.zip"))

        assertEquals(12345678L, androidTranslationStorage.readTranslationListRefreshTimestamp())
        assertEquals(listOf("https://example.com/resource.zip"), androidTranslationStorage.readDownloadLinks())
    }

    @Test
    fun testSaveThenReadAndPreserveDownloadedTranslationsWhenCatalogRefreshes() = runTest {
        androidTranslationStorage.replaceTranslations(listOf(MockContents.kjvDownloadedTranslationInfo))
        androidTranslationStorage.replaceTranslations(listOf(MockContents.kjvTranslationInfo))

        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), androidTranslationStorage.readTranslations())
    }

    @Test
    fun testSaveTranslationReplacesExistingRows() = runTest {
        androidTranslationStorage.saveTranslation(
            MockContents.kjvDownloadedTranslationInfo,
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap(),
        )
        androidTranslationStorage.saveTranslation(
            MockContents.kjvDownloadedTranslationInfo,
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap(),
        )

        assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), androidTranslationStorage.readTranslations())
        assertEquals(
            MockContents.kjvVerses,
            androidDatabase.storage.reading.readVerses(
                MockContents.kjvShortName,
                MockContents.kjvVerses.first().verseIndex.bookIndex,
                MockContents.kjvVerses.first().verseIndex.chapterIndex,
            ),
        )
    }

    @Test
    fun testRemoveTranslationLeavesMetadataButRemovesCanonicalRows() = runTest {
        androidTranslationStorage.saveTranslation(
            MockContents.kjvTranslationInfo,
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap(),
        )

        androidTranslationStorage.removeTranslation(MockContents.kjvTranslationInfo)

        assertEquals(listOf(MockContents.kjvTranslationInfo), androidTranslationStorage.readTranslations())
        assertTrue(androidDatabase.storage.reading.readBookNames(MockContents.kjvShortName).isEmpty())
        assertTrue(androidDatabase.storage.reading.readVerses(MockContents.kjvShortName, 0, 0).isEmpty())
    }

    @Test
    fun testInstallPrebuiltTranslations() = runTest {
        androidTranslationStorage.saveTranslation(
            MockContents.kjvDownloadedTranslationInfo,
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap(),
        )
        androidDatabase.close()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prebuilt = File.createTempFile("prebuilt", ".db")
        try {
            context.getDatabasePath(AndroidDatabase.DATABASE_NAME).copyTo(prebuilt, overwrite = true)
            context.deleteDatabase(AndroidDatabase.DATABASE_NAME)
            androidDatabase = AndroidDatabase(context)
            androidTranslationStorage = AndroidTranslationStorage(androidDatabase)
            androidTranslationStorage.saveDownloadLinks(listOf("https://example.com/resource.zip"))

            assertTrue(androidTranslationStorage.installPrebuiltTranslations(prebuilt))

            assertEquals(listOf(MockContents.kjvDownloadedTranslationInfo), androidTranslationStorage.readTranslations())
            assertEquals(MockContents.kjvBookNames, androidDatabase.storage.reading.readBookNames(MockContents.kjvShortName))
            assertEquals(
                MockContents.kjvVerses,
                androidDatabase.storage.reading.readVerses(
                    MockContents.kjvShortName,
                    MockContents.kjvVerses.first().verseIndex.bookIndex,
                    MockContents.kjvVerses.first().verseIndex.chapterIndex,
                ),
            )
            assertEquals(listOf("https://example.com/resource.zip"), androidTranslationStorage.readDownloadLinks())
        } finally {
            prebuilt.delete()
        }
    }

    @Test
    fun testInstallPrebuiltTranslationsWithoutContext() = runTest {
        assertFalse(androidTranslationStorage.installPrebuiltTranslations())
    }

    @Test
    fun testTranslationsShareOneCanonicalStorageTable() = runTest {
        androidTranslationStorage.saveTranslation(
            MockContents.kjvDownloadedTranslationInfo,
            MockContents.kjvBookNames,
            MockContents.kjvBookShortNames,
            MockContents.kjvVerses.toMap(),
        )
        androidTranslationStorage.saveTranslation(
            TranslationInfo("second", "Second", "en", 1, true),
            MockContents.cuvBookNames,
            MockContents.cuvBookShortNames,
            MockContents.cuvVerses.toMap(),
        )

        assertEquals(setOf(MockContents.kjvShortName, "second"), androidTranslationStorage.readTranslations().map { it.shortName }.toSet())
        assertEquals(MockContents.kjvVerses, androidDatabase.storage.reading.readVerses(MockContents.kjvShortName, 0, 0))
        assertEquals(MockContents.cuvVerses, androidDatabase.storage.reading.readVerses("second", 0, 0))
    }
}
