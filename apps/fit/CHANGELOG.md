# Changelog

## v1.0.1 — 2026-12-06
- Kalıcı Release imza sertifikası + GitHub Releases üzerinden imzalı `Kolay-Fit.apk` ve `manifest.json` yayını.
- Uygulama içi otomatik güncelleyici (`AppUpdater`, `UpdateVerifier`, `UpdateReceiver`, `UpdateBootReceiver`): açılışta 5 dk soğuma süresiyle ve Gelişim sekmesindeki `Güncellemeleri Denetle` düğmesiyle SHA-256 + ECDSA P-256 + sertifika eşleşmesi doğrulaması ve `PackageInstaller` üzerinden yerinde güncelleme.

## v1.0.0 — 2026-12-06
- İlk sürüm (`app.kolay.fit`, minSdk 26 / targetSdk 34).
- 5 adımlı kişiselleştirme kurulumu ve ekipman/odak/süre bazlı program oluşturucu.
- 66 hareketlik kütüphane, 6 program şablonu, canlı dinlenme/hareket sayacı ve tek dokunuş ekipmansız alternatif.
- RPE tabanlı kademeli zorluk artışı (progressive overload) ve otomatik toparlanma (deload) önerileri.
- Mifflin-St Jeor kalori + gram protein hedefi, hızlı tek dokunuş giriş ve 7 günlük geçmiş grafiği.
- Günlük seri, Seri Dondurma, günlük görevler, 18 rozet, 3 tema (Takımyıldız / Sıcak gece / Kağıt atlas) ve TR / EN dil desteği.
