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

package io.github.danzuep.usfmbible.core.repository

import app.cash.turbine.test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import io.github.danzuep.usfmbible.core.Highlight
import io.github.danzuep.usfmbible.core.Settings
import io.github.danzuep.usfmbible.core.repository.local.LocalSettingsStorage
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var scope: CoroutineScope
    private lateinit var storage: FakeLocalSettingsStorage
    private lateinit var repository: SettingsRepository

    @BeforeTest
    fun setup() {
        scope = CoroutineScope(SupervisorJob() + dispatcher)
        storage = FakeLocalSettingsStorage()
        repository = SettingsRepository(storage, scope)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `observes settings loaded during construction`() = runTest(dispatcher) {
        val settings = Settings(false, Settings.NIGHT_MODE_FOLLOW_SYSTEM, 2.0F, false, false, Highlight.COLOR_PINK)
        storage.settings = settings
        repository = SettingsRepository(storage, scope)

        repository.settings.test {
            assertEquals(settings, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `uses defaults when loading settings fails`() = runTest(dispatcher) {
        storage.readFailure = IllegalStateException("storage unavailable")
        repository = SettingsRepository(storage, scope)

        repository.settings.test {
            assertEquals(Settings.DEFAULT, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saves changed settings and publishes them`() = runTest(dispatcher) {
        val settings = Settings(false, Settings.NIGHT_MODE_ON, 1.5F, true, true, Highlight.COLOR_BLUE)

        repository.saveSettings(settings)

        assertEquals(listOf(settings), storage.savedSettings)
        repository.settings.test {
            assertEquals(settings, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not save settings when unchanged`() = runTest(dispatcher) {
        repository.saveSettings(Settings.DEFAULT)
        repository.saveSettings(Settings.DEFAULT)

        assertEquals(emptyList(), storage.savedSettings)
    }

    @Test
    fun `saves individual setting updates`() = runTest(dispatcher) {
        val changes = listOf(
            Settings.DEFAULT.copy(fontSizeScale = 1.5F),
            Settings.DEFAULT.copy(keepScreenOn = false),
            Settings.DEFAULT.copy(nightMode = Settings.NIGHT_MODE_ON),
            Settings.DEFAULT.copy(simpleReadingModeOn = true),
            Settings.DEFAULT.copy(showSearchButton = false),
            Settings.DEFAULT.copy(rubyOn = false),
            Settings.DEFAULT.copy(defaultHighlightColor = Highlight.COLOR_PURPLE),
        )

        changes.forEach { updated ->
            repository.saveSettings(updated)
            assertEquals(listOf(updated), storage.savedSettings.takeLast(1))
        }
    }

    private class FakeLocalSettingsStorage : LocalSettingsStorage {
        var settings: Settings = Settings.DEFAULT
        var readFailure: Throwable? = null
        val savedSettings = mutableListOf<Settings>()

        override suspend fun readSettings(): Settings {
            readFailure?.let { throw it }
            return settings
        }

        override suspend fun saveSettings(settings: Settings) {
            savedSettings += settings
            this.settings = settings
        }
    }
}
