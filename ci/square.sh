#!/usr/bin/env bash
set -euo pipefail
adb shell wm size 720x720
adb shell wm density 320
adb shell settings put system font_scale 1.05
adb shell input keyevent 82
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.abrendan.webthings/.HomeActivity
screen() {
  sleep 1
  adb shell uiautomator dump /sdcard/view.xml >/dev/null
  adb exec-out cat /sdcard/view.xml > /tmp/screen.xml
}
locate() {
  python3 - "$1" <<'PY'
import sys,re,xml.etree.ElementTree as ET
nodes=list(ET.parse('/tmp/screen.xml').iter('node'))
for n in nodes:
 if n.get('text','').startswith(sys.argv[1]) or n.get('content-desc','').startswith(sys.argv[1]):
  l,t,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
  print((l+r)//2,(t+b)//2);break
else: sys.exit(1)
PY
}
tap() {
  for try in 1 2 3 4 5 6; do
    screen
    if pos=$(locate "$1");then adb shell input tap $pos;return;fi
    adb shell input swipe 380 510 380 230 410
  done
  echo "Missing: $1";return 1
}
trap 'adb logcat -d -b crash; if test -e /tmp/screen.xml; then grep -oE "text=\"[^\"]+\"" /tmp/screen.xml |head -45;fi' EXIT
sleep 2
tap 'webThings ▾'
tap 'Settings'
tap 'Launcher mode'
tap 'Root+ setup'
tap 'Customize gestures'
tap 'Wave Launcher'
tap 'Done'
tap 'Toggle launcher'
screen
locate 'Launcher ▾'
adb shell input keyevent BACK
sleep 1
screen
locate "Launcher ▾"
adb shell pidof com.abrendan.webthings
