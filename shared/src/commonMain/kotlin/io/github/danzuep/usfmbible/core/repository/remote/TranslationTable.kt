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

package io.github.danzuep.usfmbible.core.repository.remote

enum class TranslationCatalogFormat { CSV, HTML }

data class TranslationSourceConfiguration(
    val pageUrl: String,
    val catalog: TranslationCatalogFormat,
    val filterRedistributable: Boolean,
    val filterDownloadable: Boolean,
    val downloadUrlPrefix: String,
    val downloadUrlSuffix: String,
) {
    fun downloadUrl(shortName: String): String =
        "$downloadUrlPrefix${shortName.replace('_', '-')}$downloadUrlSuffix"
}

data class TranslationConfiguration(
    val sources: List<TranslationSourceConfiguration>,
    val downloadLinks: List<String>,
)

/** Parses the small, list-based YAML format used by the bundled translation configuration. */
fun parseTranslationConfiguration(yaml: String): TranslationConfiguration {
    val sourceRows = mutableListOf<MutableMap<String, String>>()
    val downloadLinks = mutableListOf<String>()
    var section: String? = null
    var currentSource: MutableMap<String, String>? = null

    yaml.lineSequence().forEachIndexed { index, rawLine ->
        val line = rawLine.substringBefore('#').trim()
        if (line.isEmpty()) return@forEachIndexed

        when {
            line == "sources:" -> {
                section = "sources"
                currentSource = null
            }
            line == "downloadLinks:" -> {
                section = "downloadLinks"
                currentSource = null
            }
            line.startsWith("- ") && section == "downloadLinks" -> {
                downloadLinks += parseYamlScalar(line.removePrefix("- ").trim(), index + 1)
            }
            line.startsWith("- ") && section == "sources" -> {
                currentSource = mutableMapOf()
                sourceRows += currentSource
                addSourceValue(currentSource, line.removePrefix("- ").trim(), index + 1)
            }
            section == "sources" && currentSource != null -> addSourceValue(currentSource, line, index + 1)
            else -> throw IllegalArgumentException("Unexpected translation configuration at line ${index + 1}: $rawLine")
        }
    }

    require(sourceRows.isNotEmpty()) { "Translation configuration must contain at least one source" }
    val sources = sourceRows.mapIndexed { index, values ->
        val requiredKeys = setOf(
            "pageUrl", "catalog", "filterRedistributable", "filterDownloadable", "downloadUrlPrefix", "downloadUrlSuffix"
        )
        require(values.keys == requiredKeys) {
            "Translation source ${index + 1} must define exactly: ${requiredKeys.joinToString()}"
        }
        val catalog = when (values.getValue("catalog")) {
            "csv" -> TranslationCatalogFormat.CSV
            "html" -> TranslationCatalogFormat.HTML
            else -> throw IllegalArgumentException("Unsupported catalog type '${values.getValue("catalog")}' in translation source ${index + 1}")
        }
        TranslationSourceConfiguration(
            pageUrl = values.getValue("pageUrl"),
            catalog = catalog,
            filterRedistributable = values.getValue("filterRedistributable").toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("Invalid filterRedistributable in translation source ${index + 1}"),
            filterDownloadable = values.getValue("filterDownloadable").toBooleanStrictOrNull()
                ?: throw IllegalArgumentException("Invalid filterDownloadable in translation source ${index + 1}"),
            downloadUrlPrefix = values.getValue("downloadUrlPrefix"),
            downloadUrlSuffix = values.getValue("downloadUrlSuffix"),
        )
    }
    require(downloadLinks.isNotEmpty()) { "Translation configuration must contain at least one download link" }
    return TranslationConfiguration(sources, downloadLinks.distinct())
}

private fun addSourceValue(values: MutableMap<String, String>, entry: String, lineNumber: Int) {
    val separator = entry.indexOf(':')
    require(separator > 0) { "Invalid translation source at line $lineNumber" }
    val key = entry.substring(0, separator).trim()
    val value = parseYamlScalar(entry.substring(separator + 1).trim(), lineNumber)
    require(values.put(key, value) == null) { "Duplicate '$key' in translation source at line $lineNumber" }
}

