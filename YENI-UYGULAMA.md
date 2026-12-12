# Yeni uygulama ekleme (1 sayfa)

Ortak şablon yok; en yakın örnek `apps/hub` (en sade) veya `apps/qr`. Kopyala, adı değiştir.

1. **Modül:** `apps/<ad>/` (build.gradle.kts, proguard-rules.pro, version.properties, update_pubkey.pem, src/). `settings.gradle.kts` içine `include(":apps:<ad>")`.
2. **Kimlik:** `applicationId = io.github.makolay322.<ad>`, launcher adı `<Ad>` (Kolay öneki yok), minSdk 26, 12 dil (`locales_config.xml`), temalar için `:core:ui`, GPL-3.0.
3. **İkon:** KOLAY logosu kullanılmaz; ELIFBA'ya uygun yeni ikon (`ic_launcher_foreground/monochrome`, `ic_launcher_background`).
4. **Güncelleme:** Uygulamaya güncelleyici koyma; kurulum ve güncelleme yalnız Kolay Hub'dan (`kolay-app.json` kaydı yeter). `:core:update` yalnız Hub içindir.
5. **İmza:** ortak anahtar; `update_pubkey.pem` = `~/.bot-arsivi/kolay-ortak/update_key.pem` genel anahtarı (diğer uygulamalardakiyle aynı). Yeni anahtar üretme.
6. **Yayın:** `tools/release.sh` içine yeni `case` (MODULE, APP_DIR, APK_NAME, TITLE_PREFIX, TAG_PREFIX); `.github/workflows/release.yml` içine iş (hub işini kopyala) ve `paths`/`options`; `build.yml` içine test + lint + assemble.
7. **Katalog:** kök `kolay-app.json` içine kayıt ekle (`id`, `name`, `package`, `tagPrefix`, `pubkeyPath`, `minSdk`, `description`). Profil deposundaki `catalog.yml` ilk yayından sonra (en geç 3 saat) Hub'a ekler; elle: Actions > catalog > Run workflow.
8. **Sürüm:** `tools/bump-version.sh <ad>` → VERSION_NAME `YYYY.MM.NN` (o ay o uygulamanın kaçıncı sürümü; ay değişince 01), VERSION_CODE +1 (asla düşmez). Etiket `<ad>-vYYYY.MM.NN`.
9. **Kontrol:** testler + lint + `assembleRelease` yeşil; yayından sonra `apksigner verify --print-certs` ile diğer uygulamalarla aynı sertifika; manifest SHA-256 ve imza doğrulaması.
10. **Yeni uygulama: icon PNG + prerelease kuralı.**
    - **Katalog ikonu:** 512×512 PNG'yi profil deposuna `assets/icons/<id>.png` olarak ekle (uygulamanın launcher ikonundan üret); `scripts/build_catalog.py` dosyayı görünce `catalog.json` kaydına `icon` (raw.githubusercontent.com URL'si) yazar, Hub listesi bunu indirip önbelleğe alır. Dosya yoksa Hub harf yer tutucu gösterir.
    - **Prerelease kuralı:** Hub dışındaki her uygulamanın `<ad>-vX.Y.Z` ve `<ad>-latest` yayınları `--prerelease` olarak açılır (taslak değil, silme yok; manifest indirme URL'leri çalışmaya devam eder). Repo sayfasındaki "Latest" yalnız `hub-latest`te kalır (`tools/release.sh` bunu `hub` dalında `--latest`, `hub-vX.Y.Z` için `--latest=false` ile yapar). Yeni `case` eklerken `release.sh` içindeki `APP = hub` ayrımı yeni uygulamayı otomatik prerelease yapar; ayrıca elle kontrol et.
