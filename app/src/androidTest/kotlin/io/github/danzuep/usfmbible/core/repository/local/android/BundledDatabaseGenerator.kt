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
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslationInfo
import io.github.danzuep.usfmbible.core.repository.remote.android.HttpTranslationService
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The release workflow supplies `list.tsv` and `translations/<id>.zip` as test assets, then pulls the
 * generated database and copyright notices from the app's external files.
 */
@RunWith(AndroidJUnit4::class)
class BundledDatabaseGenerator {
    @Test
    fun generate() = runBlocking<Unit> {
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        assumeTrue("No bundled-translation list supplied", testAssets.list("")?.contains("list.tsv") == true)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val service = HttpTranslationService(context)
        val androidDatabase = AndroidDatabase(context)
        try {
            val storage = AndroidTranslationStorage(androidDatabase)
            testAssets.open("list.tsv").bufferedReader().useLines { lines ->
                lines.map { it.split('\t') }
                    .filter { it.size >= 3 }
                    .forEach { (shortName, name, language) ->
                        val info = RemoteTranslationInfo(shortName.trim(), name.trim(), language.trim(), 0L)
                        val translation = testAssets.open("translations/${info.shortName}.zip")
                            .use { service.toRemoteTranslation(info, it) }
                        storage.saveTranslation(
                            translation.translationInfo.toTranslationInfo(true),
                            translation.bookNames,
                            translation.bookShortNames,
                            translation.verses
                        )
                    }
            }
            androidDatabase.writableDatabase.disableWriteAheadLogging()
        } finally {
            androidDatabase.close()
        }
        val outputDirectory = File(context.getExternalFilesDir(null), "bundled").apply { mkdirs() }
        val output = File(outputDirectory, AndroidTranslationStorage.PREBUILT_ASSET.substringAfterLast('/'))
        context.getDatabasePath(AndroidDatabase.DATABASE_NAME).copyTo(output, overwrite = true)
        assertTrue(output.length() > 0)
        File(context.filesDir, "copyright").listFiles()?.forEach {
            it.copyTo(File(outputDirectory, "${AndroidTranslationStorage.PREBUILT_COPYRIGHT_DIR.substringAfterLast('/')}/${it.name}").apply { parentFile!!.mkdirs() }, overwrite = true)
        }
    }
}
