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

package io.github.danzuep.usfmbible.infra

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AndroidDocumentReaderTest {
    @Test
    fun `reads a cached file URI`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val file = File.createTempFile("supplemental-", ".zip", application.cacheDir)
        val content = byteArrayOf(1, 2, 3)
        try {
            file.writeBytes(content)
            assertContentEquals(content, AndroidDocumentReader(application).readBytes(file.toURI().toString()))
        } finally {
            file.delete()
        }
    }
}
