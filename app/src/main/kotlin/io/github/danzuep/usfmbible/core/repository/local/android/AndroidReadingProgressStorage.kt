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

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.danzuep.usfmbible.core.ReadingProgress
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingProgressStorage
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase

class AndroidReadingProgressStorage(private val androidDatabase: AndroidDatabase) : LocalReadingProgressStorage {
    override suspend fun trackReadingProgress(bookIndex: Int, chapterIndex: Int, timeSpentInMills: Long, timestamp: Long) {
        withContext(Dispatchers.IO) {
            androidDatabase.storage.progress.trackReadingProgress(bookIndex, chapterIndex, timeSpentInMills, timestamp)
        }
    }

    override suspend fun read(): ReadingProgress = withContext(Dispatchers.IO) { androidDatabase.storage.progress.read() }

    override suspend fun save(readingProgress: ReadingProgress) {
        withContext(Dispatchers.IO) { androidDatabase.storage.progress.save(readingProgress) }
    }
}
