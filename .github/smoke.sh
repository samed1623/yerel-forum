#!/usr/bin/env bash
# Uygulamayı kurar, demo modunda ekranlar arasında gezer; çökme olursa logu GitHub hatası olarak basar.
set -u
APK=android/app/build/outputs/apk/release/app-release.apk
PKG=com.yerel.forum
adb install -r "$APK"
# Animasyonlar uiautomator'ın "boşta" beklemesini bozmasın
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb logcat -c
# Uygulama varsayılan olarak forumfena.com'a bağlanır; test gerçek foruma yazmasın diye demo moduna al
adb shell am start -W -n $PKG/.MainActivity --ez demo true
sleep 4
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity
sleep 10
VISITED=""
read W H < <(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | tr 'x' ' ')
echo "ekran: ${W}x${H}"
swipe_up() { adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 300; sleep 1; }
# Klavye açıksa kapat (açık değilse geri tuşuna basmaz → ekrandan çıkmaz)
hide_kb() { if adb shell dumpsys input_method | grep -q 'mInputShown=true'; then adb shell input keyevent 4; sleep 1; fi; }

dump() {
  local i out
  rm -f /tmp/ui.xml
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  for i in 1 2 3 4; do
    out=$(adb shell uiautomator dump /sdcard/ui.xml 2>&1)
    echo "$out" | grep -q "dumped to" && break
    echo "dump denemesi $i: $out"; sleep 2
  done
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 || echo '<hierarchy/>' > /tmp/ui.xml
}

