<p align="center"><img src="docs/assets/banner.svg" alt="Kolay Portal" width="100%"></p>

<p align="center">
  <a href="https://github.com/makolay322/Kolay-Portal/releases/latest"><img alt="Son sürüm" src="https://img.shields.io/github/v/release/makolay322/Kolay-Portal?label=son%20s%C3%BCr%C3%BCm&color=D97757"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Bağımlılıksız" src="https://img.shields.io/badge/ba%C4%9F%C4%B1ml%C4%B1l%C4%B1k-yok-B6A4FF">
  <img alt="Güncelleme imzalı" src="https://img.shields.io/badge/g%C3%BCncelleme-ECDSA%20imzal%C4%B1-4C6FD9">
</p>

<p align="center">
  <a href="#-mimari-ve-%C3%B6zellikler">Özellikler</a> ·
  <a href="#-kurulum">Kurulum</a> ·
  <a href="#%EF%B8%8F-nasıl-çalışır">Nasıl çalışır</a> ·
  <a href="#-güvenlik">Güvenlik</a> ·
  <a href="#-derleme-ve-test">Derleme</a>
</p>

> **Portal**, tam ekran ince bir Android WebWrapper ile ev sunucunuzdaki tüm web arayüzünü (**Ev**, **Beyin**, **Haber**, **Medya**, **Sistem**) tek bir kabukta açar; arka planda çalışan `NtfyService` ile anlık push bildirimleri alır ve ev dışındayken yedek uzak portala geçer.
> Adresler ve kimlik bilgileri **uygulamaya gömülmez**; telefondaki **Android Keystore (AES-256-GCM)** içinde saklanır. Açılışta ve arka planda GitHub Releases üzerinden **ECDSA P-256 imzalı** sürümlerle kendini günceller.

<p align="center"><a href="https://github.com/makolay322/Kolay-Portal/releases/latest"><b>⬇ Portal.apk'yı indir</b></a></p>

## ✨ Mimari ve Özellikler

| Bileşen | İşlev |
|---|---|
| **0-Bar WebWrapper** | Mükerrer yerel sekme çubukları yok; açılışta doğrudan `/ev` yüklenir ve Panel'in tek 5'li gezinti çubuğu (**Ev**, **Beyin**, **Haber**, **Medya**, **Sistem**) tam ekran görünür. |
| **Ayarlar Köprüsü** | Panel üst çubuğundaki Ayarlar simgesinden (`PortalDl.openSettings()`) yerel ayar katmanı ve **Ev / Beyin / Haber / Portal / Desk** hızlı geçiş çipleri açılır; uzak modda sağ altta küçük bir ayar düğmesi görünür. |
| **Arka Plan Bildirimleri (`NtfyService`)** | Sürekli ntfy JSON akış aboneliği (`ForegroundService`) ve tekilleştirme geçmişi (`SQLite`); bildirime dokunulunca doğrudan Panel `/bildirimler` sayfası açılır. |
| **Otomatik Seçim ve Uzak Yedek** | Açılışta LAN/Tailscale adaylarını paralel deneyerek en hızlı Panel'i seçer; erişilemezse yapılandırılan **Portal / Desk** adresine düşer. |
| **WebView Yardımcıları** | Dosya seçici, `blob:`/`DownloadManager` indirmeleri, tam ekran video desteği ve 3 tema (`tema` çerezi). |

### Üç Tema
Ayarlar'dan **Takımyıldız**, **Sıcak gece** ve **Kağıt atlas** temaları seçilebilir; seçilen tema `tema` çerezi olarak yapılandırılan WebView adreslerine de aktarılır.

## 📲 Kurulum

1. [Releases](https://github.com/makolay322/Kolay-Portal/releases/latest) sayfasından **`Portal.apk`** dosyasını indirip kurun. Uygulama kendi barındırdığınız panel (`/ev`, `/bildirimler`) ve/veya `ntfy` sunucunuzla çalışır.
2. İlk açılışta **Ayarlar** ekranı açılır; kendi sunucu adreslerinizi, ntfy konularınızı ve varsa token/parolalarınızı girip **Kaydet**'e dokunun:
   - Birden çok aday adres (ör. yerel IP, Tailscale IP, HTTPS) virgülle yazılabilir; uygulama açılışta ve ağ değişince en hızlı erişileni otomatik seçer.
3. Yeni sürümler açılışta (5 dk aralıkla) ve arka planda (6 saatte bir) GitHub Releases üzerinden denetlenir, imzası doğrulanır ve `PackageInstaller` ile kurulur.

> [!TIP]
> Tüm adresler, kullanıcı adları, parolalar ve token'lar yalnızca telefonunuzda Android Keystore AES-256-GCM ile şifreli tutulur. Bu depoda **hiçbir sunucu adresi, IP veya gizli bilgi yoktur**.

## ⚙️ Nasıl çalışır

```
 main'e push (kod) ──► GitHub Actions (release.yml) ──► Release vX: Portal.apk + manifest.json
                 testler · derle · imzala ·                  │  (SHA-256 + ECDSA P-256)
                 ECDSA güncelleme imzası                     ▼
 Telefon: açılış / 6 sa iş ──► manifest.json denetle ──► indir & doğrula ──► PackageInstaller ile kur
```

## 🔒 Güvenlik

- **Sıfır gömülü yapılandırma:** Sunucu URL'leri, ntfy konuları, cookie alanları ve dahili WebView host izinleri tamamen Ayarlar'dan girilen adreslerden dinamik türetilir.
- **Donanım destekli saklama:** Hassas alanlar `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit) ile şifrelenir; `allowBackup="false"` etkindir.
- **Doğrulanmış güncelleme:** Güncellemeler yalnızca `github.com` / `githubusercontent.com` HTTPS üzerinden indirilir; SHA-256, ECDSA P-256 imza, paket adı, sürüm ve APK sertifikası doğrulanmadan kurulmaz.
- **İzinler ve yerel ağ HTTP:** Uygulama `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES` (ve Android 9 ve altında `WRITE_EXTERNAL_STORAGE`) izinlerini kullanır; `usesCleartextTraffic="true"` yalnızca yerel LAN/Tailscale HTTP adreslerine erişim için açıktır.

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

## 📄 Lisans

[MIT](LICENSE)

---

<p align="center"><img src="docs/assets/logo.svg" alt="Kolay Portal" width="84"><br><sub>Portal · MIT Lisansı · <a href="LICENSE">LICENSE</a></sub></p>
