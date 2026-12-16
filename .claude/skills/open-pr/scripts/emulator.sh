#!/usr/bin/env bash
# Device helper for /open-pr --test.
#
# Usage:
#   emulator.sh start [avd]      use the attached device, or boot <avd> and wait until it is ready
#   emulator.sh install          build :app:assembleDhis2Debug and install it, keeping app data
#   emulator.sh shot <file.png>  save a screenshot
#   emulator.sh ui <file.xml>    dump the UI and print its useful elements with tap centers
#   emulator.sh type-prop <KEY>  type KEY's value (environment, else local.properties) into the
#                                focused field without printing it, e.g. DHIS2_PASSWORD
#   emulator.sh stop             shut down the emulator this script started, and no other
#
# Honors ANDROID_SERIAL, which every command (and adb) needs when more than one device is attached.
# Exit 3: no device attached and no AVD given (the AVDs are listed).

set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
STATE="${TMPDIR:-/tmp}/open-pr-emulator.serial"
LOG="${TMPDIR:-/tmp}/open-pr-emulator.log"

die() { echo "error: $*" >&2; exit 1; }
# shellcheck source=SCRIPTDIR/local_props.sh
source "$(dirname "$0")/local_props.sh"

[[ -x "$ADB" ]] || die "adb not found at $ADB; export ANDROID_HOME"

# Serials whose adb state matches the regex (default: online devices).
devices() { "$ADB" devices | awk -v s="${1:-^device$}" 'NR > 1 && $2 ~ s { print $1 }'; }

cmd_start() {
  local avd="${1:-}" attached
  attached="$(devices)"
  if [[ -n "${ANDROID_SERIAL:-}" ]]; then
    grep -qx "$ANDROID_SERIAL" <<<"$attached" || die "ANDROID_SERIAL=$ANDROID_SERIAL is not attached"
    echo "$ANDROID_SERIAL"; return
  fi
  if [[ -n "$attached" && -z "$avd" ]]; then
    [[ "$(wc -l <<<"$attached")" -eq 1 ]] || { echo "$attached" >&2; die "more than one device attached; set ANDROID_SERIAL"; }
    echo "$attached"; return
  fi
  [[ -x "$EMULATOR" ]] || die "emulator not found at $EMULATOR"
  [[ -n "$avd" ]] || { echo "no device attached; available AVDs:" >&2; "$EMULATOR" -list-avds >&2; exit 3; }
  "$EMULATOR" -list-avds | grep -qx "$avd" || die "no AVD named $avd"

  local before serial="" _
  before="$(devices .)"
  nohup "$EMULATOR" -avd "$avd" -no-snapshot-save -no-boot-anim >"$LOG" 2>&1 &
  local pid=$!
  for _ in $(seq 1 60); do
    serial="$(devices . | grep '^emulator-' | grep -vxF -e "$before" | head -1 || true)"
    [[ -n "$serial" ]] && break
    sleep 2
  done
  [[ -n "$serial" ]] || die "the emulator did not appear in adb; see $LOG"
  echo "$serial $pid" >"$STATE"
  [[ "$(devices | wc -l)" -le 1 ]] || echo "more than one device attached: set ANDROID_SERIAL=$serial" >&2
  "$ADB" -s "$serial" wait-for-device
  for _ in $(seq 1 90); do
    [[ "$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]] && { echo "$serial"; return; }
    sleep 2
  done
  die "$serial did not finish booting in 3 minutes"
}

cmd_install() {
  local root apk
  root="$(git rev-parse --show-toplevel)" || die "run it from the checkout to test"
  (cd "$root" && ./gradlew :app:assembleDhis2Debug --quiet)
  apk="$(ls -t "$root"/app/build/outputs/apk/dhis2/debug/*.apk 2>/dev/null | head -1)"
  [[ -n "$apk" ]] || die "no debug APK under app/build/outputs/apk/dhis2/debug"
  "$ADB" install -r "$apk" >/dev/null
  echo "installed $apk, built from $(git -C "$root" branch --show-current) at $(git -C "$root" rev-parse --short HEAD)"
}

cmd_ui() {
  # Remove the last dump first: uiautomator can fail (while the screen animates) and exit 0.
  "$ADB" shell rm -f /sdcard/open-pr-ui.xml
  "$ADB" shell uiautomator dump /sdcard/open-pr-ui.xml >/dev/null 2>&1 || true
  "$ADB" pull /sdcard/open-pr-ui.xml "$1" >/dev/null 2>&1 || die "the UI dump failed; wait and try again"
  # One line per element worth acting on: center, flags, label, resource-id. A clickable
  # element without a label of its own shows its children's labels as "[…]".
  python3 -I - "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
def label_of(a): return a.get("text") or a.get("content-desc") or ""

for node in ET.parse(sys.argv[1]).iter("node"):
    a = node.attrib
    flags = [f for f in ("clickable", "scrollable", "checkable", "focused", "checked", "selected")
             if a.get(f) == "true"]
    label = label_of(a)
    if not label and {"clickable", "checkable"} & set(flags):
        children = [label_of(c.attrib) for c in node.iter("node") if c is not node and label_of(c.attrib)]
        label = "[" + " | ".join(children[:4]) + "]" if children else ""
    if not (label or flags):
        continue
    if a.get("enabled") == "false":
        flags.append("disabled")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", a.get("bounds", "[0,0][0,0]")))
    rid = a.get("resource-id", "").split("/")[-1]
    print(f"({(x1 + x2) // 2},{(y1 + y2) // 2})\t{','.join(flags)}\t{label}\t{rid}")
PY
}

cmd_type_prop() {
  local value="${!1:-}" quote="'\\''"
  [[ -n "$value" ]] || value="$(from_properties "$1")"
  [[ -n "$value" ]] || die "$1 is not set in the environment or local.properties"
  # input text wants spaces as %s; the value is single-quoted for the device shell.
  value="${value// /%s}"
  value="${value//\'/$quote}"
  "$ADB" shell "input text '$value'"
  echo "typed $1"
}

cmd_stop() {
  [[ -f "$STATE" ]] || { echo "no emulator started by this script; nothing stopped"; return; }
  local serial pid
  read -r serial pid <"$STATE"
  rm -f "$STATE"
  # A state file left by an earlier session must not stop an emulator someone else started on a
  # reused serial: stop it only while the process this script launched is still running.
  kill -0 "$pid" 2>/dev/null || { echo "the emulator started as $serial is gone; nothing stopped"; return; }
  "$ADB" -s "$serial" emu kill >/dev/null 2>&1 || true
  echo "stopped $serial"
}

case "${1:-}:$#" in
  start:1 | start:2) shift; cmd_start "$@" ;;
  install:1) cmd_install ;;
  shot:2) "$ADB" exec-out screencap -p >"$2"; echo "$2" ;;
  ui:2) cmd_ui "$2" ;;
  type-prop:2) cmd_type_prop "$2" ;;
  stop:1) cmd_stop ;;
  *) sed -n '2,14p' "$0" >&2; exit 1 ;;
esac
