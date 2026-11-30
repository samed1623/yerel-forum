# Yerel Forum — Android uygulaması + sunucu

```
yerel-forum/
├── server/     → Forum sunucusu (Node.js, ek paket yok) + tarayıcı arayüzü
└── android/    → Android uygulaması (Kotlin + Jetpack Compose + Material 3)
```

## 1) Sunucuyu çalıştır
Bilgisayarda (Node.js 18+ kurulu olmalı):
```bash
cd server
node server.js
# isteğe bağlı: PORT=8080 FORUM_NAME="Okul Forumu" node server.js
```
Terminal yerel ağ adresini yazar, ör. `http://192.168.1.20:3000`.
Tarayıcıdan bu adrese girince forum web olarak da açılır. Veriler `server/data.json` dosyasına kaydedilir.

> Telefon ile bilgisayar **aynı Wi-Fi'da** olmalı. Windows güvenlik duvarı sorarsa Node'a izin ver.

## 2) Uygulamayı derle
1. Android Studio'yu aç → **Open** → `android` klasörünü seç.
2. Gradle senkronizasyonu bitince telefonu bağla (USB hata ayıklama açık) → ▶ **Run**.
3. APK almak için: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.

## 3) Domain / adresi gir
Uygulama ilk açılışta **Ayarlar** ekranına düşer:
- **Domain veya IP:** `192.168.1.20:3000` · `forum.benimsite.com` · emülatörde `10.0.2.2:3000`
- **HTTPS kullan:** Sadece sertifikalı gerçek domainlerde aç.
- **Takma ad:** Mesajlarda görünen isim.
- **Kaydet ve bağlan** → sunucu adı ve konu sayısı görünürse tamam.

Adres istendiği zaman sağ üstteki ⚙ ile değiştirilebilir; uygulama yeni sunucuya anında geçer.

## Tasarım
Standart Material 3 görüntüsünden bilerek farklı "Gece Asidi" teması:
koyu zemin, asit yeşili vurgu, çapraz köşeleri yuvarlak "yaprak" kartlar, dev sıkışık başlıklar,
monospace etiketler, kategori renkli şeritler. Android 12+ cihazlarda ayarlardan **Material You**
(duvar kağıdı renkleri) açılabilir.

## API (başka istemci yazmak istersen)
| Metot | Yol | Gövde |
|---|---|---|
| GET | `/api/info` | – |
| GET | `/api/categories` | – |
| GET | `/api/threads?category=ID` | – |
| GET | `/api/threads/:id` | – |
| POST | `/api/threads` | `{title, body, author, categoryId}` |
| POST | `/api/threads/:id/posts` | `{body, author}` |

## Notlar
- Bu bir örnek: kullanıcı girişi/şifre yok, herkes takma adla yazar. İnternete açacaksan önce
  giriş sistemi ve spam koruması eklemek gerekir.
- Kategoriler `server.js` içindeki `seed()` fonksiyonunda; `data.json`'u silip yeniden başlatınca sıfırlanır.
