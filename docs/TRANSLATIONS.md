Available Translations
======================
USFM Bible builds its list of translations from the sources in
`app/src/main/assets/translation-sources.yaml`. Each source configures its catalog page, catalog format, filters, and
the prefix and suffix used to build its USFM ZIP download URLs. The default source is
[eBible.org](https://ebible.org/download.php); its catalog ships in the app as
`app/src/main/assets/translations.csv` and filters to redistributable and downloadable translations.
The "Update translation catalog" workflow downloads the CSV monthly (or on demand) with
`./gradlew updateTranslationCatalog`.

Most translations are open access: copyrighted with an open licence (typically noncommercial, unchanged text). Only a few
are public domain, and some of those carry restrictions (for example the WEB trademark). The translation details dialog
has a copyright (i) icon button linking to the translation's `copr.htm` page on eBible.org.

Downloading supplemental resources
-----------------------------------
On the Translations screen, open the menu and choose **Download resources** to see a list of ZIP links. Select a link to
download the archive and open the translation upload form. Choose **Edit links** to customize the list (one ZIP URL per
line); an empty list restores the bundled defaults from `translation-sources.yaml`.

The format of the downloaded files is USFM. Strong's numbers and cross references are not supported, as USFM
translations from these sites do not include them.
Ruby (`\rb base|reading\rb*`, e.g. furigana or pinyin) is kept and drawn above its base text; turn it off with **Show ruby** in Settings to read just the base text.
