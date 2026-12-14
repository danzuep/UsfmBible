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

package io.github.danzuep.usfmbible.core.repository.remote

data class UsfmArchiveEntry(val name: String, val content: ByteArray, val isDirectory: Boolean = false)

data class UsfmArchive(val books: Map<String, ScriptureBook>, val copyright: String?)

/** Turns archive entries into shared scripture data; platform code is responsible only for decoding the ZIP container. */
fun readUsfmArchive(entries: Sequence<UsfmArchiveEntry>): UsfmArchive {
    fun baseName(name: String) = name.substringAfterLast('/')

    val books = hashMapOf<String, ScriptureBook>()
    var copyrightPage: Pair<String, ByteArray>? = null
    var licenceFile: Pair<String, ByteArray>? = null
    for (entry in entries) {
        if (entry.isDirectory) continue
        val name = baseName(entry.name)
        val isCopyrightPage = name.equals("copr.htm", ignoreCase = true)
        val isLicence = name.startsWith("licence", true) || name.startsWith("license", true)
        when {
            isCopyrightPage && copyrightPage == null -> copyrightPage = entry.name to entry.content
            isLicence && licenceFile == null -> licenceFile = entry.name to entry.content
            !isCopyrightPage && !isLicence ->
                readUsfmBook(entry.name, entry.content)?.let { books[it.code] = it }
        }
    }

    val copyright = (copyrightPage ?: licenceFile)?.let { (name, bytes) ->
        val text = bytes.decodeToString()
        if (baseName(name).endsWith(".htm", true) || baseName(name).endsWith(".html", true)) {
            copyrightHtmlToMarkdown(text)
        } else {
            text.trim()
        }
    }?.ifEmpty { null }
    return UsfmArchive(books, copyright)
}
