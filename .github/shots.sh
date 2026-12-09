#!/usr/bin/env bash
# Tasarım kontrolü için ekran görüntüleri (demo modu). shots/ klasörüne PNG yazar.
set -u
PKG=com.yerel.forum
mkdir -p shots
shot() { sleep 3; adb exec-out screencap -p > "shots/$1.png"; echo "çekildi: $1"; }
tap_xy_text() {  # metne dokun (ilk eşleşme)
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re,sys,html,subprocess
t=sys.argv[1]; x=open('/tmp/ui.xml',encoding='utf-8').read()
for n in re.findall(r'<node [^>]*>', x):
    n2=html.unescape(n)
    if f'text="{t}"' in n2 or f'content-desc="{t}"' in n2:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n2)
        if b:
            a=list(map(int,b.groups())); subprocess.run(['adb','shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2)]); break
PY
}
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6
shot 01-ana-sayfa
adb shell input swipe 500 1600 500 600 300; shot 02-ana-sayfa-asagi
tap_xy_text "Menü"; shot 03-menu
adb shell input keyevent 4; sleep 1
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 5
tap_xy_text "Sohbet"; shot 04-forum
tap_xy_text "Kendinizi tanıtın"; shot 05-konu
adb shell input swipe 500 1600 500 600 300; shot 06-konu-asagi
adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
tap_xy_text "Ayarlar"; shot 07-ayarlar
tap_xy_text "Koyu tema"; sleep 2; adb shell input keyevent 4; sleep 2; shot 08-acik-tema
