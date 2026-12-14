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

import java.io.InputStream
import java.io.BufferedInputStream
import java.util.zip.ZipInputStream

/**
 * Reads a USFM zip (as published by eBible.org), or a single plain USFM book (`.usfm`/`.sfm`), into the books of
 * [BOOK_CODES], keyed by USFM code.
 */
internal fun readUsfmZip(input: InputStream): UsfmArchive {
    val stream = if (input.markSupported()) input else BufferedInputStream(input)
    stream.mark(2)
    val signature = ByteArray(2)
    val read = stream.read(signature)
    stream.reset()
    // Zip files start with the "PK" signature, anything else is treated as a single USFM book.
    if (!(read == 2 && signature[0] == 'P'.code.toByte() && signature[1] == 'K'.code.toByte())) {
        return readUsfmArchive(sequenceOf(UsfmArchiveEntry("book.usfm", stream.readBytes())))
    }
    return ZipInputStream(stream).use { zip ->
        readUsfmArchive(sequence {
            while (true) {
                val entry = zip.nextEntry ?: break
                yield(UsfmArchiveEntry(entry.name, if (entry.isDirectory) ByteArray(0) else zip.readBytes(), entry.isDirectory))
            }
        })
    }
}
