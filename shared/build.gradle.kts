/*
 * Copyright (C) 2023 Xizhi Zhu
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

plugins {
    id(Dependencies.Kotlin.Multiplatform.plugin)
    id("org.jetbrains.kotlin.plugin.allopen") version Versions.Kotlin.core
    id("app.cash.sqldelight") version Versions.sqlDelight
    id("dev.mokkery") version Versions.mokkery
    id("com.android.kotlin.multiplatform.library")
}

allOpen {
    annotation("io.github.danzuep.usfmbible.utils.OpenForMokkery")
}

kotlin {
    androidLibrary {
        namespace = "${Configurations.namespace}.shared"
        compileSdk = Versions.Sdk.compile
        minSdk = Versions.Sdk.min

        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(Versions.Kotlin.jvmTarget))
        }
    }

    // JVM-only target: runs commonTest without an Android SDK (`./gradlew :shared:jvmTest`, see AGENTS.md).
    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(Versions.Kotlin.jvmTarget))
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "UsfmBibleShared"
            isStatic = true
        }
    }

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(Dependencies.Kotlin.coroutinesCore)
            implementation(Dependencies.kermit)
            implementation(Dependencies.sqlDelightRuntime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(Dependencies.Kotlin.coroutinesTest)
            implementation(Dependencies.Kotlin.turbine)
            implementation(Dependencies.mokkery)
        }
        // The JVM and Android targets share the java.util based actuals, so they are written once.
        val jvmAndroidSources = "src/jvmAndroidMain/kotlin"
        jvmMain { kotlin.srcDir(jvmAndroidSources) }
        named("androidMain") { kotlin.srcDir(jvmAndroidSources) }
        jvmMain.dependencies { implementation(Dependencies.sqlDelightSqliteDriver) }
        named("androidMain") {
            dependencies { implementation(Dependencies.sqlDelightAndroidDriver) }
        }
        iosMain.dependencies { implementation(Dependencies.sqlDelightNativeDriver) }
    }
}

sqldelight {
    databases {
        create("BibleDatabase") {
            packageName.set("io.github.danzuep.usfmbible.core.repository.local.db")
            // Baseline snapshot of the v1 schema (1.db) used to verify that
            // future .sqm migrations reconstruct the schema declared in Bible.sq.
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow", "-Xshare:off")
}
