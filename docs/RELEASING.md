Releasing
=========

Releases are automated, see [Automated releases](#automated-releases) below. In short: merge a PR whose title starts with `major:`, `minor:` or `patch:`, and the next `vX.Y.Z` tag and GitHub Release are created for you. The app version is taken from the tag, so there is nothing to bump in `Configurations.kt`.

To release by hand instead:

 1. Update `docs/CHANGELOG.md` and merge it.
 2. `git tag -a vX.Y.Z -m "vX.Y.Z" && git push origin vX.Y.Z`. The `Release APK` workflow builds and publishes the APKs to GitHub Releases.
 3. To re-run a release for an existing tag: `gh workflow run release.yml --ref vX.Y.Z`.

To build locally: `./gradlew clean assembleRelease`.

Debug in a dev container:
```shell
# ./gradlew :app:kaptDebugKotlin --stacktrace --no-daemon -q
# ./gradlew :app:dependencyInsight --dependency kotlin-stdlib --configuration debugCompileClasspath --no-daemon
./gradlew assembleDebug --stacktrace --full-stacktrace --no-daemon --console=plain 2>&1 | tee build/full.log
./gradlew clean assembleDebug --stacktrace --full-stacktrace --no-daemon --console=plain 2>&1 | tee build/full.log
cat build/full.log | awk 'BEGIN{r=0} /KaptBaseError/{k=NR} {a[NR]=$0} END{for(i=k-1;i>=1;i--) if (a[i] ~ /Caused by: /) {start=i; break} if(!start) start=k-200; for(i=start;i<=k+20;i++) if(a[i]) print a[i]}' build/full.log
./gradlew --rerun-tasks connectedDebugAndroidTest # with an emulator available
```

We use [Semantic Versioning](https://semver.org/).

Prerequisites
-------------

Create a `keystore.properties` file at project's root folder:
```
KEYSTORE_FILE=<keystore file>
KEYSTORE_PASSWORD=<keystore password>
KEY_ALIAS=<key alias>
KEY_PASSWORD=<key password>
```

### Configure CI signing

Install the JDK (`keytool`) and GitHub CLI (`gh`), and authenticate with `gh auth login` using an account with repository administration access. From the repository root, run in Bash (including Git Bash on Windows):

```bash
bash .github/scripts/setup-release-secrets.sh
```

Enter one password of at least 6 characters at the hidden prompt. The [setup script](../.github/scripts/setup-release-secrets.sh) detects the repository from the Git `origin` remote using `gh` (not the upstream or CLI default repository), derives `KEY_ALIAS` from its lowercase name (`UsfmBible` becomes `usfmbible`), and creates `../usfmbible-release.keystore` in PKCS12 format if it does not exist. It uses the same password for `KEYSTORE_PASSWORD` and `KEY_PASSWORD`, generates `KEYSTORE_BASE64` directly into the upload without a temporary Base64 file, and sets all four secrets in the tag-only `release` environment. Passwords are not passed as command-line arguments.

By default, an existing local keystore is reused, not replaced; it must contain the derived alias and use the same password for the keystore and key. Existing JKS keystores do not need conversion. To choose another repository or an existing keystore path:

```bash
bash .github/scripts/setup-release-secrets.sh danzuep/UsfmBible ../usfmbible-release.keystore
```

To deliberately generate a new signing key and overwrite the local keystore and all four CI secrets, add `--overwrite`:

```bash
bash .github/scripts/setup-release-secrets.sh --overwrite
```

The flag also works with explicit repository and keystore arguments. Back up the original keystore first. The local file is replaced only after key generation succeeds, but CI uploads are not transactional: if an upload fails, rerun without `--overwrite` to upload the same new key.

For a published app, always reuse its original signing key: a new key cannot sign updates to existing installations. If CI already has `KEYSTORE_BASE64` but the local keystore is missing, the script refuses to generate a replacement unless `--overwrite` is explicitly supplied. Keep the keystore and password securely backed up; do not commit or share them.

Branch runs of `release.yml` use the secret-less `dry-run` environment. Without a keystore the release APK is signed with the debug key (installable, but not suitable for updates from a different key).

More about app signing can be found [here](https://developer.android.com/studio/publish/app-signing).

## App size

The app ships no native libraries (SQLite is the platform's, and `libshared.so` is excluded in `app/build.gradle.kts`), so ABI splits would produce identical APKs and are deliberately not configured. The release build already has R8 minification and `shrinkResources`, and `androidResources.localeFilters` limits resources to `Configurations.supportedLocales`. The AAB uploaded to Google Play gets density and language splits from Play itself. If a native dependency is ever added, add `splits.abi` (with `isUniversalApk = true`, so F-Droid and sideloading keep working) and check that `release.yml` and `fdroid.yml` pick the right APK.

## Automated releases

- Merging a PR into `main` runs the *Auto Tag* workflow, which creates the next `vX.Y.Z` tag from the prefix of the PR title: `major: ...` bumps X, `minor: ...` bumps Y, `patch: ...` bumps Z. Any other title creates no tag and no release. After a tag is created it starts the *Release APK* workflow.
- The release workflow stamps the tag into the app (`versionName` and `versionCode` via `-PappVersion`) and publishes two APKs: `UsfmBible-vX.Y.Z.apk`, and `UsfmBible-vX.Y.Z-with-WEB.apk`, which has the WEB Bible prepackaged (installed on first launch when no translation is present). The workflow parses the WEB USFM zip on an emulator with the `BundledDatabaseGenerator` instrumentation test, supplying `list.tsv` and `translations/<id>.zip` as test assets. The generator writes the fixed SQLDelight schema used by `shared`; regenerate bundled assets after schema changes. The workflow then builds with `-PbundledAssetsDir=<dir>` containing `bundled/bundled.db.zip` (zipped with `zip -9`, because SQLite compresses poorly at the APK's default deflate level; a plain `bundled/bundled.db` is still accepted). On first launch the app imports canonical translation data into its local SQLDelight database and builds or falls back from the optional FTS5 trigram index using the device's SQLite engine. As a fallback the app also accepts `bundled/list.tsv` (id, name and language separated by tabs) and `bundled/translations/<id>.zip` (USFM), which it parses on first launch.
- The SQLDelight-backed local database uses a new database filename. Updating from the previous pre-release schema intentionally starts with an empty local database; no on-device migration is performed. Users can still restore data through the JSON backup feature.


F-Droid
-------

Store listing text, icon and changelogs live in `fastlane/metadata/android/en-US/`. Add `changelogs/<versionCode>.txt` (versionCode is `major*10000 + minor*100 + patch`, e.g. `2701` for v0.27.1) for each release. To get listed, open a merge request to [fdroiddata](https://gitlab.com/fdroid/fdroiddata) using `docs/io.github.danzuep.usfmbible.yml` as the metadata file. The metadata requests upstream-signed publishing by referencing each regular GitHub release APK in its build entry and allowlisting its signing certificate. Once F-Droid verifies that its build matches the APK, it can publish it with the GitHub signing key, allowing updates between channels. Until that check passes, don't assume cross-channel updates will work.

Google Play
-----------

The same `fastlane/metadata/android/en-US/` listing feeds F-Droid, the [website](WEBSITE.md) and Google Play (`fastlane/Fastfile`, `fastlane/Appfile`, `Gemfile`). Keep it within Play's limits:

- `title.txt` up to 30 characters, `short_description.txt` up to 80, `full_description.txt` up to 4000 and plain text (bullets are `• ` lines, because Play does not render `<ul>`).
- `changelogs/<versionCode>.txt` up to 500 characters; `changelogs/default.txt` is the fallback.
- `images/icon.png` 512x512, `images/featureGraphic.png` 1024x500, and 2 to 8 `images/phoneScreenshots/` whose height is at most twice their width (typical 20:9 phone screenshots need padding, see below).

Setup: create the app in Play Console, link a service account with release permissions (Setup > API access) and save its JSON key outside the repo. Set `PLAY_STORE_JSON_KEY_PATH` to the key file's path, or `PLAY_STORE_JSON_KEY_DATA` to its JSON content (e.g. a CI secret) and optionally `ANDROID_PACKAGE_NAME` (default `io.github.danzuep.usfmbible`). Google Play needs an Android App Bundle signed with the upload key, which is the release keystore (`keystore.properties`); The *Release APK* workflow also builds the AAB (artifact `aab`, signed with the release keystore on `v*` tags and the debug key on dry runs, which Play rejects). `internal` and `closed` build it locally instead.

**The first upload must be manual.** The Play Developer API cannot create an app or its first release: create the app in Play Console and upload the first signed AAB by hand to a testing track (accept Play App Signing and complete the App content forms). After that, the lanes below work.

```
bundle install
bundle exec fastlane validate                      # check the listing without publishing
bundle exec fastlane metadata                      # upload text and images
bundle exec fastlane internal version:0.44.0       # build a signed AAB, upload a draft to internal testing
bundle exec fastlane closed version:0.44.0         # same, to closed testing ("alpha")
```

`metadata` replaces every image type it finds (screenshots are replaced as a whole set, shown in file name order), so keep all screenshots in `phoneScreenshots/` with `NN-` prefixes. The changelog is `changelogs/<versionCode>.txt`, else `default.txt`.

Run `python3 .github/scripts/check-store-assets.py` (needs `pip install pillow`) to check all of these limits; the `Website` workflow runs it on pull requests. Add new screenshots as-is and run it with `--fix`, which pads any screenshot taller than 2:1 with black side bars instead of cropping it.

`internal` and `closed` upload a draft to the internal or closed testing track, so add testers and roll it out in Play Console. See [STORE_LISTING.md](STORE_LISTING.md) for the screenshot plan, copy rationale and the tester checklist.

## Baseline Profile

`:baselineprofile` is a macrobenchmark module that records which classes and methods run at startup, so release builds are precompiled and cold start is faster on slow CPUs. Generating it needs a device or emulator (API 28+), so it runs in its own workflow.

Run the `Baseline profile` workflow (`gh workflow run baseline-profile.yml --ref <branch>`). It builds the release app with the bundled WEB translation, runs the generator on an API 33 emulator and uploads the `baseline-profile` artifact. Download it (`gh run download <id> -n baseline-profile`) and commit the files under `app/src/release/generated/baselineProfiles/`. Regenerate when startup or the reader changes a lot.

To run it locally instead, connect a device or emulator (API 28+) with a translation installed and run `./gradlew :app:generateReleaseBaselineProfile`.

`androidx.profileinstaller` in the app installs the profile on first run, and release builds pick it up automatically.
