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

import android.app.Activity
import android.app.Application
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ExpandableListView
import android.widget.TextView
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager2.widget.ViewPager2
import io.github.danzuep.usfmbible.ContainerHolder
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.Screen
import io.github.danzuep.usfmbible.container
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.core.repository.local.android.AndroidReadingStorage
import io.github.danzuep.usfmbible.core.repository.local.android.AndroidTranslationStorage
import io.github.danzuep.usfmbible.core.repository.local.android.db.AndroidDatabase
import io.github.danzuep.usfmbible.reading.chapter.ChapterSelectionItem
import io.github.danzuep.usfmbible.reading.chapter.ChapterListView
import io.github.danzuep.usfmbible.reading.verse.toPagePosition
import io.github.danzuep.usfmbible.search.SearchActivity
import io.github.danzuep.usfmbible.search.SearchAdapter
import io.github.danzuep.usfmbible.search.SearchItem
import io.github.danzuep.usfmbible.translations.TranslationsActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** Opens the book list in the drawer on a whole-Bible translation and picks a book further down, as a user would. */
class ChapterDrawerTest {
    private companion object {
        const val JOHN = 42
        const val LUKE = 41
        const val TRANSLATION = "WEBF"
        const val TIMEOUT_MS = 120_000L
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val repository get() = (context.applicationContext as ContainerHolder).container.bibleReadingRepository
    private val readingStorage by lazy {
        AndroidReadingStorage(AndroidDatabase(ApplicationProvider.getApplicationContext<Application>()))
    }

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) {
                screenshot("drawer-timeout")
                fail("Timed out waiting for $what")
            }
            Thread.sleep(250)
        }
    }

    private fun screenshot(name: String) {
        automation.executeShellCommand("mkdir -p /sdcard/Download/shots").close()
        automation.executeShellCommand("screencap -p /sdcard/Download/shots/$name.png").use { ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
    }

    private fun installed() = runBlocking {
        AndroidTranslationStorage(AndroidDatabase(ApplicationProvider.getApplicationContext<Application>()), context)
            .readTranslations().filter { it.downloaded }.map { it.shortName }
    }

    private fun clickNode(text: String): Boolean {
        fun AccessibilityNodeInfo.find(): AccessibilityNodeInfo? =
            if (this.text?.toString() == text) this else (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find() }
        return automation.rootInActiveWindow?.find()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun isShown(text: String): Boolean {
        fun AccessibilityNodeInfo.contains(): Boolean =
            this.text?.contains(text) == true || (0 until childCount).any { getChild(it)?.contains() == true }
        return automation.rootInActiveWindow?.contains() == true
    }

    private fun installWholeBible() {
        val bible = InstrumentationRegistry.getInstrumentation().context.assets.open("$TRANSLATION.zip").use { it.readBytes() }
        val file = File(context.filesDir, "$TRANSLATION.zip").apply { writeBytes(bible) }
        ActivityScenario.launch<TranslationsActivity>(Intent(Intent.ACTION_VIEW, Uri.fromFile(file), context, TranslationsActivity::class.java)).use {
            await("the import dialog") { isShown("Upload a Bible") }
            assertTrue(clickNode("OK") || run { Thread.sleep(1_000); clickNode("OK") }, "no OK button")
            await("$TRANSLATION to be installed") { TRANSLATION in installed() }
        }
    }

    private fun prepareJohnAt(chapterIndex: Int) {
        if (TRANSLATION !in installed()) installWholeBible()
        runBlocking {
            repository.currentVerseIndex.first()
            repository.saveCurrentTranslation(TRANSLATION)
            repository.saveCurrentVerseIndex(VerseIndex(JOHN, chapterIndex, 0))
        }
    }

    private fun verse(chapterIndex: Int, verseIndex: Int? = null): Verse = runBlocking {
        readingStorage.readVerses(TRANSLATION, JOHN, chapterIndex)
            .filter { it.text.text.isNotBlank() }
            .let { verses ->
                verseIndex?.let { index -> verses.first { it.verseIndex.verseIndex == index } }
                    ?: verses.maxBy { it.verseIndex.verseIndex }
            }
    }

    private fun excerpt(verse: Verse): String = verse.text.text.trim().split(Regex("\\s+")).take(4).joinToString(" ")

    /** Opens the drawer and lets it settle, since the chapter list is reset to the books when the drawer opens. */
    private fun openChapterDrawer(scenario: ActivityScenario<ReadingActivity>) {
        repeat(3) {
            scenario.onActivity { activity ->
                activity.findViewById<DrawerLayout>(R.id.drawer_layout).openDrawer(GravityCompat.START)
            }
            Thread.sleep(750)
            var open = false
            scenario.onActivity { activity ->
                open = activity.findViewById<DrawerLayout>(R.id.drawer_layout).isDrawerOpen(GravityCompat.START)
            }
            if (open) return
        }
        fail("the chapter drawer did not open")
    }

    private fun selectJohnChapter(scenario: ActivityScenario<ReadingActivity>, chapterNumber: Int) {
        openChapterDrawer(scenario)
        await("John in the book list") {
            var available = false
            scenario.onActivity { activity ->
                val adapter = activity.findViewById<ChapterListView>(R.id.chapter_list_view).expandableListAdapter
                available = adapter != null && (0 until adapter.groupCount).any {
                    (adapter.getGroup(it) as? ChapterSelectionItem)?.bookIndex == JOHN
                }
            }
            available
        }
        scenario.onActivity { activity ->
            // The book list starts collapsed, so pick John before its chapters are offered.
            val list = activity.findViewById<ChapterListView>(R.id.chapter_list_view)
            val adapter = list.expandableListAdapter!!
            val group = (0 until adapter.groupCount).first {
                (adapter.getGroup(it) as ChapterSelectionItem).bookIndex == JOHN
            }
            val flatPosition = list.getFlatListPosition(ExpandableListView.getPackedPositionForGroup(group))
            assertTrue(flatPosition >= 0, "John was not in the list")
            list.performItemClick(list, flatPosition, adapter.getGroupId(group))
        }
        await("John $chapterNumber in the chapter picker") {
            var available = false
            scenario.onActivity { activity ->
                val list = activity.findViewById<ChapterListView>(R.id.chapter_list_view)
                val adapter = list.expandableListAdapter ?: return@onActivity
                val group = (0 until adapter.groupCount).firstOrNull {
                    (adapter.getGroup(it) as? ChapterSelectionItem)?.bookIndex == JOHN
                } ?: return@onActivity
                val childPosition = (chapterNumber - 1) / 5
                val flatPosition = list.getFlatListPosition(
                    ExpandableListView.getPackedPositionForChild(group, childPosition)
                )
                val row = list.getChildAt(flatPosition - list.firstVisiblePosition) as? ViewGroup
                available = list.isGroupExpanded(group) &&
                    (row?.getChildAt((chapterNumber - 1) % 5) as? TextView)?.isShown == true
            }
            available
        }
        scenario.onActivity { activity ->
            val list = activity.findViewById<ChapterListView>(R.id.chapter_list_view)
            val adapter = list.expandableListAdapter!!
            val group = (0 until adapter.groupCount).first {
                (adapter.getGroup(it) as ChapterSelectionItem).bookIndex == JOHN
            }
            val childPosition = (chapterNumber - 1) / 5
            val flatPosition = list.getFlatListPosition(
                ExpandableListView.getPackedPositionForChild(group, childPosition)
            )
            val row = list.getChildAt(flatPosition - list.firstVisiblePosition) as ViewGroup
            val chapter = row.getChildAt((chapterNumber - 1) % 5)
            assertTrue(chapter.performLongClick(), "John $chapterNumber was not selectable")
        }
        await("John $chapterNumber selected") {
            runBlocking { repository.currentVerseIndex.first() == VerseIndex(JOHN, chapterNumber - 1, 0) }
        }
    }

    private fun currentVerseList(activity: ReadingActivity): RecyclerView? {
        val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
        val pages = pager.getChildAt(0) as? RecyclerView ?: return null
        val page = pages.findViewHolderForAdapterPosition(pager.currentItem)?.itemView ?: return null
        return page.findViewById(R.id.verse_list)
    }

    private fun visibleExcerptBounds(view: View, excerpt: String): Rect? {
        if (view is TextView) {
            val text = view.text.toString()
            val expression = excerpt.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
            val match = Regex(expression, RegexOption.IGNORE_CASE).find(text)
            val layout = view.layout
            if (match != null && layout != null && view.isShown) {
                val start = match.range.first
                val end = match.range.last
                val firstLine = layout.getLineForOffset(start)
                val lastLine = layout.getLineForOffset(end)
                val location = IntArray(2)
                view.getLocationOnScreen(location)
                val visible = Rect()
                if (view.getGlobalVisibleRect(visible)) {
                    val top = location[1] + view.totalPaddingTop + layout.getLineTop(firstLine)
                    val bottom = location[1] + view.totalPaddingTop + layout.getLineBottom(lastLine)
                    if (top >= visible.top && bottom <= visible.bottom) return Rect(visible.left, top, visible.right, bottom)
                }
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                visibleExcerptBounds(view.getChildAt(index), excerpt)?.let { return it }
            }
        }
        return null
    }

    private fun visibleExcerpt(activity: ReadingActivity, excerpt: String): Boolean {
        val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
        val pages = pager.getChildAt(0) as? RecyclerView ?: return false
        val page = pages.findViewHolderForAdapterPosition(pager.currentItem)?.itemView ?: return false
        return visibleExcerptBounds(page, excerpt) != null
    }

    private fun chapterAtStart(activity: ReadingActivity, chapterIndex: Int, excerpt: String): Boolean {
        val pager = activity.findViewById<ViewPager2>(R.id.verse_view_pager)
        if (pager.currentItem != VerseIndex(JOHN, chapterIndex, 0).toPagePosition()) return false
        val list = currentVerseList(activity) ?: return false
        val listBounds = Rect()
        if (!list.getGlobalVisibleRect(listBounds)) return false
        val verseBounds = visibleExcerptBounds(list, excerpt) ?: return false
        return verseBounds.top <= listBounds.top + list.height / 5
    }

    private fun awaitChapterAtStart(
        scenario: ActivityScenario<ReadingActivity>,
        chapterIndex: Int,
        firstVerseExcerpt: String,
    ) {
        await("John ${chapterIndex + 1} at the top of the reader") {
            var atStart = false
            scenario.onActivity { atStart = chapterAtStart(it, chapterIndex, firstVerseExcerpt) }
            atStart
        }
    }

    private fun scrollUpUntilBothVisible(
        scenario: ActivityScenario<ReadingActivity>,
        previousChapterExcerpt: String,
        selectedChapterExcerpt: String,
    ) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        var bothVisible = false
        while (!bothVisible && System.currentTimeMillis() < deadline) {
            scenario.onActivity { activity ->
                currentVerseList(activity)?.let { list ->
                    list.scrollBy(0, -(list.height / 12).coerceAtLeast(1))
                    bothVisible = visibleExcerpt(activity, previousChapterExcerpt) &&
                        visibleExcerpt(activity, selectedChapterExcerpt)
                }
            }
            if (!bothVisible) Thread.sleep(100)
        }
        assertTrue(
            bothVisible,
            "Could not scroll to show '$previousChapterExcerpt' alongside '$selectedChapterExcerpt'"
        )
    }

    @Test
    fun pickingJohnFromGenesisKeepsJohnInView() {
        if (TRANSLATION !in installed()) installWholeBible()
        runBlocking { (context.applicationContext as ContainerHolder).container.bibleReadingRepository.saveCurrentTranslation(TRANSLATION) }

        val intent = Intent(context, ReadingActivity::class.java).putExtra(ReadingActivity.KEY_OPEN_BOOK, 0)
        ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
            await("Genesis in the reader") { isShown("In the beginning") }
            openChapterDrawer(scenario)
            lateinit var list: ChapterListView
            scenario.onActivity { list = it.findViewById(R.id.chapter_list_view) }
            await("the whole book list") { var count = 0; scenario.onActivity { count = list.expandableListAdapter?.groupCount ?: 0 }; count > JOHN }

            // Scroll down until John's row is on screen, then tap it.
            scenario.onActivity {
                list.setSelectionFromTop(list.getFlatListPosition(ExpandableListView.getPackedPositionForGroup(JOHN - 3)), 0)
            }
            await("John's row") { Thread.sleep(500); isShown("John") }
            screenshot("drawer-before-john")
            assertTrue(clickNode("John"), "no John row to click")
            Thread.sleep(3_000)
            screenshot("drawer-after-john")

            var first = -1
            var last = -1
            var johnFlat = -1
            scenario.onActivity {
                johnFlat = list.getFlatListPosition(ExpandableListView.getPackedPositionForGroup(JOHN))
                first = list.firstVisiblePosition
                last = list.lastVisiblePosition
            }
            assertTrue(johnFlat in first..last && johnFlat - first <= 3, "John (row $johnFlat) should be near the top, but rows $first..$last are shown")
        }
    }

    @Test
    fun selectingJohnEightAndScrollingUpShowsJohnSevenLastVerse() {
        prepareJohnAt(chapterIndex = 6)
        val johnSevenLastVerse = verse(chapterIndex = 6)
        val johnEightFirstVerse = verse(chapterIndex = 7, verseIndex = 0)

        ActivityScenario.launch<ReadingActivity>(Intent(context, ReadingActivity::class.java)).use { scenario ->
            awaitChapterAtStart(scenario, chapterIndex = 6, firstVerseExcerpt = excerpt(verse(chapterIndex = 6, verseIndex = 0)))
            selectJohnChapter(scenario, chapterNumber = 8)
            awaitChapterAtStart(scenario, chapterIndex = 7, firstVerseExcerpt = excerpt(johnEightFirstVerse))

            scrollUpUntilBothVisible(
                scenario,
                previousChapterExcerpt = excerpt(johnSevenLastVerse),
                selectedChapterExcerpt = excerpt(johnEightFirstVerse),
            )
        }
    }

    @Test
    fun tappingBookTitlePreparesChapterPickerBeforeDrawerOpens() {
        prepareJohnAt(chapterIndex = 1)

        ActivityScenario.launch<ReadingActivity>(Intent(context, ReadingActivity::class.java)).use { scenario ->
            val johnTwoPage = VerseIndex(JOHN, 1, 0).toPagePosition()
            await("John 2 selected") {
                var selected = false
                scenario.onActivity { activity ->
                    selected = activity.findViewById<ViewPager2>(R.id.verse_view_pager).currentItem == johnTwoPage
                }
                selected
            }
            await("John in the chapter list") {
                var available = false
                scenario.onActivity { activity ->
                    val adapter = activity.findViewById<ChapterListView>(R.id.chapter_list_view).expandableListAdapter
                    available = adapter != null && (0 until adapter.groupCount).any {
                        (adapter.getGroup(it) as? ChapterSelectionItem)?.bookIndex == JOHN
                    }
                }
                available
            }

            scenario.onActivity { activity ->
                assertTrue(activity.findViewById<TextView>(R.id.chapter_title).minEms >= 3)
                activity.findViewById<TextView>(R.id.book_title).performClick()
                val list = activity.findViewById<ChapterListView>(R.id.chapter_list_view)
                val adapter = list.expandableListAdapter!!
                val group = (0 until adapter.groupCount).first {
                    (adapter.getGroup(it) as ChapterSelectionItem).bookIndex == JOHN
                }
                assertTrue(list.isGroupExpanded(group), "John's chapters should be ready as soon as the drawer starts opening")
            }
        }
    }

    @Test
    fun selectingFirstLukeTwoSearchResultOpensLukeTwo() {
        if (TRANSLATION !in installed()) installWholeBible()
        val startingVerse = VerseIndex(LUKE, 0, 0)
        val searchResultVerse = VerseIndex(LUKE, 1, 0)
        runBlocking {
            repository.currentVerseIndex.first()
            repository.saveCurrentTranslation(TRANSLATION)
            repository.saveCurrentVerseIndex(startingVerse)
        }

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val searchMonitor = instrumentation.addMonitor(SearchActivity::class.java.name, null, false)
        try {
            ActivityScenario.launch<ReadingActivity>(Intent(context, ReadingActivity::class.java)).use { readerScenario ->
                lateinit var initialReader: ReadingActivity
                readerScenario.onActivity { initialReader = it }
                await("Luke 1 in the reader") {
                    var showingLukeOne = false
                    readerScenario.onActivity { activity ->
                        showingLukeOne = activity.findViewById<ViewPager2>(R.id.verse_view_pager).currentItem ==
                            startingVerse.toPagePosition()
                    }
                    showingLukeOne
                }

                readerScenario.onActivity { it.container.navigator.navigate(Screen.SEARCH) }
                val searchActivity = instrumentation.waitForMonitorWithTimeout(searchMonitor, TIMEOUT_MS) as? SearchActivity
                    ?: fail("SearchActivity did not open")
                searchActivity.startActivity(
                    Intent(searchActivity, SearchActivity::class.java)
                        .setAction(Intent.ACTION_SEARCH)
                        .putExtra(SearchManager.QUERY, "Luke 2")
                )
                val application = context.applicationContext as Application
                var openedReader: ReadingActivity? = null
                val readerLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                    override fun onActivityStarted(activity: Activity) = Unit
                    override fun onActivityResumed(activity: Activity) {
                        if (activity is ReadingActivity && activity !== initialReader) openedReader = activity
                    }
                    override fun onActivityPaused(activity: Activity) = Unit
                    override fun onActivityStopped(activity: Activity) = Unit
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                    override fun onActivityDestroyed(activity: Activity) = Unit
                }
                application.registerActivityLifecycleCallbacks(readerLifecycleCallbacks)
                try {
                    var clickedFirstResult = false
                    var searchResultBookShortName: String? = null
                    val searchDeadline = System.currentTimeMillis() + TIMEOUT_MS
                    while (!clickedFirstResult && System.currentTimeMillis() < searchDeadline) {
                        instrumentation.runOnMainSync {
                            val results = searchActivity.findViewById<RecyclerView>(R.id.search_result)
                            val adapter = results.adapter as? SearchAdapter ?: return@runOnMainSync
                            val firstVersePosition = adapter.currentList.indexOfFirst { it is SearchItem.Verse }
                            if (firstVersePosition < 0) return@runOnMainSync

                            val firstVerse = adapter.currentList[firstVersePosition] as SearchItem.Verse
                            assertEquals(searchResultVerse, firstVerse.verseIndex)
                            searchResultBookShortName = firstVerse.bookShortName
                            val holder = results.findViewHolderForAdapterPosition(firstVersePosition)
                            if (holder?.itemView?.isShown == true) {
                                clickedFirstResult = holder.itemView.performClick()
                            }
                        }
                        if (!clickedFirstResult) Thread.sleep(100)
                    }
                    if (!clickedFirstResult) fail("The first Luke 2 search result was not clickable")
                    val expectedBookName = searchResultBookShortName ?: fail("The first Luke 2 result had no book name")

                    var reader: ReadingActivity? = null
                    val readerDeadline = System.currentTimeMillis() + TIMEOUT_MS
                    while (reader == null && System.currentTimeMillis() < readerDeadline) {
                        instrumentation.runOnMainSync { reader = openedReader }
                        if (reader == null) Thread.sleep(100)
                    }
                    val readerActivity = reader ?: fail("Selecting the Luke 2 result did not open the reader")

                    var showingLukeTwo = false
                    val pageDeadline = System.currentTimeMillis() + TIMEOUT_MS
                    while (!showingLukeTwo && System.currentTimeMillis() < pageDeadline) {
                        instrumentation.runOnMainSync {
                            showingLukeTwo =
                                readerActivity.findViewById<ViewPager2>(R.id.verse_view_pager).currentItem ==
                                    searchResultVerse.toPagePosition() &&
                                readerActivity.findViewById<TextView>(R.id.book_title).text.toString() == expectedBookName &&
                                readerActivity.findViewById<TextView>(R.id.chapter_title).text.toString() ==
                                (searchResultVerse.chapterIndex + 1).toString()
                        }
                        if (!showingLukeTwo) Thread.sleep(100)
                    }
                    assertTrue(showingLukeTwo, "Selecting Luke 2 should open Luke 2, not Luke 1")
                    assertTrue(
                        runBlocking { repository.currentVerseIndex.first() == searchResultVerse },
                        "The saved reading position should remain at the selected Luke 2 result",
                    )
                } finally {
                    application.unregisterActivityLifecycleCallbacks(readerLifecycleCallbacks)
                }
            }
        } finally {
            instrumentation.removeMonitor(searchMonitor)
        }
    }

    @Test
    fun navigatingFromJohnOneToTwoShowsBothSelectedChapters() {
        prepareJohnAt(chapterIndex = 0)
        val johnOneLastVerse = verse(chapterIndex = 0)
        val johnTwoFirstVerse = verse(chapterIndex = 1, verseIndex = 0)

        ActivityScenario.launch<ReadingActivity>(Intent(context, ReadingActivity::class.java)).use { scenario ->
            awaitChapterAtStart(scenario, chapterIndex = 0, firstVerseExcerpt = excerpt(verse(chapterIndex = 0, verseIndex = 0)))
            selectJohnChapter(scenario, chapterNumber = 2)
            awaitChapterAtStart(scenario, chapterIndex = 1, firstVerseExcerpt = excerpt(johnTwoFirstVerse))
            scrollUpUntilBothVisible(
                scenario,
                previousChapterExcerpt = excerpt(johnOneLastVerse),
                selectedChapterExcerpt = excerpt(johnTwoFirstVerse),
            )
        }
    }
}
