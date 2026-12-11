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

package io.github.danzuep.usfmbible.tests

import android.app.Application
import io.github.danzuep.usfmbible.AppContainer
import io.github.danzuep.usfmbible.ContainerHolder

class TestApp : Application(), ContainerHolder {
    private var currentContainer: AppContainer? = null

    override val container: AppContainer
        get() = currentContainer ?: (factory?.invoke(this) ?: AppContainer(this)).also { currentContainer = it }

    init {
        instance = this
    }

    companion object {
        private var instance: TestApp? = null

        @JvmStatic
        var factory: ((Application) -> AppContainer)? = null
            set(value) {
                field = value
                instance?.currentContainer = null
            }
    }
}
