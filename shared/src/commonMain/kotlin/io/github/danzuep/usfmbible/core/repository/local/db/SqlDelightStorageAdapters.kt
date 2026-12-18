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

package io.github.danzuep.usfmbible.core.repository.local.db

import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.Bookmark
import io.github.danzuep.usfmbible.core.Constants
import io.github.danzuep.usfmbible.core.Highlight
import io.github.danzuep.usfmbible.core.Note
import io.github.danzuep.usfmbible.core.ReadingProgress
import io.github.danzuep.usfmbible.core.ReadingTimeline
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseAnnotation
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.VerseSearchQuery
import io.github.danzuep.usfmbible.core.containsWholeWord
import io.github.danzuep.usfmbible.core.removeRuby
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingProgressStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalSettingsStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalTranslationStorage
import io.github.danzuep.usfmbible.core.repository.local.LocalVerseAnnotationStorage
import io.github.danzuep.usfmbible.core.stripStructure
import io.github.danzuep.usfmbible.core.toKeywords
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val KEY_CURRENT_BOOK_INDEX = "currentBookIndex"
private const val KEY_CURRENT_CHAPTER_INDEX = "currentChapterIndex"
private const val KEY_CURRENT_VERSE_INDEX = "currentVerseIndex"
private const val KEY_READING_TIMELINE = "readingTimeline"
private const val KEY_READING_TIMELINE_LIMIT = "readingTimelineLimit"
private const val KEY_CURRENT_TRANSLATION = "currentTranslation"
private const val KEY_PARALLEL_TRANSLATIONS = "parallelTranslations"
private const val KEY_TRANSLATION_LIST_REFRESH_TIMESTAMP = "translationListRefreshTimestamp"
private const val KEY_DOWNLOAD_LINKS = "downloadLinks"
private const val KEY_CONTINUOUS_READING_DAYS = "continuousReadingDays"
private const val KEY_LAST_READING_TIMESTAMP = "lastReadingTimestamp"
private const val KEY_SCREEN_ON = "screenOn"
private const val KEY_NIGHT_MODE = "nightMode"
private const val KEY_FONT_SIZE_SCALE = "fontSizeScale"
private const val KEY_SIMPLE_READING_MODE_ON = "simpleReadingModeOn"
private const val KEY_SHOW_SEARCH_BUTTON = "showSearchButton"
private const val KEY_DEFAULT_HIGHLIGHT_COLOR = "defaultHighlightColor"
private const val KEY_RUBY_ON = "rubyOn"
private const val KEY_SHOW_EXTRA_PARATEXT_ON = "showExtraParatextOn"
private const val KEY_DATA_POLICY = "dataPolicy"
private const val DAY_MILLIS = 86_400_000L

