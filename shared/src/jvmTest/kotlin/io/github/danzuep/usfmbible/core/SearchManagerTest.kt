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
import dev.mokkery.everySuspend
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.repository.BibleReadingRepositoryOperations
import io.github.danzuep.usfmbible.core.repository.VerseAnnotationRepositoryOperations
import io.github.danzuep.usfmbible.core.repository.remote.BOOK_CODES
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import io.github.danzuep.usfmbible.tests.MockContents
import kotlin.test.*

class SearchManagerTest : BaseUnitTest() {
    private lateinit var bibleReadingRepository: BibleReadingRepositoryOperations
    private lateinit var bookmarkRepository: VerseAnnotationRepositoryOperations<Bookmark>
    private lateinit var highlightRepository: VerseAnnotationRepositoryOperations<Highlight>
    private lateinit var noteRepository: VerseAnnotationRepositoryOperations<Note>
    private lateinit var searchManager: SearchManager

    @BeforeTest
    override fun setup() {
        super.setup()

        bibleReadingRepository = mock()
        every { bibleReadingRepository.currentTranslation } returns flowOf(MockContents.kjvShortName)
        everySuspend { bibleReadingRepository.readBookNames(any()) } returns MockContents.kjvBookNames
        everySuspend { bibleReadingRepository.readBookShortNames(any()) } returns MockContents.kjvBookShortNames
        everySuspend { bibleReadingRepository.readVerses(any(), any()) } returns emptyMap()
        everySuspend { bibleReadingRepository.search(any()) } returns emptyList()

        bookmarkRepository = mock()
        everySuspend { bookmarkRepository.read(Constants.SORT_BY_BOOK) } returns emptyList()

        highlightRepository = mock()
        everySuspend { highlightRepository.read(Constants.SORT_BY_BOOK) } returns emptyList()

        noteRepository = mock()
        everySuspend { noteRepository.search(any()) } returns emptyList()

        searchManager = SearchManager(bibleReadingRepository, bookmarkRepository, highlightRepository, noteRepository)
    }

