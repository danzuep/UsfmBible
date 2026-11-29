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

package io.github.danzuep.usfmbible.search

import android.text.SpannableStringBuilder
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.viewbinding.ViewBinding
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.databinding.ItemSearchBookLinkBinding
import io.github.danzuep.usfmbible.databinding.ItemSearchNoteBinding
import io.github.danzuep.usfmbible.databinding.ItemSearchVerseBinding
import io.github.danzuep.usfmbible.databinding.ItemTitleBinding
import io.github.danzuep.usfmbible.ui.append
import io.github.danzuep.usfmbible.ui.createHighlightSpans
import io.github.danzuep.usfmbible.ui.createTitleSpans
import io.github.danzuep.usfmbible.ui.createTitleStyleSpan
import io.github.danzuep.usfmbible.ui.recyclerview.VerticalRecyclerViewAdapter
import io.github.danzuep.usfmbible.ui.recyclerview.VerticalRecyclerViewHolder
import io.github.danzuep.usfmbible.ui.setPrimaryTextSize
import io.github.danzuep.usfmbible.ui.setSecondaryTextSize
import io.github.danzuep.usfmbible.ui.setSpan
import io.github.danzuep.usfmbible.ui.setSpans
import io.github.danzuep.usfmbible.ui.toCharSequence
import java.util.concurrent.Executor
import io.github.danzuep.usfmbible.utils.localized

class SearchAdapter(
    private val inflater: LayoutInflater,
    executor: Executor,
    private val onViewEvent: (ViewEvent) -> Unit,
) : VerticalRecyclerViewAdapter<SearchItem, SearchViewHolder<SearchItem, *>>(DiffCallback(), executor) {
    override fun viewTypeOf(item: SearchItem): Int = when (item) {
        is SearchItem.Header -> R.layout.item_title
        is SearchItem.BookLink -> R.layout.item_search_book_link
        is SearchItem.Note -> R.layout.item_search_note
        is SearchItem.Verse -> R.layout.item_search_verse
    }

    sealed class ViewEvent {
        data class OpenVerse(val verseToOpen: VerseIndex) : ViewEvent()
        data class OpenBook(val bookIndex: Int) : ViewEvent()
        data class ShowPreview(val verseToPreview: VerseIndex) : ViewEvent()
    }

    @Suppress("UNCHECKED_CAST")
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SearchViewHolder<SearchItem, *> = when (viewType) {
        R.layout.item_title -> SearchViewHolder.Header(inflater, parent)
        R.layout.item_search_book_link -> SearchViewHolder.BookLink(inflater, parent, onViewEvent)
        R.layout.item_search_note -> SearchViewHolder.Note(inflater, parent, onViewEvent)
        R.layout.item_search_verse -> SearchViewHolder.Verse(inflater, parent, onViewEvent)
        else -> throw IllegalStateException("Unknown view type - $viewType")
    } as SearchViewHolder<SearchItem, *>
    class DiffCallback : DiffUtil.ItemCallback<SearchItem>() {
        override fun areItemsTheSame(oldItem: SearchItem, newItem: SearchItem): Boolean = oldItem.hasSameIdentityAs(newItem)

        override fun areContentsTheSame(oldItem: SearchItem, newItem: SearchItem): Boolean = oldItem == newItem
    }
}

private val NOTE_BOOK_NAME_SPAN = createTitleStyleSpan()
private val VERSE_BOOK_NAME_SPANS = createTitleSpans()

internal fun SearchItem.Note.verseForDisplay(): CharSequence = SpannableStringBuilder()
        .append(bookShortName).append(' ')
        .append((verseIndex.chapterIndex + 1).localized()).append(':').append((verseIndex.verseIndex + 1).localized())
        .setSpan(NOTE_BOOK_NAME_SPAN)
        .append(' ').append(verseText)
        .toCharSequence()

