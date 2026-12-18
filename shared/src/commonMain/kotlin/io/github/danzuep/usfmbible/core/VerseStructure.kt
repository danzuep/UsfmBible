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


package io.github.danzuep.usfmbible.core

/**
 * USFM structure kept inside the stored verse text so that chapters can be read as flowing paragraphs:
 * [PARAGRAPH] starts a new paragraph, a heading is wrapped in [HEADING] (at the start of a verse), and poetry lines
 * are separated by '\n' (indented with em spaces). Footnotes and cross-references are wrapped in [NOTE_MARK]s, see
 * [extractNotes]. Ruby is stored as [RUBY_MARK]base[RUBY_SEPARATOR]reading[RUBY_MARK], see [toRubyParts].
 * Tables are stored as [TABLE_START]...[TABLE_END] with rows separated by [TABLE_ROW] and cells by [TABLE_CELL].
 * Headers use [TABLE_HEADER] instead of [TABLE_CELL]. Everything outside the reading screen sees [stripStructure]d text.
 */
const val PARAGRAPH = '\u2029'
const val HEADING = '\u2028'
const val NOTE_MARK = '\u2027'
const val RUBY_MARK = '\u2025'
const val RUBY_SEPARATOR = '\u2024'
const val TABLE_START = '\u2023'
const val TABLE_END = '\u2022'
const val TABLE_ROW = '\u2021'
const val TABLE_CELL = '\u2020'
const val TABLE_HEADER = '\u201F'
const val RED_LETTER_START = '\u201E'
const val RED_LETTER_END = '\u201D'
// Character styles stored as START/END pairs; private use area so they can't collide with text.
const val BOLD_START = '\uE000'
const val BOLD_END = '\uE001'
const val ITALIC_START = '\uE002'
const val ITALIC_END = '\uE003'
const val UNDERLINE_START = '\uE004'
const val UNDERLINE_END = '\uE005'
const val SMALL_CAPS_START = '\uE006'
const val SMALL_CAPS_END = '\uE007'
const val SUPERSCRIPT_START = '\uE008'
const val SUPERSCRIPT_END = '\uE009'
const val SUBSCRIPT_START = '\uE00A'
const val SUBSCRIPT_END = '\uE00B'
const val DROPPED_CAPSULE_START = '\uE00C'
const val DROPPED_CAPSULE_END = '\uE00D'
const val WORD_GREEK_START = '\uE00E'
const val WORD_GREEK_END = '\uE00F'
const val ADDED_START = '\uE010'
const val ADDED_END = '\uE011'
const val PRONOUNCIATION_START = '\uE012'
const val PRONOUNCIATION_END = '\uE013'
const val QUOTATION_START = '\uE014'
const val QUOTATION_END = '\uE015'
const val PERSON_NAME_START = '\uE016'
const val PERSON_NAME_END = '\uE017'

private val HEADING_REGEX = Regex("$HEADING[^$HEADING]*$HEADING")
private val NOTE_REGEX = Regex("$NOTE_MARK[fx][^$NOTE_MARK]*$NOTE_MARK")
private val NOTE_CONTENT_REGEX = Regex("$NOTE_MARK([fx])([^$NOTE_MARK]*)$NOTE_MARK")
private val RUBY_REGEX = Regex("$RUBY_MARK([^$RUBY_MARK$RUBY_SEPARATOR]*)$RUBY_SEPARATOR([^$RUBY_MARK]*)$RUBY_MARK")
private val HEADING_CONTENT_REGEX = Regex("$HEADING([^$HEADING]*)$HEADING")
private val TABLE_REGEX = Regex("$TABLE_START[\\s\\S]*?$TABLE_END")
private val TABLE_ROW_REGEX = Regex("$TABLE_ROW([^$TABLE_ROW]*)")
private val TABLE_CELL_REGEX = Regex("[$TABLE_CELL$TABLE_HEADER]([^$TABLE_CELL$TABLE_HEADER]*)")
private val RED_LETTER_REGEX = Regex("$RED_LETTER_START([^$RED_LETTER_START$RED_LETTER_END]*)$RED_LETTER_END")
/** A footnote ([isCrossReference] = false) or a cross-reference of a verse. */
class VerseNote(val isCrossReference: Boolean, val text: String)