    @Test
    fun `test search() with verses from New Testament only`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 0), VerseIndex(0, 0, 1)))
        } returns mapOf(Pair(VerseIndex(0, 0, 0), MockContents.kjvVerses[0]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "query", true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])

        searchManager.saveConfiguration(SearchConfiguration(false, true, false, false, false))
        val actual = searchManager.search("query")
        assertTrue(actual.verses.isEmpty())
        assertTrue(actual.bookmarks.isEmpty())
        assertTrue(actual.highlights.isEmpty())
        assertTrue(actual.notes.isEmpty())
    }

    @Test
    fun `test search() with verses and bookmarks`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 0), VerseIndex(0, 0, 1)))
        } returns mapOf(Pair(VerseIndex(0, 0, 0), MockContents.kjvVerses[0]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God", true, true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend {
            bookmarkRepository.read(Constants.SORT_BY_BOOK)
        } returns listOf(Bookmark(VerseIndex(0, 0, 0), 12345L), Bookmark(VerseIndex(0, 0, 1), 12345L))

        val actual = searchManager.search("God")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertEquals(listOf(Pair(Bookmark(VerseIndex(0, 0, 0), 12345L), MockContents.kjvVerses[0])), actual.bookmarks)
        assertTrue(actual.highlights.isEmpty())
        assertTrue(actual.notes.isEmpty())
    }

    @Test
    fun `test search() truncates to the maximum number of results`() = runTest {
        val matches = List(MAX_SEARCH_RESULTS + 1) { MockContents.kjvVerses[0] }
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God", true, true, true))
        } returns matches

        val actual = searchManager.search("God")
        assertEquals(MAX_SEARCH_RESULTS, actual.verses.size)
        assertTrue(actual.truncated)
    }

    @Test
    fun `test search() with verses excluding bookmarks`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 0), VerseIndex(0, 0, 1)))
        } returns mapOf(Pair(VerseIndex(0, 0, 0), MockContents.kjvVerses[0]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God", true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend {
            bookmarkRepository.read(Constants.SORT_BY_BOOK)
        } returns listOf(Bookmark(VerseIndex(0, 0, 0), 12345L), Bookmark(VerseIndex(0, 0, 1), 12345L))

        searchManager.saveConfiguration(SearchConfiguration(true, true, false, true, true))
        val actual = searchManager.search("God")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertTrue(actual.bookmarks.isEmpty())
        assertTrue(actual.highlights.isEmpty())
        assertTrue(actual.notes.isEmpty())
    }

    @Test
    fun `test search() with verses and highlights`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 0), VerseIndex(0, 0, 1)))
        } returns mapOf(Pair(VerseIndex(0, 0, 0), MockContents.kjvVerses[0]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God", true, true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend {
            highlightRepository.read(Constants.SORT_BY_BOOK)
        } returns listOf(Highlight(VerseIndex(0, 0, 0), Highlight.COLOR_PINK, 12345L), Highlight(VerseIndex(0, 0, 1), Highlight.COLOR_BLUE, 12345L))

        val actual = searchManager.search("God")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertTrue(actual.bookmarks.isEmpty())
        assertEquals(listOf(Pair(Highlight(VerseIndex(0, 0, 0), Highlight.COLOR_PINK, 12345L), MockContents.kjvVerses[0])), actual.highlights)
        assertTrue(actual.notes.isEmpty())
    }

    @Test
    fun `test search() with verses excluding highlights`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 0), VerseIndex(0, 0, 1)))
        } returns mapOf(Pair(VerseIndex(0, 0, 0), MockContents.kjvVerses[0]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God", true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend {
            highlightRepository.read(Constants.SORT_BY_BOOK)
        } returns listOf(Highlight(VerseIndex(0, 0, 0), Highlight.COLOR_PINK, 12345L), Highlight(VerseIndex(0, 0, 1), Highlight.COLOR_BLUE, 12345L))

        searchManager.saveConfiguration(SearchConfiguration(true, true, true, false, true))
        val actual = searchManager.search("God")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertTrue(actual.bookmarks.isEmpty())
        assertTrue(actual.highlights.isEmpty())
        assertTrue(actual.notes.isEmpty())
    }

    @Test
    fun `test search() with verses and notes`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(
                    MockContents.kjvShortName,
                    listOf(VerseIndex(0, 0, 9), VerseIndex(1, 2, 3))
            )
        } returns mapOf(Pair(VerseIndex(0, 0, 9), MockContents.kjvVerses[9]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "query", true, true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend { noteRepository.search("query") } returns listOf(
                Note(VerseIndex(0, 0, 9), "a note about query", 12345L),
                // no verse is available for this note, should be ignored
                // Upstream issue 153
                Note(VerseIndex(1, 2, 3), "should be ignored", 54321L)
        )

        val actual = searchManager.search("query")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertTrue(actual.bookmarks.isEmpty())
        assertTrue(actual.highlights.isEmpty())
        assertEquals(listOf(Pair(Note(VerseIndex(0, 0, 9), "a note about query", 12345L), MockContents.kjvVerses[9])), actual.notes)
    }

    @Test
    fun `test search() with verses excluding notes`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(
                    MockContents.kjvShortName,
                    listOf(VerseIndex(0, 0, 9), VerseIndex(1, 2, 3))
            )
        } returns mapOf(Pair(VerseIndex(0, 0, 9), MockContents.kjvVerses[9]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "query", true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend { noteRepository.search("query") } returns listOf(
                Note(VerseIndex(0, 0, 9), "just a note", 12345L),
                // no verse is available for this note, should be ignored
                // Upstream issue 153
                Note(VerseIndex(1, 2, 3), "should be ignored", 54321L)
        )

        searchManager.saveConfiguration(SearchConfiguration(true, true, true, true, false))
        val actual = searchManager.search("query")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertTrue(actual.bookmarks.isEmpty())
        assertTrue(actual.highlights.isEmpty())
        assertTrue(actual.notes.isEmpty())
    }

    @Test
    fun `test search() with verses, bookmarks, highlights, and notes`() = runTest {
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 0), VerseIndex(0, 0, 1)))
        } returns mapOf(Pair(VerseIndex(0, 0, 0), MockContents.kjvVerses[0]))
        everySuspend {
            bibleReadingRepository.readVerses(MockContents.kjvShortName, listOf(VerseIndex(0, 0, 9), VerseIndex(1, 2, 3)))
        } returns mapOf(Pair(VerseIndex(0, 0, 9), MockContents.kjvVerses[9]))
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God", true, true, true))
        } returns listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2])
        everySuspend {
            bookmarkRepository.read(Constants.SORT_BY_BOOK)
        } returns listOf(Bookmark(VerseIndex(0, 0, 0), 12345L), Bookmark(VerseIndex(0, 0, 1), 12345L))
        everySuspend {
            highlightRepository.read(Constants.SORT_BY_BOOK)
        } returns listOf(Highlight(VerseIndex(0, 0, 0), Highlight.COLOR_PINK, 12345L), Highlight(VerseIndex(0, 0, 1), Highlight.COLOR_BLUE, 12345L))
        everySuspend { noteRepository.search("God") } returns listOf(
                Note(VerseIndex(0, 0, 9), "a note about God", 12345L),
                // no verse is available for this note, should be ignored
                // Upstream issue 153
                Note(VerseIndex(1, 2, 3), "should be ignored", 54321L)
        )

        val actual = searchManager.search("God")
        assertEquals(listOf(MockContents.kjvVerses[0], MockContents.kjvVerses[2]), actual.verses)
        assertEquals(listOf(Pair(Bookmark(VerseIndex(0, 0, 0), 12345L), MockContents.kjvVerses[0])), actual.bookmarks)
        assertEquals(listOf(Pair(Highlight(VerseIndex(0, 0, 0), Highlight.COLOR_PINK, 12345L), MockContents.kjvVerses[0])), actual.highlights)
        assertEquals(listOf(Pair(Note(VerseIndex(0, 0, 9), "a note about God", 12345L), MockContents.kjvVerses[9])), actual.notes)
    }

    @Test
    fun `test search() by reference`() = runTest {
        everySuspend { bibleReadingRepository.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        everySuspend { bibleReadingRepository.readBookShortNames(MockContents.kjvShortName) } returns MockContents.kjvBookShortNames
        everySuspend { bibleReadingRepository.readVerses(MockContents.kjvShortName, 0, 0) } returns MockContents.kjvVerses
        searchManager.saveConfiguration(SearchConfiguration(true, true, true, true, true, searchByReference = true))

        val chapter = searchManager.search("Genesis 1")
        assertEquals(MockContents.kjvVerses, chapter.verses)
        assertTrue(chapter.byReference)
        assertTrue(chapter.bookmarks.isEmpty())

        val verse = searchManager.search("gen. 1:2")
        assertEquals(listOf(MockContents.kjvVerses[1]), verse.verses)
        assertTrue(verse.byReference)
    }

    @Test
    fun `test search() by reference falls back to text search`() = runTest {
        everySuspend { bibleReadingRepository.readBookNames(MockContents.kjvShortName) } returns MockContents.kjvBookNames
        everySuspend { bibleReadingRepository.readBookShortNames(MockContents.kjvShortName) } returns MockContents.kjvBookShortNames
        everySuspend {
            bibleReadingRepository.search(VerseSearchQuery(MockContents.kjvShortName, "God created", true, true))
        } returns listOf(MockContents.kjvVerses[0])
        searchManager.saveConfiguration(SearchConfiguration(true, true, true, true, true, searchByReference = true))

        val actual = searchManager.search("God created")
        assertEquals(listOf(MockContents.kjvVerses[0]), actual.verses)
        assertFalse(actual.byReference)
    }

    @Test
    fun `test search() by reference strips verse structure`() = runTest {
        val structured = MockContents.kjvVerses[0].let { it.copy(text = it.text.copy(text = "$PARAGRAPH${it.text.text}")) }
        everySuspend { bibleReadingRepository.readVerses(MockContents.kjvShortName, 0, 0) } returns listOf(structured)
        searchManager.saveConfiguration(SearchConfiguration(true, true, true, true, true, searchByReference = true))

        assertEquals(listOf(MockContents.kjvVerses[0]), searchManager.search("Genesis 1").verses)
    }

    @Test
    fun `test search() with a book code`() = runTest {
        assertEquals(BOOK_CODES.indexOf("HAG"), searchManager.search("hag").bookIndex)
        assertEquals(BOOK_CODES.indexOf("1JN"), searchManager.search(" 1JN ").bookIndex)
        assertNull(searchManager.search("god").bookIndex)
        assertNull(searchManager.search("haggai").bookIndex)
    }

    @Test
    fun `test parseReference() finds Philippians 4-13 however it is written`() {
        val philippians = BibleReference(49, 3, 12..12)
        listOf("philippians 4 13", "phil 4.13", "Php4:13").forEach { query ->
            assertEquals(philippians, parseReference(query, MockContents.kjvBookNames, MockContents.kjvBookShortNames), query)
        }
    }

    @Test
    fun `test parseReference() finds Philippians 4-13 when the translation names are only a prefix`() {
        val names = MockContents.kjvBookNames.mapIndexed { i, n -> if (i == 49) "Philippians" else n }
        val shortNames = MockContents.kjvBookShortNames.mapIndexed { i, n -> if (i == 49) "Philippians" else n }
        listOf("philippians 4 13", "phil 4.13", "Phil4.13", "Php4:13").forEach { query ->
            assertEquals(BibleReference(49, 3, 12..12), parseReference(query, names, shortNames), query)
        }
    }

    @Test
    fun `searching for Psalms 98 9 preserves the selected verse index`() = runTest {
        val verseIndex = VerseIndex(18, 97, 8)
        val verse = Verse(verseIndex, Verse.Text(MockContents.kjvShortName, "Let the rivers clap their hands"), emptyList())
        everySuspend { bibleReadingRepository.readVerses(MockContents.kjvShortName, 18, 97) } returns listOf(verse)

        val result = searchManager.search("Psalms 98:9")

        assertTrue(result.byReference)
        assertEquals(listOf(verseIndex), result.verses.map { it.verseIndex })
    }

    @Test
    fun `test normalizeQuery()`() {
        assertEquals("Genesis 23:17-18", "  Genesis\u00A023:17-18\u200B ".normalizeQuery())
        assertEquals("caf\u00E9 bar", "cafe\u0301\u3000bar\n".normalizeQuery())
        assertEquals("in the beginning", "in \u00ADthe \uFEFF beginning".normalizeQuery())
    }

    @Test
    fun `test parseReference()`() {
        val bookNames = MockContents.kjvBookNames
        val bookShortNames = MockContents.kjvBookShortNames
        fun parse(query: String) = parseReference(query, bookNames, bookShortNames)

        assertEquals(BibleReference(0, 0), parse("Genesis 1"))
        assertEquals(BibleReference(42, 0), parse("jhn1"))
        assertEquals(BibleReference(42, 0, 0..0), parse("jhn1:1"))
        assertEquals(BibleReference(0, 0, 0..0), parse("Gen. 1:1"))
        assertEquals(BibleReference(0, 0, 0..0), parse("  Genesis 1:1  "))
        assertEquals(BibleReference(42, 0, 3..3), parse("John 1:4"))
        assertEquals(BibleReference(42, 0, 3..3), parse("St. John 1:4"))
        assertEquals(BibleReference(8, 1, 2..4), parse("1 Samuel 2:3-5"))
        assertEquals(BibleReference(8, 1, 2..4), parse("1 Sam 2:3 - 5"))
        assertEquals(BibleReference(bookNames.indexOf("1 John"), 2), parse("1 John 3"))
        assertEquals(BibleReference(bookNames.indexOf("Song of Solomon"), 1), parse("Song of Solomon 2"))

        assertEquals(BibleReference(0, 22, 16..17), parse("Genesis 23:17-18"))
        assertEquals(BibleReference(0, 22, 16..17), parse("Genesis 23:17\u201318"))
        assertEquals(BibleReference(0, 22, 16..17), parse("Genesis 23:17 \u2014 18"))

        assertNull(parse(""))
        assertNull(parse("John"))
        assertNull(parse("God created"))
        assertNull(parse("John 0"))
        assertNull(parse("John 1:0"))
        assertNull(parse("John 1:5-3"))
        assertNull(parse("Unknown 1"))
        assertEquals(BibleReference(42, 0), parse("Joh 1"))
        assertNull(parse("John 1 2 3"))
        assertEquals(BibleReference(42, 0, 1..1), parse("John 1 2"))

        assertEquals(BibleReference(42, 0), parse("JHN 1"))
        assertEquals(BibleReference(42, 0), parse("jhn 1"))
        assertEquals(BibleReference(42, 0, 0..0), parse("JHN1.1"))
        assertEquals(BibleReference(42, 0, 0..0), parse("jhn1:1"))
        assertEquals(BibleReference(42, 0, 0..0), parse("Jhn 1.1"))
        assertEquals(BibleReference(42, 10), parse("JHN11"))
        assertEquals(BibleReference(42, 0, 0..2), parse("jhn 1.1-3"))
        assertEquals(BibleReference(BOOK_CODES.indexOf("1JN"), 1, 2..2), parse("1jn 2:3"))
        assertEquals(BibleReference(BOOK_CODES.indexOf("1JN"), 1, 2..3), parse("1 JN 2.3-4"))
        assertEquals(BibleReference(0, 0, 0..0), parse("gen1.1"))
        assertNull(parse("JHN"))
        assertNull(parse("XYZ 1"))
        assertNull(parse("JHN 1:0"))
    }

    @Test
    fun `test default configuration searches by reference`() = runTest {
        assertTrue(SearchConfiguration(true, true, true, true, true).searchByReference)
        assertTrue(searchManager.configuration().first().searchByReference)
    }

    @Test
    fun `test toKeywords()`() {
        assertTrue("".toKeywords().isEmpty())
        assertTrue("    ".toKeywords().isEmpty())
        assertTrue("　 　".toKeywords().isEmpty())

        assertEquals(listOf("query"), "query".toKeywords())
        assertEquals(listOf("query"), "QueRy".toKeywords())
        assertEquals(listOf("query"), "  query 　\t\t  ".toKeywords())
        assertEquals(listOf("query"), "\tQUERY　\t  ".toKeywords())

        assertEquals(listOf("multiple", "keywords"), "multiple keywords".toKeywords())
        assertEquals(listOf("multiple", "keywords"), "Multiple  　\t\t   　   Keywords\t\t".toKeywords())
        assertEquals(listOf("multiple", "keywords"), "    \t　　 MULTIPLE   keywords　　　  ".toKeywords())
        assertEquals(listOf("multiple", "keywords"), "   　　　  　 multiple　　 　\t　　   keywords 　　 　　  ".toKeywords())

        assertEquals(listOf("with double quotes"), "\"with double quotes\"".toKeywords())
        assertEquals(listOf("outside", "with double quotes"), "outside     \"with double quotes\"   \t\t\t   ".toKeywords())
        assertEquals(listOf("before", "with double quotes", "after"), "before     \"with double quotes\"   \tafter\t\t   ".toKeywords())
        assertEquals(listOf("before", "with double quotes", "after"), "before\"with double quotes\"   \tafter\t\t   ".toKeywords())
    }

    @Test
    fun `test containsWholeWord()`() {
        assertTrue("God created God's world".containsWholeWord("God"))
        assertFalse("godly creation".containsWholeWord("God"))
        assertFalse("my_God".containsWholeWord("God"))
    }
}
