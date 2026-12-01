# forumfena.com — MyBB + Yerel Forum uygulaması kurulumu

## 1. MyBB'yi kur (Hostinger)
1. https://mybb.com/download adresinden **MyBB 1.8** (en son 1.8.x) zip dosyasını indir.
2. Hostinger hPanel → **Veritabanları → MySQL Veritabanları**: yeni veritabanı + kullanıcı oluştur.
   Veritabanı adı, kullanıcı adı ve şifreyi bir yere not et.
3. hPanel → **Dosya Yöneticisi** → `public_html` klasörünü aç. İçindeki varsayılan `default.php` dosyasını sil.
4. MyBB zip'inin içindeki **Upload** klasörünün *içindekileri* `public_html`'e yükle
   (sonunda `public_html/index.php`, `public_html/global.php`, `public_html/install/` olmalı).
5. `inc/config.default.php` dosyasının adını `inc/config.php` yap.
6. Tarayıcıda `https://forumfena.com/install/` aç, sihirbazı izle:
   - Veritabanı sunucusu: `localhost`, 2. adımda not ettiğin bilgiler
   - Forum adresi: `https://forumfena.com`, çerez alanı: `.forumfena.com`
   - Yönetici hesabını oluştur (uygulamaya da bununla gireceksin)
7. Kurulum bitince `install` klasörünü sil (MyBB uyarır).

> hPanel → **SSL** bölümünde ücretsiz SSL'in açık olduğundan emin ol (https için gerekli).

## 2. Köprüyü yükle
`yerelforum-api.php` dosyasını `public_html` klasörüne yükle (`index.php` ile yan yana).

Kontrol: tarayıcıda `https://forumfena.com/yerelforum-api.php?r=/api/info` aç.
Forum adının geçtiği bir JSON yazısı görürsen köprü çalışıyor.

## 3. Uygulamayı bağla
Uygulama → **Ayarlar → Sunucu**: `forumfena.com` yaz, **HTTPS kullan**'ı aç, **Kaydet ve Dene**.
Köprü kendiliğinden bulunur. Sonra MyBB yönetici hesabınla giriş yap.

## Sorun olursa
- Sayfa yerine boş ekran / 500 hatası: hPanel → **Gelişmiş → PHP Yapılandırması**'nda PHP 8.1, 8.2 ya da 8.3 seçili olsun.
- Giriş yapıyorum ama "giriş yapmalısın" diyor: köprü yeni sürümde bunu kendisi çözüyor; yine olursa haber ver.
- Hata yazısının ya da ekranın görüntüsünü gönder, köprüyü düzeltip yeni sürüm çıkarırım.