private fun parseYamlScalar(value: String, lineNumber: Int): String {
    if (value.length >= 2 && value.first() == value.last() && value.first() in setOf('"', '\'')) {
        return value.substring(1, value.lastIndex)
    }
    require(value.isNotEmpty()) { "Empty value in translation configuration at line $lineNumber" }
    return value
}

/** A row of the eBible translation catalog or the equivalent fields parsed from a download page. */
data class TranslationTableRow(
    val languageCode: String = "",
    val translationId: String = "",
    val languageName: String = "",
    val languageNameInEnglish: String = "",
    val dialect: String = "",
    val homeDomain: String = "",
    val title: String = "",
    val description: String = "",
    val redistributable: String = "",
    val copyright: String = "",
    val updateDate: String = "",
    val publicationUrl: String = "",
    val otBooks: String = "",
    val otChapters: String = "",
    val otVerses: String = "",
    val ntBooks: String = "",
    val ntChapters: String = "",
    val ntVerses: String = "",
    val dcBooks: String = "",
    val dcChapters: String = "",
    val dcVerses: String = "",
    val fcbhId: String = "",
    val certified: String = "",
    val inScript: String = "",
    val swordName: String = "",
    val rodCode: String = "",
    val textDirection: String = "",
    val downloadable: String = "",
    val font: String = "",
    val shortTitle: String = "",
    val podIsbn: String = "",
    val script: String = "",
    val sourceDate: String = "",
    val territory: String = "",
    val detailsHref: String = "",
) {
    val id: String get() = translationId
    val language: String get() = languageName
    val languageEnglish: String
        get() = when {
            languageNameInEnglish.isEmpty() || dialect.isEmpty() || languageNameInEnglish.endsWith(dialect) -> languageNameInEnglish
            else -> "$languageNameInEnglish, $dialect"
        }
    val vernacularTitle: String get() = title
    val englishTitle: String get() = shortTitle.ifEmpty { title }
}

