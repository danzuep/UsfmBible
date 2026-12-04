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

package io.github.danzuep.usfmbible.reading.toolbar

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.appbar.MaterialToolbar
import io.github.danzuep.usfmbible.R

class ReadingToolbar : MaterialToolbar {
    sealed class ViewEvent {
        data class OpenCopyright(val translationShortName: String) : ViewEvent()
        object OpenTimeline : ViewEvent()
        object OpenBookmarks : ViewEvent()
        object OpenHighlights : ViewEvent()
        object OpenNotes : ViewEvent()
        object OpenReadingProgress : ViewEvent()
        object OpenSearch : ViewEvent()
        object OpenSettings : ViewEvent()
        object OpenTranslations : ViewEvent()
        data class RemoveParallelTranslation(val translationToRemove: String) : ViewEvent()
        data class RequestParallelTranslation(val translationToRequest: String) : ViewEvent()
        data class SelectCurrentTranslation(val translationToSelect: String) : ViewEvent()
        object BookTitleClicked : ViewEvent()
        object ChapterTitleClicked : ViewEvent()
    }

    private var spinnerPosition = -1
    private var currentTranslationShortName: String? = null
    private val titleView: View = LayoutInflater.from(context).inflate(R.layout.view_reading_title, this, false)
    private val bookTitle: TextView = titleView.findViewById(R.id.book_title)
    private val chapterTitle: TextView = titleView.findViewById(R.id.chapter_title)

    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    init {
        addView(titleView)
        inflateMenu(R.menu.menu_reading)
    }

    /** Splits "Book chapter" so the two parts can open the chapters and the verses respectively. */
    fun showTitle(title: String) {
        val separator = title.lastIndexOf(' ')
        if (separator > 0) {
            bookTitle.text = title.substring(0, separator)
            chapterTitle.text = title.substring(separator + 1)
            chapterTitle.visibility = View.VISIBLE
        } else {
            bookTitle.text = title
            chapterTitle.text = null
            chapterTitle.visibility = View.GONE
        }
    }

    fun initialize(onViewEvent: (ViewEvent) -> Unit) {
        with(spinner()) {
            adapter = TranslationSpinnerAdapter(context = context, onViewEvent = onViewEvent)
            dropDownWidth = resources.getDimensionPixelSize(R.dimen.translation_spinner_drop_down_width)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                    if (spinnerPosition == position) return

                    when (val item = spinnerAdapter().getItem(position)) {
                        is TranslationItem.Translation -> {
                            spinnerPosition = position
                            onViewEvent(ViewEvent.SelectCurrentTranslation(item.translationShortName))
                        }
                        is TranslationItem.More -> {
                            // selected "More", re-select the current translation,
                            // and start translations management activity
                            if (spinnerPosition >= 0) setSelection(spinnerPosition)
                            onViewEvent(ViewEvent.OpenTranslations)
                        }
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>) {
                    // do nothing
                }
            }
        }
        setOnClickListener { onViewEvent(ViewEvent.BookTitleClicked) }
        bookTitle.setOnClickListener { onViewEvent(ViewEvent.BookTitleClicked) }
        chapterTitle.setOnClickListener { onViewEvent(ViewEvent.ChapterTitleClicked) }
        setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_translation_copyright -> {
                    currentTranslationShortName?.let { onViewEvent(ViewEvent.OpenCopyright(it)) }
                    true
                }
                R.id.action_reading_progress -> {
                    onViewEvent(ViewEvent.OpenReadingProgress)
                    true
                }
                R.id.action_timeline -> {
                    onViewEvent(ViewEvent.OpenTimeline)
                    true
                }
                R.id.action_bookmarks -> {
                    onViewEvent(ViewEvent.OpenBookmarks)
                    true
                }
                R.id.action_highlights -> {
                    onViewEvent(ViewEvent.OpenHighlights)
                    true
                }
                R.id.action_notes -> {
                    onViewEvent(ViewEvent.OpenNotes)
                    true
                }
                R.id.action_search -> {
                    onViewEvent(ViewEvent.OpenSearch)
                    true
                }
                R.id.action_settings -> {
                    onViewEvent(ViewEvent.OpenSettings)
                    true
                }
                else -> false
            }
        }
    }

    private fun spinner(): Spinner = menu.findItem(R.id.action_translations).actionView as Spinner

    private fun spinnerAdapter(): TranslationSpinnerAdapter = spinner().adapter as TranslationSpinnerAdapter

    fun setTranslationItems(items: List<TranslationItem>) {
        spinnerAdapter().setItems(items)

        val currentTranslationPosition = items.indexOfFirst { (it as? TranslationItem.Translation)?.isCurrentTranslation == true }
        if (currentTranslationPosition >= 0) {
            spinnerPosition = currentTranslationPosition
            currentTranslationShortName = (items[currentTranslationPosition] as TranslationItem.Translation).translationShortName
            spinner().setSelection(currentTranslationPosition)
        }
    }
}
