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

import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.repository.local.db.BibleDatabase

class TranslationInfoDao(private val database: BibleDatabase) {
    fun read(): List<TranslationInfo> = database.bibleQueries.selectTranslationInfo().executeAsList().map {
        TranslationInfo(it.shortName, it.name, it.language, it.size, it.downloaded)
    }

    fun replace(translations: List<TranslationInfo>) {
        database.transaction {
            database.bibleQueries.selectTranslationInfo().executeAsList().forEach {
                database.bibleQueries.deleteTranslationInfo(it.shortName)
            }
            translations.forEach(::save)
        }
    }

    fun save(translation: TranslationInfo) {
        val queries = database.bibleQueries
        queries.insertTranslationInfo(
            translation.shortName,
            translation.name,
            translation.language,
            translation.size,
            translation.downloaded,
        )
        queries.updateTranslationInfo(
            translation.name,
            translation.language,
            translation.size,
            translation.downloaded,
            translation.shortName,
        )
    }
}
