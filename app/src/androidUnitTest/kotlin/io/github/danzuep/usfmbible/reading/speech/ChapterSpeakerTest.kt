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

package io.github.danzuep.usfmbible.reading.speech

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.danzuep.usfmbible.core.VerseIndex
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class ChapterSpeakerTest {
    @Test
    fun `higher_rates_are_persisted_and_unsupported_rates_are_rejected`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firstPreferences = AndroidSpeechPreferences(context)
        val first = ChapterSpeaker(TestSpeechEngine(), firstPreferences, listener)
        val second = ChapterSpeaker(TestSpeechEngine(), AndroidSpeechPreferences(context), listener)
        try {
            first.playbackSpeed = 4f
            assertEquals(4f, second.playbackSpeed)
            second.playbackSpeed = 5f
            assertEquals(5f, first.playbackSpeed)
            assertFailsWith<IllegalArgumentException> { first.playbackSpeed = 6f }
        } finally {
            first.shutdown()
            second.shutdown()
            context.getSharedPreferences("speech", Context.MODE_PRIVATE).edit().remove("playback_speed_v2").commit()
        }
    }

    @Test
    fun `verses_without_punctuation_between_them_are_spoken_as_one_utterance`() {
        val engine = TestSpeechEngine()
        val events = mutableListOf<String>()
        val speaker = ChapterSpeaker(engine, TestSpeechPreferences(), listener(events))
        try {
            val verse16 = "Abraham listened to Ephron, and weighed the silver."
            val verse17 = "So the field of Ephron, which was in Machpelah, which was before Mamre, the field, the cave"
            val verse18 = "and all the trees that were in the field, that were in all of its borders, were deeded"
            val genesis = { verse: Int -> VerseIndex(0, 22, verse - 1) }
            speaker.speak(
                listOf(
                    genesis(16) to verse16,
                    genesis(17) to verse17,
                    genesis(18) to verse18
                ),
                "en"
            )
            engine.finishAll()

            assertEquals(listOf("Abraham listened to Ephron, and weighed the silver.", "$verse17 $verse18"), engine.spokenText)
            listOf(15, 16, 17).forEach {
                assertEquals(true, "started $it" in events && "finished $it" in events, "verse $it")
            }
            assertEquals("chapter", events.last())
        } finally {
            speaker.shutdown()
        }
    }

    @Test
    fun `an_incomplete_sentence_over_the_length_limit_is_split_at_a_comma`() {
        val engine = TestSpeechEngine()
        val events = mutableListOf<String>()
        val speaker = ChapterSpeaker(engine, TestSpeechPreferences(), listener(events))
        try {
            val clause = "alpha beta gamma, ".repeat(20).trim()
            val verses = listOf(clause, clause, "$clause.")
            speaker.speak(verses.mapIndexed { i, text -> VerseIndex(0, 0, i) to text }, "en")
            engine.finishAll()

            assertEquals(2, engine.spokenText.size)
            assertEquals(true, engine.spokenText.all { it.length <= 1000 && (it.endsWith(",") || it.endsWith(".")) })
            assertEquals(verses.joinToString(" "), engine.spokenText.joinToString(" "))
            listOf(0, 1, 2).forEach {
                assertEquals(true, "started $it" in events && "finished $it" in events, "verse $it")
            }
            assertEquals("chapter", events.last())
        } finally {
            speaker.shutdown()
        }
    }

    private class TestSpeechEngine : SpeechEngine {
        private lateinit var callback: SpeechEngine.Callback
        private val utterances = mutableListOf<Pair<String, String>>()
        val spokenText get() = utterances.map { it.second }

        override fun initialize(callback: SpeechEngine.Callback, onInit: (Boolean) -> Unit) {
            this.callback = callback
            onInit(true)
        }

        override fun selectVoice(translationLanguage: String, selectedLanguage: String?, selectedVoice: String?) =
            selectedLanguage ?: translationLanguage

        override fun speak(utteranceId: String, text: String, rate: Float, pitch: Float, volume: Float, flush: Boolean): Boolean {
            if (flush) utterances.clear()
            utterances += utteranceId to text
            return true
        }

        fun finishAll() {
            var index = 0
            while (index < utterances.size) {
                val utteranceId = utterances[index++].first
                callback.onStart(utteranceId)
                callback.onDone(utteranceId)
            }
        }

        override fun stop() = Unit
        override fun voices() = emptyList<SpeechVoice>()
        override fun shutdown() = Unit
    }

    private class TestSpeechPreferences : SpeechPreferences {
        override var language: String? = null
        override var voice: String? = null
        override var playbackSpeed: Float = 1f
    }

    private val listener
        get() = listener(mutableListOf())

    private fun listener(events: MutableList<String>) = object : ChapterSpeaker.Listener {
        override fun onVerseQueued(verseIndex: VerseIndex) = Unit
        override fun onVerseStarted(verseIndex: VerseIndex) { events += "started ${verseIndex.verseIndex}" }
        override fun onVerseFinished(verseIndex: VerseIndex) { events += "finished ${verseIndex.verseIndex}" }
        override fun onChapterFinished() { events += "chapter" }
        override fun onLanguageUnavailable(language: String) = Unit
        override fun onError() { events += "error" }
    }
}
