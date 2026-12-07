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

package io.github.danzuep.usfmbible.reading.verse

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import io.github.danzuep.usfmbible.core.Bible
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.databinding.PageVerseBinding
import io.github.danzuep.usfmbible.reading.VerseUpdate
import io.github.danzuep.usfmbible.reading.verse.Paragraph
import io.github.danzuep.usfmbible.ui.fadeIn
import io.github.danzuep.usfmbible.ui.fadeOut
import io.github.danzuep.usfmbible.ui.recyclerview.BaseItem

internal fun verseRevealScroll(top: Int, bottom: Int, visibleTop: Int, visibleBottom: Int): Int =
    if (top < visibleTop || bottom > visibleBottom) top - visibleTop else 0

class VersePagerAdapter(
    context: Context,
    private val loadVerses: (Int, Int) -> Unit,
    private val onUserScroll: () -> Unit = {},
    private val updateCurrentVerse: (pagePosition: Int, firstVerse: VerseIndex, middleVerse: VerseIndex) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private val inflater = LayoutInflater.from(context)
    private val chapterItems = mutableMapOf<Int, List<BaseItem>>()
    // Kept so a selection made before its chapter finished loading, e.g. when opening a search result, is applied on load.
    private val selectedVerses = mutableSetOf<VerseIndex>()
    private val loadingPositions = mutableSetOf<Int>()
    private val livePages = mutableSetOf<Page>()
    private var currentPagePosition = RecyclerView.NO_POSITION
    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            currentPagePosition = position
            val newBookIndex = position.toBookIndex()
            val newChapterIndex = position.toChapterIndex()
            if (currentVerseIndex.bookIndex != newBookIndex || currentVerseIndex.chapterIndex != newChapterIndex) {
                currentVerseIndex = VerseIndex(newBookIndex, newChapterIndex, 0)
            }
        }
    }

    private var attachedRecyclerView: RecyclerView? = null
    private var currentVerseIndex = VerseIndex.INVALID
    private var currentTranslation = ""
    private var parallelTranslations = emptyList<String>()

    /** Height at the bottom of the pager covered by a control bar; pages scroll their last verse clear of it. */
    var bottomInset = 0
        set(value) {
            if (field == value) return
            field = value
            forEachAttachedPage { it.setBottomInset(value) }
        }

    var settings: Settings? = null
        set(value) {
            field = value
            notifyDataSetChangedSafely()
        }

    private fun notifyDataSetChangedSafely() {
        attachedRecyclerView?.let { recyclerView ->
            if (recyclerView.isComputingLayout) {
                recyclerView.post { notifyDataSetChanged() }
                return
            }
        }
        notifyDataSetChanged()
    }

    fun setCurrent(verseIndex: VerseIndex, translation: String, parallel: List<String>) {
        // The chapter items only depend on the translation, so a parallel change must not drop them or restart the loads.
        val shouldNotifyDataSetChanged = currentTranslation != translation
        if (shouldNotifyDataSetChanged) {
            chapterItems.clear()
            loadingPositions.clear()
        }
        currentVerseIndex = verseIndex
        currentTranslation = translation
        parallelTranslations = parallel
        if (shouldNotifyDataSetChanged) notifyDataSetChangedSafely()
    }

    fun setVerses(translation: String, bookIndex: Int, chapterIndex: Int, paragraphs: List<Paragraph>) {
        // A load started before a translation change must not be cached as the new translation's chapter.
        if (translation != currentTranslation) return
        val position = indexToPagePosition(bookIndex, chapterIndex)
        loadingPositions.remove(position)
        val items = paragraphs.map { ParagraphItem(inflater.context, it) }
        chapterItems[position] = items
        selectedVerses.filter { it.toPagePosition() == position }.forEach { selected ->
            items.forEach { item ->
                if (item is ParagraphItem && item.containsVerse(selected.verseIndex)) {
                    item.update(VerseUpdate(selected, VerseUpdate.VERSE_SELECTED))
                }
            }
        }
        // Pages in RecyclerView's cache are detached but are reused without rebinding, so they must receive the chapter too.
        livePages.forEach { it.setChapter(position, items) }
    }

    fun onVersesLoadFailed(bookIndex: Int, chapterIndex: Int) {
        val position = indexToPagePosition(bookIndex, chapterIndex)
        loadingPositions.remove(position)
    }

    fun containsChapterInCurrentPage(verseIndex: VerseIndex): Boolean {
        val position = runCatching { verseIndex.toPagePosition() }.getOrNull() ?: return false
        val page = attachedRecyclerView?.findViewHolderForAdapterPosition(currentPagePosition) as? Page ?: return false
        return page.containsChapter(position)
    }

    fun scrollToChapterStart(position: Int) {
        forEachAttachedPage { it.scrollToChapterStart(position) }
    }

    fun scrollToVerse(verseIndex: VerseIndex): Boolean {
        var scrolled = false
        forEachAttachedPage { if (it.scrollToVerse(verseIndex)) scrolled = true }
        return scrolled
    }

    /** Follows speech within the currently displayed page, including its loaded neighbouring chapters. */
    fun revealVerse(verseIndex: VerseIndex): Boolean {
        val page = attachedRecyclerView?.findViewHolderForAdapterPosition(currentPagePosition) as? Page ?: return false
        return page.revealVerse(verseIndex)
    }

    private fun forEachAttachedPage(action: (Page) -> Unit) {
        attachedRecyclerView?.let { recyclerView ->
            for (index in 0 until recyclerView.childCount) {
                (recyclerView.getChildViewHolder(recyclerView.getChildAt(index)) as? Page)?.let(action)
            }
        }
    }

    private fun getChapter(position: Int): List<BaseItem>? = chapterItems[position]

    private fun loadChapter(position: Int) {
        if (position !in 0 until Bible.TOTAL_CHAPTER_COUNT || !loadingPositions.add(position)) return
        loadVerses(position.toBookIndex(), position.toChapterIndex())
    }

    private fun notifyItemChangedSafely(position: Int, payload: Any) {
        attachedRecyclerView?.let { recyclerView ->
            if (recyclerView.isComputingLayout) {
                recyclerView.post { notifyItemChanged(position, payload) }
                return
            }
        }
        notifyItemChanged(position, payload)
    }

    fun selectVerse(verseIndex: VerseIndex) {
        selectedVerses.add(verseIndex)
        notifyVerseUpdate(VerseUpdate(verseIndex, VerseUpdate.VERSE_SELECTED))
    }

    fun deselectVerse(verseIndex: VerseIndex) {
        selectedVerses.remove(verseIndex)
        notifyVerseUpdate(VerseUpdate(verseIndex, VerseUpdate.VERSE_DESELECTED))
    }

    fun notifyVerseUpdate(verseUpdate: VerseUpdate) {
        notifyItemChangedSafely(verseUpdate.verseIndex.toPagePosition(), verseUpdate)
        forEachAttachedPage { it.notifyVerseUpdate(verseUpdate) }
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        attachedRecyclerView = recyclerView
        (recyclerView.parent as ViewPager2).registerOnPageChangeCallback(pageChangeCallback)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        attachedRecyclerView = null
        currentPagePosition = RecyclerView.NO_POSITION
        (recyclerView.parent as ViewPager2).unregisterOnPageChangeCallback(pageChangeCallback)
    }

    override fun getItemCount(): Int =
        if (currentVerseIndex.isValid() && currentTranslation.isNotEmpty() && settings != null) Bible.TOTAL_CHAPTER_COUNT else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        Page(inflater, parent, ::getChapter, ::loadChapter, onUserScroll, updateCurrentVerse)

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        (holder as? Page)?.let(livePages::remove)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        // Holders taken from RecyclerView's pool were removed in onViewRecycled and are not recreated, so register on every bind.
        // Otherwise a chapter that finishes loading after the bind never reaches the page, which then spins forever.
        livePages.add(holder as Page)
        holder.bind(position, settings!!, currentVerseIndex)
        holder.setBottomInset(bottomInset)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty()) {
            (holder as Page).bind(payloads)
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }
}

