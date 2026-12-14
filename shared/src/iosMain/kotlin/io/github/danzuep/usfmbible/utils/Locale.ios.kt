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

package io.github.danzuep.usfmbible.utils

import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSLocaleLanguageCode
import platform.Foundation.currentLocale

actual fun Int.localized(): String {
    val formatter = NSNumberFormatter()
    formatter.locale = NSLocale.currentLocale
    formatter.numberStyle = NSNumberFormatterDecimalStyle
    formatter.usesGroupingSeparator = false
    return formatter.stringFromNumber(NSNumber(int = this)) ?: toString()
}

actual fun userLanguageName(): String {
    val locale = NSLocale.currentLocale
    val language = locale.objectForKey(NSLocaleLanguageCode) as? String ?: return "English"
    return locale.displayNameForKey(NSLocaleLanguageCode, language) as? String ?: language
}
