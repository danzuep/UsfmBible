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

import kotlin.test.Test
import kotlin.test.assertEquals

class TranslationTableTest {
    private val html = """
        <html><body>
        <table><tr><td>menu</td></tr></table>
        <table class="downloadtable">
          <thead><tr><th>Territory</th><th>Language</th><th>Language (English)</th><th>Vernacular title</th><th>English title</th></tr></thead>
          <tbody>
          <tr><td>United States</td><td>English</td><td>English</td><td>World English Bible</td>
              <td><a href="details.php?id=eng-web">World English Bible &amp; more</a></td></tr>
          <tr><td>Spain</td><td>Espa&#241;ol</td><td>Spanish</td><td>Reina Valera</td>
              <td><a href="/details.php?id=spaRV">Reina Valera 1909</a></td></tr>
          <tr><td>Short</td><td>row</td></tr>
          <tr><td>Dup</td><td>English</td><td>English</td><td>x</td><td><a href="details.php?id=eng-web">Dup</a></td></tr>
          </tbody>
        </table></body></html>
    """.trimIndent()

    @Test
    fun `test parseTranslationTable()`() {
        val rows = parseTranslationTable(html, "https://ebible.org/download.php")
        assertEquals(listOf("eng-web", "spaRV"), rows.map { it.id })
        assertEquals("United States", rows[0].territory)
        assertEquals("World English Bible & more", rows[0].englishTitle)
        assertEquals("https://ebible.org/details.php?id=eng-web", rows[0].detailsHref)
        assertEquals("Español", rows[1].language)
        assertEquals("https://ebible.org/details.php?id=spaRV", rows[1].detailsHref)
    }

    @Test
    fun `test parseTranslationTable() without a translation table`() {
        assertEquals(emptyList(), parseTranslationTable("<table><tr><td>nothing</td></tr></table>", "https://example.com"))
    }

    @Test
    fun `test parseTranslationCsv() handles quoted values and filters unavailable translations`() {
        val csv = "\uFEFFlanguageCode,translationId,languageName,languageNameInEnglish,dialect,homeDomain,title,description,Redistributable,downloadable,shortTitle,textDirection\r\n" +
            "eng,eng-web,English,English,,ebible.org,\"World English Bible, Expanded\",\"Description, with \"\"quotes\"\"\nand another line\",True,True,\"WEB, Expanded\",ltr\r\n" +
            "eng,eng-private,English,English,,ebible.org,Private Bible,,False,True,Private Bible,ltr\r\n" +
            "eng,eng-unavailable,English,English,,ebible.org,Unavailable Bible,,True,False,Unavailable Bible,ltr\r\n"

        val rows = parseTranslationCsv(csv, "https://ebible.org/download.php", true, true)
        assertEquals(listOf("eng-web"), rows.map { it.id })
        assertEquals("World English Bible, Expanded", rows[0].vernacularTitle)
        assertEquals("WEB, Expanded", rows[0].englishTitle)
        assertEquals("ltr", rows[0].textDirection)
        assertEquals("https://ebible.org/details.php?id=eng-web", rows[0].detailsHref)
        assertEquals(3, parseTranslationCsv(csv, "https://ebible.org/download.php", false, false).size)
    }

    @Test
    fun `test parseTranslationCsv() maps every catalog field`() {
        val csv = """
            ﻿"languageCode","translationId","languageName","languageNameInEnglish","dialect","homeDomain","title","description","Redistributable","Copyright","UpdateDate","publicationURL","OTbooks","OTchapters","OTverses","NTbooks","NTchapters","NTverses","DCbooks","DCchapters","DCverses","FCBHID","Certified","inScript","swordName","rodCode","textDirection","downloadable","font","shortTitle","PODISBN","script","sourceDate"
            "eng","engbsb","English","English","","ebible.org","Berean Standard Bible","The Holy Bible in English: Berean Standard Bible","True","public domain","2026-10-30","http://ebible.org/engbsb/","39","929","23145","27","260","7941","0","0","0","ENGBSB","True","http://eBible.org/study/?v1=GN1_1&w1=bible&t1=local%3A","engbsb2020eb","","ltr","True","DejaVu Serif","English Berean Standard Bible","","Latin","2026-10-30"
        """.trimIndent()

        val row = parseTranslationCsv(csv, "https://ebible.org/download.php", true, true).single()

        assertEquals(
            TranslationTableRow(
                languageCode = "eng",
                translationId = "engbsb",
                languageName = "English",
                languageNameInEnglish = "English",
                homeDomain = "ebible.org",
                title = "Berean Standard Bible",
                description = "The Holy Bible in English: Berean Standard Bible",
                redistributable = "True",
                copyright = "public domain",
                updateDate = "2026-10-30",
                publicationUrl = "http://ebible.org/engbsb/",
                otBooks = "39",
                otChapters = "929",
                otVerses = "23145",
                ntBooks = "27",
                ntChapters = "260",
                ntVerses = "7941",
                dcBooks = "0",
                dcChapters = "0",
                dcVerses = "0",
                fcbhId = "ENGBSB",
                certified = "True",
                inScript = "http://eBible.org/study/?v1=GN1_1&w1=bible&t1=local%3A",
                swordName = "engbsb2020eb",
                textDirection = "ltr",
                downloadable = "True",
                font = "DejaVu Serif",
                shortTitle = "English Berean Standard Bible",
                script = "Latin",
                sourceDate = "2026-10-30",
                detailsHref = "https://ebible.org/details.php?id=engbsb",
            ),
            row,
        )
    }

