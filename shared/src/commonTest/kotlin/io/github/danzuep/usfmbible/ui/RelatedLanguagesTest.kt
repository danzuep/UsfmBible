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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RelatedLanguagesTest {
    @Test
    fun ancientLanguageCodesFallBackToModernCodes() {
        assertEquals("heb", languageNameFallbackCode("hbo"))
        assertEquals("ell", languageNameFallbackCode("grc"))
    }

    @Test
    fun ancientLanguageCodesAreRelatedToTheirModernEquivalents() {
        assertTrue(areRelatedLanguages("hbo", "heb"))
        assertTrue(areRelatedLanguages("grc", "ell"))
    }

    @Test
    fun ancientLanguageCodesUseModernDisplayNames() {
        assertEquals(languageDisplayName("heb"), languageDisplayName("hbo"))
        assertEquals(languageDisplayName("ell"), languageDisplayName("grc"))
    }
}