internal class SqlDelightReadingStorage(
    private val queries: BibleQueries,
    private val ftsIndex: SqlDelightFts5Index?,
) : LocalReadingStorage {
    override suspend fun readCurrentVerseIndex(): VerseIndex = VerseIndex(
        queries.selectMetadata(KEY_CURRENT_BOOK_INDEX).executeAsOneOrNull()?.toIntOrNull() ?: 0,
        queries.selectMetadata(KEY_CURRENT_CHAPTER_INDEX).executeAsOneOrNull()?.toIntOrNull() ?: 0,
        queries.selectMetadata(KEY_CURRENT_VERSE_INDEX).executeAsOneOrNull()?.toIntOrNull() ?: 0,
    )

    override suspend fun saveCurrentVerseIndex(verseIndex: VerseIndex) {
        saveMetadata(
            queries,
            KEY_CURRENT_BOOK_INDEX to verseIndex.bookIndex.toString(),
            KEY_CURRENT_CHAPTER_INDEX to verseIndex.chapterIndex.toString(),
            KEY_CURRENT_VERSE_INDEX to verseIndex.verseIndex.toString(),
        )
    }

    override suspend fun readTimeline(): List<VerseIndex> =
        ReadingTimeline.parse(queries.selectMetadata(KEY_READING_TIMELINE).executeAsOneOrNull().orEmpty())

    override suspend fun saveTimeline(timeline: List<VerseIndex>) {
        saveMetadata(queries, KEY_READING_TIMELINE to ReadingTimeline.serialize(timeline))
    }

    override suspend fun readTimelineLimit(): Int =
        queries.selectMetadata(KEY_READING_TIMELINE_LIMIT).executeAsOneOrNull()?.toIntOrNull()
            ?.coerceIn(ReadingTimeline.MIN_LIMIT, ReadingTimeline.MAX_LIMIT) ?: ReadingTimeline.DEFAULT_LIMIT

    override suspend fun saveTimelineLimit(limit: Int) {
        saveMetadata(queries, KEY_READING_TIMELINE_LIMIT to limit.toString())
    }

    override suspend fun readCurrentTranslation(): String =
        queries.selectMetadata(KEY_CURRENT_TRANSLATION).executeAsOneOrNull().orEmpty()

    override suspend fun saveCurrentTranslation(translationShortName: String) {
        saveMetadata(queries, KEY_CURRENT_TRANSLATION to translationShortName)
    }

    override suspend fun readParallelTranslations(): List<String> =
        queries.selectMetadata(KEY_PARALLEL_TRANSLATIONS).executeAsOneOrNull()
            ?.takeIf { it.isNotEmpty() }?.split('-') ?: emptyList()

    override suspend fun saveParallelTranslations(parallelTranslations: List<String>) {
        saveMetadata(queries, KEY_PARALLEL_TRANSLATIONS to parallelTranslations.joinToString("-"))
    }

    override suspend fun readBookNames(translationShortName: String): List<String> =
        queries.selectBookNames(translationShortName).executeAsList().map { it.bookName.removeRuby() }

    override suspend fun readBookShortNames(translationShortName: String): List<String> =
        queries.selectBookNames(translationShortName).executeAsList().map { it.bookShortName.removeRuby() }

    override suspend fun readBookIndicesWithVerses(translationShortName: String): Set<Int> =
        queries.selectVerseBookIndices(translationShortName).executeAsList().map { it.toInt() }.toSet()

    override suspend fun readVerses(translationShortName: String, bookIndex: Int, chapterIndex: Int): List<Verse> =
        queries.selectVerses(translationShortName, bookIndex.toLong(), chapterIndex.toLong())
            .executeAsList().map { row ->
                Verse(
                    VerseIndex(row.bookIndex.toInt(), row.chapterIndex.toInt(), row.verseIndex.toInt()),
                    Verse.Text(translationShortName, row.rawText),
                    emptyList(),
                )
            }

    override suspend fun readVerses(
        translationShortName: String,
        parallelTranslations: List<String>,
        bookIndex: Int,
        chapterIndex: Int,
    ): List<Verse> {
        val primary = readVerseTexts(translationShortName, bookIndex, chapterIndex)
        val parallel = parallelTranslations.map { readVerseTexts(it, bookIndex, chapterIndex) }
        val count = max(primary.size, parallel.maxOfOrNull { it.size } ?: 0)
        return (0 until count).map { verseIndex ->
            Verse(
                VerseIndex(bookIndex, chapterIndex, verseIndex),
                primary.getOrNull(verseIndex) ?: Verse.Text(translationShortName, ""),
                parallel.mapIndexed { index, verses ->
                    verses.getOrNull(verseIndex) ?: Verse.Text(parallelTranslations[index], "")
                },
            )
        }
    }

    override suspend fun readVerses(
        translationShortName: String,
        verseIndexes: List<VerseIndex>,
    ): Map<VerseIndex, Verse> {
        val result = HashMap<VerseIndex, Verse>()
        verseIndexes.groupBy { it.bookIndex to it.chapterIndex }.forEach { (chapter, indexes) ->
            val requested = indexes.map { it.verseIndex }.toSet()
            queries.selectVerses(translationShortName, chapter.first.toLong(), chapter.second.toLong())
                .executeAsList()
                .filter { it.verseIndex.toInt() in requested }
                .forEach { row ->
                    val index = VerseIndex(row.bookIndex.toInt(), row.chapterIndex.toInt(), row.verseIndex.toInt())
                    result[index] = Verse(index, Verse.Text(translationShortName, row.rawText.stripStructure()), emptyList())
                }
        }
        return result
    }

    override suspend fun search(query: VerseSearchQuery): List<Verse> {
        if (query.keyword.isBlank() || (!query.includeOldTestament && !query.includeNewTestament)) return emptyList()
        val keywords = query.keyword.toKeywords()
        if (keywords.isEmpty()) return emptyList()
        if (queries.selectTranslationInfoByShortName(query.translation).executeAsOneOrNull() == null) return emptyList()

        val indexedCandidates = ftsIndex?.searchCandidates(
            query.translation,
            keywords,
            query.includeOldTestament,
            query.includeNewTestament,
            Bible.OLD_TESTAMENT_COUNT,
            Bible.CANON_BOOK_COUNT,
        )
        val candidates = indexedCandidates ?: queries.selectVerseSearchCandidatesForTestaments(
                translationShortName = query.translation,
                rawText = "%${keywords.first()}%",
                includeOldTestament = query.includeOldTestament,
                oldTestamentCount = Bible.OLD_TESTAMENT_COUNT.toLong(),
                includeNewTestament = query.includeNewTestament,
                canonBookCount = Bible.CANON_BOOK_COUNT.toLong(),
            ).executeAsList()
        return filterVerseSearchCandidates(candidates.map { row ->
            Verse(
                VerseIndex(row.bookIndex.toInt(), row.chapterIndex.toInt(), row.verseIndex.toInt()),
                Verse.Text(query.translation, row.rawText.stripStructure()),
                emptyList(),
            )
        }, query, keywords)
    }

    private fun readVerseTexts(translation: String, bookIndex: Int, chapterIndex: Int): List<Verse.Text> =
        queries.selectVerses(translation, bookIndex.toLong(), chapterIndex.toLong()).executeAsList()
            .map { Verse.Text(translation, it.rawText.stripStructure()) }
}

