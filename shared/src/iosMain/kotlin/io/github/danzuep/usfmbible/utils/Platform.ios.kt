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

package io.github.danzuep.usfmbible.utils

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRecursiveLock
import io.github.danzuep.usfmbible.ui.languageDisplayName

private val platformLock = NSRecursiveLock()

actual fun ioDispatcher(): CoroutineDispatcher = Dispatchers.Default

actual fun <T> synchronizedBlock(lock: Any, block: () -> T): T {
    platformLock.lock()
    return try {
        block()
    } finally {
        platformLock.unlock()
    }
}

actual fun maxCacheBytes(): Long = NSProcessInfo.processInfo.physicalMemory.toLong()

actual fun isKnownLanguageCode(code: String): Boolean =
    languageDisplayName(code).let { it.isNotEmpty() && !it.equals(code, ignoreCase = true) }

actual open class IOException actual constructor(message: String?) : Exception(message)
