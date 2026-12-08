<p align="center">
  <img src="docs/assets/banner.svg" alt="Kolay Fit Banner" width="100%">
</p>

# Kolay Fit

Kişiselleştirilmiş antrenman programları, zahmetsiz kalori/protein takibi ve Duolingo tarzı seri motivasyonu sunan, tamamen çevrimdışı çalışan modern Android fitness uygulaması (**TR / EN**).

---

## İndirme & Otomatik Güncelleme / Download & Self-Update

- En güncel imzalı APK'yı **[GitHub Releases](https://github.com/makolay322/Kolay-Fit/releases/latest)** sayfasından (`Kolay-Fit.apk`, telefon başlatıcı adı: **Fit**) indirebilirsiniz.
- Uygulama, açılışta ve **Gelişim → Uygulama Güncellemesi → Güncellemeleri Denetle** düğmesinden `manifest.json` kontrolü yapar; indirdiği APK'nın **SHA-256** özetini, **ECDSA P-256** imzasını ve imza sertifikasını doğruladıktan sonra yerinde kurulum sunar.

---

## Özellikler / Features

- **Kişiye Özel Başlangıç Kurulumu (Onboarding):** Yaş, cinsiyet, kilo, boy, aktivite düzeyi, hedef, sahip olunan ekipmanlar, odak bölgeleri (üst vücut, alt vücut, kardiyo, core, tüm vücut, mobilite), haftalık gün ve seans/program süresi seçimi.
- **77 Hareket & 6 Hazır Program Şablonu:** Ekipmana göre filtrelenen (ekipmansız, dambıl, direnç bandı, barfiks barı, kettlebell, halter/salon), her hareket için form ipuçları ve ekipmansız alternatif sunan kütüphane. 4 / 8 / 12 haftalık veya sürekli adaptif planlar.
- **Sakatlık Hariç Tutma & Tek-Taraflı Simetri:** 6 hassas bölge (`Diz`, `Bel`, `Omuz`, `El Bileği`, `Boyun`, `Ayak Bileği`) filtresi, antrenman içinde tek dokunuşla **"Yapamıyorum · Değiştir"** güvenli alternatif atama, tek-taraflı (Sağ/Sol) hareket akışı ve **10 / 20 / 30 dk** hızlı kardiyo/HIIT başlatıcı.
- **Kademeli Zorluk Artışı (Progressive Overload):** Antrenman sonrası RPE zorluk geri bildirimine göre otomatik set, tekrar, süre, ağırlık veya daha zor hareket varyasyonu önerileri (tek dokunuşla onayla +25 XP veya yorucu seanslarda deload).
- **Esnek Kalori, Protein & Kilo Takibi:** Karmaşık yemek veritabanları olmadan hızlı protein çipleri (`+5g`..`+30g`) ve özel kalori/protein girişi, Mifflin-St Jeor bazal/günlük enerji hedefi, `7 Gün / 30 Gün / Tümü` istatistikleri, 35 günlük aktivite ısı haritası ve kilo grafiği.
- **Oyunlaştırma & Teşvik:** Günlük seri (streak) ateşi, XP ile satın alınabilen ve 7 günde bir kazanılan **Seri Dondurma (Streak Freeze)**, 3 günlük görev + bonus sandığı, 18 stroke'suz modern rozet/başarım, kutlama animasyonları ve yerel WorkManager hatırlatma bildirimleri.
- **3 Değiştirilebilir Tema:** **Takımyıldız** (varsayılan koyu), **Sıcak gece** ve **Kağıt atlas** (açık).

---

## Teknik Yapı / Tech Stack

- **Dil & UI:** Kotlin 2.0, Jetpack Compose (Material 3), Custom Canvas visuals
- **Veri & Kalıcılık:** %100 cihaz içi atomik JSON (`kotlinx.serialization`), `minSdk 26`, `targetSdk 34`
- **Bildirimler:** Android `WorkManager` günlük antrenman ve akşam seri kurtarma bildirimleri
- **Güncelleme:** GitHub Releases `manifest.json` + ECDSA P-256 doğrulamalı `PackageInstaller`

---

## Yerel Derleme / Build

JDK 17 ve Android SDK (`compileSdk 34`) gerekir:

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

İmzalı release APK üretmek için `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE` ve `KEY_ALIAS` ortam değişkenleri tanımlanabilir (veya `./build.sh` kullanılabilir; tanımlanmazsa debug imzalı çıkış üretilir).

---

## Lisans / License

Kaynak kod [MIT](LICENSE) ile lisanslanmıştır. Uygulama içine gömülü yazı tipleri (`Sora`, `Lora`, `Plus Jakarta Sans`) **SIL Open Font License 1.1** koşullarına tabidir.
