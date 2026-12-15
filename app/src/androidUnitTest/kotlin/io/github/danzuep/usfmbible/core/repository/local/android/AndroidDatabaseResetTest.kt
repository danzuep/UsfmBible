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

package io.github.danzuep.usfmbible.core.repository.local.android

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.SQLiteMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class AndroidDatabaseResetTest : BaseUnitTest() {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun openingTheSqlDelightDatabaseDoesNotMigrateOrReuseThePreReleaseSchema() = runTest {
        val oldName = "DATABASE_USFMBIBLE"
        context.deleteDatabase(oldName)
        context.deleteDatabase(AndroidDatabase.DATABASE_NAME)
        val legacyFile = context.getDatabasePath(oldName)
        SQLiteDatabase.openOrCreateDatabase(legacyFile, null).use { legacy ->
            legacy.execSQL("CREATE TABLE metadata(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            legacy.execSQL("INSERT INTO metadata VALUES('currentTranslation', 'engwebp')")
            legacy.execSQL("CREATE TABLE engwebp(bookIndex INTEGER, chapterIndex INTEGER, verseIndex INTEGER, text TEXT)")
            legacy.version = 1
        }

        val database = AndroidDatabase(context)
        try {
            assertFalse(legacyFile.absolutePath == context.getDatabasePath(AndroidDatabase.DATABASE_NAME).absolutePath)
            assertTrue(legacyFile.exists())
            assertTrue(database.storage.translations.readTranslations().isEmpty())
            assertTrue(File(context.getDatabasePath(AndroidDatabase.DATABASE_NAME).path).length() > 0L)
        } finally {
            database.close()
            context.deleteDatabase(oldName)
            context.deleteDatabase(AndroidDatabase.DATABASE_NAME)
        }
    }
}
