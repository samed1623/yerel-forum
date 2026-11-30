#!/usr/bin/env bash
# Uygulamayı kurar, açar, ekranlarda biraz gezinir; çökme olursa logu GitHub uyarısı olarak basar.
set -u
APK=android/app/build/outputs/apk/release/app-release.apk
adb install -r "$APK"
adb logcat -c
adb shell am start -W -n com.yerel.forum/.MainActivity
sleep 12
# Ekranın ortasına ve sağ üste (ayarlar) dokun, geri dön
adb shell input tap 540 1400; sleep 4; adb shell input keyevent 4; sleep 3
adb shell input tap 980 260; sleep 4; adb shell input keyevent 4; sleep 3
adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png screen.png || true

CRASH=$(adb logcat -d -b crash)
RUNNING=$(adb shell pidof com.yerel.forum || true)
if [ -n "$CRASH" ]; then
  # Çok satırlı mesajı annotation'a sığdır
  MSG=$(echo "$CRASH" | head -40 | sed ':a;N;$!ba;s/%/%25/g;s/\r/%0D/g;s/\n/%0A/g')
  echo "::error title=CRASH::$MSG"
  exit 1
fi
if [ -z "$RUNNING" ]; then echo "::error title=CRASH::Uygulama çalışmıyor ama crash logu yok"; exit 1; fi
echo "::notice title=OK::Uygulama açıldı ve çökmedi"
