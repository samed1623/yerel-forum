#!/usr/bin/env bash
# Tasarım kontrolü için ekran görüntüleri (demo modu). shots/ klasörüne PNG yazar.
set -u
PKG=com.yerel.forum
mkdir -p shots
read W H < <(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | tr 'x' ' ')
shot() { sleep 3; adb exec-out screencap -p > "shots/$1.png"; echo "çekildi: $1"; }
up() { adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 300; sleep 1; }
# metni bul (gerekirse aşağı kaydırarak) ve dokun
tap() {
  for i in 1 2 3 4 5 6; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    if python3 - "$1" <<'PY'
import re,sys,html,subprocess
t=sys.argv[1]; x=open('/tmp/ui.xml',encoding='utf-8').read()
for n in re.findall(r'<node [^>]*>', x):
    n2=html.unescape(n)
    if f'text="{t}"' in n2 or f'content-desc="{t}"' in n2:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n2)
        if b:
            a=list(map(int,b.groups())); subprocess.run(['adb','shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2)]); sys.exit(0)
sys.exit(1)
PY
    then sleep 3; return 0; fi
    up
  done
  echo "bulunamadı: $1"; return 1
}
start() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6; }
start; shot 01-ana-sayfa
up; up; shot 02-ana-sayfa-forumlar
tap "Menü"; shot 03-menu
start; tap "Sohbet" && shot 04-forum
tap "Bu akşam ne izliyorsunuz?" && shot 05-konu
up; shot 06-konu-asagi
start; tap "Ayarlar" && shot 07-ayarlar
tap "Koyu tema" && { start; shot 08-acik-tema; tap "Sohbet" && tap "Bu akşam ne izliyorsunuz?" && shot 09-acik-konu; start; tap "Ayarlar" && tap "Koyu tema"; }
start; tap "Menü" && tap "Üyeler" && shot 10-uyeler && tap "mert" && shot 11-profil
