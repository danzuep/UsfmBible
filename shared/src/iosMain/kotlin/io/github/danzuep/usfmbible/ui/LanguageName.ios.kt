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

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.danzuep.usfmbible.ui

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleLanguageCode
import platform.Foundation.currentLocale
import platform.Foundation.languageCode

private fun languageCode(language: String): String = language.substringBefore('_').substringBefore('-')

private fun localeLanguageCode(code: String): String =
    NSLocale(localeIdentifier = languageNameFallbackCode(code)).languageCode.lowercase()

actual fun languageDisplayName(language: String): String {
    val code = languageCode(language)
    val fallbackCode = languageNameFallbackCode(code)
    val locale = NSLocale(localeIdentifier = fallbackCode)
    return locale.displayNameForKey(NSLocaleLanguageCode, fallbackCode) as? String ?: fallbackCode
}

actual fun languageDisplayNameWithNative(language: String): String {
    val code = languageCode(language)
    val english = languageDisplayName(code)
    val fallbackCode = languageNameFallbackCode(code)
    val locale = NSLocale(localeIdentifier = fallbackCode)
    val native = locale.displayNameForKey(NSLocaleLanguageCode, fallbackCode) as? String
    return if (native.isNullOrEmpty() || native == english) english else "$english ($native)"
}

actual fun languageMatchesUserLocale(language: String): Boolean {
    val requested = localeLanguageCode(languageCode(language))
    val userCode = NSLocale.currentLocale.languageCode.lowercase()
    if (requested == userCode) return true
    return areRelatedLanguages(userCode, requested)
}
