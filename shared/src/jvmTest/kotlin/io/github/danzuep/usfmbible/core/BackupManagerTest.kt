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

package io.github.danzuep.usfmbible.core

import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.repository.ReadingProgressRepositoryOperations
import io.github.danzuep.usfmbible.core.repository.VerseAnnotationRepositoryOperations
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class BackupManagerTest : BaseUnitTest() {
    private lateinit var serializer: BackupManager.Serializer
    private lateinit var bookmarkRepository: VerseAnnotationRepositoryOperations<Bookmark>
    private lateinit var highlightRepository: VerseAnnotationRepositoryOperations<Highlight>
    private lateinit var noteRepository: VerseAnnotationRepositoryOperations<Note>
    private lateinit var readingProgressRepository: ReadingProgressRepositoryOperations
    private lateinit var backupManager: BackupManager

    @BeforeTest
    override fun setup() {
        super.setup()

        serializer = mock()
        bookmarkRepository = mock()
        everySuspend { bookmarkRepository.read(Constants.SORT_BY_BOOK) } returns emptyList<Bookmark>()
        everySuspend { bookmarkRepository.save(any<Bookmark>()) } returns Unit
        everySuspend { bookmarkRepository.save(any<List<Bookmark>>()) } returns Unit
        highlightRepository = mock()
        everySuspend { highlightRepository.read(Constants.SORT_BY_BOOK) } returns emptyList<Highlight>()
        everySuspend { highlightRepository.save(any<Highlight>()) } returns Unit
        everySuspend { highlightRepository.save(any<List<Highlight>>()) } returns Unit
        noteRepository = mock()
        everySuspend { noteRepository.read(Constants.SORT_BY_BOOK) } returns emptyList<Note>()
        everySuspend { noteRepository.save(any<Note>()) } returns Unit
        everySuspend { noteRepository.save(any<List<Note>>()) } returns Unit
        readingProgressRepository = mock()
        everySuspend { readingProgressRepository.read() } returns ReadingProgress(0, 0L, emptyList())
        everySuspend { readingProgressRepository.save(any()) } returns Unit

        backupManager = BackupManager(serializer, bookmarkRepository, highlightRepository, noteRepository, readingProgressRepository)
    }

    @Test
    fun `test prepareForBackup()`() = runTest {
        every { serializer.serialize(any()) } returns "random value"
        assertEquals("random value", backupManager.prepareForBackup())
    }

    @Test(expected = RuntimeException::class)
    fun `test prepareForBackup() with exception`(): Unit = runTest {
        every { serializer.serialize(any()) } throws RuntimeException("Random exception")

        backupManager.prepareForBackup()
        fail()
    }

    @Test(expected = RuntimeException::class)
    fun `test prepareForBackup() with failure in async operations`(): Unit = runTest {
        everySuspend { bookmarkRepository.read(Constants.SORT_BY_BOOK) } throws RuntimeException("Random exception")

        backupManager.prepareForBackup()
        fail()
    }

    @Test
    fun `test restore() with minimum content`() = runTest {
        every { serializer.deserialize("") } returns BackupManager.Data(emptyList(), emptyList(), emptyList(), ReadingProgress(1, 2L, emptyList()))
        everySuspend { readingProgressRepository.save(ReadingProgress(1, 2L, emptyList())) } returns Unit

        backupManager.restore("")
        verifySuspend(exactly(1)) {
            bookmarkRepository.save(emptyList())
            highlightRepository.save(emptyList())
            noteRepository.save(emptyList())
            readingProgressRepository.save(ReadingProgress(1, 2L, emptyList()))
        }
    }

    @Test
    fun `test restore() with bookmarks`() = runTest {
        everySuspend { bookmarkRepository.read(Constants.SORT_BY_BOOK) } returns listOf(
                Bookmark(VerseIndex(0, 1, 2), 3L),
                Bookmark(VerseIndex(4, 5, 6), 7L)
        )
        every { serializer.deserialize("") } returns BackupManager.Data(
                listOf(
                        Bookmark(VerseIndex(0, 1, 2), 33L),
                        Bookmark(VerseIndex(0, 1, 3), 456L),
                        Bookmark(VerseIndex(4, 5, 6), 1L)
                ),
                emptyList(),
                emptyList(),
                ReadingProgress(0, 0L, emptyList())
        )

        backupManager.restore("")
        verifySuspend(exactly(1)) {
            bookmarkRepository.save(listOf(
                    Bookmark(VerseIndex(0, 1, 2), 33L),
                    Bookmark(VerseIndex(0, 1, 3), 456L),
                    Bookmark(VerseIndex(4, 5, 6), 7L)
            ))
            highlightRepository.save(emptyList())
            noteRepository.save(emptyList())
            readingProgressRepository.save(ReadingProgress(0, 0L, emptyList()))
        }
    }

    @Test
    fun `test restore() with highlights`() = runTest {
        everySuspend { highlightRepository.read(Constants.SORT_BY_BOOK) } returns listOf(
                Highlight(VerseIndex(0, 1, 2), Highlight.COLOR_YELLOW, 3L),
                Highlight(VerseIndex(4, 5, 6), Highlight.COLOR_BLUE, 7L)
        )
        every { serializer.deserialize("") } returns BackupManager.Data(
                emptyList(),
                listOf(
                        Highlight(VerseIndex(0, 1, 2), Highlight.COLOR_GREEN, 33L),
                        Highlight(VerseIndex(0, 1, 3), Highlight.COLOR_PINK, 456L),
                        Highlight(VerseIndex(4, 5, 6), Highlight.COLOR_PURPLE, 1L)
                ),
                emptyList(),
                ReadingProgress(0, 0L, emptyList())
        )

        backupManager.restore("")
        verifySuspend(exactly(1)) {
            bookmarkRepository.save(emptyList())
            highlightRepository.save(listOf(
                    Highlight(VerseIndex(0, 1, 2), Highlight.COLOR_GREEN, 33L),
                    Highlight(VerseIndex(0, 1, 3), Highlight.COLOR_PINK, 456L),
                    Highlight(VerseIndex(4, 5, 6), Highlight.COLOR_BLUE, 7L)
            ))
            noteRepository.save(emptyList())
            readingProgressRepository.save(ReadingProgress(0, 0L, emptyList()))
        }
    }

    @Test
    fun `test restore() with notes`() = runTest {
        everySuspend { noteRepository.read(Constants.SORT_BY_BOOK) } returns listOf(
                Note(VerseIndex(0, 1, 2), "random note", 3L),
                Note(VerseIndex(4, 5, 6), "random note 2", 7L)
        )
        every { serializer.deserialize("") } returns BackupManager.Data(
                emptyList(),
                emptyList(),
                listOf(
                        Note(VerseIndex(0, 1, 2), "newer random note", 33L),
                        Note(VerseIndex(0, 1, 3), "another random note", 456L),
                        Note(VerseIndex(4, 5, 6), "older random note", 1L)
                ),
                ReadingProgress(0, 0L, emptyList())
        )

        backupManager.restore("")
        verifySuspend(exactly(1)) {
            bookmarkRepository.save(emptyList())
            highlightRepository.save(emptyList())
            noteRepository.save(listOf(
                    Note(VerseIndex(0, 1, 2), "newer random note", 33L),
                    Note(VerseIndex(0, 1, 3), "another random note", 456L),
                    Note(VerseIndex(4, 5, 6), "random note 2", 7L)
            ))
            readingProgressRepository.save(ReadingProgress(0, 0L, emptyList()))
        }
    }

    @Test
    fun `test restore() with reading progress`() = runTest {
        everySuspend { readingProgressRepository.read() } returns ReadingProgress(
                continuousReadingDays = 0,
                lastReadingTimestamp = 0L,
                chapterReadingStatus = listOf(
                        ReadingProgress.ChapterReadingStatus(0, 1, 2, 3L, 4L),
                        ReadingProgress.ChapterReadingStatus(5, 6, 7, 8L, 9L)
                )
        )
        every { serializer.deserialize("") } returns BackupManager.Data(
                emptyList(),
                emptyList(),
                emptyList(),
                ReadingProgress(
                        continuousReadingDays = 1,
                        lastReadingTimestamp = 2L,
                        chapterReadingStatus = listOf(
                                ReadingProgress.ChapterReadingStatus(0, 1, 2, 3L, 55L),
                                ReadingProgress.ChapterReadingStatus(1, 2, 3, 4L, 5L),
                                ReadingProgress.ChapterReadingStatus(5, 6, 7, 2L, 1L)
                        )
                )
        )

        backupManager.restore("")
        verifySuspend(exactly(1)) {
            bookmarkRepository.save(emptyList())
            highlightRepository.save(emptyList())
            noteRepository.save(emptyList())
            readingProgressRepository.save(ReadingProgress(
                    continuousReadingDays = 1,
                    lastReadingTimestamp = 2L,
                    chapterReadingStatus = listOf(
                            ReadingProgress.ChapterReadingStatus(0, 1, 2, 3L, 55L),
                            ReadingProgress.ChapterReadingStatus(1, 2, 3, 4L, 5L),
                            ReadingProgress.ChapterReadingStatus(5, 6, 7, 8L, 9L)
                    )
            ))
        }
    }

    @Test
    fun `test restore()`() = runTest {
        everySuspend { bookmarkRepository.read(Constants.SORT_BY_BOOK) } returns listOf(
                Bookmark(VerseIndex(0, 1, 2), 3L),
                Bookmark(VerseIndex(4, 5, 6), 7L)
        )
        everySuspend { highlightRepository.read(Constants.SORT_BY_BOOK) } returns listOf(
                Highlight(VerseIndex(0, 1, 2), Highlight.COLOR_YELLOW, 3L),
                Highlight(VerseIndex(4, 5, 6), Highlight.COLOR_BLUE, 7L)
        )
        everySuspend { noteRepository.read(Constants.SORT_BY_BOOK) } returns listOf(
                Note(VerseIndex(0, 1, 2), "random note", 3L),
                Note(VerseIndex(4, 5, 6), "random note 2", 7L)
        )
        everySuspend { readingProgressRepository.read() } returns ReadingProgress(0, 0L, listOf(
                ReadingProgress.ChapterReadingStatus(0, 1, 2, 3L, 4L),
                ReadingProgress.ChapterReadingStatus(5, 6, 7, 8L, 9L)
        ))
        every { serializer.deserialize("") } returns BackupManager.Data(
                listOf(
                        Bookmark(VerseIndex(0, 1, 2), 33L),
                        Bookmark(VerseIndex(0, 1, 3), 456L),
                        Bookmark(VerseIndex(4, 5, 6), 1L)
                ),
                listOf(
                        Highlight(VerseIndex(0, 1, 2), Highlight.COLOR_GREEN, 33L),
                        Highlight(VerseIndex(0, 1, 3), Highlight.COLOR_PINK, 456L),
                        Highlight(VerseIndex(4, 5, 6), Highlight.COLOR_PURPLE, 1L)
                ),
                listOf(
                        Note(VerseIndex(0, 1, 2), "newer random note", 33L),
                        Note(VerseIndex(0, 1, 3), "another random note", 456L),
                        Note(VerseIndex(4, 5, 6), "older random note", 1L)
                ),
                ReadingProgress(
                        continuousReadingDays = 1,
                        lastReadingTimestamp = 2L,
                        chapterReadingStatus = listOf(
                                ReadingProgress.ChapterReadingStatus(0, 1, 2, 3L, 55L),
                                ReadingProgress.ChapterReadingStatus(1, 2, 3, 4L, 5L),
                                ReadingProgress.ChapterReadingStatus(5, 6, 7, 2L, 1L)
                        )
                )
        )

        backupManager.restore("")
        verifySuspend(exactly(1)) {
            bookmarkRepository.save(listOf(
                    Bookmark(VerseIndex(0, 1, 2), 33L),
                    Bookmark(VerseIndex(0, 1, 3), 456L),
                    Bookmark(VerseIndex(4, 5, 6), 7L)
            ))
            highlightRepository.save(listOf(
                    Highlight(VerseIndex(0, 1, 2), Highlight.COLOR_GREEN, 33L),
                    Highlight(VerseIndex(0, 1, 3), Highlight.COLOR_PINK, 456L),
                    Highlight(VerseIndex(4, 5, 6), Highlight.COLOR_BLUE, 7L)
            ))
            noteRepository.save(listOf(
                    Note(VerseIndex(0, 1, 2), "newer random note", 33L),
                    Note(VerseIndex(0, 1, 3), "another random note", 456L),
                    Note(VerseIndex(4, 5, 6), "random note 2", 7L)
            ))
            readingProgressRepository.save(ReadingProgress(
                    continuousReadingDays = 1,
                    lastReadingTimestamp = 2L,
                    chapterReadingStatus = listOf(
                            ReadingProgress.ChapterReadingStatus(0, 1, 2, 3L, 55L),
                            ReadingProgress.ChapterReadingStatus(1, 2, 3, 4L, 5L),
                            ReadingProgress.ChapterReadingStatus(5, 6, 7, 8L, 9L)
                    )
            ))
        }
    }
}
