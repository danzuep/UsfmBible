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

package io.github.danzuep.usfmbible.reading.detail

import android.text.SpannableStringBuilder
import io.github.danzuep.usfmbible.utils.localized
import io.github.danzuep.usfmbible.utils.toTranslationDisplayName
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.core.view.isVisible
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.Verse
import io.github.danzuep.usfmbible.core.VerseIndex
import io.github.danzuep.usfmbible.reading.detail.VerseTextData
import io.github.danzuep.usfmbible.databinding.ItemVerseTextBinding
import io.github.danzuep.usfmbible.ui.*
import io.github.danzuep.usfmbible.ui.recyclerview.BaseItem
import io.github.danzuep.usfmbible.ui.recyclerview.BaseViewHolder
import io.github.danzuep.usfmbible.ui.recyclerview.CommonRecyclerView

class VerseTextItem(val data: VerseTextData) : BaseItem(R.layout.item_verse_text, { inflater, parent -> VerseTextItemViewHolder(inflater, parent) }) {
    constructor(
        verseIndex: VerseIndex,
        followingEmptyVerseCount: Int,
        verseText: Verse.Text,
        bookName: String,
        isReorderable: Boolean = false,
    ) : this(VerseTextData(verseIndex, followingEmptyVerseCount, verseText, bookName, isReorderable))

    val verseIndex: VerseIndex get() = data.verseIndex
    val verseText: Verse.Text get() = data.verseText
    override val isReorderable: Boolean get() = data.isReorderable

    companion object {
        private val BOOK_NAME_SPANS = createTitleSpans()
        private val SPANNABLE_STRING_BUILDER = SpannableStringBuilder()
    }

    interface Callback {
        fun onVerseTextClicked(translation: String)

        fun onVerseTextLongClicked(verse: Verse)
    }

    val textForDisplay: CharSequence by lazy {
        if (!data.verseIndex.isValid() || !data.verseText.isValid()) {
            return@lazy ""
        }

        // format:
        // <book name> <chapter verseIndex>:<verse verseIndex> <translation short name>
        // <verse text>
        SPANNABLE_STRING_BUILDER.clearAll()
                .append(data.bookName).append(' ')
                .append((data.verseIndex.chapterIndex + 1).localized()).append(':').append((data.verseIndex.verseIndex + 1).localized())
        if (data.followingEmptyVerseCount > 0) {
            SPANNABLE_STRING_BUILDER.append('-').append((data.verseIndex.verseIndex + data.followingEmptyVerseCount + 1).localized())
        }
        SPANNABLE_STRING_BUILDER.append(' ').append(verseText.translationShortName.toTranslationDisplayName())
        return@lazy SPANNABLE_STRING_BUILDER.setSpans(BOOK_NAME_SPANS)
                .append('\n').append(verseText.text)
                .toCharSequence()
    }
}

private class VerseTextItemViewHolder(inflater: LayoutInflater, parent: ViewGroup)
    : BaseViewHolder<VerseTextItem, ItemVerseTextBinding>(ItemVerseTextBinding.inflate(inflater, parent, false)) {
    init {
        itemView.setOnClickListener { item?.let { callback().onVerseTextClicked(it.verseText.translationShortName) } }
        itemView.setOnLongClickListener {
            return@setOnLongClickListener item?.let { item ->
                callback().onVerseTextLongClicked(Verse(item.verseIndex, item.verseText, emptyList()))
                true
            } ?: false
        }
        viewBinding.dragHandle.setOnTouchListener { _, event ->
            if (event.actionMasked != MotionEvent.ACTION_DOWN) return@setOnTouchListener false
            (itemView.parent as? CommonRecyclerView)?.startDrag(this)
            true
        }
    }

    private fun callback(): VerseTextItem.Callback = (itemView.activity as? VerseTextItem.Callback)
            ?: throw IllegalStateException("Attached activity [${itemView.activity.javaClass.name}] does not implement VerseTextItem.Callback")

    override fun bind(settings: Settings, item: VerseTextItem, payloads: List<Any>) {
        with(viewBinding.text) {
            setPrimaryTextSize(settings)
            text = item.textForDisplay
        }
        viewBinding.dragHandle.isVisible = item.isReorderable
    }
}