private fun sameBookNeighbour(position: Int, offset: Int): Int? {
    val neighbour = position + offset
    if (neighbour !in 0 until Bible.TOTAL_CHAPTER_COUNT) return null
    return neighbour.takeIf { it.toBookIndex() == position.toBookIndex() }
}

private class Page(
    inflater: LayoutInflater,
    container: ViewGroup,
    private val getChapter: (Int) -> List<BaseItem>?,
    private val loadChapter: (Int) -> Unit,
    private val onUserScroll: () -> Unit,
    updateCurrentVerse: (pagePosition: Int, firstVerse: VerseIndex, middleVerse: VerseIndex) -> Unit
) : RecyclerView.ViewHolder(PageVerseBinding.inflate(inflater, container, false).root) {
    private val chapters = sortedMapOf<Int, List<BaseItem>>()
    private val requestedPositions = mutableSetOf<Int>()
    private var pagePosition = RecyclerView.NO_POSITION
    private var currentVerseIndex = VerseIndex.INVALID
    private var hasRendered = false
    private var pendingVerseScroll: VerseIndex? = null
    private var pendingProgrammaticVerse: VerseIndex? = null
    private var renderedItems = emptyList<BaseItem>()

    private val viewBinding = PageVerseBinding.bind(itemView).apply {
        verseList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    pendingProgrammaticVerse = null
                    onUserScroll()
                }
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    val verse = verseIndexAfterScroll(pendingProgrammaticVerse, firstVisibleVerse(recyclerView))
                        ?: return
                    val middle = if (pendingProgrammaticVerse != null) verse else middleVisibleVerse(recyclerView) ?: verse
                    pendingProgrammaticVerse = null
                    updateCurrentVerse(pagePosition, verse, middle)
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy == 0 || chapters.isEmpty()) return
                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                if (layoutManager.findFirstVisibleItemPosition() <= 1) {
                    sameBookNeighbour(chapters.firstKey(), -1)?.let(::ensureChapter)
                }
                if (layoutManager.findLastVisibleItemPosition() >= (recyclerView.adapter?.itemCount ?: 0) - 2) {
                    sameBookNeighbour(chapters.lastKey(), 1)?.let(::ensureChapter)
                }
            }
        })
    }

    fun setBottomInset(inset: Int) = with(viewBinding.verseList) {
        clipToPadding = false
        if (paddingBottom != inset) setPadding(paddingLeft, paddingTop, paddingRight, inset)
    }

    fun bind(position: Int, settings: Settings, currentVerseIndex: VerseIndex) {
        pagePosition = position
        this.currentVerseIndex = currentVerseIndex
        hasRendered = false
        pendingVerseScroll = null
        renderedItems = emptyList()
        chapters.clear()
        requestedPositions.clear()
        // Unfinished fades of the previous binding would otherwise hide the spinner or the list again.
        viewBinding.verseList.animate().cancel()
        viewBinding.loadingSpinner.animate().setListener(null).cancel()
        viewBinding.verseList.alpha = 1.0F
        viewBinding.loadingSpinner.alpha = 1.0F
        viewBinding.verseList.setScrollbarSections(emptyList())
        viewBinding.verseList.visibility = View.GONE
        viewBinding.loadingSpinner.visibility = View.VISIBLE
        viewBinding.verseList.setSettings(settings)

        listOfNotNull(sameBookNeighbour(position, -1), position, sameBookNeighbour(position, 1)).forEach(::ensureChapter)
    }

    fun bind(payloads: MutableList<Any>) {
        payloads.filterIsInstance<VerseUpdate>().forEach(::notifyVerseUpdate)
    }

    private fun ensureChapter(position: Int) {
        if (position in requestedPositions || position !in 0 until Bible.TOTAL_CHAPTER_COUNT) return
        requestedPositions.add(position)
        val cachedItems = getChapter(position)
        if (cachedItems != null) setChapter(position, cachedItems) else loadChapter(position)
    }

    fun setChapter(position: Int, items: List<BaseItem>) {
        if (position !in requestedPositions) return
        if (viewBinding.verseList.isComputingLayout) {
            viewBinding.verseList.post { setChapter(position, items) }
            return
        }

        val anchor = if (hasRendered) captureScrollAnchor() else null

        chapters[position] = items
        if (!chapters.containsKey(pagePosition)) return
        renderedItems = combinedItems()
        if (renderedItems.isEmpty()) return

        // The scroll bar spans one chapter at a time, the one in the middle of the screen.
        var chapterStart = 0
        viewBinding.verseList.setScrollbarSections(chapters.values.map { items ->
            (chapterStart to chapterStart + items.size).also { chapterStart += items.size }
        })
        viewBinding.verseList.setItems(renderedItems)
        viewBinding.verseList.fadeIn()
        viewBinding.loadingSpinner.fadeOut()

        if (!hasRendered) {
            hasRendered = true
            val targetVerse = pendingVerseScroll?.takeIf { it.toPagePosition() == pagePosition }
                ?: currentVerseIndex.takeIf { it.toPagePosition() == pagePosition }
            val target = targetVerse?.let { renderedItems.positionOfVerse(it) }
                ?: renderedItems.positionOfChapter(pagePosition)
            if (target >= 0) {
                pendingProgrammaticVerse = targetVerse
                scrollToPosition(target, 0)
                pendingVerseScroll = null
                targetVerse?.let(::alignVerseToTop)
            }
        } else if (anchor != null) {
            val target = renderedItems.positionOfVerse(anchor.verseIndex)
            if (target >= 0) scrollToPosition(target, anchor.offset)
        }
    }

    private data class ScrollAnchor(val verseIndex: VerseIndex, val offset: Int)

    /** Remembers the first visible paragraph and its on-screen top, so content inserted above it does not shift the view. */
    private fun captureScrollAnchor(): ScrollAnchor? {
        val layoutManager = viewBinding.verseList.layoutManager as LinearLayoutManager
        val firstPosition = layoutManager.findFirstVisibleItemPosition()
        val lastPosition = layoutManager.findLastVisibleItemPosition()
        if (firstPosition == RecyclerView.NO_POSITION) return null
        for (position in firstPosition..lastPosition) {
            val paragraph = renderedItems.getOrNull(position) as? ParagraphItem ?: continue
            val view = layoutManager.findViewByPosition(position) ?: return null
            return ScrollAnchor(paragraph.firstVerse, layoutManager.getDecoratedTop(view))
        }
        return null
    }

    private fun scrollToPosition(position: Int, offset: Int) {
        (viewBinding.verseList.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(position, offset)
    }

    fun scrollToChapterStart(chapterPosition: Int) {
        if (chapterPosition != pagePosition || !hasRendered) return
        val verseOne = VerseIndex(chapterPosition.toBookIndex(), chapterPosition.toChapterIndex(), 0)
        val target = renderedItems.positionOfVerse(verseOne).takeIf { it >= 0 } ?: renderedItems.positionOfChapter(chapterPosition)
        if (target >= 0) scrollToPosition(target, 0)
    }


    /** A page reused from RecyclerView's cache is not rebound, so it keeps the scroll position of its last visit. */
    fun scrollToVerse(verseIndex: VerseIndex): Boolean {
        val chapterPosition = runCatching { verseIndex.toPagePosition() }.getOrNull() ?: return false
        if (chapterPosition != pagePosition) return false
        if (!hasRendered) {
            pendingVerseScroll = verseIndex
            ensureChapter(chapterPosition)
            return false
        }
        val target = renderedItems.positionOfVerse(verseIndex).takeIf { it >= 0 } ?: renderedItems.positionOfChapter(chapterPosition)
        if (target < 0) {
            pendingVerseScroll = verseIndex
            return false
        }
        pendingProgrammaticVerse = verseIndex
        scrollToPosition(target, 0)
        pendingVerseScroll = null
        alignVerseToTop(verseIndex)
        return true
    }

    /** A verse in the middle of a long paragraph is not at the top, or even on screen, after scrolling to the paragraph. */
    private fun alignVerseToTop(verseIndex: VerseIndex, attempts: Int = 5) {
        if (verseIndex.verseIndex <= 0) return
        val list = viewBinding.verseList
        list.post {
            val target = renderedItems.positionOfVerse(verseIndex)
            val paragraph = renderedItems.getOrNull(target) as? ParagraphItem ?: return@post
            val view = (list.layoutManager as LinearLayoutManager).findViewByPosition(target)
            val textView = view?.findViewById<TextView>(R.id.text)
            val layout = textView?.layout
            if (view == null || textView == null || layout == null || textView.isLayoutRequested) {
                if (attempts > 0) alignVerseToTop(verseIndex, attempts - 1)
                return@post
            }
            val offset = paragraph.verseStart(verseIndex) ?: return@post
            val line = layout.getLineForOffset(offset.coerceIn(0, (textView.text.length - 1).coerceAtLeast(0)))
            val textTop = view.top + (if (view === textView) 0 else textView.top) + textView.totalPaddingTop
            val delta = textTop + layout.getLineTop(line) - list.paddingTop
            if (delta > 0) list.scrollBy(0, delta)
        }
    }

    fun revealVerse(verseIndex: VerseIndex): Boolean {
        val chapterPosition = verseIndex.toPagePosition()
        if (!hasRendered || !chapters.containsKey(chapterPosition)) return false
        val target = renderedItems.positionOfVerse(verseIndex)
        // Empty verses in a bridge have no separate rendered segment.
        if (target < 0) return true
        val list = viewBinding.verseList
        if (list.isLayoutRequested || list.height == 0) return false
        val layoutManager = list.layoutManager as LinearLayoutManager
        val view = layoutManager.findViewByPosition(target)
        if (view == null) {
            scrollToPosition(target, 0)
            return false
        }
        val textView = view.findViewById<TextView>(R.id.text) ?: return false
        if (textView.isLayoutRequested) return false
        val layout = textView.layout ?: return false
        val paragraph = renderedItems[target] as ParagraphItem
        val offset = paragraph.verseStart(verseIndex) ?: return false
        val endOffset = paragraph.verseEnd(verseIndex) ?: offset
        val maxOffset = (textView.text.length - 1).coerceAtLeast(0)
        val line = layout.getLineForOffset(offset.coerceIn(0, maxOffset))
        val lastLine = layout.getLineForOffset((endOffset - 1).coerceIn(offset, maxOffset).coerceAtLeast(0))
        val textTop = view.top + (if (view === textView) 0 else textView.top) + textView.totalPaddingTop
        val top = textTop + layout.getLineTop(line)
        val bottom = textTop + layout.getLineBottom(lastLine)
        val visibleTop = list.paddingTop
        // One spare line keeps the verse clear of the bottom bar; a verse that doesn't fit is brought to the top.
        val lineHeight = layout.getLineBottom(line) - layout.getLineTop(line)
        val visibleBottom = list.height - list.paddingBottom - lineHeight
        val scroll = verseRevealScroll(top, bottom, visibleTop, visibleBottom)
        if (scroll != 0) list.scrollBy(0, scroll)
        return true
    }

    fun containsChapter(position: Int): Boolean = chapters.containsKey(position)

    private fun combinedItems(): List<BaseItem> = chapters.values.flatten()

    private fun List<BaseItem>.positionOfChapter(position: Int): Int {
        var itemPosition = 0
        chapters.forEach { (chapterPosition, items) ->
            if (chapterPosition == position) return itemPosition
            itemPosition += items.size
        }
        return RecyclerView.NO_POSITION
    }

    private fun List<BaseItem>.positionOfVerse(verseIndex: VerseIndex): Int {
        forEachIndexed { index, item ->
            if (item is ParagraphItem && item.firstVerse.bookIndex == verseIndex.bookIndex
                && item.firstVerse.chapterIndex == verseIndex.chapterIndex && item.containsVerse(verseIndex.verseIndex)) {
                return index
            }
        }
        return RecyclerView.NO_POSITION
    }

    private fun firstVisibleVerse(recyclerView: RecyclerView): VerseIndex? {
        val layoutManager = recyclerView.layoutManager as LinearLayoutManager
        val firstPosition = layoutManager.findFirstVisibleItemPosition()
        val lastPosition = layoutManager.findLastVisibleItemPosition()
        for (position in firstPosition..lastPosition) {
            (renderedItems.getOrNull(position) as? ParagraphItem)?.let { return it.firstVerse }
        }
        return null
    }

    /** The verse in the middle of the screen, so the chapter changes once most of the visible text belongs to it. */
    private fun middleVisibleVerse(recyclerView: RecyclerView): VerseIndex? {
        val layoutManager = recyclerView.layoutManager as LinearLayoutManager
        val firstPosition = layoutManager.findFirstVisibleItemPosition()
        val lastPosition = layoutManager.findLastVisibleItemPosition()
        if (firstPosition == RecyclerView.NO_POSITION) return null
        val middle = (firstPosition + lastPosition) / 2
        for (distance in 0..(lastPosition - firstPosition)) {
            for (position in listOf(middle - distance, middle + distance)) {
                if (position < firstPosition || position > lastPosition) continue
                (renderedItems.getOrNull(position) as? ParagraphItem)?.let { return it.firstVerse }
            }
        }
        return null
    }

    fun notifyVerseUpdate(verseUpdate: VerseUpdate) {
        if (viewBinding.verseList.isComputingLayout) {
            viewBinding.verseList.post { notifyVerseUpdate(verseUpdate) }
            return
        }
        val chapterPosition = verseUpdate.verseIndex.toPagePosition()
        if (!chapters.containsKey(chapterPosition)) return
        val adapter = viewBinding.verseList.adapter ?: return
        var itemPosition = 0
        chapters.forEach { (position, chapterItems) ->
            if (position == chapterPosition) {
                chapterItems.forEachIndexed { index, item ->
                    if (item is ParagraphItem && item.containsVerse(verseUpdate.verseIndex.verseIndex)) {
                        // Applied here as well as on bind, so the state is right even if the payload never reaches a bind.
                        item.update(verseUpdate)
                        adapter.notifyItemChanged(itemPosition + index, verseUpdate)
                    }
                }
                return
            }
            itemPosition += chapterItems.size
        }
    }
}
