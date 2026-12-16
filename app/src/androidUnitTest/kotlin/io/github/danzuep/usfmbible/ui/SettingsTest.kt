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

package io.github.danzuep.usfmbible.ui

import android.content.Context
import android.content.res.Resources
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import io.github.danzuep.usfmbible.R
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.tests.BaseUnitTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class SettingsTest : BaseUnitTest() {
    private lateinit var resources: Resources
    private lateinit var textView: TextView

    @BeforeTest
    override fun setup() {
        super.setup()

        val context = ApplicationProvider.getApplicationContext<Context>()
        resources = context.resources
        textView = TextView(context)
    }

    @Test
    fun `test getPrimaryTextSize()`() {
        val dimen = resources.getDimension(R.dimen.text_primary)
        assertEquals(dimen * 2.0F, Settings.DEFAULT.copy(fontSizeScale = 2.0F).getPrimaryTextSize(resources))
        assertEquals(dimen * 2.0F, Settings.DEFAULT.copy(fontSizeScale = 2.0F).getPrimaryTextSize(resources))
        assertEquals(dimen * 2.5F, Settings.DEFAULT.copy(fontSizeScale = 2.5F).getPrimaryTextSize(resources))
    }

    @Test
    fun `test getSecondaryTextSize()`() {
        val dimen = resources.getDimension(R.dimen.text_secondary)
        assertEquals(dimen * 2.0F, Settings.DEFAULT.copy(fontSizeScale = 2.0F).getSecondaryTextSize(resources))
        assertEquals(dimen * 2.0F, Settings.DEFAULT.copy(fontSizeScale = 2.0F).getSecondaryTextSize(resources))
        assertEquals(dimen * 2.5F, Settings.DEFAULT.copy(fontSizeScale = 2.5F).getSecondaryTextSize(resources))
    }

    @Test
    fun `test setPrimaryTextSize()`() {
        textView.setPrimaryTextSize(Settings.DEFAULT.copy(fontSizeScale = 2.0F))
        assertEquals(resources.getDimension(R.dimen.text_primary) * 2.0F, textView.textSize)
    }

    @Test
    fun `test setSecondaryTextSize()`() {
        textView.setSecondaryTextSize(Settings.DEFAULT.copy(fontSizeScale = 2.0F))
        assertEquals(resources.getDimension(R.dimen.text_secondary) * 2.0F, textView.textSize)
    }
}
