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

package io.github.danzuep.usfmbible.ui

internal val RELATED_LANGUAGES = mapOf(
    "zho" to setOf("cmn", "yue", "wuu", "hak", "nan", "gan", "hsn", "cdo"),
    "ara" to setOf("arb", "arz", "apd", "ary", "acm"),
    "msa" to setOf("zsm", "ind"),
    "fas" to setOf("pes", "prs"),
    "swa" to setOf("swh"),
    "ell" to setOf("grc"),
    "heb" to setOf("hbo"),
)

internal fun areRelatedLanguages(first: String, second: String): Boolean {
    val firstCode = first.lowercase()
    val secondCode = second.lowercase()
    return RELATED_LANGUAGES.any { (modern, related) ->
        (firstCode == modern || firstCode in related) &&
            (secondCode == modern || secondCode in related)
    }
}

internal fun languageNameFallbackCode(code: String): String =
    RELATED_LANGUAGES.entries.firstOrNull { (_, related) -> code.lowercase() in related }?.key ?: code