internal fun filterVerseSearchCandidates(
    candidates: List<Verse>,
    query: VerseSearchQuery,
    keywords: List<String> = query.keyword.toKeywords(),
): List<Verse> {
    if (query.limit < 0) return emptyList()
    val result = ArrayList<Verse>(minOf(query.limit.toLong() + 1, candidates.size.toLong()).toInt())
    for (verse in candidates) {
        val bookIndex = verse.verseIndex.bookIndex
        if ((!query.includeOldTestament && bookIndex < Bible.OLD_TESTAMENT_COUNT)
            || (!query.includeNewTestament && bookIndex >= Bible.OLD_TESTAMENT_COUNT)
            || bookIndex >= Bible.CANON_BOOK_COUNT) continue

        val text = verse.text.text.stripStructure()
        val matches = keywords.all { keyword ->
            text.contains(keyword, ignoreCase = true) && (!query.wholeWords || text.containsWholeWord(keyword))
        }
        if (matches) {
            result += verse.copy(text = verse.text.copy(text = text))
            if (result.size > query.limit) break
        }
    }
    return result
}

internal class SqlDelightTranslationStorage(
    private val database: BibleDatabase,
    private val ftsIndex: SqlDelightFts5Index?,
) : LocalTranslationStorage {
    private val queries get() = database.bibleQueries

    // Builds FTS indexes in the background after a translation is saved, so it's
    // usually ready by the time the user first searches without blocking install.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override suspend fun readTranslationListRefreshTimestamp(): Long =
        queries.selectMetadata(KEY_TRANSLATION_LIST_REFRESH_TIMESTAMP).executeAsOneOrNull()?.toLongOrNull() ?: 0L

    override suspend fun saveTranslationListRefreshTimestamp(timestamp: Long) {
        saveMetadata(queries, KEY_TRANSLATION_LIST_REFRESH_TIMESTAMP to timestamp.toString())
    }

    override suspend fun readDownloadLinks(): List<String> =
        queries.selectMetadata(KEY_DOWNLOAD_LINKS).executeAsOneOrNull().orEmpty().lines()
            .map { it.trim() }.filter { it.isNotEmpty() }

    override suspend fun saveDownloadLinks(links: List<String>) {
        saveMetadata(queries, KEY_DOWNLOAD_LINKS to links.joinToString("\n"))
    }

    override suspend fun readTranslations(): List<TranslationInfo> = queries.selectTranslationInfo().executeAsList()
        .map { TranslationInfo(it.shortName, it.name, it.language, it.size, it.downloaded) }

    override suspend fun replaceTranslations(translations: List<TranslationInfo>) {
        val incoming = translations.associateBy { it.shortName }
        database.transaction {
            val existing = queries.selectTranslationInfo().executeAsList()
            existing.filter { !it.downloaded && it.shortName !in incoming }.forEach {
                queries.deleteTranslationInfo(it.shortName)
            }
            translations.forEach { translation ->
                val keepDownloaded = existing.any { it.shortName == translation.shortName && it.downloaded }
                saveTranslationInfo(translation.copy(downloaded = translation.downloaded || keepDownloaded))
            }
        }
    }

    override suspend fun saveTranslation(
        translationInfo: TranslationInfo,
        bookNames: List<String>,
        bookShortNames: List<String>,
        verses: Map<Pair<Int, Int>, List<String>>,
    ) {
        database.transaction {
            queries.deleteBookNames(translationInfo.shortName)
            queries.deleteVerses(translationInfo.shortName)
            saveTranslationInfo(translationInfo.copy(downloaded = true))
            ftsIndex?.markDirty(translationInfo.shortName)
            bookNames.zip(bookShortNames).forEachIndexed { index, (name, shortName) ->
                queries.insertBookName(translationInfo.shortName, index.toLong(), name, shortName)
            }
            verses.forEach { (chapter, texts) ->
                texts.forEachIndexed { verseIndex, text ->
                    queries.insertVerse(
                        translationInfo.shortName,
                        chapter.first.toLong(),
                        chapter.second.toLong(),
                        verseIndex.toLong(),
                        text,
                    )
                }
            }
        }
        // FTS index is built in the background after install so it's usually ready
        // by the time the user first searches, without blocking translation install.
        scope.launch {
            ftsIndex?.ensureReady(translationInfo.shortName)
        }
    }

    override suspend fun removeTranslation(translationInfo: TranslationInfo) {
        database.transaction {
            queries.deleteBookNames(translationInfo.shortName)
            queries.deleteVerses(translationInfo.shortName)
            saveTranslationInfo(translationInfo.copy(downloaded = false))
            ftsIndex?.markDirty(translationInfo.shortName)
        }
    }

    private fun saveTranslationInfo(translation: TranslationInfo) {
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

internal class SqlDelightSettingsStorage(private val queries: BibleQueries) : LocalSettingsStorage {
    override suspend fun readSettings(): Settings {
        fun value(key: String, default: String): String = queries.selectMetadata(key).executeAsOneOrNull() ?: default
        val defaults = Settings.DEFAULT
        return Settings(
            value(KEY_SCREEN_ON, defaults.keepScreenOn.toString()).toBoolean(),
            value(KEY_NIGHT_MODE, defaults.nightMode.toString()).toInt(),
            value(KEY_FONT_SIZE_SCALE, defaults.fontSizeScale.toString()).toFloat(),
            value(KEY_SIMPLE_READING_MODE_ON, defaults.simpleReadingModeOn.toString()).toBoolean(),
            value(KEY_SHOW_SEARCH_BUTTON, defaults.showSearchButton.toString()).toBoolean(),
            value(KEY_DEFAULT_HIGHLIGHT_COLOR, defaults.defaultHighlightColor.toString()).toInt(),
            value(KEY_RUBY_ON, defaults.rubyOn.toString()).toBoolean(),
            value(KEY_SHOW_EXTRA_PARATEXT_ON, defaults.showExtraParatextOn.toString()).toBoolean(),
            value(KEY_DATA_POLICY, defaults.dataPolicy.toString()).toInt(),
        )
    }

    override suspend fun saveSettings(settings: Settings) {
        saveMetadata(
            queries,
            KEY_SCREEN_ON to settings.keepScreenOn.toString(),
            KEY_NIGHT_MODE to settings.nightMode.toString(),
            KEY_FONT_SIZE_SCALE to settings.fontSizeScale.toString(),
            KEY_SIMPLE_READING_MODE_ON to settings.simpleReadingModeOn.toString(),
            KEY_SHOW_SEARCH_BUTTON to settings.showSearchButton.toString(),
            KEY_DEFAULT_HIGHLIGHT_COLOR to settings.defaultHighlightColor.toString(),
            KEY_RUBY_ON to settings.rubyOn.toString(),
            KEY_SHOW_EXTRA_PARATEXT_ON to settings.showExtraParatextOn.toString(),
            KEY_DATA_POLICY to settings.dataPolicy.toString(),
        )
    }
}

internal class SqlDelightReadingProgressStorage(private val database: BibleDatabase) : LocalReadingProgressStorage {
    private val queries get() = database.bibleQueries

    override suspend fun trackReadingProgress(
        bookIndex: Int,
        chapterIndex: Int,
        timeSpentInMills: Long,
        timestamp: Long,
    ) {
        database.transaction {
            val current = queries.selectReadingProgressByChapter(bookIndex.toLong(), chapterIndex.toLong())
                .executeAsOneOrNull()
            val previousTimestamp = current?.lastReadingTimestamp ?: 0L
            if (previousTimestamp < timestamp) {
                queries.insertReadingProgress(
                    bookIndex.toLong(),
                    chapterIndex.toLong(),
                    (current?.readCount ?: 0L) + 1,
                    (current?.timeSpentInMillis ?: 0L) + timeSpentInMills,
                    timestamp,
                )
            }

            val days = queries.selectMetadata(KEY_CONTINUOUS_READING_DAYS).executeAsOneOrNull()?.toIntOrNull() ?: 0
            val lastTimestamp = queries.selectMetadata(KEY_LAST_READING_TIMESTAMP).executeAsOneOrNull()?.toLongOrNull() ?: 0L
            if (lastTimestamp < timestamp) {
                val daysSince = timestamp / DAY_MILLIS - lastTimestamp / DAY_MILLIS
                val continuousDays = when (daysSince) {
                    0L -> max(1, days)
                    1L -> days + 1
                    else -> 1
                }
                saveMetadata(
                    queries,
                    KEY_CONTINUOUS_READING_DAYS to continuousDays.toString(),
                    KEY_LAST_READING_TIMESTAMP to timestamp.toString(),
                )
            }
        }
    }

    override suspend fun read(): ReadingProgress = database.transactionWithResult {
        val days = queries.selectMetadata(KEY_CONTINUOUS_READING_DAYS).executeAsOneOrNull()?.toIntOrNull() ?: 1
        val timestamp = queries.selectMetadata(KEY_LAST_READING_TIMESTAMP).executeAsOneOrNull()?.toLongOrNull() ?: 0L
        ReadingProgress(
            days,
            timestamp,
            queries.selectAllReadingProgress().executeAsList().map {
                ReadingProgress.ChapterReadingStatus(
                    it.bookIndex.toInt(), it.chapterIndex.toInt(), it.readCount.toInt(),
                    it.timeSpentInMillis, it.lastReadingTimestamp,
                )
            },
        )
    }

    override suspend fun save(readingProgress: ReadingProgress) {
        database.transaction {
            saveMetadata(
                queries,
                KEY_CONTINUOUS_READING_DAYS to readingProgress.continuousReadingDays.toString(),
                KEY_LAST_READING_TIMESTAMP to readingProgress.lastReadingTimestamp.toString(),
            )
            readingProgress.chapterReadingStatus.forEach {
                queries.insertReadingProgress(
                    it.bookIndex.toLong(), it.chapterIndex.toLong(), it.readCount.toLong(),
                    it.timeSpentInMillis, it.lastReadingTimestamp,
                )
            }
        }
    }
}

private fun saveMetadata(queries: BibleQueries, vararg entries: Pair<String, String>) {
    queries.transaction {
        entries.forEach { (key, value) -> queries.insertMetadata(key, value) }
    }
}

private fun readSortOrder(queries: BibleQueries, key: String): Int =
    queries.selectMetadata(key).executeAsOneOrNull()?.toIntOrNull() ?: Constants.DEFAULT_SORT_ORDER

internal abstract class SqlDelightAnnotationStorage<T : VerseAnnotation>(
    protected val database: BibleDatabase,
    private val sortOrderKey: String,
) : LocalVerseAnnotationStorage<T> {
    protected val queries get() = database.bibleQueries

    abstract fun bySortOrder(sortOrder: Int): List<T>
    abstract fun byChapter(bookIndex: Int, chapterIndex: Int): List<T>
    abstract fun byVerse(verseIndex: VerseIndex): T
    abstract fun saveOne(annotation: T)
    abstract fun deleteOne(verseIndex: VerseIndex)
    open fun searchNotes(query: String): List<T> = throw UnsupportedOperationException("Search not supported")

    override suspend fun readSortOrder(): Int = readSortOrder(queries, sortOrderKey)

    override suspend fun saveSortOrder(sortOrder: Int) {
        require(sortOrder == Constants.SORT_BY_DATE || sortOrder == Constants.SORT_BY_BOOK) {
            "Unsupported sort order - $sortOrder"
        }
        saveMetadata(queries, sortOrderKey to sortOrder.toString())
    }

    override suspend fun read(sortOrder: Int): List<T> {
        require(sortOrder == Constants.SORT_BY_DATE || sortOrder == Constants.SORT_BY_BOOK) {
            "Unsupported sort order - $sortOrder"
        }
        return bySortOrder(sortOrder)
    }

    override suspend fun read(bookIndex: Int, chapterIndex: Int): List<T> = byChapter(bookIndex, chapterIndex)

    override suspend fun read(verseIndex: VerseIndex): T = byVerse(verseIndex)

    override suspend fun search(query: String): List<T> = if (query.isBlank()) emptyList() else searchNotes(query)

    override suspend fun save(verseAnnotation: T) {
        database.transaction { saveOne(verseAnnotation) }
    }

    override suspend fun save(verseAnnotations: List<T>) {
        database.transaction { verseAnnotations.forEach(::saveOne) }
    }

    override suspend fun remove(verseIndex: VerseIndex) {
        database.transaction { deleteOne(verseIndex) }
    }

    protected fun checkSort(sortOrder: Int) {
        require(sortOrder == Constants.SORT_BY_DATE || sortOrder == Constants.SORT_BY_BOOK) {
            "Unsupported sort order - $sortOrder"
        }
    }
}

internal class SqlDelightBookmarkStorage(database: BibleDatabase) :
    SqlDelightAnnotationStorage<Bookmark>(database, "bookmarksSortOrder") {
    override fun bySortOrder(sortOrder: Int): List<Bookmark> {
        checkSort(sortOrder)
        val rows = if (sortOrder == Constants.SORT_BY_DATE) queries.selectBookmarksByDate() else queries.selectBookmarksByBook()
        return rows.executeAsList().map { Bookmark(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.timestamp) }
    }

    override fun byChapter(bookIndex: Int, chapterIndex: Int): List<Bookmark> =
        queries.selectBookmarksByChapter(bookIndex.toLong(), chapterIndex.toLong()).executeAsList()
            .map { Bookmark(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.timestamp) }

    override fun byVerse(verseIndex: VerseIndex): Bookmark =
        queries.selectBookmarkByVerse(verseIndex.bookIndex.toLong(), verseIndex.chapterIndex.toLong(), verseIndex.verseIndex.toLong())
            .executeAsOneOrNull()?.let { Bookmark(verseIndex, it.timestamp) } ?: Bookmark(verseIndex, -1L)

    override fun saveOne(annotation: Bookmark) {
        queries.insertBookmark(annotation.verseIndex.bookIndex.toLong(), annotation.verseIndex.chapterIndex.toLong(),
            annotation.verseIndex.verseIndex.toLong(), annotation.timestamp)
    }

    override fun deleteOne(verseIndex: VerseIndex) {
        queries.deleteBookmark(verseIndex.bookIndex.toLong(), verseIndex.chapterIndex.toLong(), verseIndex.verseIndex.toLong())
    }
}

internal class SqlDelightHighlightStorage(database: BibleDatabase) :
    SqlDelightAnnotationStorage<Highlight>(database, "highlightsSortOrder") {
    override fun bySortOrder(sortOrder: Int): List<Highlight> {
        checkSort(sortOrder)
        val rows = if (sortOrder == Constants.SORT_BY_DATE) queries.selectHighlightsByDate() else queries.selectHighlightsByBook()
        return rows.executeAsList().map {
            Highlight(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.color.toInt(), it.timestamp)
        }
    }

    override fun byChapter(bookIndex: Int, chapterIndex: Int): List<Highlight> =
        queries.selectHighlightsByChapter(bookIndex.toLong(), chapterIndex.toLong()).executeAsList().map {
            Highlight(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.color.toInt(), it.timestamp)
        }

    override fun byVerse(verseIndex: VerseIndex): Highlight =
        queries.selectHighlightByVerse(verseIndex.bookIndex.toLong(), verseIndex.chapterIndex.toLong(), verseIndex.verseIndex.toLong())
            .executeAsOneOrNull()?.let { Highlight(verseIndex, it.color.toInt(), it.timestamp) }
            ?: Highlight(verseIndex, Highlight.COLOR_NONE, -1L)

    override fun saveOne(annotation: Highlight) {
        queries.insertHighlight(annotation.verseIndex.bookIndex.toLong(), annotation.verseIndex.chapterIndex.toLong(),
            annotation.verseIndex.verseIndex.toLong(), annotation.timestamp, annotation.color.toLong())
    }

    override fun deleteOne(verseIndex: VerseIndex) {
        queries.deleteHighlight(verseIndex.bookIndex.toLong(), verseIndex.chapterIndex.toLong(), verseIndex.verseIndex.toLong())
    }
}

internal class SqlDelightNoteStorage(database: BibleDatabase) :
    SqlDelightAnnotationStorage<Note>(database, "notesSortOrder") {
    override fun bySortOrder(sortOrder: Int): List<Note> {
        checkSort(sortOrder)
        val rows = if (sortOrder == Constants.SORT_BY_DATE) queries.selectNotesByDate() else queries.selectNotesByBook()
        return rows.executeAsList().map {
            Note(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.note, it.timestamp)
        }
    }

    override fun byChapter(bookIndex: Int, chapterIndex: Int): List<Note> =
        queries.selectNotesByChapter(bookIndex.toLong(), chapterIndex.toLong()).executeAsList().map {
            Note(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.note, it.timestamp)
        }

    override fun byVerse(verseIndex: VerseIndex): Note =
        queries.selectNoteByVerse(verseIndex.bookIndex.toLong(), verseIndex.chapterIndex.toLong(), verseIndex.verseIndex.toLong())
            .executeAsOneOrNull()?.let { Note(verseIndex, it.note, it.timestamp) } ?: Note(verseIndex, "", -1L)

    override fun saveOne(annotation: Note) {
        queries.insertNote(annotation.verseIndex.bookIndex.toLong(), annotation.verseIndex.chapterIndex.toLong(),
            annotation.verseIndex.verseIndex.toLong(), annotation.timestamp, annotation.note)
    }

    override fun deleteOne(verseIndex: VerseIndex) {
        queries.deleteNote(verseIndex.bookIndex.toLong(), verseIndex.chapterIndex.toLong(), verseIndex.verseIndex.toLong())
    }

    override fun searchNotes(query: String): List<Note> {
        val keywords = query.toKeywords()
        if (keywords.isEmpty()) return emptyList()
        return queries.selectAllNotes().executeAsList().asSequence().filter { row ->
            keywords.all { row.note.contains(it, ignoreCase = true) }
        }.map {
            Note(VerseIndex(it.bookIndex.toInt(), it.chapterIndex.toInt(), it.verseIndex.toInt()), it.note, it.timestamp)
        }.toList()
    }
}
