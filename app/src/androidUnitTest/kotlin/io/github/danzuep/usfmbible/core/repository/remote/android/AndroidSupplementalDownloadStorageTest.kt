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

import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class AndroidSupplementalDownloadStorageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `keeps a download and replaces it only when content changes`() {
        val url = "https://example.org/grc_sbl-nt.zip"
        var content = byteArrayOf(1, 2, 3)
        val storage = AndroidSupplementalDownloadStorage(temporaryFolder.newFolder()) {
            TestConnection(url, content)
        }

        assertEquals("grc_sbl-nt.zip", storage.displayName(url))
        assertFalse(storage.isDownloaded(url))

        val first = storage.download(url)
        assertTrue(first.changed)
        assertTrue(storage.isDownloaded(url))
        assertContentEquals(content, first.file.readBytes())

        val unchanged = storage.download(url)
        assertFalse(unchanged.changed)
        assertEquals(first.file, unchanged.file)
        assertContentEquals(content, unchanged.file.readBytes())

        content = byteArrayOf(4, 5, 6)
        val updated = storage.download(url)
        assertTrue(updated.changed)
        assertContentEquals(content, updated.file.readBytes())
    }

    private class TestConnection(url: String, private val content: ByteArray) : HttpURLConnection(URL(url)) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = HTTP_OK
        override fun getContentLengthLong() = content.size.toLong()
        override fun getInputStream() = ByteArrayInputStream(content)
    }
}
