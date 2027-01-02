#!/usr/bin/env bash
# Installs the debug APK on a running emulator, walks through the first screens,
# takes screenshots and fails if the app crashed. Used by the "smoke" CI job.
set -u
APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
OUT="${2:-shots}"
PKG="com.meyouww.app"
mkdir -p "$OUT"

shot() { sleep "${2:-2}"; dismiss_system_dialogs; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }

# A freshly booted emulator sometimes shows "<system app> isn't responding"; press Wait.
dismiss_system_dialogs() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  if grep -q "t responding" /tmp/ui.xml 2>/dev/null; then
    # Say whose it is: a slow emulator's own programs stop answering too, but ours never may.
    local whose
    whose=$(grep -o 'text="[^"]*t responding[^"]*"' /tmp/ui.xml | head -1)
    echo "dismissing a system 'not responding' dialog: $whose"
    adb logcat -d -s ActivityManager:E 2>/dev/null | grep -A3 "ANR in" | tail -4 || true
    if echo "$whose" | grep -qi meyouww; then echo "Meyouww stopped responding"; exit 1; fi
    _tap_from_dump "Wait"
    sleep 2
  fi
}

_tap_from_dump() {
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
needle = sys.argv[1].lower()
root = ET.parse('/tmp/ui.xml').getroot()
for node in root.iter('node'):
    label = (node.get('text') or '') + ' ' + (node.get('content-desc') or '')
    if needle in label.lower():
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  [ -n "$xy" ] && adb shell input tap $xy
}

# Taps the centre of the first on-screen node whose text or content description contains $1.
tap_text() {
  local xy again
  # A slow emulator may still be drawing, or another program's "not responding" dialog may have come up again.
  for again in 1 2 3 4 5; do
    dismiss_system_dialogs
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    xy=$(python3 - "$1" "${2:-contains}" <<'PY'
import re, sys, xml.etree.ElementTree as ET
needle = sys.argv[1].lower()
root = ET.parse('/tmp/ui.xml').getroot()
for node in root.iter('node'):
    labels = [(node.get(k) or '').lower() for k in ('text', 'content-desc')]
    if (needle in labels if sys.argv[2] == 'exact' else any(needle in label for label in labels)):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.get('bounds')))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
    [ -n "$xy" ] && break
    sleep 2
  done
  if [ -z "$xy" ]; then
    echo "tap_text: '$1' not found"
    adb shell dumpsys window | grep -m2 -E "mCurrentFocus|mFocusedApp"
    grep -oE '(text|content-desc)="[^"]+"' /tmp/ui.xml | sort -u | head -30
    return 1
  fi
  adb shell input tap $xy
  echo "tapped '$1' at $xy"
}

# Closes the on-screen keyboard if it is showing (BACK would otherwise navigate).
hide_kb() {
  sleep 1
  if adb shell dumpsys input_method | grep -q "mInputShown=true"; then adb shell input keyevent 4; sleep 1; fi
}

launch() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/.MainActivity" >/dev/null
}

adb install -r "$APK"
# Let the freshly booted emulator settle before driving the UI.
sleep 25
dismiss_system_dialogs
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 1
adb logcat -c

launch
sleep 4; dismiss_system_dialogs
shot 01_welcome 2
tap_text "Next" && shot 02_welcome_page2
tap_text "Next" && shot 03_welcome_page3
# Sign-in comes straight after the welcome pages; the age question follows sign-in
# (or Google answers it), so it needs the backend and isn't driven here.
tap_text "Get started" && shot 04_sign_in
# The legal buttons sit side by side at the same size as every other button.
adb shell input swipe 540 1600 540 900 300; shot 04b_sign_in_buttons 1
# Google's picker on an emulator with no Google account: expect the friendly "no account" message.
tap_text "Continue with Google" && shot 06_google_no_account 6
adb shell input keyevent 4 >/dev/null 2>&1; sleep 1
# Google's own window can hang here, and would come back over every page after it.
adb shell am force-stop com.google.android.gms >/dev/null 2>&1

# Phone in dark mode (the app stays light) and 200% font scale.
adb shell pm clear "$PKG" >/dev/null
adb shell cmd uimode night yes
launch; shot 09_dark_welcome 6
tap_text "Skip" && shot 10_dark_sign_in
adb shell cmd uimode night no
adb shell settings put system font_scale 2.0
launch; shot 11_font200_welcome 6
tap_text "Skip" && shot 12_font200_sign_in
adb shell settings put system font_scale 1.0

