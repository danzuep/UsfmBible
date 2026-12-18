# USFM Compatibility Matrix

This document tracks USFM (Unified Standard Format Markers) support in the USFM Bible app.

## Legend
- ✅ **Implemented** — Parsed, stored, and rendered in the reading view
- ⚠️ **Partially Implemented** — Parsed but limited rendering or missing features
- ❌ **Not Implemented** — Ignored or stripped during parsing

---

## 1. Identification & Metadata

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\id` | Book identification code (e.g., GEN) | ✅ | Required; used for book lookup in `BOOK_CODES` |
| `\ide` | Encoding declaration | ❌ | Not parsed; assumes UTF-8 |
| `\h` | Book title (abbreviation) | ✅ | Used as fallback book name |
| `\toc1` | Short table of contents title | ❌ | Ignored |
| `\toc2` | Long table of contents title | ✅ | Preferred book name when present |
| `\toc3` | Abbreviated table of contents title | ❌ | Ignored |
| `\mt1`..`\mt4` | Major title (book introduction) | ❌ | Treated as non-scripture, skipped |
| `\is` | Introduction section | ❌ | Treated as non-scripture, skipped |
| `\ip` | Introduction paragraph | ❌ | Treated as non-scripture, skipped |
| `\im` | Introduction margin | ❌ | Treated as non-scripture, skipped |

---

## 2. Chapter & Verse Structure

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\c` | Chapter number | ✅ | Starts new chapter; verses reset |
| `\v` | Verse number | ✅ | Supports ranges (e.g., `\v 2-3`) and verse bridges |
| `\vp` | Verse prefix (e.g., verse number in text) | ❌ | Stripped as generic marker |
| `\vps` | Verse prefix spacing | ❌ | Ignored |
| `\b` | Blank verse | ❌ | Not explicitly handled; empty verses kept as `""` |

---

## 3. Paragraph & Block Formatting

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\p` | Normal paragraph | ✅ | Starts new paragraph (`PARAGRAPH` = U+2029) |
| `\m` | Margin paragraph (flush left) | ✅ | Same as paragraph in rendering |
| `\po` | Opening paragraph (no indent) | ✅ | Treated as paragraph |
| `\pr` | Right-aligned paragraph | ⚠️ | Parsed as paragraph; alignment not rendered |
| `\cls` | Close speech | ❌ | Treated as non-scripture, skipped |
| `\pmo` | Embedded paragraph opening | ❌ | Ignored |
| `\pm` | Embedded paragraph | ❌ | Ignored |
| `\pmc` | Embedded paragraph centered | ❌ | Ignored |
| `\pmr` | Embedded paragraph right | ❌ | Ignored |
| `\pi` | Indented paragraph | ✅ | Parsed as paragraph; indentation not rendered |
| `\pi#` | Indented paragraph with level | ✅ | Parsed as paragraph; level not rendered |
| `\mi` | Indented margin | ✅ | Parsed as paragraph |
| `\nb` | No break (prevent paragraph break) | ❌ | Not supported; paragraph breaks always inserted |
| `\bk` | Page break | ❌ | Ignored |

---

## 4. Poetry

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\q` | Poetry line (no indent) | ✅ | Newline + em-space indentation |
| `\q1`..`\q9` | Poetry line with indent level | ✅ | Indent level rendered as em-spaces (U+2003) |
| `\qa` | Acrostic poetry | ❌ | Ignored |
| `\qm` | Embedded poetry | ❌ | Ignored |
| `\qr` | Right-aligned poetry | ❌ | Ignored |
| `\qc` | Centered poetry | ❌ | Ignored |
| `\qd` | Poetry with different indentation | ❌ | Ignored |

---

## 5. Section Headings

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\s` | Section heading | ✅ | Wrapped in `HEADING` (U+2028); rendered as heading |
| `\s1`..`\s4` | Section heading levels | ✅ | All levels treated equally; level not rendered |
| `\sr` | Section heading (reference) | ❌ | Treated as non-scripture, skipped |
| `\r` | Parallel reference | ❌ | Treated as non-scripture, skipped |
| `\d` | Descriptive title | ❌ | Treated as non-scripture, skipped |
| `\sp` | Speaker label | ❌ | Treated as non-scripture, skipped |

---

