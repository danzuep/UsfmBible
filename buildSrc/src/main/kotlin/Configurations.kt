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

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.gradle.api.JavaVersion

object Configurations {
    const val applicationId = "io.github.danzuep.usfmbible"
    const val namespace = "io.github.danzuep.usfmbible"
    val supportedLocales = listOf("en", "zh", "b+zh+Hant", "es", "hi", "ar", "fr", "pt", "bn", "ru", "ur", "id", "in", "de", "ja", "tr", "vi", "ko", "it", "th")
}

object Versions {
    object App {
        const val code = 2002
        val name: String by lazy {
            "${code / 10000}.${(code % 10000) / 100}.${code % 100} " +
                "(${LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))})"
        }
    }

    object Sdk {
        const val classpath = "9.0.0"
        const val buildTools = "36.0.0"
        const val compile = 36
        const val min = 23
        const val target = 36
    }

    val java = JavaVersion.VERSION_25

    object Kotlin {
        val jvmTarget = java.toString()
        const val core = "2.3.20"
        const val coroutines = "1.11.0"
    }

    object AndroidX {
        const val activity = "1.10.1"
        const val annotation = "1.9.1"
        const val appCompat = "1.7.0"
        const val core = "1.15.0"
        const val fragment = "1.8.6"
        const val lifecycle = "2.8.7"

        object View {
            const val coordinatorLayout = "1.3.0"
            const val drawerLayout = "1.2.0"
            const val recyclerView = "1.4.0"
            const val swipeRefreshLayout = "1.1.0"
            const val viewPager2 = "1.1.0"
        }

        const val baselineProfile = "1.5.0-alpha06"
        const val benchmark = "1.5.0-alpha06"
        const val profileInstaller = "1.4.1"
        const val uiAutomator = "2.3.0"

        object Test {
            const val core = "1.5.0"
            const val junit = "1.1.4"
            const val runner = "1.5.2"
            const val espresso = "3.5.1"
        }
    }

    const val kermit = "2.2.0"
    const val materialComponent = "1.12.0"
    const val mockk = "1.14.11"
    const val mokkery = "3.3.0"
    const val robolectric = "4.16.1"
    const val sqlDelight = "2.1.0"
    const val turbine = "1.2.1"
}

object Dependencies {
    object Sdk {
        const val classpath = "com.android.tools.build:gradle:${Versions.Sdk.classpath}"
    }

    object Kotlin {
        const val classpath = "org.jetbrains.kotlin:kotlin-gradle-plugin:${Versions.Kotlin.core}"
        const val coroutines = "org.jetbrains.kotlinx:kotlinx-coroutines-android:${Versions.Kotlin.coroutines}"
        const val coroutinesCore = "org.jetbrains.kotlinx:kotlinx-coroutines-core:${Versions.Kotlin.coroutines}"
        const val reflect = "org.jetbrains.kotlin:kotlin-reflect:${Versions.Kotlin.core}"

        const val test = "org.jetbrains.kotlin:kotlin-test-junit:${Versions.Kotlin.core}"
        const val coroutinesTest = "org.jetbrains.kotlinx:kotlinx-coroutines-test:${Versions.Kotlin.coroutines}"
        const val turbine = "app.cash.turbine:turbine:${Versions.turbine}"

        object Multiplatform {
            const val plugin = "org.jetbrains.kotlin.multiplatform"
        }
    }

    object AndroidX {
        const val activity = "androidx.activity:activity-ktx:${Versions.AndroidX.activity}"
        const val annotation = "androidx.annotation:annotation:${Versions.AndroidX.annotation}"
        const val appCompat = "androidx.appcompat:appcompat:${Versions.AndroidX.appCompat}"
        const val core = "androidx.core:core:${Versions.AndroidX.core}"
        const val baselineProfilePlugin = "androidx.baselineprofile:androidx.baselineprofile.gradle.plugin:${Versions.AndroidX.baselineProfile}"
        const val benchmarkMacro = "androidx.benchmark:benchmark-macro-junit4:${Versions.AndroidX.benchmark}"
        const val profileInstaller = "androidx.profileinstaller:profileinstaller:${Versions.AndroidX.profileInstaller}"
        const val uiAutomator = "androidx.test.uiautomator:uiautomator:${Versions.AndroidX.uiAutomator}"

        object Fragment {
            const val core = "androidx.fragment:fragment-ktx:${Versions.AndroidX.fragment}"
            const val test = "androidx.fragment:fragment-testing:${Versions.AndroidX.fragment}"
        }

        object Lifecycle {
            const val common = "androidx.lifecycle:lifecycle-common-java8:${Versions.AndroidX.lifecycle}"
            const val runtime = "androidx.lifecycle:lifecycle-runtime-ktx:${Versions.AndroidX.lifecycle}"
            const val viewModel = "androidx.lifecycle:lifecycle-viewmodel-ktx:${Versions.AndroidX.lifecycle}"
        }

        object View {
            const val coordinatorLayout = "androidx.coordinatorlayout:coordinatorlayout:${Versions.AndroidX.View.coordinatorLayout}"
            const val drawerLayout = "androidx.drawerlayout:drawerlayout:${Versions.AndroidX.View.drawerLayout}"
            const val recyclerView = "androidx.recyclerview:recyclerview:${Versions.AndroidX.View.recyclerView}"
            const val swipeRefreshLayout = "androidx.swiperefreshlayout:swiperefreshlayout:${Versions.AndroidX.View.swipeRefreshLayout}"
            const val viewPager2 = "androidx.viewpager2:viewpager2:${Versions.AndroidX.View.viewPager2}"
        }

        object Test {
            const val core = "androidx.test:core:${Versions.AndroidX.Test.core}"
            const val junit = "androidx.test.ext:junit:${Versions.AndroidX.Test.junit}"
            const val runner = "androidx.test:runner:${Versions.AndroidX.Test.runner}"
            const val espresso = "androidx.test.espresso:espresso-core:${Versions.AndroidX.Test.espresso}"
            const val espressoIntents = "androidx.test.espresso:espresso-intents:${Versions.AndroidX.Test.espresso}"
        }
    }


    const val kermit = "co.touchlab:kermit:${Versions.kermit}"
    const val materialComponent = "com.google.android.material:material:${Versions.materialComponent}"
    const val sqlDelightRuntime = "app.cash.sqldelight:runtime:${Versions.sqlDelight}"
    const val sqlDelightAndroidDriver = "app.cash.sqldelight:android-driver:${Versions.sqlDelight}"
    const val sqlDelightNativeDriver = "app.cash.sqldelight:native-driver:${Versions.sqlDelight}"
    const val sqlDelightSqliteDriver = "app.cash.sqldelight:sqlite-driver:${Versions.sqlDelight}"

    const val mockk = "io.mockk:mockk:${Versions.mockk}"
    const val mokkery = "dev.mokkery:mokkery-core:${Versions.mokkery}"
    const val robolectric = "org.robolectric:robolectric:${Versions.robolectric}"
}