private val TABLE_START = Regex("<table\\b", RegexOption.IGNORE_CASE)
private val TABLE_END = Regex("</table>", RegexOption.IGNORE_CASE)
private val HEADER_CELL = Regex("<th\\b", RegexOption.IGNORE_CASE)
private val ROW = Regex("<tr\\b", RegexOption.IGNORE_CASE)
private val CELL = Regex("<t[dh]\\b[^>]*>", RegexOption.IGNORE_CASE)
private val CELL_END = Regex("</t[dh]>|</tr>", RegexOption.IGNORE_CASE)
private val ANCHOR = Regex("<a\\b([^>]*)>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE)
private val HREF = Regex("href\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^>]*>")
private val ENTITY = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
private val HEADER_PREFIXES = listOf("territory", "language", "vernacular")

/**
 * Parses the translation table of a download page: the first table whose header starts with "Territory",
 * "Language" or "Vernacular", with the columns territory, language, English language name, vernacular title and
 * English title. The translation id is taken from the `id` query parameter of the details link on the last column.
 */
fun parseTranslationTable(html: String, pageUrl: String): List<TranslationTableRow> {
    val table = html.split(TABLE_START).drop(1).map { it.split(TABLE_END).first() }.firstOrNull { table ->
        splitRows(table).firstOrNull { row -> splitCells(row).any { it.text.isNotEmpty() } }
            ?.let { row -> splitCells(row).any { cell -> HEADER_PREFIXES.any { cell.text.lowercase().startsWith(it) } } } == true
    } ?: return emptyList()

    return splitRows(table).mapNotNull { row ->
        if (HEADER_CELL.containsMatchIn(row)) return@mapNotNull null

        val cells = splitCells(row)
        if (cells.size < 5) return@mapNotNull null

        val href = cells[4].href
        val id = idOf(href) ?: return@mapNotNull null
        TranslationTableRow(
            territory = cells[0].text,
            languageName = cells[1].anchorText,
            languageNameInEnglish = cells[2].anchorText,
            title = cells[3].anchorText,
            shortTitle = cells[4].anchorText,
            detailsHref = resolve(pageUrl, href),
            translationId = id,
        )
    }.toList().distinctBy { it.id }
}

/** Parses the translations.csv catalog, applying the source's configured availability filters. */
fun parseTranslationCsv(
    csv: String,
    pageUrl: String,
    filterRedistributable: Boolean,
    filterDownloadable: Boolean,
): List<TranslationTableRow> {
    val records = parseCsvRecords(csv.removePrefix("\uFEFF"))
    val header = records.firstOrNull()?.map { it.trim().lowercase() } ?: return emptyList()
    val columns = header.withIndex().associate { it.value to it.index }

    fun List<String>.value(name: String): String =
        columns[name.lowercase()]?.let { getOrNull(it)?.trim() }.orEmpty()

    return records.drop(1).mapNotNull { row ->
        if (filterRedistributable && !row.value("Redistributable").equals("true", ignoreCase = true)) return@mapNotNull null
        if (filterDownloadable && columns.containsKey("downloadable") &&
            !row.value("downloadable").equals("true", ignoreCase = true)
        ) return@mapNotNull null
        val translationId = row.value("translationId").ifEmpty { return@mapNotNull null }
        TranslationTableRow(
            languageCode = row.value("languageCode"),
            translationId = translationId,
            languageName = row.value("languageName"),
            languageNameInEnglish = row.value("languageNameInEnglish"),
            dialect = row.value("dialect"),
            homeDomain = row.value("homeDomain"),
            title = row.value("title"),
            description = row.value("description"),
            redistributable = row.value("Redistributable"),
            copyright = row.value("Copyright"),
            updateDate = row.value("UpdateDate"),
            publicationUrl = row.value("publicationURL"),
            otBooks = row.value("OTbooks"),
            otChapters = row.value("OTchapters"),
            otVerses = row.value("OTverses"),
            ntBooks = row.value("NTbooks"),
            ntChapters = row.value("NTchapters"),
            ntVerses = row.value("NTverses"),
            dcBooks = row.value("DCbooks"),
            dcChapters = row.value("DCchapters"),
            dcVerses = row.value("DCverses"),
            fcbhId = row.value("FCBHID"),
            certified = row.value("Certified"),
            inScript = row.value("inScript"),
            swordName = row.value("swordName"),
            rodCode = row.value("rodCode"),
            textDirection = row.value("textDirection"),
            downloadable = row.value("downloadable"),
            font = row.value("font"),
            shortTitle = row.value("shortTitle"),
            podIsbn = row.value("PODISBN"),
            script = row.value("script"),
            sourceDate = row.value("sourceDate"),
            detailsHref = resolve(pageUrl, "details.php?id=$translationId"),
        )
    }.distinctBy { it.id }
}

private fun parseCsvRecords(csv: String): List<List<String>> {
    val records = mutableListOf<List<String>>()
    var record = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var index = 0

    fun endField() {
        record.add(field.toString())
        field.setLength(0)
    }

    fun endRecord() {
        endField()
        if (record.any { it.isNotEmpty() }) records.add(record)
        record = mutableListOf()
    }

    while (index < csv.length) {
        val char = csv[index]
        when {
            char == '"' && quoted && csv.getOrNull(index + 1) == '"' -> {
                field.append('"')
                index++
            }
            char == '"' -> quoted = !quoted
            char == ',' && !quoted -> endField()
            char == '\n' && !quoted -> endRecord()
            char == '\r' && !quoted -> {
                if (csv.getOrNull(index + 1) == '\n') index++
                endRecord()
            }
            else -> field.append(char)
        }
        index++
    }
    require(!quoted) { "Unterminated quoted field in translations.csv" }
    if (field.isNotEmpty() || record.isNotEmpty()) endRecord()
    return records
}

private class Cell(private val html: String) {
    val text: String = decode(html.replace(TAG, " "))
    private val anchor = ANCHOR.find(html)
    val anchorText: String = anchor?.let { decode(it.groupValues[2].replace(TAG, " ")) } ?: text
    val href: String = anchor?.let { a -> HREF.find(a.groupValues[1])?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } } } ?: ""
}

