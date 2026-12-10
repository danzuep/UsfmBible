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

package io.github.danzuep.usfmbible.core.repository.remote.android

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

data class SupplementalDownloadResult(val file: File, val changed: Boolean)

class AndroidSupplementalDownloadStorage internal constructor(
    private val storageDirectory: File,
    private val connectionFactory: (String) -> HttpURLConnection = ::openHttpConnection,
) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "supplemental-downloads"))

    fun displayName(url: String): String = fileName(url)

    fun isDownloaded(url: String): Boolean = targetFile(url).isFile

    fun download(
        url: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        ensureActive: () -> Unit = {},
    ): SupplementalDownloadResult {
        val uri = URI(url)
        require(uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) {
            "Download links must use HTTP or HTTPS"
        }
        require(!uri.host.isNullOrBlank()) { "Download link must include a host" }

        val destination = targetFile(url)
        val directory = requireNotNull(destination.parentFile)
        check(directory.exists() || directory.mkdirs()) { "Could not create download storage directory" }
        val temporary = File(directory, ".${UUID.randomUUID()}.download")
        val connection = connectionFactory(url).apply {
            connectTimeout = 30_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }

        try {
            val response = connection.responseCode
            if (response !in 200..299) throw IOException("HTTP $response while downloading $url")
            val totalBytes = connection.contentLengthLong
            onProgress(0, totalBytes)
            connection.inputStream.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloadedBytes = 0L
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        onProgress(downloadedBytes, totalBytes)
                    }
                }
            }

            val changed = !destination.isFile || !sameContent(destination, temporary, ensureActive)
            if (changed) replaceAtomically(temporary, destination) else temporary.delete()
            return SupplementalDownloadResult(destination, changed)
        } catch (error: Exception) {
            temporary.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun targetFile(url: String): File =
        File(File(storageDirectory, url.sha256()), fileName(url))

    private fun fileName(url: String): String =
        runCatching { URI(url).path.substringAfterLast('/') }
            .getOrNull()
            ?.takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) && it != "." && it != ".." }
            ?: "resource.zip"

    private fun sameContent(first: File, second: File, ensureActive: () -> Unit): Boolean {
        if (first.length() != second.length()) return false
        FileInputStream(first).use { firstInput ->
            FileInputStream(second).use { secondInput ->
                val firstBuffer = ByteArray(DEFAULT_BUFFER_SIZE)
                val secondBuffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    ensureActive()
                    val firstRead = firstInput.read(firstBuffer)
                    val secondRead = secondInput.read(secondBuffer)
                    if (firstRead != secondRead) return false
                    if (firstRead < 0) return true
                    for (index in 0 until firstRead) {
                        if (firstBuffer[index] != secondBuffer[index]) return false
                    }
                }
            }
        }
    }

    private fun replaceAtomically(temporary: File, destination: File) {
        val backup = File(destination.parentFile, ".${UUID.randomUUID()}.backup")
        val hadOriginal = destination.exists()
        if (hadOriginal && !destination.renameTo(backup)) throw IOException("Could not preserve the previous download")
        if (!temporary.renameTo(destination)) {
            if (hadOriginal && !backup.renameTo(destination)) {
                throw IOException("Could not restore the previous download from ${backup.name}")
            }
            throw IOException("Could not save the downloaded file")
        }
        backup.delete()
    }
}

private fun openHttpConnection(url: String): HttpURLConnection =
    URL(url).openConnection() as HttpURLConnection

private fun String.sha256(): String =
    MessageDigest.getInstance("SHA-256")
        .digest(toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
