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

package io.github.danzuep.usfmbible.core.repository.remote.android

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.danzuep.usfmbible.core.repository.remote.TranslationCatalogFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AssetTranslationCatalogTest {
    @Test
    fun `reads configured translation source and supplemental links`() {
        val catalog = AssetTranslationCatalog(ApplicationProvider.getApplicationContext<Application>())
        val source = catalog.sources().single()

        assertEquals("https://ebible.org/download.php", source.pageUrl)
        assertEquals(TranslationCatalogFormat.CSV, source.catalog)
        assertEquals(true, source.filterRedistributable)
        assertEquals(true, source.filterDownloadable)
        assertEquals("https://ebible.org/Scriptures/", source.downloadUrlPrefix)
        assertEquals("_usfm.zip", source.downloadUrlSuffix)
        assertEquals(
            listOf(
                "https://github.com/danzuep/UsfmBible/releases/download/usfm-ruby-assets/grc_sbl-nt.zip",
                "https://github.com/danzuep/UsfmBible/releases/download/usfm-ruby-assets/hbo_wlc-ot.zip",
                "https://github.com/danzuep/UsfmBible/releases/download/usfm-ruby-assets/cmn_ncvt_zh-HK.zip",
            ),
            catalog.downloadLinks(),
        )
    }
}
