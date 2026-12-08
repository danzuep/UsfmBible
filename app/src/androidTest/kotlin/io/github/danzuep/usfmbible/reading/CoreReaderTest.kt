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

package io.github.danzuep.usfmbible.reading

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import io.github.danzuep.usfmbible.ContainerHolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.TranslationInfo
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.reading.verse.VersePagerAdapter
import io.github.danzuep.usfmbible.core.repository.BibleReadingRepository
import io.github.danzuep.usfmbible.core.repository.local.LocalReadingStorage
import io.github.danzuep.usfmbible.core.repository.local.android.AndroidReadingStorage
import io.github.danzuep.usfmbible.core.repository.local.android.AndroidTranslationStorage
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import io.github.danzuep.usfmbible.reading.verse.toPagePosition
import io.github.danzuep.usfmbible.testing.CoreReader
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Seeds the reading position with the shared [CoreReader] and checks that the real reader opens there.
 *
 * Root cause of the earlier failure: the app's singleton [BibleReadingRepository] loads the position from SQLite once
 * and then serves it from memory, so a write through a separate [AndroidDatabase] is never seen by the running app.
 * [AppReadingStorage] therefore sends the saves through that repository, which updates its memory and SQLite together.
 */
class CoreReaderTest {
    private companion object {
        const val JOHN = 42
        const val HEBREWS = 57
        const val TIMEOUT_MS = 20_000L
        const val VERSE_29 = "takes away the sin of the world"
        const val LAST_VERSE_TEXT = "LAST VERSE OF THE TEST BIBLE"

        private val context: Context get() = ApplicationProvider.getApplicationContext()

        private val repository: BibleReadingRepository
            get() = (context.applicationContext as ContainerHolder).container.bibleReadingRepository

        /** The first launch imports the bundled translation, so wait for it once. */
        @BeforeClass
        @JvmStatic
        fun importBundledTranslation() {
            val intent = Intent(context, ReadingActivity::class.java).putExtra(ReadingActivity.KEY_OPEN_BOOK, JOHN)
            ActivityScenario.launch<ReadingActivity>(intent).use { awaitParagraph(it, "In the beginning was the Word") }
        }

        fun awaitParagraph(scenario: ActivityScenario<ReadingActivity>, contains: String) {
            val deadline = System.currentTimeMillis() + 120_000L
            while (System.currentTimeMillis() < deadline) {
                var found = false
                scenario.onActivity { found = find(it.window.decorView, contains) != null }
                if (found) return
                Thread.sleep(250)
            }
            fail("No paragraph containing \"$contains\" was shown")
        }

        fun find(view: View, contains: String): TextView? {
            if (view is TextView && view.text.toString().contains(contains)) return view
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) find(view.getChildAt(i), contains)?.let { return it }
            }
            return null
        }
    }

    /** Reads and writes the SQLite storage, but routes the saves through the app's repository so its cache sees them. */
    private class AppReadingStorage(
        private val repository: BibleReadingRepository,
        private val delegate: LocalReadingStorage,
    ) : LocalReadingStorage by delegate {
        override suspend fun saveCurrentVerseIndex(verseIndex: VerseIndex) = repository.saveCurrentVerseIndex(verseIndex)

        override suspend fun saveCurrentTranslation(translationShortName: String) =
            repository.saveCurrentTranslation(translationShortName)

        override suspend fun saveParallelTranslations(parallelTranslations: List<String>) =
            repository.saveParallelTranslations(parallelTranslations)
    }

    private lateinit var database: AndroidDatabase
    private lateinit var storage: LocalReadingStorage
    private var originalReaderState: Pair<String, VerseIndex>? = null

    @Before
    fun setUp() {
        database = AndroidDatabase(ApplicationProvider.getApplicationContext<Application>())
        storage = AndroidReadingStorage(database)
    }

    @After
    fun restoreReaderState() = runBlocking {
        val (translation, verse) = originalReaderState ?: return@runBlocking
        CoreReader(AppReadingStorage(repository, storage))
            .toTranslation(translation).toBook(verse.bookIndex).toChapter(verse.chapterIndex).toVerse(verse.verseIndex)
        originalReaderState = null
    }

    @Test
    fun separateDatabaseWriteIsInvisibleToTheCachedRepository() = runBlocking {
        val appReader = AppReadingStorage(repository, storage)
        CoreReader(appReader).toBook(JOHN).toChapter(0).toVerse(1)

        CoreReader(storage).toBook(57).toChapter(0).toVerse(3).expectVerseIndex(VerseIndex(57, 0, 3))

        assertEquals(VerseIndex(JOHN, 0, 1), repository.currentVerseIndex.first(), "cached position after a separate-DB write")
    }

    @Test
    fun johnOneVerse29SeededThroughCoreReaderIsBound() {
        val translation = runBlocking { storage.readCurrentTranslation() }
        runBlocking {
            CoreReader(AppReadingStorage(repository, storage)).toTranslation(translation).toBook(JOHN).toChapter(0).toVerse(28)
                .expectVerseIndex(VerseIndex(JOHN, 0, 28))
        }

        ActivityScenario.launch<ReadingActivity>(Intent(context, ReadingActivity::class.java)).use { scenario ->
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            var visible = false
            while (!visible && System.currentTimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    val view = find(activity.window.decorView, VERSE_29)
                    visible = view != null && view.isShown && view.getGlobalVisibleRect(android.graphics.Rect())
                }
                if (!visible) Thread.sleep(250)
            }
            if (!visible) {
                var bound = false
                var shown = ""
                scenario.onActivity { activity ->
                    bound = find(activity.window.decorView, VERSE_29) != null
                    shown = find(activity.window.decorView, "")?.text?.take(40)?.toString().orEmpty().replace('\n', ' ')
                }
                fail("John 1:29 not visible: bound=$bound firstText='$shown' stored=${runBlocking { storage.readCurrentVerseIndex() }}")
            }
        }
    }

    @Test
    fun openingSearchResultInJohnTwoDoesNotSelectTheInitialPage() {
        val verseIndex = VerseIndex(JOHN, 1, 0)
        val translation = runBlocking { storage.readCurrentTranslation() }
        runBlocking {
            CoreReader(AppReadingStorage(repository, storage)).toTranslation(translation)
                .toBook(JOHN).toChapter(0).toVerse(0)
        }

        val intent = Intent(context, ReadingActivity::class.java)
            .putExtra(ReadingActivity.KEY_OPEN_VERSE, intArrayOf(verseIndex.bookIndex, verseIndex.chapterIndex, verseIndex.verseIndex))
            .putExtra(ReadingActivity.KEY_SELECT_VERSE, true)
        ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            var showingJohnTwo = false
            while (!showingJohnTwo && System.currentTimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
                    showingJohnTwo = pager.currentItem == verseIndex.toPagePosition()
                }
                if (!showingJohnTwo) Thread.sleep(100)
            }
            if (!showingJohnTwo) fail("John 2 was not selected")

            Thread.sleep(500)
            assertEquals(verseIndex, runBlocking { repository.currentVerseIndex.first() })
            scenario.onActivity { activity ->
                val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
                assertEquals(verseIndex.toPagePosition(), pager.currentItem)
            }
        }
    }

    @Test
    fun openingAnotherBookDoesNotKeepThePreviouslySavedPage() {
        val targetVerse = VerseIndex(HEBREWS, 0, 0)
        val translation = runBlocking { storage.readCurrentTranslation() }
        runBlocking {
            CoreReader(AppReadingStorage(repository, storage)).toTranslation(translation)
                .toBook(JOHN).toChapter(1).toVerse(0)
        }

        val intent = Intent(context, ReadingActivity::class.java)
            .putExtra(ReadingActivity.KEY_OPEN_BOOK, HEBREWS)
        ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            var showingHebrews = false
            while (!showingHebrews && System.currentTimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    showingHebrews = activity.findViewById<ViewPager2>(R.id.verse_view_pager).currentItem ==
                        targetVerse.toPagePosition()
                }
                if (!showingHebrews) Thread.sleep(100)
            }
            if (!showingHebrews) fail("Hebrews 1 was not selected")

            Thread.sleep(500)
            assertEquals(targetVerse, runBlocking { repository.currentVerseIndex.first() })
        }
    }

    @Test
    fun followingAnOffscreenVerseRevealsItsText() {
        val translation = runBlocking { storage.readCurrentTranslation() }
        runBlocking {
            CoreReader(AppReadingStorage(repository, storage)).toTranslation(translation).toBook(JOHN).toChapter(0).toVerse(0)
        }
        ActivityScenario.launch<ReadingActivity>(Intent(context, ReadingActivity::class.java)).use { scenario ->
            awaitParagraph(scenario, "In the beginning was the Word")
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            var visible = false
            while (!visible && System.currentTimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
                    (pager.adapter as VersePagerAdapter).revealVerse(VerseIndex(JOHN, 0, 28))
                    val page = (pager.getChildAt(0) as RecyclerView).findViewHolderForAdapterPosition(pager.currentItem)?.itemView
                    val text = page?.let { find(it, VERSE_29) }
                    val layout = text?.layout
                    if (text != null && layout != null) {
                        val offset = text.text.toString().indexOf(VERSE_29)
                        val line = layout.getLineForOffset(offset)
                        val location = IntArray(2)
                        text.getLocationOnScreen(location)
                        val lineTop = location[1] + text.totalPaddingTop + layout.getLineTop(line)
                        val lineBottom = location[1] + text.totalPaddingTop + layout.getLineBottom(line)
                        val visibleRect = Rect()
                        visible = text.getGlobalVisibleRect(visibleRect) &&
                            lineTop >= visibleRect.top && lineBottom <= visibleRect.bottom
                    }
                }
                if (!visible) Thread.sleep(100)
            }
            if (!visible) fail("John 1:29's text was not scrolled into view")
        }
    }

    @Test
    fun selectingLastVerseOfBookLeavesNoFurtherDownwardScroll() = runBlocking<Unit> {
        val shortName = "LASTTEST"
        val johnIndex = 42 // John ends before Revelation, so this exercises a book end rather than the Bible end.
        val lastChapterIndex = Bible.getChapterCount(johnIndex) - 1
        val verses = (0 until 40).map { verse ->
            if (verse == 39) LAST_VERSE_TEXT else "Test verse $verse with enough content to fill the page."
        }
        val bookNames = List(Bible.BOOK_COUNT) { "Book $it" }
        val shortBookNames = List(Bible.BOOK_COUNT) { "B$it" }
        val translationStorage = AndroidTranslationStorage(database)
        translationStorage.saveTranslation(
            TranslationInfo(shortName, "Last verse test", "en", verses.sumOf(String::length).toLong(), true),
            bookNames,
            shortBookNames,
            mapOf((johnIndex to lastChapterIndex) to verses)
        )
        translationStorage.saveTranslationListRefreshTimestamp(System.currentTimeMillis())
        val container = (context.applicationContext as ContainerHolder).container
        container.translationManager.reload(forceRefresh = false)
        withTimeout(TIMEOUT_MS) { container.bibleReadingManager.currentTranslation().first { it == shortName } }

        originalReaderState = storage.readCurrentTranslation() to repository.currentVerseIndex.first()
        val lastVerse = VerseIndex(johnIndex, lastChapterIndex, verses.lastIndex)
        CoreReader(AppReadingStorage(repository, storage))
            .toTranslation(shortName).toBook(johnIndex).toChapter(lastChapterIndex).toVerse(0)

        val intent = Intent(context, ReadingActivity::class.java)
            .putExtra(ReadingActivity.KEY_OPEN_VERSE, intArrayOf(lastVerse.bookIndex, lastVerse.chapterIndex, lastVerse.verseIndex))
            .putExtra(ReadingActivity.KEY_SELECT_VERSE, true)
        ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            var readyList: RecyclerView? = null
            var readyText: TextView? = null
            var ready = false
            var currentPage = RecyclerView.NO_POSITION
            var textBound = false
            var scrollState = RecyclerView.SCROLL_STATE_IDLE
            while (!ready && System.currentTimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
                    val pages = pager.getChildAt(0) as RecyclerView
                    val page = pages.findViewHolderForAdapterPosition(pager.currentItem)?.itemView
                    val list = page?.findViewById<RecyclerView>(R.id.verse_list)
                    val text = page?.let { find(it, LAST_VERSE_TEXT) }
                    currentPage = pager.currentItem
                    textBound = text?.layout != null
                    scrollState = list?.scrollState ?: RecyclerView.SCROLL_STATE_IDLE
                    readyList = list
                    readyText = text
                    ready = currentPage == lastVerse.toPagePosition() && textBound &&
                        scrollState == RecyclerView.SCROLL_STATE_IDLE
                }
                if (ready && repository.currentVerseIndex.first() == lastVerse) {
                    Thread.sleep(500)
                    scenario.onActivity {
                        ready = readyList?.scrollState == RecyclerView.SCROLL_STATE_IDLE
                    }
                } else {
                    ready = false
                }
                if (!ready) Thread.sleep(100)
            }
            if (!ready) {
                fail(
                    "Last verse was not selected and bound: page=$currentPage, target=${lastVerse.toPagePosition()}, " +
                        "textBound=$textBound, scrollState=$scrollState, current=${repository.currentVerseIndex.first()}"
                )
            }

            scenario.onActivity {
                assertFalse(readyList!!.canScrollVertically(1), "The reader can still scroll below the last verse")
                val text = readyText!!
                val layout = text.layout!!
                val offset = text.text.toString().indexOf(LAST_VERSE_TEXT)
                val line = layout.getLineForOffset(offset)
                val location = IntArray(2)
                text.getLocationOnScreen(location)
                val lineTop = location[1] + text.totalPaddingTop + layout.getLineTop(line)
                val lineBottom = location[1] + text.totalPaddingTop + layout.getLineBottom(line)
                val visibleRect = Rect()
                val listVisible = readyList!!.getGlobalVisibleRect(visibleRect)
                assertTrue(listVisible && lineTop >= visibleRect.top && lineBottom <= visibleRect.bottom,
                    "The last verse is not fully visible: line=$lineTop..$lineBottom, viewport=${visibleRect.top}..${visibleRect.bottom}, " +
                        "list=${readyList!!.height}, paddingBottom=${readyList!!.paddingBottom}")
            }
        }
    }
}
