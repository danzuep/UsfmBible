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

package io.github.danzuep.usfmbible.core.repository.local.android.db

import io.github.danzuep.usfmbible.core.ReadingProgress
import io.github.danzuep.usfmbible.core.repository.local.db.BibleDatabase

class ReadingProgressDao(private val database: BibleDatabase) {
    fun save(chapterReadingStatus: ReadingProgress.ChapterReadingStatus) {
        database.bibleQueries.insertReadingProgress(
            chapterReadingStatus.bookIndex.toLong(),
            chapterReadingStatus.chapterIndex.toLong(),
            chapterReadingStatus.readCount.toLong(),
            chapterReadingStatus.timeSpentInMillis,
            chapterReadingStatus.lastReadingTimestamp,
        )
    }

    fun read(): List<ReadingProgress.ChapterReadingStatus> =
        database.bibleQueries.selectAllReadingProgress().executeAsList().map {
            ReadingProgress.ChapterReadingStatus(
                it.bookIndex.toInt(),
                it.chapterIndex.toInt(),
                it.readCount.toInt(),
                it.timeSpentInMillis,
                it.lastReadingTimestamp,
            )
        }

    fun read(bookIndex: Int, chapterIndex: Int): ReadingProgress.ChapterReadingStatus =
        database.bibleQueries.selectReadingProgressByChapter(bookIndex.toLong(), chapterIndex.toLong())
            .executeAsOneOrNull()
            ?.let {
                ReadingProgress.ChapterReadingStatus(
                    it.bookIndex.toInt(), it.chapterIndex.toInt(), it.readCount.toInt(),
                    it.timeSpentInMillis, it.lastReadingTimestamp,
                )
            }
            ?: ReadingProgress.ChapterReadingStatus(bookIndex, chapterIndex, 0, 0L, 0L)
}
