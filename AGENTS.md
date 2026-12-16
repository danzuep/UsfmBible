# Agent notes

## Project structure

- `app/` is the Android UI module; `shared/` holds Android-free managers, repositories, parsing, and view models.
- Keep platform APIs behind interfaces in `shared` and implement them in `AppContainer`. Dependencies are wired manually.
- Source namespace and permanent Android application ID: `io.github.danzuep.usfmbible`.
- Database schema changes: `Bible.sq` always describes the latest schema; add `<oldVersion>.sqm` next to it (e.g. `1.sqm` migrates v1 to v2) transforming the previous schema, and never drop user data. `src/commonMain/sqldelight/databases/1.db` is the frozen v1 baseline — do not regenerate it; the `verifyCommonMainBibleDatabaseMigration` task (run by the Shared tests workflow) checks that migrations applied to it reproduce the schema in `Bible.sq`.
- The app version comes from release tags, not `buildSrc/src/main/kotlin/Configurations.kt`. See `docs/RELEASING.md`.

## Tests and builds

Run local Gradle checks when the JDK 25 toolchain and Android SDK are available:

```text
./gradlew :shared:jvmTest
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest # with an emulator available
./gradlew :shared:iosSimulatorArm64Test :shared:linkDebugFrameworkIosSimulatorArm64 # on macOS
```

Shared logic belongs in `shared/src/commonMain` with tests in `shared/src/commonTest`. Keep Android-specific behavior thin and cover it with focused instrumentation tests.
Use Mokkery for test doubles of interfaces and of final classes marked `@OpenForMokkery` (managers/ViewModels are opened via the all-open plugin for this), and Turbine for Flow assertions; prefer fakes when the dependency is a concrete platform-independent class, and real Robolectric objects for Android framework types (Context, Resources, Views) where practical.
App host tests live in `app/src/androidUnitTest` and run through Gradle's `test` source set; keep Robolectric confined to this host-test configuration for tests that directly exercise Android SDK classes. Tests that require real device behavior belong in `app/src/androidTest`.

Use GitHub Actions if the local environment lacks the SDK or cannot resolve Android dependencies; do not spend time installing SDKs or configuring mirrors:

- `Shared tests` runs for changes under `shared/`.
- `Android CI` runs app host tests, builds the app, and runs instrumentation tests for `app/`, Gradle, or workflow changes.
- Emulator smoke and instrumented tests: `gh workflow run smoke-test.yml --ref <branch>`. The workflow accepts `test_class` to target instrumented tests; artifacts include `instrumented-results` and `smoke-results`.
- Check runs with `gh pr checks <number>` or `gh run list --branch <branch>`. Failed Android CI uploads `test-reports`; use `gh run view <id> --log-failed` and `gh run download <id> -n test-reports`.

For reader instrumentation, seed and inspect position through the app's singleton `BibleReadingRepository`; a separate `AndroidDatabase` does not update its in-memory cache. See `CoreReaderTest`. The bundled fixture contains John 1-2 and Hebrews 1-2.

## Testing conventions

- Prefer the fluent test builders in `shared/src/commonMain/.../testing` (`CoreVerse`, `CoreReader`, `CoreSettings`, and `CoreTranslations`) over hand-built fixtures.
- `CoreReader` can navigate books, chapters, and verses, scroll, and swipe.
- Reader instrumentation tests share the app's singleton repository and translation manager. Reset the expected translation and reading position in each test's setup, especially after registering synthetic translations, so test execution order cannot leak state into later tests.
- A JUnit `@Before` method using `runBlocking` must explicitly return `Unit` (for example, `runBlocking<Unit>`) or JUnit rejects the test class.
- For reader visibility regressions, assert the rendered verse is fully inside the list's globally visible viewport as well as checking scrollability; reaching the RecyclerView's content end alone does not prove that content is not clipped by system bars or overlays. Exercise a book-ending verse before the Bible's final book to catch assumptions that only work at the absolute end.
- `BaseUnitTest` cancels its shared coroutine scope during teardown; cancel any additional test scopes too.

## Repository workflow

- `main` is protected; push a branch and open a PR. Use `.github/pull_request_template.md`.
- PR titles prefixed with `major:`, `minor:`, or `patch:` trigger release tagging after merge.
- Rebase stale branches onto `origin/main` before debugging unresolved references or CI failures.
- Translation metadata is in `app/src/main/assets/translations.csv`; the monthly catalog workflow refreshes it.