## 6. Character Formatting (Inline)

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\add` | Added text (italics) | ⚠️ | Stripped; text content kept, formatting lost |
| `\bk` | Book name in text | ❌ | Stripped |
| `\dc` | Deuterocanonical | ❌ | Stripped |
| `\em` | Emphasis (italics) | ⚠️ | Stripped; text content kept |
| `\bd` | Bold | ❌ | Stripped |
| `\bdit` | Bold + italic | ❌ | Stripped |
| `\it` | Italic | ⚠️ | Stripped; text content kept |
| `\sc` | Small caps | ❌ | Stripped |
| `\sup` | Superscript | ❌ | Stripped |
| `\pro` | Pronunciation | ❌ | Stripped |
| `\w` | Word-level attribute | ⚠️ | Attributes stripped; text content kept |
| `\wg` | Word-level gloss | ❌ | Stripped |
| `\wh` | Word-level Hebrew | ❌ | Stripped |
| `\wa` | Word-level Aramaic | ❌ | Stripped |
| `\wgr` | Word-level Greek | ❌ | Stripped |
| `\wn` | Word-level note | ❌ | Stripped |
| `\wl` | Word-level lemma | ❌ | Stripped |

---

## 7. Footnotes & Cross-References

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\f` | Footnote | ✅ | Stored as `NOTE_MARK` (U+2027) with type `f`; extracted via `extractNotes()` |
| `\f*` | End footnote | ✅ | Paired with opening |
| `\fe` | Extended footnote | ✅ | Same as footnote |
| `\fe*` | End extended footnote | ✅ | Paired |
| `\fr` | Footnote reference | ✅ | Included in note text |
| `\ft` | Footnote text | ✅ | Included in note text |
| `\fk` | Footnote keyword | ❌ | Stripped |
| `\fq` | Footnote quote | ❌ | Stripped |
| `\fl` | Footnote lemma | ❌ | Stripped |
| `\fp` | Footnote pronunciation | ❌ | Stripped |
| `\fv` | Footnote verse | ❌ | Stripped |
| `\x` | Cross-reference | ✅ | Stored as `NOTE_MARK` with type `x`; extracted via `extractNotes()` |
| `\x*` | End cross-reference | ✅ | Paired |
| `\xo` | Cross-reference origin | ✅ | Included in note text |
| `\xt` | Cross-reference target | ✅ | Included in note text |
| `\xk` | Cross-reference keyword | ❌ | Stripped |
| `\xq` | Cross-reference quote | ❌ | Stripped |

---

## 8. Ruby / Phonetic Annotations

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\rb` | Ruby base text | ✅ | Stored as `RUBY_MARK` (U+2025) + base + `RUBY_SEPARATOR` (U+2024) + reading + `RUBY_MARK` |
| `\rb*` | End ruby | ✅ | Paired |
| `\rbt` | Ruby reading (alternative) | ❌ | Not supported; uses `\rb base|reading\rb*` format |
| `\rp` | Ruby punctuation | ❌ | Stripped |
| `\rt` | Ruby text | ❌ | Not supported |

**Rendering:** `toRubyParts()` splits text into `RubyPart(text, reading?)` for inline ruby display. Controlled by `Settings.rubyOn`.

---

## 9. Lists

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\li` | List item | ✅ | Parsed as paragraph |
| `\li#` | List item with level | ✅ | Parsed as paragraph; level not rendered |
| `\lvl` | List level | ❌ | Ignored |
| `\ln` | List number | ❌ | Ignored |

---

## 10. Tables

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\tbl` | Table start | ❌ | Ignored |
| `\tr` | Table row | ❌ | Ignored |
| `\tc` | Table cell | ❌ | Ignored |
| `\th` | Table header | ❌ | Ignored |
| `\thr` | Table header row | ❌ | Ignored |
| `\tcr` | Table cell row | ❌ | Ignored |

---

## 11. Special Text

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\ot` | Old Testament quote | ❌ | Stripped |
| `\nt` | New Testament quote | ❌ | Stripped |
| `\jmp` | Jump (cross-ref in text) | ❌ | Stripped |
| `\sig` | Signature | ❌ | Stripped |
| `\sls` | Secondary language start | ❌ | Stripped |
| `\sle` | Secondary language end | ❌ | Stripped |

---

