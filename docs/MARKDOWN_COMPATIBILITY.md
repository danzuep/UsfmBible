# Markdown Compatibility Matrix

This document tracks CommonMark / Markdown support in the USFM Bible app.

## Legend
- ✅ **Implemented** — Parsed, stored, and rendered
- ⚠️ **Partially Implemented** — Parsed but limited rendering or missing features
- ❌ **Not Implemented** — Ignored or not supported

---

## Current Scope

Markdown is currently used **only for copyright/license content** (from eBible.org `copr.htm` converted via `copyrightHtmlToMarkdown()`). It is not used for scripture text.

---

## 1. Headings

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| ATX headings | `# H1` .. `###### H6` | ✅ | Levels 1-6 parsed; stored in `CopyrightBlock.level` |
| Setext headings | `H1\n===` / `H2\n---` | ✅ | Level 1 (=) or 2 (-); requires preceding paragraph |
| Trailing `#` | `### H3 ###` | ✅ | Optional closing hashes stripped |

---

## 2. Paragraphs & Line Breaks

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Paragraphs | Blank line separated | ✅ | Lines joined with spaces |
| Hard line breaks | Two trailing spaces | ✅ | `\n` inserted in output |
| Explicit breaks | Backslash `\` | ✅ | Treated as hard break |

---

## 3. Emphasis & Inline Formatting

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Emphasis (italic) | `*text*` or `_text_` | ⚠️ | Kept as literal markdown in block text |
| Strong (bold) | `**text**` or `__text__` | ⚠️ | Kept as literal markdown |
| Strikethrough | `~~text~~` | ❌ | Not parsed (GFM extension) |
| Inline code | `` `code` `` | ⚠️ | Kept as literal markdown |
| Links | `[text](url)` | ✅ | Converted from HTML anchors during HTML→MD |
| Images | `![alt](url)` | ❌ | Not parsed |
| Autolinks | `<http://example.com>` | ❌ | Not parsed |

---

## 4. Lists

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Bullet lists | `- item` / `* item` / `+ item` | ✅ | Rendered as `• ` (top) / `◦ ` (nested) |
| Numbered lists | `1. item` / `1) item` | ✅ | Number preserved in output |
| Task lists | `- [ ] task` / `- [x] task` | ✅ | Rendered as `☐ ` / `☑ ` |
| Nested lists | Indented 2 spaces | ✅ | `indent` tracked (max 3 levels) |
| List continuation | Indented paragraphs | ⚠️ | Basic support; complex nesting limited |

---

## 5. Block Quotes

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Block quotes | `> text` | ✅ | `quote` depth tracked per block |
| Nested quotes | `>> nested` | ✅ | Multiple `>` increase depth |
| Lazy continuation | `> continued` | ✅ | Lines without `>` in quote continue |

---

## 6. Code Blocks

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Fenced code | `` ```lang\ncode\n``` `` | ✅ | Language ignored; stored as `code = true` |
| Tilde fences | `~~~code~~~` | ✅ | Same as backticks |
| Indented code | 4 spaces | ❌ | Treated as regular paragraph |
| Inline code | `` `code` `` | ⚠️ | Kept as markdown literal |

---

## 7. Horizontal Rules

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Thematic break | `---` / `***` / `___` | ✅ | `rule = true` block; min 3 chars |

---

## 8. Tables (Current)

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Basic table rows | `| a | b |\n| c | d |` | ⚠️ | Parsed as single line with `│` separator |
| Header row | `| a | b |\n|---|---|` | ❌ | Delimiter row detected but not used |
| Alignment | `|:---|:---:|---:|` | ❌ | Delimiter row detected but alignment lost |
| Cell spanning | N/A | ❌ | Not in CommonMark |

**Current output:** `"a │ b"` per row — no structure preserved for rendering.

---

## 9. HTML Blocks

| Feature | Syntax | Status | Notes |
|---------|--------|--------|-------|
| Raw HTML | `<div>...</div>` | ⚠️ | Stripped during HTML→MD conversion; not parsed from MD |
| HTML comments | `<!-- comment -->` | ❌ | Stripped |
| Block HTML | `<table>...</table>` | ❌ | Stripped |