private fun splitRows(table: String): List<String> = table.split(ROW).drop(1)

private fun splitCells(row: String): List<Cell> = row.split(CELL).drop(1).map { Cell(it.split(CELL_END).first()) }

private fun decode(text: String): String = ENTITY.replace(text) { match ->
    val entity = match.groupValues[1]
    when {
        entity.startsWith("#x", ignoreCase = true) -> entity.substring(2).toIntOrNull(16)?.let { codePointToString(it) }
        entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let { codePointToString(it) }
        else -> when (entity.lowercase()) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> null
        }
    } ?: match.value
}.replace(Regex("\\s+"), " ").trim()

private fun idOf(href: String): String? {
    val query = href.substringAfter('?', "").substringBefore('#')
    return query.split('&').firstOrNull { it.startsWith("id=") }?.substringAfter('=')?.trim()?.ifEmpty { null }
}

private val SCHEME = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""")
private val ORIGIN = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*)://([^/?#\s]*)""")

private fun codePointToString(codePoint: Int): String? = when {
    codePoint in 0..0xFFFF -> codePoint.toChar().toString()
    codePoint in 0x10000..0x10FFFF -> {
        val offset = codePoint - 0x10000
        charArrayOf((0xD800 + (offset shr 10)).toChar(), (0xDC00 + (offset and 0x3FF)).toChar()).concatToString()
    }
    else -> null
}

/** Resolves [href] against [pageUrl] like a browser would, or returns [href] as it is if [pageUrl] has no origin. */
private fun resolve(pageUrl: String, href: String): String {
    if (SCHEME.containsMatchIn(href)) return href
    val origin = ORIGIN.find(pageUrl.trim()) ?: return href
    val base = origin.value
    val pathAndQuery = pageUrl.trim().removePrefix(base).substringBefore('#')
    val basePath = pathAndQuery.substringBefore('?')
    return when {
        href.startsWith("//") -> "${origin.groupValues[1]}:$href"
        href.startsWith("/") -> base + normalizePath(href)
        href.startsWith("?") -> base + basePath + href
        href.startsWith("#") -> base + pathAndQuery + href
        else -> base + normalizePath(basePath.substringBeforeLast('/', "") + "/" + href)
    }
}

private fun normalizePath(pathAndQuery: String): String {
    val path = pathAndQuery.substringBefore('?').substringBefore('#')
    val suffix = pathAndQuery.removePrefix(path)
    val segments = mutableListOf<String>()
    val parts = path.split('/')
    parts.forEachIndexed { index, part ->
        when {
            part == "." -> if (index == parts.lastIndex) segments.add("")
            part == ".." -> {
                if (segments.size > 1) segments.removeAt(segments.lastIndex)
                if (index == parts.lastIndex) segments.add("")
            }
            else -> segments.add(part)
        }
    }
    return segments.joinToString("/") + suffix
}

/** The app uses the translation id as the name of a database table, so it can only contain letters, digits and underscores. */
fun TranslationTableRow.toShortName(): String = translationId.replace(Regex("[^A-Za-z0-9]"), "_")

/** Uses the catalog's language code, falling back to the three-letter prefix of legacy eBible ids when possible. */
fun TranslationTableRow.toLanguage(): String {
    if (languageCode.isNotEmpty()) return languageCode
    val code = translationId.take(3).lowercase()
    return if (translationId.length >= 6 && code.all { it in 'a'..'z' }) code else translationId.lowercase()
}

fun TranslationTableRow.toRemoteTranslationInfo(): RemoteTranslationInfo =
        RemoteTranslationInfo(toShortName(), englishTitle.ifEmpty { title }.ifEmpty { translationId }, toLanguage(), 0L)
