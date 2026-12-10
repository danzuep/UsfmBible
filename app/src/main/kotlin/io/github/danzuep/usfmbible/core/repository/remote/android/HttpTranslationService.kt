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

package io.github.danzuep.usfmbible.core.repository.remote.android

import android.content.Context
import co.touchlab.kermit.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.withContext
import io.github.danzuep.usfmbible.core.repository.remote.NetworkPolicy
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslation
import io.github.danzuep.usfmbible.core.repository.remote.TranslationCatalog
import io.github.danzuep.usfmbible.core.repository.remote.TranslationCatalogFormat
import io.github.danzuep.usfmbible.core.repository.remote.TranslationSourceConfiguration
import io.github.danzuep.usfmbible.core.repository.remote.TranslationVersions
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslationInfo
import io.github.danzuep.usfmbible.core.repository.remote.RemoteTranslationService
import io.github.danzuep.usfmbible.core.repository.remote.parseTranslationTable
import io.github.danzuep.usfmbible.core.repository.remote.readUsfmZip
import io.github.danzuep.usfmbible.core.repository.remote.toRemoteTranslation as buildRemoteTranslation
import io.github.danzuep.usfmbible.core.repository.remote.toRemoteTranslationInfo
import io.github.danzuep.usfmbible.ui.saveCopyright
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

private const val TAG = "HttpTranslationService"

class HttpTranslationService(
    private val context: Context,
    private val networkPolicy: NetworkPolicy = AndroidNetworkPolicy(context),
    private val catalog: TranslationCatalog = AssetTranslationCatalog(context),
    private val versions: TranslationVersions = AndroidTranslationVersions(context),
) : RemoteTranslationService {
    private val cacheDir: File by lazy { File(context.cacheDir, "translations").apply { mkdirs() } }

    override suspend fun fetchTranslations(): List<RemoteTranslationInfo> = withContext(Dispatchers.IO) {
        catalog.sources().flatMap { source ->
            try {
                if (source.catalog == TranslationCatalogFormat.HTML) networkPolicy.check()
                readTable(source).map { it.toRemoteTranslationInfo() }
            } catch (e: Exception) {
                Logger.withTag(TAG).w(e) { "Failed to read translations from ${source.pageUrl}" }
                emptyList()
            }
        }.distinctBy { it.shortName }
    }

    private fun readTable(source: TranslationSourceConfiguration) = when (source.catalog) {
        TranslationCatalogFormat.CSV -> catalog.rows(source.pageUrl)
        TranslationCatalogFormat.HTML -> parseTranslationTable(fetchText(source.pageUrl), source.pageUrl)
    }

    override suspend fun fetchTranslation(
            downloadProgress: SendChannel<Int>, translationInfo: RemoteTranslationInfo
    ): RemoteTranslation = withContext(Dispatchers.IO) {
        networkPolicy.check()
        val destination = File(cacheDir, translationInfo.shortName)
        var lastError: Exception? = null
        for (source in catalog.sources()) {
            val url = source.downloadUrl(translationInfo.shortName)
            try {
                // Read before downloading, so a file published in between is reported as an update next time.
                val version = runCatching { fetchLastModified(url) }.getOrNull()
                download(downloadProgress, url, translationInfo.size, destination)
                versions.save(translationInfo.shortName, version)
                return@withContext FileInputStream(destination).use { toRemoteTranslation(translationInfo, it) }
            } catch (e: Exception) {
                Logger.withTag(TAG).w(e) { "Failed to download ${translationInfo.shortName} from $url" }
                lastError = e
            }
        }
        throw lastError ?: IOException("No download site is available for ${translationInfo.shortName}")
    }

    internal fun toRemoteTranslation(translationInfo: RemoteTranslationInfo, inputStream: InputStream): RemoteTranslation =
            readUsfmZip(inputStream).let { zip ->
                zip.copyright?.let { context.saveCopyright(translationInfo.shortName, it) }
                buildRemoteTranslation(translationInfo, zip.books)
            }

    override suspend fun readTranslation(translationInfo: RemoteTranslationInfo, content: ByteArray): RemoteTranslation =
            withContext(Dispatchers.IO) { toRemoteTranslation(translationInfo, content.inputStream()) }

    /** Reads `bundled/list.tsv` (`id<TAB>name<TAB>language` per line) and the matching `bundled/translations/<id>.zip` USFM zips. */
    override suspend fun fetchBundledTranslations(): List<RemoteTranslation> = withContext(Dispatchers.IO) {
        val list = try {
            context.assets.open("bundled/list.tsv").use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (_: FileNotFoundException) {
            return@withContext emptyList()
        }
        list.lines().map { it.split('\t') }.filter { it.size >= 3 }.map { (shortName, name, language) ->
            val info = RemoteTranslationInfo(shortName.trim(), name.trim(), language.trim(), 0L)
            context.assets.open("bundled/translations/${info.shortName}.zip").use { toRemoteTranslation(info, it) }
        }
    }

    override suspend fun removeTranslationCache(translationInfo: RemoteTranslationInfo): Unit = withContext(Dispatchers.IO) {
        File(cacheDir, translationInfo.shortName).delete()
    }
}
