# Yerel Forum — MyBB tarzı Android forum uygulaması

```
yerel-forum/
├── android/       → Android uygulaması (Kotlin + Jetpack Compose + Material 3)
├── server/        → Kendi forum sunucumuz (Node.js, ek paket yok) + basit web görünümü
└── mybb-bridge/   → Gerçek bir MyBB sitesine bağlanmak için tek PHP dosyası
```

Uygulama MyBB yapısını izler: **Kategori → Forum → Alt forum → Konu → Mesaj**, sabit/kilitli konular,
üye kartı (rütbe, yıldız, mesaj sayısı, katılım), grup renkleri (Yönetici kırmızı vb.), MyCode/BBCode
(kalın, link, alıntı, kod, liste, renk…), alıntılama, hızlı yanıt, giriş/kayıt, profil,
"Kimler Çevrimiçi" ve forum istatistikleri; özel mesajlar, üye listesi, kullanıcı kontrol paneli (avatar, imza),
itibar, ifadeler, arama, mesaj düzenleme/silme, moderasyon (sabitle/kilitle/sil), **anketler**, **konu takibi**,
**bildirim merkezi + telefon bildirimleri** ve **resim yükleme** (MyBB'de ek dosya olarak). Temalar: **Klasik MyBB** (varsayılan) ve **Gece Asidi**.

## Uygulamayı kur
GitHub **Releases** sayfasından `YerelForum-v1.0.<numara>.apk`'yı indir. Sonraki sürümler uygulama içinden
(Ayarlar → Güncelleme) kurulabilir (depo herkese açıksa).

Sunucu adresi girilmezse uygulama **demo modunda** sahte verilerle çalışır (giriş: herhangi bir ad + şifre).

## Seçenek 1 — Kendi sunucumuz (Node.js)
```bash
cd server
node server.js            # PORT=8080 FORUM_NAME="Okul Forumu" node server.js
```
- İlk çalıştırmada **admin şifresi terminale yazılır** (bir kez gösterilir).
- Uygulamada: Ayarlar → `192.168.1.20:3000` (terminaldeki yerel ağ adresi).
- Forumlar/kategoriler `server/data.json` içindeki `forums` listesinden düzenlenir
  (`type: "c"` kategori, `"f"` forum, `pid` üst öğe).

## Seçenek 2 — Gerçek MyBB sitesi
1. `mybb-bridge/yerelforum-api.php` dosyasını MyBB'nin kurulu olduğu klasöre (index.php'nin yanına) yükle.
2. Uygulamada: Ayarlar → `siten.com/yerelforum-api.php`, HTTPS'i aç.
3. MyBB hesabınla giriş yap. Konu/yanıtlar MyBB'nin kendi sistemiyle eklenir (izinler, sayaçlar,
   eklentiler çalışır). Yeni üye kaydı sitenin kayıt sayfasından yapılır.

> Köprü MyBB 1.8 için yazıldı; canlı siteye koymadan önce bir test kurulumunda dene.

## API
| Metot | Yol | Not |
|---|---|---|
| GET | `/api/info` | forum adı, yazılım |
| GET | `/api/index` | kategoriler, forumlar, istatistik, çevrimiçi |
| GET | `/api/forum/:fid?page=` | alt forumlar + konular |
| GET | `/api/thread/:tid?page=` | mesajlar + yazar bilgisi |
| POST | `/api/forum/:fid/newthread` | `{subject, message}` · giriş gerekir |
| POST | `/api/thread/:tid/reply` | `{message}` · giriş gerekir |
| POST | `/api/login` · `/api/register` | `{username, password[, email]}` → `{token, user}` |
| GET | `/api/user/:uid` · `/api/me` | profil |

Kimlik: `Authorization: Bearer <token>`. MyBB köprüsünde yollar `?r=/api/...` olarak verilir.

## Testler
`cd server && node --test` — kayıt/giriş, izinler, anket kuralları, abonelik, bildirimler, düzenleme yetkileri,
moderasyon, resim yükleme (sahte dosya reddi dahil). GitHub'da her gönderimde otomatik çalışır.

## Derleme
Her `main` gönderiminde GitHub Actions APK'yı derler, Releases'a koyar ve uygulamayı
Android 9/14/15 emülatörlerinde gezerek çökme testi yapar. İmza anahtarı GitHub Secrets'tadır
(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`).