/** The footnotes and cross-references of a verse, in the order they appear. */
fun String.extractNotes(): List<VerseNote> =
        NOTE_CONTENT_REGEX.findAll(this).map { VerseNote(it.groupValues[1] == "x", it.groupValues[2]) }.toList()

/** The section headings of a verse, in the order they appear; with [rubyOn] their ruby marks are kept for [toRubyParts]. */
fun String.extractHeadings(rubyOn: Boolean = false): List<String> =
        HEADING_CONTENT_REGEX.findAll(this).map { it.groupValues[1].let { heading -> if (rubyOn) heading else heading.removeRuby() } }
                .filter { it.removeRuby().isNotBlank() }.toList()

/** A part of verse text; [reading] (e.g. furigana or pinyin) is only set where the text is ruby that goes above [text]. */
class RubyPart(val text: String, val reading: String? = null)

/** Splits the text at its ruby, e.g. "a<RUBY>b|c<RUBY>d" gives "a", "b" over "c", and "d". Text without ruby is one part. */
fun String.toRubyParts(): List<RubyPart> {
    if (indexOf(RUBY_MARK) < 0) return listOf(RubyPart(this))
    val parts = ArrayList<RubyPart>()
    var cursor = 0
    for (match in RUBY_REGEX.findAll(this)) {
        if (match.range.first > cursor) parts.add(RubyPart(substring(cursor, match.range.first)))
        parts.add(RubyPart(match.groupValues[1], match.groupValues[2]))
        cursor = match.range.last + 1
    }
    if (cursor < length) parts.add(RubyPart(substring(cursor)))
    return parts
}

fun String.hasRuby(): Boolean = indexOf(RUBY_MARK) >= 0

/** The text without its ruby readings, keeping the base text. */
fun String.removeRuby(): String = if (indexOf(RUBY_MARK) < 0) this else replace(RUBY_REGEX, "$1")

fun String.hasNotes(): Boolean = indexOf(NOTE_MARK) >= 0

/** The text without its footnotes and cross-references. */
fun String.removeNotes(): String = if (indexOf(NOTE_MARK) < 0) this else replace(NOTE_REGEX, "")

/** Removes table markup, keeping only cell text separated by tabs. */
fun String.removeTables(): String =
        if (indexOf(TABLE_START) < 0) this
        else replace(TABLE_REGEX) { match ->
            TABLE_ROW_REGEX.findAll(match.value).map { row ->
                TABLE_CELL_REGEX.findAll(row.groupValues[1]).map { it.groupValues[1] }.joinToString("\t")
            }.joinToString("\n")
        }

/** Checks if text contains red letter markup. */
fun String.hasRedLetter(): Boolean = indexOf(RED_LETTER_START) >= 0

/** Removes red letter markup, keeping the text. */
fun String.removeRedLetter(): String = if (indexOf(RED_LETTER_START) < 0) this else replace(RED_LETTER_REGEX, "$1")

/** Text style markers, stored as [start]...[end] pairs; see [BOLD_START] and the other styles. */
class TextStyle(val start: Char, val end: Char)

/** Bold (\bd), italic (\bi), underline (\bu), small caps (\sc), superscript (\sup), subscript (\sub), dropped capsule (\nd), word in Greek (\wj), added (\add), pronunciation (\pro), quotation (\qt), personal name (\pn), reading (\rq) and small quotation (\qs). */
val TEXT_STYLES = listOf(
    TextStyle(BOLD_START, BOLD_END),
    TextStyle(ITALIC_START, ITALIC_END),
    TextStyle(UNDERLINE_START, UNDERLINE_END),
    TextStyle(SMALL_CAPS_START, SMALL_CAPS_END),
    TextStyle(SUPERSCRIPT_START, SUPERSCRIPT_END),
    TextStyle(SUBSCRIPT_START, SUBSCRIPT_END),
    TextStyle(DROPPED_CAPSULE_START, DROPPED_CAPSULE_END),
    TextStyle(WORD_GREEK_START, WORD_GREEK_END),
    TextStyle(ADDED_START, ADDED_END),
    TextStyle(PRONOUNCIATION_START, PRONOUNCIATION_END),
    TextStyle(QUOTATION_START, QUOTATION_END),
    TextStyle(PERSON_NAME_START, PERSON_NAME_END),
)