    @Test
    fun `test toRemoteTranslationInfo() uses the id prefix when language code is missing`() {
        val rows = parseTranslationCsv(
            "translationId,languageName,languageNameInEnglish,dialect,title,shortTitle,Redistributable\n" +
                "zzzsbl,\u0395\u03bb\u03bb\u03b7\u03bd\u03b9\u03ba\u03ac,Greek,Ancient,x,SBL Greek NT,True\n",
            "https://ebible.org/download.php", true, true
        )
        assertEquals("zzz", rows[0].toRemoteTranslationInfo().language)
    }

    @Test
    fun `test toRemoteTranslationInfo() prefers catalog language code`() {
        val rows = parseTranslationCsv(
            "translationId,languageCode,Redistributable\n" +
                "engbsb,cmn,True\n",
            "https://ebible.org/download.php", true, true
        )
        assertEquals("cmn", rows[0].toRemoteTranslationInfo().language)
    }

    @Test
    fun `test toRemoteTranslationInfo() keeps non-code ids intact`() {
        val rows = parseTranslationCsv(
            "translationId,Redistributable\n" +
                "123456,True\n",
            "https://ebible.org/download.php", true, true
        )
        assertEquals("123456", rows[0].toRemoteTranslationInfo().language)
    }

    @Test
    fun `test parseTranslationConfiguration`() {
        val configuration = parseTranslationConfiguration(
            """
                sources:
                  - pageUrl: https://ebible.org/download.php
                    catalog: csv
                    filterRedistributable: true
                    filterDownloadable: false
                    downloadUrlPrefix: https://ebible.org/Scriptures/
                    downloadUrlSuffix: _usfm.zip
                  - pageUrl: https://example.org/translations
                    catalog: html
                    filterRedistributable: false
                    filterDownloadable: true
                    downloadUrlPrefix: https://example.org/files/
                    downloadUrlSuffix: .zip
                downloadLinks:
                  - https://example.org/bible.zip
            """.trimIndent()
        )
        assertEquals(
            listOf(
                TranslationSourceConfiguration(
                    "https://ebible.org/download.php",
                    TranslationCatalogFormat.CSV,
                    true,
                    false,
                    "https://ebible.org/Scriptures/",
                    "_usfm.zip",
                ),
                TranslationSourceConfiguration(
                    "https://example.org/translations",
                    TranslationCatalogFormat.HTML,
                    false,
                    true,
                    "https://example.org/files/",
                    ".zip",
                ),
            ),
            configuration.sources,
        )
        assertEquals("https://ebible.org/Scriptures/eng-web_usfm.zip", configuration.sources.first().downloadUrl("eng_web"))
        assertEquals(listOf("https://example.org/bible.zip"), configuration.downloadLinks)
    }

    @Test
    fun `test parseTranslationConfiguration rejects missing filters`() {
        val error = kotlin.runCatching {
            parseTranslationConfiguration(
                """
                    sources:
                      - pageUrl: https://ebible.org/download.php
                        catalog: csv
                        filterRedistributable: true
                        downloadUrlPrefix: https://ebible.org/Scriptures/
                        downloadUrlSuffix: _usfm.zip
                    downloadLinks:
                      - https://example.org/bible.zip
                """.trimIndent()
            )
        }.exceptionOrNull()
        kotlin.test.assertIs<IllegalArgumentException>(error)
    }

}
