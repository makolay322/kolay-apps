<p align="center"><img src="docs/assets/banner.svg" alt="Kolay Portal" width="100%"></p>

<p align="center">
  <a href="https://github.com/makolay322/Kolay-Portal/releases/latest"><img alt="Son sürüm" src="https://img.shields.io/github/v/release/makolay322/Kolay-Portal?label=son%20s%C3%BCr%C3%BCm&color=D97757"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Bağımlılıksız" src="https://img.shields.io/badge/ba%C4%9F%C4%B1ml%C4%B1l%C4%B1k-yok-B6A4FF">
  <img alt="Güncelleme imzalı" src="https://img.shields.io/badge/g%C3%BCncelleme-ECDSA%20imzal%C4%B1-4C6FD9">
</p>

<p align="center">
  <a href="#-sekmeler">Sekmeler</a> ·
  <a href="#-kurulum">Kurulum</a> ·
  <a href="#%EF%B8%8F-nasıl-çalışır">Nasıl çalışır</a> ·
  <a href="#-güvenlik">Güvenlik</a> ·
  <a href="#-derleme-ve-test">Derleme</a>
</p>

> **Portal**, kişisel ev sunucusu araçlarını (yerel haber servisi, ntfy bildirim akışı, ev cihazları, yönetim paneli, uzak web portalı ve isteğe bağlı notlar/beyin katmanı) tek bir Android kabuğunda toplar.
> Adresler ve anahtarlar **uygulamaya gömülmez**; telefondaki **Android Keystore (AES-256-GCM)** içinde saklanır. Açılışta ve arka planda GitHub Releases üzerinden **ECDSA P-256 imzalı** sürümlerle kendini günceller.

<p align="center"><a href="https://github.com/makolay322/Kolay-Portal/releases/latest"><b>⬇ Portal.apk'yı indir</b></a></p>

## ✨ Sekmeler

| Sekme / Katman | İşlev |
|---|---|
| **Haber** | Kendi haber API'nizden (`/api/items`, Bearer token) sayfalama ve aşağı çekerek yenileme desteğiyle haber akışı. |
| **Bildirim** | Sürekli ntfy JSON akış aboneliği (`ForegroundService`), SQLite geçmişi (1500 kayıt), öncelik vurgusu ve okunmamış rozeti. |
| **Ev** | Yapılandırılan panel adresinin `/ev?app=1` ev kontrol görünümü ve paralel bağlantı seçimi. |
| **Sunucu** | Yapılandırılan yerel/Tailscale sunucu adaylarını paralel deneyerek en hızlısını açan tam web paneli. |
| **Portal** | Uzak HTTPS portal (ve isteğe bağlı ikinci Desk kısayolu) görünümü; dosya ve `blob:` indirmelerini destekler. |
| **Açılış katmanı** | İsteğe bağlı olarak Ayarlar'dan tanımlanan kişisel bilgi tabanı / notlar adresi ilk açılışta üst katmanda açılır. |

### Üç Tema
Ayarlar'dan **Takımyıldız**, **Sıcak gece** ve **Kağıt atlas** temaları seçilebilir; seçilen tema `tema` çerezi olarak yapılandırılan WebView adreslerine de aktarılır.

## 📲 Kurulum

1. [Releases](https://github.com/makolay322/Kolay-Portal/releases/latest) sayfasından **`Portal.apk`** dosyasını indirip kurun.
2. İlk açılışta **Ayarlar** ekranı açılır; kendi sunucu adreslerinizi, ntfy konularınızı ve varsa token/parolalarınızı girip **Kaydet**'e dokunun:
   - Birden çok aday adres (ör. yerel IP, Tailscale IP, HTTPS) virgülle yazılabilir; uygulama açılışta ve ağ değişince en hızlı erişileni otomatik seçer.
3. Yeni sürümler açılışta (5 dk aralıkla) ve arka planda (6 saatte bir) GitHub Releases üzerinden denetlenir, imzası doğrulanır ve `PackageInstaller` ile kurulur.

> [!TIP]
> Tüm adresler, kullanıcı adları, parolalar ve token'lar yalnızca telefonunuzda Android Keystore AES-256-GCM ile şifreli tutulur. Bu depoda **hiçbir sunucu adresi, IP veya gizli bilgi yoktur**.

## ⚙️ Nasıl çalışır

```
 main'e push ──► GitHub Actions (release.yml) ──► Release vX: Portal.apk + manifest.json
                 testler · derle · imzala ·                  │  (SHA-256 + ECDSA P-256)
                 ECDSA güncelleme imzası                     ▼
 Telefon: açılış / 6 sa iş ──► manifest.json denetle ──► indir & doğrula ──► PackageInstaller ile kur
```

## 🔒 Güvenlik

- **Sıfır gömülü yapılandırma:** Sunucu URL'leri, ntfy konuları, cookie alanları ve dahili WebView host izinleri tamamen Ayarlar'dan girilen adreslerden dinamik türetilir.
- **Donanım destekli saklama:** Hassas alanlar `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit) ile şifrelenir; `allowBackup="false"` etkindir.
- **Doğrulanmış güncelleme:** Güncellemeler yalnızca `github.com` / `githubusercontent.com` HTTPS üzerinden indirilir; SHA-256, ECDSA P-256 imza, paket adı, sürüm ve APK sertifikası doğrulanmadan kurulmaz.

## 🛠 Derleme ve test

Saf-Java birim testlerini çalıştırmak için (Android SDK gerekmez):

```bash
./tests/run.sh
```

APK derlemek için `ANDROID_HOME` (Android SDK `platforms/android-34` ve `build-tools/34.0.0`) ve JDK 17 gerekir:

```bash
./build.sh
```

İmzalı çıkış için `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE` ve `KEY_ALIAS` tanımlanabilir.

---

<p align="center"><img src="docs/assets/logo.svg" alt="Kolay Portal" width="84"><br><sub>Portal · MIT Lisansı · <a href="LICENSE">LICENSE</a></sub></p>
