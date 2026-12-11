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

@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.danzuep.usfmbible.utils

import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.currentLocale
import platform.Foundation.lowercaseStringWithLocale
import platform.Foundation.precomposedStringWithCanonicalMapping

actual fun String.lowercaseForUser(): String =
    NSString.create(string = this).lowercaseStringWithLocale(NSLocale.currentLocale) as String

actual fun String.composeUnicode(): String =
    NSString.create(string = this).precomposedStringWithCanonicalMapping as String

actual fun String.isWordCharacterBefore(index: Int): Boolean =
    index > 0 && this[index - 1].isLetterOrDigit() || index > 0 && this[index - 1] == '_'

actual fun String.isWordCharacterAt(index: Int): Boolean =
    index in indices && (this[index].isLetterOrDigit() || this[index] == '_')
