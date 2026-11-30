#!/usr/bin/env bash
# Uygulamayı kurar, demo modunda ekranlar arasında gezer; çökme olursa logu GitHub hatası olarak basar.
set -u
APK=android/app/build/outputs/apk/release/app-release.apk
PKG=com.yerel.forum
adb install -r "$APK"
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 10

# Ekrandaki bir yazıya dokun (Compose metinleri uiautomator dökümünde görünür)
tap_text() {
  local which="${2:-first}"
  local out
  out=$(adb shell uiautomator dump /sdcard/ui.xml 2>&1)
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 || adb exec-out cat /sdcard/ui.xml > /tmp/ui.xml
  if [ ! -s /tmp/ui.xml ] || ! grep -q "text=" /tmp/ui.xml; then
    echo "::warning::uiautomator dökümü boş: $out"
  fi
  local b
  b=$(python3 - "$1" "$which" <<'EOF'
import re, sys
t, which = sys.argv[1], sys.argv[2]
hits = []
xml = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', xml):
    n = m.group(0)
    if f'text="{t}"' in n or f'content-desc="{t}"' in n:
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if hits:
    x, y = hits[-1] if which == "last" else hits[0]
    print(x, y)
EOF
)
  if [ -n "$b" ]; then echo "dokun: $1 ($b)"; adb shell input tap $b; sleep 3
  else echo "::warning::bulunamadı: $1 | xml=$(wc -c < /tmp/ui.xml) bayt, eşleşme=$(grep -c "text=\"$1\"" /tmp/ui.xml) | py=$(python3 --version 2>&1)"; fi
}
type_text() { adb shell input text "$1"; sleep 1; }
back() { adb shell input keyevent 4; sleep 2; }

# Tanı: ilk ekrandaki metinlerden birkaçı
adb shell uiautomator dump /sdcard/ui.xml; adb pull /sdcard/ui.xml /tmp/ui.xml
echo "::notice title=DUMP::$(grep -o 'text="[^"]*"' /tmp/ui.xml | grep -v 'text=""' | head -15 | tr '\n' ' ')"

tap_text "Sohbet"
tap_text "Kendinizi tanıtın"
adb shell input swipe 540 1600 540 400 300; sleep 2
back; back
tap_text "Donanım & Yazılım"
back
tap_text "Giriş Yap"
tap_text "Kullanıcı adı"; type_text "testci"
tap_text "Şifre"; type_text "123456"
adb shell input keyevent 4; sleep 1   # klavyeyi kapat
tap_text "Giriş Yap" last
sleep 2
tap_text "Sohbet"
tap_text "Kendinizi tanıtın"
tap_text "Ayarlar"
back
tap_text "👥 Üye Listesi"
back
tap_text "Ayarlar"
tap_text "Gece Asidi"
tap_text "Klasik MyBB"
back

CRASH=$(adb logcat -d -b crash)
RUNNING=$(adb shell pidof $PKG || true)
if [ -n "$CRASH" ]; then
  MSG=$(echo "$CRASH" | head -40 | sed ':a;N;$!ba;s/%/%25/g;s/\r/%0D/g;s/\n/%0A/g')
  echo "::error title=CRASH::$MSG"
  exit 1
fi
if [ -z "$RUNNING" ]; then echo "::error title=CRASH::Uygulama çalışmıyor ama crash logu yok"; exit 1; fi
echo "::notice title=OK::Uygulama gezildi ve çökmedi"
