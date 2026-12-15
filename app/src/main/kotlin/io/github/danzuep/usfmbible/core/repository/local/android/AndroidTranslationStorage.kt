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
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.repository.local.LocalTranslationStorage
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import io.github.danzuep.usfmbible.core.repository.local.db.BibleDatabase
import io.github.danzuep.usfmbible.core.repository.local.db.SqlDelightStorage
import io.github.danzuep.usfmbible.ui.saveCopyright
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.ZipInputStream

class AndroidTranslationStorage(
    private val androidDatabase: AndroidDatabase,
    private val context: Context? = null,
) : LocalTranslationStorage {
    companion object {
        /** A database built by the release workflow with the translations already parsed, see docs/RELEASING.md. */
        const val PREBUILT_ASSET = "bundled/bundled.db"

        const val PREBUILT_COPYRIGHT_DIR = "bundled/copyright"

        /** Zipped [PREBUILT_ASSET] (one entry), preferred because SQLite compresses poorly in the APK's default deflate. */
        const val PREBUILT_ZIP_ASSET = "bundled/bundled.db.zip"

        private const val PREBUILT_DATABASE_NAME = "prebuilt-translations.db"
    }

    private val storage get() = androidDatabase.storage.translations

    override suspend fun readTranslationListRefreshTimestamp(): Long =
        withContext(Dispatchers.IO) { storage.readTranslationListRefreshTimestamp() }

    override suspend fun saveTranslationListRefreshTimestamp(timestamp: Long) {
        withContext(Dispatchers.IO) { storage.saveTranslationListRefreshTimestamp(timestamp) }
    }

    override suspend fun readDownloadLinks(): List<String> = withContext(Dispatchers.IO) { storage.readDownloadLinks() }

    override suspend fun saveDownloadLinks(links: List<String>) {
        withContext(Dispatchers.IO) { storage.saveDownloadLinks(links) }
    }

    override suspend fun readTranslations(): List<TranslationInfo> = withContext(Dispatchers.IO) { storage.readTranslations() }

    override suspend fun replaceTranslations(translations: List<TranslationInfo>) {
        withContext(Dispatchers.IO) { storage.replaceTranslations(translations) }
    }

    override suspend fun saveTranslation(
        translationInfo: TranslationInfo,
        bookNames: List<String>,
        bookShortNames: List<String>,
        verses: Map<Pair<Int, Int>, List<String>>,
    ) {
        withContext(Dispatchers.IO) {
            storage.saveTranslation(translationInfo, bookNames, bookShortNames, verses)
        }
    }

    override suspend fun removeTranslation(translationInfo: TranslationInfo) {
        withContext(Dispatchers.IO) { storage.removeTranslation(translationInfo) }
    }

    override suspend fun installPrebuiltTranslations(): Boolean = withContext(Dispatchers.IO) {
        val context = context ?: return@withContext false
        val file = File(context.cacheDir, PREBUILT_DATABASE_NAME)
        try {
            try {
                ZipInputStream(context.assets.open(PREBUILT_ZIP_ASSET).buffered()).use { zip ->
                    if (zip.nextEntry == null) return@withContext false
                    file.outputStream().use { zip.copyTo(it) }
                }
            } catch (_: FileNotFoundException) {
                try {
                    context.assets.open(PREBUILT_ASSET).use { input -> file.outputStream().use { input.copyTo(it) } }
                } catch (_: FileNotFoundException) {
                    return@withContext false
                }
            }
            installPrebuiltTranslations(file).also { if (it) installPrebuiltCopyrights(context) }
        } finally {
            file.delete()
        }
    }

    /** Keeps the copyright notices (markdown, one `<short name>.md` per translation) that were bundled next to the database. */
    private fun installPrebuiltCopyrights(context: Context) {
        context.assets.list(PREBUILT_COPYRIGHT_DIR)?.filter { it.endsWith(".md") }?.forEach { name ->
            val markdown = context.assets.open("$PREBUILT_COPYRIGHT_DIR/$name").bufferedReader().use { it.readText() }
            context.saveCopyright(name.removeSuffix(".md"), markdown)
        }
    }

    /** Reads canonical rows from a generated bundled database and saves them through the shared repository. */
    internal suspend fun installPrebuiltTranslations(file: File): Boolean {
        val context = androidDatabase.context
        val staged = context.getDatabasePath(PREBUILT_DATABASE_NAME)
        if (file.absoluteFile != staged.absoluteFile) file.copyTo(staged, overwrite = true)

        val driver = AndroidSqliteDriver(BibleDatabase.Schema, context, PREBUILT_DATABASE_NAME)
        try {
            val sourceDatabase = BibleDatabase(driver)
            val sourceStorage = SqlDelightStorage(sourceDatabase)
            val translations = sourceStorage.translations.readTranslations()
            if (translations.isEmpty()) return false

            for (translation in translations) {
                val bookRows = sourceDatabase.bibleQueries.selectBookNames(translation.shortName).executeAsList()
                val bookNames = bookRows.map { it.bookName }
                val bookShortNames = bookRows.map { it.bookShortName }
                val verses = buildMap {
                    sourceStorage.reading.readBookIndicesWithVerses(translation.shortName).forEach { bookIndex ->
                        for (chapterIndex in 0 until Bible.getChapterCount(bookIndex)) {
                            val chapter = sourceStorage.reading.readVerses(translation.shortName, bookIndex, chapterIndex)
                            if (chapter.isNotEmpty()) {
                                put(bookIndex to chapterIndex, chapter.map { it.text.text })
                            }
                        }
                    }
                }
                storage.saveTranslation(translation, bookNames, bookShortNames, verses)
            }
            return true
        } finally {
            driver.close()
            context.deleteDatabase(PREBUILT_DATABASE_NAME)
        }
    }
}
