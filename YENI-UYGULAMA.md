# Yeni uygulama ekleme (1 sayfa)

Ortak şablon yok; en yakın örnek `apps/hub` (en sade) veya `apps/qr`. Kopyala, adı değiştir.

1. **Modül:** `apps/<ad>/` (build.gradle.kts, proguard-rules.pro, version.properties, update_pubkey.pem, src/). `settings.gradle.kts` içine `include(":apps:<ad>")`.
2. **Kimlik:** `applicationId = io.github.makolay322.<ad>`, launcher adı `<Ad>` (Kolay öneki yok), minSdk 26, 12 dil (`locales_config.xml`), temalar için `:core:ui`, GPL-3.0.
3. **İkon:** KOLAY logosu kullanılmaz; ELIFBA'ya uygun yeni ikon (`ic_launcher_foreground/monochrome`, `ic_launcher_background`).
4. **Güncelleme:** GitHub sürümünde `:core:update` (`AppUpdater`) kullan; Play derlemesi varsa güncelleyicisiz flavor.
5. **İmza:** ortak anahtar; `update_pubkey.pem` = `~/.bot-arsivi/kolay-ortak/update_key.pem` genel anahtarı (diğer uygulamalardakiyle aynı). Yeni anahtar üretme.
6. **Yayın:** `tools/release.sh` içine yeni `case` (MODULE, APP_DIR, APK_NAME, TITLE_PREFIX, TAG_PREFIX); `.github/workflows/release.yml` içine iş (hub işini kopyala) ve `paths`/`options`; `build.yml` içine test + lint + assemble.
7. **Katalog:** kök `kolay-app.json` içine kayıt ekle (`id`, `name`, `package`, `tagPrefix`, `pubkeyPath`, `minSdk`, `description`). Profil deposundaki `catalog.yml` ilk yayından sonra (en geç 3 saat) Hub'a ekler; elle: Actions > catalog > Run workflow.
8. **Sürüm:** `version.properties` (VERSION_CODE her yayında artar). İlk etiket `<ad>-v1.0.0`.
9. **Kontrol:** testler + lint + `assembleRelease` yeşil; yayından sonra `apksigner verify --print-certs` ile diğer uygulamalarla aynı sertifika; manifest SHA-256 ve imza doğrulaması.
