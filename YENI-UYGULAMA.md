# Yeni uygulama ekleme (1 sayfa)

Ortak şablon yok; en yakın örnek `apps/qr`. Kopyala, adı değiştir.

1. **Modül:** `apps/<ad>/` (`build.gradle.kts`, `proguard-rules.pro`, `version.properties`, `update_pubkey.pem`, `src/`). `settings.gradle.kts` içine `include(":apps:<ad>")`.
2. **Kimlik:** `applicationId = io.github.makolay322.<ad>`, launcher adı `<Ad>` (Kolay öneki yok), minSdk 26, 12 dil (`locales_config.xml`), temalar için `:core:ui`, GPL-3.0.
3. **İkon:** KOLAY logosu kullanılmaz; ELIFBA'ya uygun yeni ikon (`ic_launcher_foreground/monochrome`, `ic_launcher_background`) ve 512×512 `docs/assets/<ad>.png`. `tools/check-icons.sh` içine ekle.
4. **Dağıtım ve güncelleme:** Uygulamalar yalnız GitHub Releases üzerinden dağıtılır (product flavor yok; düz `debug`/`release`). Her uygulama açılışta kendi `<prefix>-latest/manifest.json` dosyasını kontrol edip imzalı güncellemeyi otomatik kurar (`:core:update` / `SelfUpdater`); `REQUEST_INSTALL_PACKAGES` ve `INTERNET` ana `AndroidManifest.xml` içinde koşulsuz tanımlıdır. Ayarlar ekranında sürüm + "Güncellemeleri otomatik kontrol et" anahtarı (varsayılan açık) yer alır.
5. **İmza:** Ortak anahtar kullanılır; `update_pubkey.pem` diğer uygulamalardakiyle aynı genel anahtardır. Yeni anahtar üretme.
6. **Yayın:** `tools/release.sh` içine yeni `case` (`MODULE`, `APP_DIR`, `APK_NAME`, `TITLE_PREFIX`, `TAG_PREFIX`); `.github/workflows/release.yml` içine `paths`/`options`/`APPS`; `.github/workflows/build.yml` içine test + lint + assemble.
7. **Kayıt:** Kök `kolay-app.json`, `README.md` ve `docs/APPS.md` içine kayıt ekle.
8. **Sürüm:** `tools/bump-version.sh <ad>` → `VERSION_NAME` = `YYYY.MM.NN` (o ay o uygulamanın kaçıncı sürümü; ay değişince 01), `VERSION_CODE` +1 (asla düşmez). Etiket `<prefix>-vYYYY.MM.NN`.
9. **Kontrol:** Testler + lint + `assembleRelease` yeşil; yayından sonra `apksigner verify --print-certs` ile diğer uygulamalarla aynı sertifika; manifest SHA-256 ve imza doğrulaması.