# The chat's look with made-up messages, from the debug-only design preview
# (the real chat needs a signed-in account).
preview() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/.DesignPreviewActivity" --es level "$1" >/dev/null
}
preview partner; shot 20_chat_partner 4
preview best_friend; shot 21_chat_best_friend 3
preview friend; shot 22_chat_friend 3
adb shell cmd uimode night yes
preview partner; shot 23_chat_partner_phone_dark_mode 4
adb shell cmd uimode night no

# Open the real drawing controls on each chat skin. Verify both tool switching and return to typing.
for look in Sky Pastel Crayon; do
  adb shell am start -S -W -n "$PKG/.DesignPreviewActivity" --es look "$look" >/dev/null
  sleep 3
  if [ "$look" = "Sky" ]; then
    # A held message lifts up with everything you can do under it.
    said=$(tap_text "Bring the umbrella, it might rain") || { echo "$said"; exit 1; }
    read -r hx hy <<< "${said##* at }"
    adb shell input swipe "$hx" "$hy" "$hx" "$hy" 900
    sleep 1
    shot 24_message_menu 1
    tap_text "Reply" exact || exit 1
    tap_text "Open chat actions" exact || exit 1
    shot 24_chat_actions 1
  fi
  tap_text "Draw on chat" exact || exit 1
  if [ "$look" = "Pastel" ]; then
    read -r sw sh < <(adb shell wm size | tr -d '\r' | tail -1 | awk '{print $NF}' | tr x ' ')
    adb shell input swipe "$((sw / 5))" "$((sh / 3))" "$((sw * 4 / 5))" "$((sh / 3))" 600
  fi
  tap_text "Eraser" exact || exit 1
  if [ "$look" = "Pastel" ]; then
    python3 -c 'import PIL' || python3 -m pip install Pillow || exit 1
    sleep 1
    adb exec-out screencap -p > /tmp/pen-stroke.png
    stroke_y=$(python3 scripts/check_partial_eraser.py /tmp/pen-stroke.png) || exit 1
    adb shell input swipe "$((sw / 2))" "$((stroke_y - 32))" "$((sw / 2))" "$((stroke_y + 32))" 300
    sleep 1
    adb exec-out screencap -p > "$OUT/26_drawing_partial_erase.png"
    python3 scripts/check_partial_eraser.py "$OUT/26_drawing_partial_erase.png" "$stroke_y" || exit 1
  fi
  shot "24_drawing_${look}_eraser" 1
  # The Living Sky bar has no pen button: a colour is the pen.
  if [ "$look" = "Sky" ]; then tap_text "Rose" exact || exit 1; else tap_text "Pen" exact || exit 1; fi
  shot "25_drawing_${look}_pen" 1
  tap_text "Colour wheel" exact || exit 1
  tap_text "Use colour" exact || exit 1
  if [ "$look" = "Sky" ]; then
    tap_text "Stickers" exact || exit 1
    shot 26_sticker_sheet 1
    tap_text "Whity says hi" exact || exit 1
    read -r sw sh < <(adb shell wm size | tr -d '\r' | tail -1 | awk '{print $NF}' | tr x ' ')
    adb shell input tap "$((sw / 2))" "$((sh / 2))"
    shot 27_drawing_sky_sticker 1
    tap_text "Drag Whity to move her" || exit 1
  fi
  if [ "$look" = "Pastel" ]; then
    tap_text "Whity says hi" exact || exit 1
    sleep 1
    adb shell input tap "$((sw / 2))" "$((sh / 3))"
    # The shelf also contains this sticker. Locate the placed copy above the shelf.
    draft_center() {
      adb shell uiautomator dump /sdcard/ui.xml >/dev/null
      adb exec-out cat /sdcard/ui.xml | python3 -c '
import sys, re, xml.etree.ElementTree as ET
bounds = [list(map(int,re.findall(r"\d+",n.get("bounds")))) for n in ET.parse(sys.stdin).iter("node") if n.get("content-desc") == "Whity says hi"]
if len(bounds) != 2: sys.exit(1)
l,t,r,b = min(bounds, key=lambda box: box[1])
print((l+r)//2, (t+b)//2)'
    }
    start=$(draft_center) || exit 1
    read -r sx sy <<< "$start"
    adb shell input swipe "$sx" "$sy" "$((sx + sw / 4))" "$sy" 450
    end=$(draft_center) || exit 1
    read -r ex ey <<< "$end"
    # The finger goes a quarter of the width. The first 18 dp of a drag are the system's touch slop (47 px here), and
    # a busy emulator drops an event or two more: at most 223 of 270 px arrive.
    (( ex - sx > sw / 6 && ex - sx < sw / 4 )) || { echo "Draft sticker failed to move after retouch ($start to $end)"; exit 1; }
    shot 27_drawing_sticker_retouch 1
  fi
  tap_text "Cancel" exact || exit 1
done

# Read the encrypted fixture in a fresh process with networking disabled.
adb shell am start -S -W -n "$PKG/.DesignPreviewActivity" --es look Sky --es calendar_fixture seed >/dev/null
sleep 2
tap_text "Offline calendar check" || exit 1
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell am start -S -W -n "$PKG/.DesignPreviewActivity" --es look Sky --es calendar_fixture read >/dev/null
sleep 2
tap_text "Offline calendar check" || exit 1
shot 27_offline_calendar 1
adb shell cmd connectivity airplane-mode disable
adb shell svc wifi enable

# The 3D sky, drawn by the emulator's own OpenGL ES 3 (slowly: there is no graphics chip here).
flat() { adb logcat -d -s SkyScene | grep -c "flat sky"; }
before=$(flat)
for sky in Gold Night; do
  adb shell am start -S -W -n "$PKG/.DesignPreviewActivity" --es level partner --es look Sky --es sky "$sky" >/dev/null
  shot "28_scene_${sky}" 14
  # Small copies in the log, for looking at a run without downloading it.
  python3 -c 'import PIL' 2>/dev/null || python3 -m pip install -q Pillow
  python3 - "$OUT/28_scene_${sky}.png" "$sky" <<'PY'
import base64, io, sys
from PIL import Image
small = Image.open(sys.argv[1]).convert("RGB")
small.thumbnail((420, 940))
out = io.BytesIO()
small.save(out, "JPEG", quality=62)
text = base64.b64encode(out.getvalue()).decode()
for i in range(0, len(text), 4000):
    print("PICTURE", sys.argv[2], text[i:i + 4000])
PY
done
adb logcat -d -s SkyScene | tail -8
adb logcat -d -s SkyScene | grep -q "stays bare" && { echo "The garden is missing"; exit 1; }
[ "$(flat)" = "$before" ] || { echo "The 3D sky wasn't drawn:"; adb logcat -d -s SkyScene; exit 1; }
# meyouww updates itself: without a question, keeping its data, and not while it is on the screen.
adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow
since() { adb shell dumpsys package "$PKG" | grep -m1 "$1=" | tr -d '\r '; }
born=$(since firstInstallTime)
for how in now away; do
  was=$(since lastUpdateTime)
  adb shell am start -S -W -n "$PKG/.DesignPreviewActivity" --es selfupdate "$how" >/dev/null
  if [ "$how" = away ]; then
    sleep 12
    [ "$(since lastUpdateTime)" = "$was" ] || { echo "It updated while someone was using it"; exit 1; }
    adb shell input keyevent 3
  fi
  for i in $(seq 30); do [ "$(since lastUpdateTime)" != "$was" ] && break; sleep 3; done
  adb logcat -d -s SelfUpdate | tail -3
  [ "$(since lastUpdateTime)" != "$was" ] || { shot "29_self_update_$how"; adb logcat -d | grep -iE "PackageInstaller|$PKG" | tail -20; echo "It did not update itself ($how)"; exit 1; }
  [ "$(since firstInstallTime)" = "$born" ] || { echo "The update was not in place"; exit 1; }
  echo "updated itself: $how"
  # Android asks about a second silent update of the same app within half a minute.
  sleep 40
done
# A real release is fetched and checked, and refused by this test build, which has another key.
adb shell am start -S -W -n "$PKG/.DesignPreviewActivity" --es selfupdate fetch >/dev/null
for i in $(seq 40); do adb logcat -d -s SelfUpdate | grep -q "refused it" && break; sleep 3; done
adb logcat -d -s SelfUpdate | grep "refused it" || { echo "No release was fetched and refused"; adb logcat -d -b crash | tail -20; exit 1; }
adb shell am start -W -n "$PKG/.MainActivity" >/dev/null; sleep 5
adb shell pidof "$PKG" >/dev/null || { echo "It does not start after updating itself"; exit 1; }
adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION" -A20 "$OUT/logcat.txt" | grep -q "$PKG"; then
  echo "The app crashed:"; grep -E "FATAL EXCEPTION" -A30 "$OUT/logcat.txt"
  exit 1
fi
echo "No crash detected."