private val STYLE_REGEX = TEXT_STYLES.joinToString("|") { Regex.escape(it.start.toString()) + "([^" + it.start + it.end + "]*)" + Regex.escape(it.end.toString()) }
    .let(::Regex)

/** Checks if text has any character style markup. */
fun String.hasTextStyle(): Boolean = TEXT_STYLES.any { indexOf(it.start) >= 0 }

/** Removes all character style markup, keeping the text. */
fun String.removeTextStyles(): String = if (!hasTextStyle()) this else STYLE_REGEX.replace(this, "$1")

/** Extracts all tables from the text as structured data. */
fun String.extractTables(): List<Table> =
        TABLE_REGEX.findAll(this).map { match ->
            val rows = TABLE_ROW_REGEX.findAll(match.groupValues[0]).map { rowMatch ->
                val cells = TABLE_CELL_REGEX.findAll(rowMatch.groupValues[1]).map { cellMatch ->
                    val isHeader = cellMatch.value.startsWith(TABLE_HEADER.toString())
                    TableCell(cellMatch.groupValues[1], isHeader)
                }.toList()
                TableRow(cells)
            }.toList()
            Table(rows)
        }.toList()

/** A table cell; [isHeader] true for header cells (\th in USFM, header row in Markdown). */
data class TableCell(val text: String, val isHeader: Boolean = false)

/** A table row. */
data class TableRow(val cells: List<TableCell>)

/** A complete table. */
data class Table(val rows: List<TableRow>) {
    val header: List<TableCell> = rows.firstOrNull { it.cells.any { it.isHeader } }?.let { it.cells.filter { it.isHeader } } ?: emptyList()
    val body: List<TableRow> = rows.filter { it.cells.none { it.isHeader } }
    val columnCount: Int = rows.maxOfOrNull { it.cells.size } ?: 0
}

/** The plain verse text, without headings, notes, paragraph marks or the line breaks of poetry. */
fun String.stripStructure(): String =
        if (indexOf(PARAGRAPH) < 0 && indexOf(HEADING) < 0 && indexOf(NOTE_MARK) < 0 && indexOf(RUBY_MARK) < 0 && indexOf('\n') < 0 && indexOf(TABLE_START) < 0 && indexOf(RED_LETTER_START) < 0) this
        else removeNotes().removeRuby().removeTables().removeRedLetter().replace(HEADING_REGEX, "").replace(PARAGRAPH, ' ').replace(Regex("[\\s\u2003]+"), " ").trim()

fun Verse.stripStructure(): Verse = copy(
        text = text.copy(text = text.text.stripStructure()),
        parallel = parallel.map { it.copy(text = it.text.stripStructure()) }
)

/** The text as the reading screen shows it: headings and notes removed, paragraph and poetry line breaks kept as '\n'. */
fun String.toDisplayedText(): String = toDisplayedText(rubyOn = false)

/** The text to display; with [rubyOn] the ruby marks are kept for [toRubyParts], otherwise only the base text stays. Red letter markup is always preserved for rendering. */
fun String.toDisplayedText(rubyOn: Boolean): String =
        removeNotes().let { if (rubyOn) it else it.removeRuby() }.replace(HEADING_REGEX, "").replace(PARAGRAPH, '\n').trim { it == '\n' || it == ' ' }

fun Verse.toDisplayedVerse(): Verse = copy(
        text = text.copy(text = text.text.toDisplayedText()),
        parallel = parallel.map { it.copy(text = it.text.toDisplayedText()) }
)
