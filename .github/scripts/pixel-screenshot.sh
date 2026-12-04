#!/usr/bin/env bash
# Launches the release APK on the Pixel 9 emulator profile and captures the reading screen in portrait and landscape,
# the left navigation, a long press on John 1:5 (its footnote) and the start of John 2 in dark mode, to check that the
# toolbar and chapter picker stay inside the system bars.
set -u

APP_ID="io.github.danzuep.usfmbible"
APP_NAMESPACE="io.github.danzuep.usfmbible"
status=0

dump_ui() {
  rm -f ui.xml
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml > /dev/null 2>&1
}

# Prints "x y" inside the first node whose text matches $1; $2 picks the point: "start" (left, near the bottom) or "center".
find_text() {
  TEXT="$1" WHERE="$2" python3 - << 'PY'
import os, re
xml = open("ui.xml", encoding="utf-8").read()
node = re.search(r'<node[^>]*text="[^"]*' + os.environ["TEXT"] + r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
if node:
    x1, y1, x2, y2 = map(int, node.groups())
    print((x1 + x2) // 2 if os.environ["WHERE"] == "center" else x1 + 150, (y1 + y2) // 2 if os.environ["WHERE"] == "center" else y2 - 35)
PY
}

# Prints "x y" on the chapter number in the toolbar, in the same row as the book name; that opens the verse picker.
find_chapter_title() {
  BOOK="$1" python3 - << 'PY'
import os, re, xml.etree.ElementTree as ET
root = ET.parse("ui.xml").getroot()
book = next((node for node in root.iter("node") if node.get("text") == os.environ["BOOK"]), None)
if book is None:
    raise SystemExit
book_bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", book.get("bounds", ""))
if book_bounds is None:
    raise SystemExit
bx1, by1, bx2, by2 = map(int, book_bounds.groups())
# The chapter number is the short numeric node on the book's row, at or just right of the book name.
for node in root.iter("node"):
    text = node.get("text") or ""
    if not (0 < len(text) <= 3 and text.isdigit()):
        continue
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if bounds is None:
        continue
    x1, y1, x2, y2 = map(int, bounds.groups())
    if abs((y1 + y2) - (by1 + by2)) < 20 and x1 >= bx2 - 4:
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

# Prints "x y" inside the first node whose verse-picker header is "BOOK chapter:".
find_verse_header() {
  BOOK="$1" python3 - << 'PY'
import os, re
xml = open("ui.xml", encoding="utf-8").read()
pattern = r'<node[^>]*text="' + re.escape(os.environ["BOOK"]) + r' [0-9]+:"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
node = re.search(pattern, xml)
if node:
    x1, y1, x2, y2 = map(int, node.groups())
    print((x1 + x2) // 2, (y1 + y2) // 2)
PY
}

find_chapter() {
  CHAPTER="$1" python3 - << 'PY'
import os, re, xml.etree.ElementTree as ET
root = ET.parse("ui.xml").getroot()
for node in root.iter("node"):
    if node.get("text") != os.environ["CHAPTER"] or node.get("long-clickable") != "true":
        continue
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if bounds:
        x1, y1, x2, y2 = map(int, bounds.groups())
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

open_john() {
  adb shell am start -W --activity-single-top -n "$APP_ID/$APP_NAMESPACE.LauncherActivity" --ei "$APP_NAMESPACE.KEY_OPEN_BOOK" 42 > /dev/null
  sleep 5
}

adb install app/build/outputs/apk/release/app-release.apk
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
open_john
# The bundled translation is imported on first launch.
sleep 25
open_john

adb exec-out screencap -p > pixel9-1-reading-portrait.png
adb shell settings put system user_rotation 1
sleep 3
adb exec-out screencap -p > pixel9-1-reading-landscape.png
adb shell settings put system user_rotation 0
sleep 3

# The chapter number opens the verse picker.
dump_ui
xy=$(find_chapter_title "John")
if [ -n "$xy" ]; then adb shell input tap $xy; else echo "no chapter number found"; fi
sleep 2
adb exec-out screencap -p > pixel9-2-navigation.png
adb shell input keyevent KEYCODE_BACK
sleep 1

# Long press the last line of the paragraph holding verses 1-5, which is verse 5 and has the footnote.
dump_ui
xy=$(find_text "The light shines in the darkness" start)
if [ -n "$xy" ]; then adb shell input swipe $xy $xy 1200; else echo "no verse 5 found"; fi
sleep 2
adb exec-out screencap -p > pixel9-3-footnote.png
dump_ui
cp ui.xml pixel9-3-footnote.xml
adb shell input keyevent KEYCODE_BACK
sleep 1

# Dark mode, scrolled to the start of John 2.
adb shell cmd uimode night yes
sleep 3
open_john
read -r width height < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -n 1 | tr 'x' ' ')
for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
  adb shell input swipe $((width / 2)) $((height * 3 / 4)) $((width / 2)) $((height / 4)) 300
  sleep 1
  dump_ui
  if grep -q "¶2" ui.xml 2> /dev/null; then break; fi
done
adb exec-out screencap -p > pixel9-4-chapter-dark.png

# Select John 8, scroll upward across the chapter boundary, and capture both chapters in view.
adb shell cmd uimode night no
sleep 3
open_john
dump_ui
title_xy=$(find_chapter_title "John")
if [ -z "$title_xy" ]; then
  echo "FAIL: could not open the verse picker"
  status=1
else
  adb shell input tap $title_xy
  sleep 2
fi
# The chapter number opens the verse picker; its header switches to the chapters of the current book.
dump_ui
header_xy=$(find_verse_header "John")
if [ -n "$header_xy" ]; then
  adb shell input tap $header_xy
  sleep 2
else
  echo "FAIL: could not open the chapter list"
  status=1
fi
chapter_xy=""
for _ in 1 2 3 4 5; do
  dump_ui
  chapter_xy=$(find_chapter "8")
  [ -n "$chapter_xy" ] && break
  sleep 1
done
if [ -z "$chapter_xy" ]; then
  echo "FAIL: John 8 was not available in the chapter picker"
  status=1
else
  read -r chapter_x chapter_y <<< "$chapter_xy"
  adb shell input swipe "$chapter_x" "$chapter_y" "$chapter_x" "$chapter_y" 1200
fi

chapter_found=0
for _ in 1 2 3 4 5 6 7 8 9 10; do
  dump_ui
  if grep -q "John 8" ui.xml 2> /dev/null && grep -q "Mount of Olives" ui.xml 2> /dev/null; then
    chapter_found=1
    break
  fi
  sleep 1
done
adb exec-out screencap -p > pixel9-5-chapter-8.png
if [ "$chapter_found" -ne 1 ]; then
  echo "FAIL: John 8 was not selected in the reader"
  status=1
fi

read -r width height < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -n 1 | tr 'x' ' ')
boundary_found=0
for _ in 1 2 3 4 5 6 7 8; do
  adb shell input swipe $((width / 2)) $((height * 48 / 100)) $((width / 2)) $((height * 52 / 100)) 300
  sleep 1
  dump_ui
  if grep -q "Everyone went to his own house" ui.xml 2> /dev/null &&
      grep -q "Mount of Olives" ui.xml 2> /dev/null; then
    boundary_found=1
    break
  fi
done
adb exec-out screencap -p > pixel9-6-chapter-boundary.png
cp ui.xml pixel9-6-chapter-boundary.xml
if [ "$boundary_found" -ne 1 ]; then
  echo "FAIL: John 7's last verse and John 8's first verse were not shown together after scrolling up"
  status=1
else
  echo "PASS: John 7's last verse and John 8's first verse are visible together"
fi

adb logcat -d > logcat.txt
exit "$status"
