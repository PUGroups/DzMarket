#!/usr/bin/env bash
# يثبّت التطبيق على المحاكي، يشغّل DeviceTest، ويطبع النتائج والصور المصغّرة في السجل.
mkdir -p out
adb logcat -G 8M; adb logcat -c
# نوافذ «System UI لا يستجيب» من المحاكي البطيء تغطي الصور
adb shell settings put global hide_error_dialogs 1
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.dz.market.test/androidx.test.runner.AndroidJUnitRunner | tee out/result.txt
# خدمات Google في المحاكي تموت أحياناً فيغلق أندرويد كل تطبيق متصل بها: نعيد مرة واحدة لهذا السبب وحده
if ! grep -q "^OK (" out/result.txt && adb shell dumpsys activity exit-info com.dz.market | grep -q "DEPENDENCY DIED"; then
  echo "DZTEST RETRY emulator Google services died"; adb shell pm clear com.dz.market; adb install -r -g app/build/outputs/apk/debug/app-debug.apk; sleep 20; adb logcat -c
  adb shell am instrument -w com.dz.market.test/androidx.test.runner.AndroidJUnitRunner | tee out/result.txt
fi
adb logcat -d -s DZTEST:* | tee out/live.txt
adb logcat -d AndroidRuntime:E '*:S' | tail -60 | tee out/crash.txt
adb logcat -d | grep -iE 'com.dz.market.* (has died|exited)|Killing .*com.dz.market|Render process|lowmemorykiller.*(dz.market|webview)|Fatal signal|ANR in com.dz' | tail -25 | sed 's/^/CRASHINFO /'
# سبب الإغلاق كما يسجله أندرويد نفسه، ومقتطف السجل حول لحظته
adb shell dumpsys activity exit-info com.dz.market | grep -E "timestamp|reason|description|pss|rss" | head -24 | sed 's/^/EXITINFO /'
if ! grep -q "^OK (" out/result.txt; then
  adb logcat -d > out/full.txt; L=$(grep -nE "Process com.dz.market .* has died" out/full.txt | head -1 | cut -d: -f1)
  [ -n "$L" ] && head -n "$L" out/full.txt | tail -400 | grep -iE "lmkd|lowmem|kill|libc|DEBUG|tombstone|art|WebView|chromium|OutOfMemory|died" | tail -40 | cut -c1-220 | sed 's/^/AROUND /'
  grep -E "MonitoringInstr|FATAL EXCEPTION|AndroidRuntime" out/full.txt | grep -vE "Lifecycle|Activities that are still|Unstopped" | head -60 | cut -c1-260 | sed 's/^/TRACE /'
  adb shell cat /proc/meminfo | head -3 | sed 's/^/MEM /'
fi
adb exec-out run-as com.dz.market tar cf - files/shots > out/shots.tar
tar xf out/shots.tar -C out || true
# زمن الفتح البارد على المحاكي (نسخة debug، فالهاتف الحقيقي أسرع عادة)
for n in 1 2 3; do adb shell am force-stop com.dz.market; sleep 2; echo "DZTEST PERF start $(adb shell am start -W -n com.dz.market/.MainActivity | grep TotalTime)"; sleep 4; done
# نسخة release المصغّرة: تُفتح وتجمع البيانات فعلاً؟ (التصغير قد يحذف كوداً لازماً)
adb uninstall com.dz.market > /dev/null; adb logcat -c; adb install -g release-test.apk
adb shell am start -W -n com.dz.market/.MainActivity | grep TotalTime | sed 's/^/DZTEST RELEASE /'; sleep 75
PIDR=$(adb shell pidof com.dz.market); echo "DZTEST RELEASE pid=$PIDR"
[ -n "$PIDR" ] && ! adb logcat -d | grep -q "FATAL EXCEPTION" && echo ok > out/release_ok
adb logcat -d AndroidRuntime:E '*:S' | tail -30 | sed 's/^/DZTEST RELEASE /'
adb exec-out screencap -p > out/files/shots/99_release.png
sudo apt-get install -y -q imagemagick > /dev/null
i=0
ls out/files/shots/[0-9][0-9]_*.png | grep -v 00_pdf | sort | xargs -n 6 | while read -r set; do
  i=$((i+1)); montage $set -tile 6x1 -geometry 360x+6+6 -quality 62 out/sheet$i.jpg
  echo "BEGIN_IMG sheet$i"; base64 -w 4000 out/sheet$i.jpg; echo "END_IMG"
done
convert out/files/shots/00_pdf.png -resize 1300x -quality 65 out/pdf.jpg && { echo "BEGIN_IMG pdf"; base64 -w 4000 out/pdf.jpg; echo "END_IMG"; }
grep -q "^OK (" out/result.txt && [ -f out/release_ok ]
