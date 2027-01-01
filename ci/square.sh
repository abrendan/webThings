#!/usr/bin/env bash
set -euo pipefail
[[ $(adb shell getprop ro.kernel.qemu | tr -d "\r") == 1 ]]
adb shell wm density 320
adb shell wm size 720x720
adb shell settings put system font_scale 1.05
adb shell input keyevent 82
adb install -r app/build/outputs/apk/full/debug/app-full-debug.apk
adb shell am start -W -n com.abrendan.webthings/.HomeActivity
screen() {
  # Android can briefly lose its accessibility root on display resize.
  for attempt in 1 2 3 4; do
    sleep 1
    adb shell rm -f /sdcard/view.xml
    if adb shell uiautomator dump /sdcard/view.xml >/dev/null &&
       adb exec-out cat /sdcard/view.xml > /tmp/screen.xml &&
       grep -q '</hierarchy>' /tmp/screen.xml; then return 0; fi
  done
  echo 'No fresh window tree after resize' >&2;return 1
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
trap 'adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" || true; adb logcat -d -b crash; if test -e /tmp/screen.xml; then grep -oE "text=\"[^\"]+\"" /tmp/screen.xml |head -45;fi' EXIT
sleep 2
screen
read -r menuX menuY <<< "$(locate 'webThings ▾')"
((menuX < 240))
tap 'webThings ▾'
tap 'Settings'
screen
locate 'FOSS Full Edition'
tap 'Launcher mode'
tap 'Root+ setup'
tap 'LSPosed integration'
screen
locate 'Integration'
tap 'Root+ setup'
tap 'Customize gestures'
tap 'Navigation hint'
tap 'Raise gesture area'
tap 'Wave Launcher'
tap 'Done'
tap 'Toggle launcher'
screen
locate 'Launcher ▾'
adb shell input keyevent BACK
screen
locate "webThings ▾"
adb shell input swipe 360 574 360 208 355
screen
locate "Launcher ▾"
adb shell pidof com.abrendan.webthings
# Exercise the exact native helper protocol on the disposable AOSP test image.
# Only test-built software and the emulator's Settings task are present.
adb root
adb wait-for-device
adb shell am start -W -a android.settings.SETTINGS
sleep 2
python3 - <<'PY'
import subprocess,struct,io
apk=subprocess.check_output(['adb','shell','pm','path','com.abrendan.webthings'],text=True).splitlines()[0].split(':')[1].strip()
def invoke(action):
 command=f'CLASSPATH={apk} /system/bin/app_process /system/bin com.abrendan.webthings.TaskReader'
 # adb shell -T transports binary streams without a PTY.
 p=subprocess.run(['adb','shell','-T',command],input=struct.pack('>IH',0,len(action))+action.encode(),capture_output=True,timeout=40)
 if p.returncode: raise RuntimeError(p.stderr.decode(errors='replace')[-1500:])
 f=io.BytesIO(p.stdout)
 def integer():return struct.unpack('>i',f.read(4))[0]
 def string():return f.read(struct.unpack('>H',f.read(2))[0]).decode()
 assert integer()==0x57543132
 tasks=[(integer(),string()) for _ in range(integer())]
 assert tasks and tasks[0][1]=='com.android.settings',tasks
 reason=string();n=integer();frame=f.read(n)
 if action=="list":open("/tmp/wt-settings-task","w").write(str(tasks[0][0]))
 print(action,reason,n)
 assert reason=='Ready' and n>0 and frame.startswith(b'\xff\xd8')
invoke('gesture')
subprocess.run(['adb','shell','am','start','-W','-n','com.abrendan.webthings/.HomeActivity'],check=True)
import time;time.sleep(1)
invoke('list')
PY
# Run the gesture UI test only on a fresh, disposable emulator.
adb install -r -t app/build/outputs/apk/androidTest/full/debug/app-full-debug-androidTest.apk
adb shell appops set com.abrendan.webthings SYSTEM_ALERT_WINDOW allow
adb shell pm grant com.abrendan.webthings android.permission.POST_NOTIFICATIONS
adb shell cmd package set-home-activity com.abrendan.webthings/.HomeActivity
adb shell settings put global animator_duration_scale 1
adb shell am instrument -w -e settingsTask "$(cat /tmp/wt-settings-task)" com.abrendan.webthings.test/com.abrendan.webthings.WaveCheck | tee /tmp/wave-result
grep -q WAVE_CHECK_OK /tmp/wave-result

# Normal mode without root, on a tall display and a compact landscape display.
for shape in 720x1440 1080x600; do
  adb shell wm size "$shape"
  adb shell am start -W -n com.abrendan.webthings/.HomeActivity
  screen
  locate 'webThings ▾'
  tap 'Toggle launcher'
  screen
  locate 'Launcher ▾'
  adb shell input keyevent BACK
  screen
  locate 'webThings ▾'
done

# Replacing Full with either reduced flavor must not expose the service or mode.
adb shell wm size 720x720
for flavor in lite play; do
  adb install -r app/build/outputs/apk/$flavor/debug/app-$flavor-debug.apk
  adb shell am start -W -n com.abrendan.webthings/.HomeActivity
  tap 'webThings ▾'
  tap 'Settings'
  screen
  if [[ $flavor == lite ]]; then locate 'FOSS Lite Edition'; else locate 'Play Store Edition'; fi
  tap 'Launcher mode'
  screen
  locate 'Normal'
  locate 'Root'
  if grep -Fq 'Root+' /tmp/screen.xml; then exit 1; fi
  tap 'Done'
done

# One pull from the physical edge opens SystemUI, not just the status bar.
adb shell input swipe 320 1 320 640 410
adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp|mStatusBarHeight" || true
screen
grep -Eq 'com.android.systemui:id/(notification_stack_scroller|quick_settings_panel|qs_frame|notification_panel|qs_header|qs_container)' /tmp/screen.xml
adb shell cmd statusbar collapse
sleep 3
echo 'Shade verified with webOS bar'
# The Android bar option must apply in place and keep the one-pull shade.
tap 'webThings ▾'
tap 'Settings'
tap 'Status bar'
sleep 2
screen
if ! locate 'Status bar'; then
  adb shell input swipe 380 510 380 230 410
  screen
fi
locate 'Status bar'
grep -Fq 'text="Android"' /tmp/screen.xml
tap 'Done'
screen
locate 'Search apps'
adb shell input swipe 320 1 320 640 410
adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp|mStatusBarHeight" || true
screen
grep -Eq 'com.android.systemui:id/(notification_stack_scroller|quick_settings_panel|qs_frame|notification_panel|qs_header|qs_container)' /tmp/screen.xml
adb shell cmd statusbar collapse
sleep 3
echo 'Shade verified with Android bar'
tap 'webThings ▾'
tap 'Settings'
tap 'Status bar'
sleep 2
tap 'Done'
screen
if grep -Fq 'Search apps' /tmp/screen.xml; then exit 1; fi
# A pull starting on the launcher bar, below the screen edge, also works.
adb shell input swipe 360 30 360 500 300
screen
grep -Eq 'com.android.systemui:id/(notification_stack_scroller|quick_settings_panel|qs_frame|notification_panel|qs_header|qs_container)' /tmp/screen.xml
adb shell cmd statusbar collapse
sleep 3
echo 'Shade verified from launcher bar'
# Choose a single shortcut and preserve the selection across window sizes.
adb shell wm size 1600x1440
sleep 3
tap 'webThings ▾'
tap 'Settings'
tap 'Home screen'
screen
locate 'App grid'
tap 'Grid columns'
tap '4 columns'
tap 'Choose home apps'
tap 'Clear selection'
tap 'Clock'
tap 'Done'
for shape in 1600x1440 720x1440 1440x1800 720x720; do
  adb shell wm size "$shape"
  sleep 3
  screen
  locate 'Clock'
  locate 'Toggle launcher'
  if locate 'Calendar' | grep -q . && grep -Fq 'text="Calendar"' /tmp/screen.xml; then exit 1;fi
  if [[ $shape == 720* ]]; then
    if locate 'Just type'; then exit 1;fi
  else
    locate 'Just type'
  fi
  echo "Home shortcut verified at $shape"
done

# Free placement: any cell, another page, and the Remove strip.
adb shell wm size 720x720
sleep 3
shots=shots; mkdir -p "$shots"
shot() { sleep 1; adb exec-out screencap -p > "$shots/$1.png"; }
saved() { adb shell run-as com.abrendan.webthings cat shared_prefs/home.xml | grep -F "name=\"$1\""; }
screen
read -r x y <<< "$(locate 'Clock')"
adb shell input draganddrop "$x" "$y" 450 "$y" 1500
sleep 1
saved gridApps | grep -E '>-\|-\|com\.[^|]*clock[^|]*<'
echo 'Icon moved to a free cell'
screen
read -r x y <<< "$(locate 'Clock')"
((x > 360 && x < 540))
adb shell input motionevent DOWN "$x" "$y"
sleep 1
adb shell input motionevent MOVE 560 "$y"
adb shell input motionevent MOVE 712 "$y"
sleep 2
adb shell input motionevent MOVE 270 "$y"
shot grid-drag
adb shell input motionevent UP 270 "$y"
sleep 1
saved gridApps | grep -E '>(-\|){8,}com\.[^|]*clock'
echo 'Icon moved to a new page'
screen
read -r x y <<< "$(locate 'Clock')"
adb shell input draganddrop "$x" "$y" 360 90 1500
sleep 1
screen
locate 'Choose home apps'
echo 'Icon removed from Home'
# The default app list scrolls continuously and closes only from its top.
tap 'webThings ▾'
tap 'Settings'
tap 'Home screen'
tap 'Done'
shot home-square
# Check the drawer against the emulator's built-in Clock without opening an app.
tap 'Toggle launcher'
tap 'Downloaded'
screen
if grep -Fq 'text="Clock"' /tmp/screen.xml; then exit 1; fi
tap 'System'
screen
locate 'Clock'
shot system-apps
tap 'Filter apps'
sleep 2
adb shell input text clock
sleep 1
adb shell input keyevent BACK
screen
locate 'Clock'
if grep -Fq 'text="Camera"' /tmp/screen.xml; then exit 1; fi
shot filtered
tap 'Clear search'
screen
locate 'Camera'
tap 'Drawer settings'
screen
locate 'Settings'
tap 'Done'
tap 'Close launcher'
echo 'Drawer categories, search, clear and settings verified'
adb shell wm size 540x540
sleep 3
tap 'Toggle launcher'
shot list-top
screen
cp /tmp/screen.xml /tmp/list-top.xml
adb shell input swipe 270 330 270 130 200
adb shell input swipe 270 330 270 130 200
sleep 2
shot list-scrolled
screen
locate 'Launcher ▾'
if cmp -s /tmp/screen.xml /tmp/list-top.xml; then exit 1; fi
adb shell input swipe 270 200 270 300 300
sleep 1
screen
locate 'Launcher ▾'
for n in 1 2 3 4 5 6; do adb shell input swipe 270 180 270 375 80; done
sleep 1
screen
locate 'webThings ▾'
echo 'Continuous list verified'
# Three swipes during a slowed page animation must advance three pages.
tap 'webThings ▾'
tap 'Settings'
tap 'App list'
tap 'Done'
tap 'Toggle launcher'
screen
grep -Fq 'text="┃ │ │ │' /tmp/screen.xml
adb shell settings put global animator_duration_scale 10
sleep 1
adb shell 'input swipe 450 250 90 250 60; input swipe 450 250 90 250 60; input swipe 450 250 90 250 60'
sleep 5
adb shell settings put global animator_duration_scale 0
screen
grep -E 'text="│ │ │ ┃|text="4 / ' /tmp/screen.xml
echo 'Rapid paging verified'
adb shell input keyevent BACK
# Status icons keep their shape on every bar height.
for shape in "1080x2400 420" "1600x2560 320" "720x720 320"; do
  set -- $shape
  adb shell wm size "$1"
  adb shell wm density "$2"
  sleep 4
  adb shell am start -W -n com.abrendan.webthings/.HomeActivity
  shot "status-$1"
done