---

## 10. Escaping & Entities

| Feature | Status | Notes |
|---------|--------|-------|
| Backslash escapes | ✅ | Handled in HTML→MD (`\*`, `\_`, etc.) |
| Named entities | ✅ | Decoded (`&amp;`, `&copy;`, etc.) |
| Numeric entities | ✅ | Decimal (`&#169;`) and hex (`&#xA9;`) |

---

## 11. Not in Scope (GFM / Extensions)

| Feature | Status |
|---------|--------|
| Footnotes | ❌ |
| Definition lists | ❌ |
| Abbreviations | ❌ |
| Subscript / Superscript | ❌ |
| Emoji shortcodes | ❌ |
| Math ($$...$$) | ❌ |
| Diagrams (mermaid) | ❌ |

---

## Implementation Summary

### What Works Well
- **Headings** (ATX + Setext) with levels
- **Lists** (bullet, numbered, task) with nesting
- **Block quotes** with nesting
- **Fenced code blocks**
- **Thematic breaks**
- **HTML→Markdown conversion** for copyright pages

### Gaps for Full CommonMark

| Gap | Suggested Implementation |
|-----|--------------------------|
| **Inline formatting** (emphasis, strong, code, links) | Add inline parser; render as `SpannableString` / `AnnotatedString` |
| **Tables** (proper structure) | Parse header/alignment/delimiter rows; store as structured `TableBlock` with rows/cells |
| **Images** | Parse `![alt](url)`; store URL for async loading |
| **Indented code blocks** | Detect 4-space indent; treat as code block |
| **Reference-style links** | Parse `[text][ref]` / `[ref]: url` |
| **HTML passthrough** | Optionally allow safe HTML tags |

### Architecture Notes

- **Entry point**: `Copyright.kt::copyrightHtmlToMarkdown(html)` converts eBible HTML → Markdown
- **Parser**: `parseCopyrightMarkdown(lines: Sequence<String>)` — streaming, line-by-line
- **Output**: `List<CopyrightBlock>` — each block is paragraph, heading, list item, code, rule, or table row
- **Storage**: Blocks stored as-is; displayed in `CopyrightActivity` via `RecyclerView`
- **Max block length**: 2000 chars (`MAX_BLOCK_LENGTH`) — long paragraphs split

### Testing
See `CopyrightTest.kt` for parser behavior verification. Key test cases:
- Heading levels (ATX + Setext)
- Paragraph joining + hard breaks
- Lists (bullet, numbered, task, nested)
- Block quotes + code fences + thematic breaks
- Table rows → `│`-separated lines
- Long paragraph splitting

---

## Table Implementation Plan (Markdown)

### Parsing Enhancement
```kotlin
// In parseCopyrightMarkdown(), detect table structure:
data class TableBlock(
    val header: List<String>,           // Header cells
    val alignments: List<Alignment>,    // LEFT, CENTER, RIGHT, NONE
    val rows: List<List<String>>,       // Data rows
    val quote: Int = 0                  // Block quote depth
)
enum class Alignment { NONE, LEFT, CENTER, RIGHT }
```

### Detection Logic
1. First row with `|` → potential header
2. Next row matches `TABLE_DELIMITER` (`|:?---+:?|...`) → confirm table, parse alignments
3. Subsequent `|...|` rows → data rows
4. Non-table line → end table

### Rendering
- `TableBlock` → `TableLayout` (Android) or HTML in `WebView`
- Support scrolling for wide tables
- Header row sticky

---

## USFM Tables (Reference)

USFM table markers (currently **not implemented**):
| Marker | Description |
|--------|-------------|
| `\tbl` | Table start |
| `\tr` | Table row |
| `\tc` | Table cell |
| `\th` | Table header cell |
| `\thr` | Table header row |
| `\tcr` | Table cell row |

### USFM Table Implementation Plan
1. Add `\tbl`..`\tcr` parsing in `Usfm.kt::parseUsfm()`
2. Store as structured data in verse text (new markers `TABLE_START`, `TABLE_ROW`, `TABLE_CELL`, `TABLE_HEADER`)
3. Reuse `TableBlock` model from Markdown
4. Render in reading view same as Markdown tables