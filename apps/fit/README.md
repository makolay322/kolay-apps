<p align="center">
  <img src="docs/assets/banner.svg" alt="Kolay Fit Banner" width="100%">
</p>

# Kolay Fit

Kişiselleştirilmiş antrenman programları, zahmetsiz kalori/protein takibi ve Duolingo tarzı seri motivasyonu sunan, tamamen çevrimdışı çalışan modern Android fitness uygulaması (**TR / EN**).

---

## İndirme & Otomatik Güncelleme / Download & Self-Update

- En güncel imzalı APK'yı **[GitHub Releases](https://github.com/makolay322/Kolay-Fit/releases/latest)** sayfasından (`Kolay-Fit.apk`) indirebilirsiniz.
- Uygulama, açılışta ve **Gelişim → Uygulama Güncellemesi → Güncellemeleri Denetle** düğmesinden `manifest.json` kontrolü yapar; indirdiği APK'nın **SHA-256** özetini, **ECDSA P-256** imzasını ve imza sertifikasını doğruladıktan sonra yerinde kurulum sunar.

---

## Özellikler / Features

- **Kişiye Özel Başlangıç Kurulumu (Onboarding):** Yaş, cinsiyet, kilo, boy, aktivite düzeyi, hedef, sahip olunan ekipmanlar, odak bölgeleri (üst vücut, alt vücut, kardiyo, core, tüm vücut, mobilite), haftalık gün ve seans/program süresi seçimi.
- **66 Hareket & 6 Hazır Program Şablonu:** Ekipmana göre filtrelenen (ekipmansız, dambıl, direnç bandı, barfiks barı, kettlebell, halter/salon), her hareket için form ipuçları ve ekipmansız alternatif sunan kütüphane. 4 / 8 / 12 haftalık veya sürekli adaptif planlar.
- **Kademeli Zorluk Artışı (Progressive Overload):** Antrenman sonrası RPE zorluk geri bildirimine göre otomatik set, tekrar, süre, ağırlık veya daha zor hareket varyasyonu önerileri (tek dokunuşla onayla +25 XP veya yorucu seanslarda deload).
- **Basit Kalori & Protein Sayacı:** Karmaşık yemek veritabanları olmadan tek dokunuşla hızlı kalori/protein girişi, Mifflin-St Jeor bazal/günlük enerji ve gram cinsinden protein hedefi, 7 günlük grafik.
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

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Lisans: [MIT](LICENSE)
