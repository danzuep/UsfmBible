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

import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslationInfo
import io.github.danzuep.usfmbible.core.repository.remote.android.HttpTranslationService
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The release workflow supplies the translation as test assets and retrieves the generated bundle
 * from shared Downloads, where it survives Gradle uninstalling the test app.
 */
@RunWith(AndroidJUnit4::class)
class BundledDatabaseGenerator {
    @Test
    fun generate() = runBlocking<Unit> {
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        assumeTrue("No bundled-translation list supplied", testAssets.list("")?.contains("list.tsv") == true)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = HttpTranslationService(context)
        val androidDatabase = AndroidDatabase(context)
        try {
            val storage = AndroidTranslationStorage(androidDatabase)
            val shortNames = mutableListOf<String>()
            testAssets.open("list.tsv").bufferedReader().useLines { lines ->
                lines.map { it.split('\t') }
                    .filter { it.size >= 3 }
                    .forEach { (shortName, name, language) ->
                        shortNames.add(shortName.trim())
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
            // Build FTS indexes off-device so the bundled database ships search-ready.
            shortNames.forEach { shortName ->
                androidDatabase.storage.buildFtsIndex(shortName)
            }
        } finally {
            androidDatabase.close()
        }
        val outputDirectory = File(context.filesDir, "bundled").apply { mkdirs() }
        val output = File(outputDirectory, AndroidTranslationStorage.PREBUILT_ASSET.substringAfterLast('/'))
        context.getDatabasePath(AndroidDatabase.DATABASE_NAME).copyTo(output, overwrite = true)
        assertTrue(output.length() > 0)
        File(context.filesDir, "copyright").listFiles()?.forEach {
            it.copyTo(File(outputDirectory, "${AndroidTranslationStorage.PREBUILT_COPYRIGHT_DIR.substringAfterLast('/')}/${it.name}").apply { parentFile!!.mkdirs() }, overwrite = true)
        }

        val exportUri = context.contentResolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "usfmbible-bundled-export.zip")
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        ) ?: error("Unable to create the bundled database export")
        val exportStream = context.contentResolver.openOutputStream(exportUri)
            ?: error("Unable to open the bundled database export")
        ZipOutputStream(exportStream).use { zip ->
            outputDirectory.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val relativePath = file.relativeTo(outputDirectory).path.replace(File.separatorChar, '/')
                    zip.putNextEntry(ZipEntry("bundled/$relativePath"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
        }
        val published = context.contentResolver.update(
            exportUri,
            ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
            null,
            null
        )
        assertTrue(published == 1)
    }
}