## 12. Peripherals (Front/Back Matter)

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\mt` | Main title | ❌ | Non-scripture, skipped |
| `\mte` | Main title (English) | ❌ | Non-scripture, skipped |
| `\ms` | Major section | ❌ | Non-scripture, skipped |
| `\mr` | Marginal note | ❌ | Non-scripture, skipped |
| `\cl` | Chapter label | ❌ | Non-scripture, skipped |
| `\cd` | Chapter description | ❌ | Non-scripture, skipped |
| `\cp` | Chapter preview | ❌ | Non-scripture, skipped |
| `\qa` | Question & answer | ❌ | Non-scripture, skipped |
| `\rem` | Remark | ❌ | Non-scripture, skipped |
| `\h` | Heading (in periphery) | ❌ | Non-scripture, skipped |
| `\toc` | Table of contents | ❌ | Non-scripture, skipped |
| `\imt` | Introduction major title | ❌ | Non-scripture, skipped |
| `\is` | Introduction section | ❌ | Non-scripture, skipped |
| `\ip` | Introduction paragraph | ❌ | Non-scripture, skipped |
| `\im` | Introduction margin | ❌ | Non-scripture, skipped |
| `\io` | Introduction outline | ❌ | Non-scripture, skipped |
| `\io1`..`\io9` | Introduction outline levels | ❌ | Non-scripture, skipped |
| `\ie` | Introduction end | ❌ | Non-scripture, skipped |
| `\bk` | Book name (in periphery) | ❌ | Non-scripture, skipped |

---

## 13. USFM 3.0+ Features

| Marker | Description | Status | Notes |
|--------|-------------|--------|-------|
| `\z` | Custom marker | ❌ | Stripped as generic marker |
| `\zn` | Custom marker name | ❌ | Ignored |
| `\zc` | Custom marker content | ❌ | Ignored |
| `\zs` | Custom marker start | ❌ | Ignored |
| `\ze` | Custom marker end | ❌ | Ignored |
| `\periph` | Peripheral content | ❌ | Ignored |
| `\trans` | Translation note | ❌ | Ignored |

---

## Implementation Summary

### What Works Well
- **Chapter/Verse structure** — Core navigation works perfectly
- **Paragraphs & Poetry** — Flowing text with paragraph breaks and poetry indentation
- **Section Headings** — Extracted and displayed as headings
- **Footnotes & Cross-References** — Fully parsed, stored, and extractable per verse
- **Ruby / Phonetic** — Full inline ruby with base+reading; toggleable in settings
- **Deuterocanon** — All 73 books (66 canon + 7 deuterocanon) supported via `BOOK_CODES`

### Gaps & Suggested Fixes

| Gap | Suggested Implementation |
|-----|--------------------------|
| **Character formatting** (bold, italic, small caps) | Add `CHAR_START`/`CHAR_END` markers to stored text (like `PARAGRAPH`/`HEADING`); render via `SpannableString` in Android `TextView` |
| **Tables** | Parse `\tbl`..`\tcr` into structured data; render as `TableLayout` or HTML in `WebView` |
| **Lists** | Track list level (`\li1`..`\li9`); render with bullet/number indentation |
| **Peripherals** (introductions, titles) | Add `bookFrontMatter` / `bookBackMatter` fields to `ScriptureBook`; show in book intro screen |
| **Word-level attributes** (`\w` with `strong`, `lemma`, `gloss`) | Store attributes alongside text; enable Strong's lookup in verse detail |
| **Acrostic poetry** (`\qa`) | Detect and render with letter markers |
| **Custom markers** (`\z*`) | Allow passthrough for extensibility |

### Architecture Notes

- **Parsing**: `Usfm.kt::parseUsfm()` → `ScriptureBook` (chapters → verses → structured text)
- **Storage**: Structured text stored in SQLDelight `verses` table with embedded markers (`PARAGRAPH`, `HEADING`, `NOTE_MARK`, `RUBY_MARK`)
- **Display**: `VerseStructure.kt` provides `toDisplayedText()` (reading view) and `stripStructure()` (search, TTS)
- **Paragraphs**: `ParagraphTransformer.kt::toParagraphs()` converts verses → `Paragraph` objects with segments
- **Ruby**: `toRubyParts()` enables inline ruby rendering when `Settings.rubyOn = true`

### Testing
See `UsfmTest.kt` for parser behavior verification. Key test cases:
- Footnotes/cross-references preserved and extractable
- Ruby with various scripts (CJK, Hebrew, Greek, emoji)
- Poetry indentation levels
- Paragraph/heading structure
- Bridged verses (`\v 2-3`)
- Empty verse handling