internal fun SearchItem.Note.noteForDisplay(): CharSequence =
    SpannableStringBuilder().append(note)
        .highlightKeyword(query, 0)
        .toCharSequence()

internal fun SearchItem.Verse.textForDisplay(): CharSequence {
    val builder = SpannableStringBuilder()
        .append(bookShortName)
        .append(' ')
        .append((verseIndex.chapterIndex + 1).localized()).append(':').append((verseIndex.verseIndex + 1).localized())
        .setSpans(VERSE_BOOK_NAME_SPANS)
        .append('\n')
        .append(verseText)

    builder.highlightKeyword(query, builder.length - verseText.length)
    builder.setSpans(createHighlightSpans(highlightColor), builder.length - verseText.length, builder.length)
    return builder.toCharSequence()
}

sealed class SearchViewHolder<Item : SearchItem, VB : ViewBinding>(viewBinding: VB) : VerticalRecyclerViewHolder<Item, VB>(viewBinding) {
    class Header(inflater: LayoutInflater, parent: ViewGroup)
        : SearchViewHolder<SearchItem.Header, ItemTitleBinding>(ItemTitleBinding.inflate(inflater, parent, false)) {
        init {
            viewBinding.divider.isVisible = true
        }

        override fun bind(item: SearchItem.Header, payloads: List<Any>) = with(viewBinding.title) {
            setSecondaryTextSize(item.settings)
            text = item.text
        }
    }

    class BookLink(inflater: LayoutInflater, parent: ViewGroup, onViewEvent: (SearchAdapter.ViewEvent) -> Unit)
        : SearchViewHolder<SearchItem.BookLink, ItemSearchBookLinkBinding>(ItemSearchBookLinkBinding.inflate(inflater, parent, false)) {
        init {
            itemView.setOnClickListener {
                item?.let { onViewEvent(SearchAdapter.ViewEvent.OpenBook(it.bookIndex)) }
            }
        }

        override fun bind(item: SearchItem.BookLink, payloads: List<Any>) = with(viewBinding.root) {
            setPrimaryTextSize(item.settings)
            text = "\u2192 ${item.bookName}"
        }
    }

    class Note(inflater: LayoutInflater, parent: ViewGroup, onViewEvent: (SearchAdapter.ViewEvent) -> Unit)
        : SearchViewHolder<SearchItem.Note, ItemSearchNoteBinding>(ItemSearchNoteBinding.inflate(inflater, parent, false)) {
        init {
            itemView.setOnClickListener {
                item?.let { onViewEvent(SearchAdapter.ViewEvent.OpenVerse(it.verseIndex)) }
            }
            itemView.setOnLongClickListener {
                item?.let { onViewEvent(SearchAdapter.ViewEvent.ShowPreview(it.verseIndex)) }
                true
            }
        }

        override fun bind(item: SearchItem.Note, payloads: List<Any>) = with(viewBinding) {
            verse.setSecondaryTextSize(item.settings)
            verse.text = item.verseForDisplay()

            note.setPrimaryTextSize(item.settings)
            note.text = item.noteForDisplay()
        }
    }

    class Verse(inflater: LayoutInflater, parent: ViewGroup, onViewEvent: (SearchAdapter.ViewEvent) -> Unit)
        : SearchViewHolder<SearchItem.Verse, ItemSearchVerseBinding>(ItemSearchVerseBinding.inflate(inflater, parent, false)) {
        init {
            itemView.setOnClickListener {
                item?.let { onViewEvent(SearchAdapter.ViewEvent.OpenVerse(it.verseIndex)) }
            }
            itemView.setOnLongClickListener {
                item?.let { onViewEvent(SearchAdapter.ViewEvent.ShowPreview(it.verseIndex)) }
                true
            }
        }

        override fun bind(item: SearchItem.Verse, payloads: List<Any>) = with(viewBinding.root) {
            setPrimaryTextSize(item.settings)
            text = item.textForDisplay()
        }
    }
}