# Yazıyı (text ya da content-desc) bul; yoksa aşağı kaydırıp tekrar dene. Bulursa dokunur ve 0 döner.
tap_text() {
  local which="${2:-first}" b try
  for try in 1 2 3 4; do
    dump
    b=$(python3 - "$1" "$which" <<'EOF'
import re, sys, html
t, which = sys.argv[1], sys.argv[2]
xml = open('/tmp/ui.xml', encoding='utf-8').read()
hits = []
for m in re.finditer(r'<node [^>]*>', xml):
    n = html.unescape(m.group(0))      # emojiler dökümde &#128101; olarak gelir
    if f'text="{t}"' in n or f'content-desc="{t}"' in n or (which == "prefix" and f'text="{t}' in n):
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if hits:
    x, y = hits[-1] if which == "last" else hits[0]
    print(x, y)
EOF
)
    if [ -n "$b" ]; then
      echo "dokun: $1 ($b)"; adb shell input tap $b; sleep 3
      VISITED="$VISITED · $1"; return 0
    fi
    swipe_up
  done
  echo "::warning::bulunamadı: $1 (ekranda: $(grep -o 'text="[^"]*"' /tmp/ui.xml | grep -v 'text=""' | sed -n '7,30p' | tr '\n' ' '))"
  return 1
}
type_text() { adb shell input text "$1"; sleep 1; }
back() { adb shell input keyevent 4; sleep 2; }
# Alt çubuktaki "Menü" sayfasından bir bağlantı aç
menu_item() { tap_text "Menü" && tap_text "$1"; }
# Giriş ekranını açıp giriş yapar; ekran açılmadıysa bir kez daha dener
login_as() {
  local i
  for i in 1 2 3; do
    adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 2
    tap_text "Giriş Yap" || continue
    dump; grep -q 'text="Kullanıcı adı"' /tmp/ui.xml || { echo "giriş ekranı açılmadı, tekrar"; continue; }
    tap_text "Kullanıcı adı" && type_text "$1"; hide_kb
    tap_text "Şifre" && type_text "123456"; hide_kb
    tap_text "Giriş Yap" last; sleep 3
    return 0
  done
  return 1
}
front() { adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 2; }

# Forum → konu
if tap_text "Sohbet"; then tap_text "Kendinizi tanıtın" && back; back; fi
front
menu_item "👥 Üyeler" && back
front
tap_text "Ara" && back
front
# Giriş (demo: her ad/şifre kabul)
if tap_text "Giriş Yap"; then
  tap_text "Kullanıcı adı" && type_text "testci"
  hide_kb
  tap_text "Şifre" && type_text "123456"
  hide_kb
  tap_text "Giriş Yap" last
  sleep 2
fi
front
# Anket: oy ver
if tap_text "Sohbet"; then
  if tap_text "Bu akşam ne izliyorsunuz?"; then tap_text "Bilim kurgu" && tap_text "Oy Ver"; sleep 2; back; fi
  back
fi
front
# Konuya yanıt → demo otomatik yanıt → bildirim
if tap_text "Sohbet"; then
  if tap_text "Kendinizi tanıtın"; then
    tap_text "Mesajını yaz… (MyCode / BBCode kullanabilirsin)" && type_text "Merhaba%sben%stestci" && hide_kb
    tap_text "Yanıtı Gönder"; sleep 3; back
  fi
  back
fi
front
tap_text "Bildirimler" && { tap_text "Takip ettiğim konular" && back; back; }
front
# Özel mesajlar (demo hoş geldin mesajı)
if tap_text "Mesajlar"; then tap_text "Hoş geldin testci! 👋" && back; back; fi
front
# Parti 1: profil → arkadaş ekle → engelle → tüm mesajları; KP sekmeleri
if menu_item "👥 Üyeler"; then
  if tap_text "mert"; then
    tap_text "👥 Arkadaş ekle"; sleep 1
    tap_text "🚫 Engelle"; sleep 1
    tap_text "Tüm mesajları" && back
    back
  fi
  back
fi
front
if menu_item "⚙ Kontrol Paneli (KP)"; then
  tap_text "Hesap"; tap_text "Listeler"; tap_text "Tercihler"; tap_text "Profil"
  back
fi
front
# Parti 2: yeni/bugün, bildir, çoklu alıntı, gelişmiş arama, taslaklar
tap_text "Yeni" && back
front
menu_item "📅 Bugünün Mesajları" && back
front
if tap_text "Duyurular"; then
  if tap_text "Mobil uygulamamız yayında! 📱"; then
    tap_text "+❝"; sleep 1
    if tap_text "⚑ Bildir"; then tap_text "• Spam / reklam"; tap_text "Bildir" last; sleep 2; fi
    back
  fi
  back
fi
front
if tap_text "Ara"; then tap_text "▼ Gelişmiş arama"; tap_text "Son 1 hafta"; back; fi
front
if menu_item "⚙ Kontrol Paneli (KP)"; then tap_text "💾 Taslaklarım" && back; back; fi
front
if tap_text "Ayarlar"; then back; fi
front
# Parti 3: ÖM klasörleri/okundu bilgisi, yönetici olarak moderatör paneli, taşı, toplu, uyarı
if tap_text "Mesajlar"; then
  if tap_text "📁 Klasörler"; then tap_text "Yeni klasör adı" && type_text "Arsiv"; hide_kb; tap_text "+ Klasör ekle"; sleep 2; tap_text "Kapat"; fi
  if tap_text "✉ Yeni Mesaj"; then
    tap_text "Alıcılar (virgülle ayır, en fazla 5)" && type_text "mert,ece"; hide_kb
    tap_text "Mesajın…" && type_text "Toplanti%syarin"; hide_kb
    tap_text "Okundu bilgisi iste"; tap_text "Mesajı Gönder"; sleep 3
  fi
  tap_text "📤 Gönderilmiş"; tap_text "🗑 Çöp Kutusu"; back
fi
front
menu_item "🚪 Çıkış"; sleep 3
login_as admin
front
if menu_item "⚙ Kontrol Paneli (KP)"; then
  if tap_text "🛡 Moderatör Paneli"; then
    tap_text "Raporlar (1)" && tap_text "✓ Kapat"
    tap_text "Onay Kuyruğu (1)" && tap_text "✓ Onayla"
    tap_text "Silinenler (1)" && tap_text "↺ Geri al"
    tap_text "Kayıtlar"
    back
  fi
  back
fi
front
if tap_text "Sohbet"; then
  if tap_text "☑ Toplu moderasyon"; then tap_text "Bu akşam ne izliyorsunuz?"; tap_text "🔒 Kilitle"; sleep 2; fi
  if tap_text "Kendinizi tanıtın"; then
    if tap_text "➜ Taşı"; then tap_text "Eğlence › Oyunlar"; sleep 3; fi
    tap_text "✂ Böl" && tap_text "Vazgeç"
    back
  fi
  back
fi
front
if menu_item "👥 Üyeler"; then
  if tap_text "kaan"; then
    if tap_text "⚠ Uyar"; then tap_text "• Spam / reklam (2 puan)"; tap_text "Uyar" last; sleep 2; fi
    back
  fi
  back
fi

front
# Parti 4: yönetim paneli (yönetici olarak)
if menu_item "⚙ Kontrol Paneli (KP)"; then
  if tap_text "⚙ Yönetim Paneli"; then
    tap_text "Forumlar"
    if tap_text "+ Forum"; then tap_text "Ad" && type_text "Test%sForumu"; hide_kb; tap_text "Kaydet"; sleep 2; fi
    tap_text "Gruplar"
    tap_text "Duyurular"
    if tap_text "📢 Yeni duyuru"; then
      tap_text "Başlık" && type_text "Deneme%sduyurusu"; hide_kb
      tap_text "Metin (BBCode kullanılabilir)" && type_text "Merhaba"; hide_kb
      tap_text "Yayınla"; sleep 2
    fi
    tap_text "Kelime Filtresi"
    tap_text "Genel"
    back
  fi
  back
fi
front
if menu_item "👥 Üyeler"; then
  if tap_text "mert"; then
    if tap_text "👑 Grubu değiştir (Üye)"; then tap_text "Moderatör"; sleep 2; fi
    back
  fi
  back
fi
front
tap_text "Deneme duyurusu" && back

front
# Parti 5: portal, takvim (+ etkinlik), forum ekibi, kimler çevrimiçi
menu_item "📰 Portal" && { tap_text "Devamı ve yorumlar ›" && back; back; }
front
if menu_item "📆 Takvim"; then
  tap_text "Sonraki ›"; tap_text "‹ Önceki"
  if tap_text "+ Etkinlik ekle"; then tap_text "Etkinlik adı" && type_text "Test%setkinligi"; hide_kb; tap_text "Kaydet"; sleep 2; fi
  tap_text "Test etkinligi" && back
  back
fi
front
menu_item "👮 Forum Ekibi" && back
front
tap_text "Kimler Çevrimiçi ›" && back

front
# Forum FENA: alt menü ve lider tablosu
tap_text "Menü" && { tap_text "🏆 Lider Tablosu" && { tap_text "En yüksek itibar"; back; } || back; }
front

CRASH=$(adb logcat -d -b crash)
RUNNING=$(adb shell pidof $PKG || true)
if [ -n "$CRASH" ]; then
  MSG=$(echo "$CRASH" | head -40 | sed ':a;N;$!ba;s/%/%25/g;s/\r/%0D/g;s/\n/%0A/g')
  echo "::error title=CRASH::$MSG"
  exit 1
fi
if [ -z "$RUNNING" ]; then echo "::error title=CRASH::Uygulama çalışmıyor ama crash logu yok"; exit 1; fi
echo "::notice title=OK::Çökme yok. Gezilen:$VISITED"

