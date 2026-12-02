#!/usr/bin/env bash
# Builds a World English Bible zip containing John and Hebrews chapters for emulator tests.
# Usage: make-minimal-web.sh <full engwebp_usfm.zip> <output zip> [last John chapter]
set -euo pipefail

src="$1"
out="$(realpath -m "$2")"
last_john_chapter="${3:-2}"
if [[ ! "$last_john_chapter" =~ ^[1-9][0-9]*$ ]]; then
  echo "Invalid last John chapter: $last_john_chapter" >&2
  exit 1
fi
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

unzip -q "$src" -d "$work/full"
john="$(find "$work/full" -type f \( -name '*.usfm' -o -name '*.sfm' \) | grep -E 'JHN|-43-' | head -n 1)"
hebrews="$(find "$work/full" -type f \( -name '*.usfm' -o -name '*.sfm' \) | grep -E 'HEB|-58-' | head -n 1)"
if [ -z "$john" ] || [ -z "$hebrews" ]; then
  echo "John or Hebrews USFM file not found in $src" >&2
  exit 1
fi

mkdir -p "$work/minimal"
# Keep the file header and requested chapter range, dropping later chapters.
for book in "$john" "$hebrews"; do
  if [ "$book" = "$john" ]; then
    awk -v last="$last_john_chapter" '$1 == "\\c" && ($2 + 0) > last { exit } { print }' "$book" > "$work/minimal/$(basename "$book")"
  else
    awk '$1 == "\\c" && ($2 + 0) > 2 { exit } { print }' "$book" > "$work/minimal/$(basename "$book")"
  fi
  grep -q '^\\c 1' "$work/minimal/$(basename "$book")"
done

# Split verse 1 across two paragraphs, like a verse with a quote in it, to check its icons go at the end of the verse.
sed -i -E '/^\\v 1 /s/(.*\*,) (\\w and[|])/\1\n\\p\n\2/' "$work/minimal/$(basename "$john")"
grep -q '^\\w and[|]' "$work/minimal/$(basename "$john")" || { grep -n -m3 '^\\v 1 ' "$work/minimal/$(basename "$john")" >&2; exit 1; }

# Add ruby to the start of verse 2, to check the reader draws the reading above its base text.
# Set NO_RUBY=1 to leave it out, e.g. for plain screenshots.
if [ -z "${NO_RUBY:-}" ]; then
  sed -i -E '/^\\v 2 /s/^\\v 2 /\\v 2 \\rb Ruby|reading\\rb* /' "$work/minimal/$(basename "$john")"
  grep -q '^\\v 2 \\rb Ruby|reading\\rb\* ' "$work/minimal/$(basename "$john")"
fi

# Keep the copyright notice, which the app stores and shows offline.
copr="$(find "$work/full" -type f -iname 'copr.htm' | head -n 1)"
if [ -n "$copr" ]; then cp "$copr" "$work/minimal/copr.htm"; fi

(cd "$work/minimal" && zip -q -r "$out" .)
echo "Wrote $out ($(unzip -l "$out" | tail -n 1))"
