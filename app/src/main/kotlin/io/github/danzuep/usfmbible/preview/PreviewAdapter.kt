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

package io.github.danzuep.usfmbible.preview

import android.text.SpannableStringBuilder
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.viewbinding.ViewBinding
import java.util.concurrent.Executor
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.databinding.ItemPreviewVerseBinding
import io.github.danzuep.usfmbible.databinding.ItemPreviewVerseWithQueryBinding
import io.github.danzuep.usfmbible.search.highlightKeyword
import io.github.danzuep.usfmbible.ui.append
import io.github.danzuep.usfmbible.ui.clearAll
import io.github.danzuep.usfmbible.ui.createTitleSpans
import io.github.danzuep.usfmbible.ui.recyclerview.VerticalRecyclerViewAdapter
import io.github.danzuep.usfmbible.ui.recyclerview.VerticalRecyclerViewHolder
import io.github.danzuep.usfmbible.ui.recyclerview.VerticalRecyclerViewItem
import io.github.danzuep.usfmbible.ui.setPrimaryTextSize
import io.github.danzuep.usfmbible.ui.setSpans
import io.github.danzuep.usfmbible.ui.toCharSequence
import io.github.danzuep.usfmbible.utils.localized

class PreviewAdapter(
    private val inflater: LayoutInflater,
    executor: Executor,
    private val onViewEvent: (ViewEvent) -> Unit,
) : VerticalRecyclerViewAdapter<PreviewItem, PreviewViewHolder<PreviewItem, *>>(DiffCallback(), executor) {
    override fun viewTypeOf(item: PreviewItem): Int = item.viewType

    sealed class ViewEvent {
        data class OpenVerse(val verseToOpen: VerseIndex) : ViewEvent()
    }

    @Suppress("UNCHECKED_CAST")
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PreviewViewHolder<PreviewItem, *> = when (viewType) {
        R.layout.item_preview_verse -> PreviewViewHolder.Verse(inflater, parent, onViewEvent)
        R.layout.item_preview_verse_with_query -> PreviewViewHolder.VerseWithQuery(inflater, parent, onViewEvent)
        else -> throw IllegalStateException("Unknown view type - $viewType")
    } as PreviewViewHolder<PreviewItem, *>
    class DiffCallback : DiffUtil.ItemCallback<PreviewItem>() {
        override fun areItemsTheSame(oldItem: PreviewItem, newItem: PreviewItem): Boolean = when {
            oldItem is PreviewItem.Verse && newItem is PreviewItem.Verse -> oldItem.verseIndex == newItem.verseIndex
            oldItem is PreviewItem.VerseWithQuery && newItem is PreviewItem.VerseWithQuery -> oldItem.verseIndex == newItem.verseIndex
            else -> false
        }

        override fun areContentsTheSame(oldItem: PreviewItem, newItem: PreviewItem): Boolean = oldItem == newItem
    }
}

private val VERSE_INDEX_SPANS = createTitleSpans()
private val SPANNABLE_STRING_BUILDER = SpannableStringBuilder()

internal val PreviewItem.viewType: Int
    get() = when (this) {
        is PreviewItem.Verse -> R.layout.item_preview_verse
        is PreviewItem.VerseWithQuery -> R.layout.item_preview_verse_with_query
    }

internal val PreviewItem.Verse.textForDisplay: CharSequence
    get() = formatPreviewVerse(verseIndex, verseText, followingEmptyVerseCount)

internal val PreviewItem.VerseWithQuery.textForDisplay: CharSequence
    get() = formatPreviewVerse(verseIndex, verseText, followingEmptyVerseCount, query)

private fun formatPreviewVerse(verseIndex: VerseIndex, verseText: String, followingEmptyVerseCount: Int, query: String? = null): CharSequence {
    SPANNABLE_STRING_BUILDER.clearAll()
    SPANNABLE_STRING_BUILDER.append((verseIndex.chapterIndex + 1).localized()).append(':').append((verseIndex.verseIndex + 1).localized())
    if (followingEmptyVerseCount > 0) {
        SPANNABLE_STRING_BUILDER.append('-').append((verseIndex.verseIndex + followingEmptyVerseCount + 1).localized())
    }
    SPANNABLE_STRING_BUILDER.setSpans(VERSE_INDEX_SPANS).append(' ').append(verseText)
    query?.let { SPANNABLE_STRING_BUILDER.highlightKeyword(it, SPANNABLE_STRING_BUILDER.length - verseText.length) }
    return SPANNABLE_STRING_BUILDER.toCharSequence()
}

sealed class PreviewViewHolder<Item : PreviewItem, VB : ViewBinding>(viewBinding: VB) : VerticalRecyclerViewHolder<Item, VB>(viewBinding) {
    class Verse(inflater: LayoutInflater, parent: ViewGroup, onViewEvent: (PreviewAdapter.ViewEvent) -> Unit)
        : PreviewViewHolder<PreviewItem.Verse, ItemPreviewVerseBinding>(ItemPreviewVerseBinding.inflate(inflater, parent, false)) {
        init {
            itemView.setOnClickListener {
                item?.let { item -> onViewEvent(PreviewAdapter.ViewEvent.OpenVerse(item.verseIndex)) }
            }
        }

        override fun bind(item: PreviewItem.Verse, payloads: List<Any>) = with(viewBinding.verse) {
            text = item.textForDisplay
            setPrimaryTextSize(item.settings)
        }
    }

    class VerseWithQuery(inflater: LayoutInflater, parent: ViewGroup, onViewEvent: (PreviewAdapter.ViewEvent) -> Unit)
        : PreviewViewHolder<PreviewItem.VerseWithQuery, ItemPreviewVerseWithQueryBinding>(ItemPreviewVerseWithQueryBinding.inflate(inflater, parent, false)) {
        init {
            itemView.setOnClickListener {
                item?.let { item -> onViewEvent(PreviewAdapter.ViewEvent.OpenVerse(item.verseIndex)) }
            }
        }

        override fun bind(item: PreviewItem.VerseWithQuery, payloads: List<Any>) = with(viewBinding.verse) {
            text = item.textForDisplay
            setPrimaryTextSize(item.settings)
        }
    }
}
