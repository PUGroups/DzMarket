#!/usr/bin/env bash
# يثبّت التطبيق على المحاكي، يشغّل DeviceTest، ويطبع النتائج والصور المصغّرة في السجل.
mkdir -p out
adb logcat -G 8M; adb logcat -c
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.dz.market.test/androidx.test.runner.AndroidJUnitRunner | tee out/result.txt
adb logcat -d -s DZTEST:* | tee out/live.txt
adb logcat -d AndroidRuntime:E '*:S' | tail -60 | tee out/crash.txt
adb exec-out run-as com.dz.market tar cf - files/shots > out/shots.tar
tar xf out/shots.tar -C out || true
# زمن الفتح البارد وسلاسة الرسم على المحاكي (نسخة debug، فالهاتف الحقيقي أسرع عادة)
for n in 1 2 3; do adb shell am force-stop com.dz.market; sleep 2; echo "DZTEST PERF start $(adb shell am start -W -n com.dz.market/.MainActivity | grep TotalTime)"; sleep 4; done
adb shell dumpsys gfxinfo com.dz.market | grep -E "Total frames|Janky frames:|90th percentile:" | sed 's/^/DZTEST PERF /'
sudo apt-get install -y -q imagemagick > /dev/null
i=0
ls out/files/shots/[0-9][0-9]_*.png | grep -v 00_pdf | sort | xargs -n 6 | while read -r set; do
  i=$((i+1)); montage $set -tile 6x1 -geometry 360x+6+6 -quality 62 out/sheet$i.jpg
  echo "BEGIN_IMG sheet$i"; base64 -w 4000 out/sheet$i.jpg; echo "END_IMG"
done
convert out/files/shots/00_pdf.png -resize 1300x -quality 65 out/pdf.jpg && { echo "BEGIN_IMG pdf"; base64 -w 4000 out/pdf.jpg; echo "END_IMG"; }
grep -q "^OK (" out/result.txt
