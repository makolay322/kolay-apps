# Haber

Haber, 12 gruptaki 137 herkese açık RSS, RDF ve Atom beslemesini doğrudan
yayıncılarından alır. İlk kurulumda 11 Türkçe besleme açıktır. Güncelleme mevcut
seçimleri korur ve yeni eklenen beslemeleri kapalı tutar.

Kaynaklar sekmesinde kategoriye dokunarak listeyi açabilir, anahtarla tüm grubu
yönetebilirsin. Sayaç açık besleme sayısını ve toplamı gösterir. En az bir
besleme açıksa grup anahtarı hepsini kapatır. Arama yayın adı, alan adı ve
kategoriyle çalışır. Arama sırasında da grup anahtarı bütün gruba uygulanır.

## Akış nasıl sıralanıyor?

- Haber cihazda, kaynağın kayıt kimliği ve takip parametrelerinden arındırılmış
  bağlantısıyla tekilleştirilir. En fazla 48 saat arayla yayımlanan
  başlıklarda yazım, noktalama ve Türkçe karakter farkları giderilir.
  En az üç ayrı sözcüklü eş başlıklar veya en az dört sözcüklü, sayıları aynı
  ve sözcük kümelerinin Jaccard benzerliği en az %68 olan başlıklar birleştirilir.
  Kaynak sayısı ayrı yayınları gösterir. Ayrıntıda bağlantılar açılabilir.
- Akışta önce okunmamışlar görünür. Haberin yaşı dakika cinsinden hesaplanır.
  Çok kısa başlık 90, kısa özet 30, tıklama tuzağı 180, aynı yayının tekrarı
  45 dakika geriye düşer.
- Daha önce gösterilen her yayın kartı o yayın için 35, her kategori kartı
  o kategori için 15 dakika ekler. Bir önceki kartla aynı yayın için 90,
  aynı kategori için 45 dakika daha eklenir. Yayın başına en fazla 12 kart
  gösterilir. Arama ve kayıtlılarda sınır uygulanmaz. Kayıtlılar ayrı ayrı
  ve tarihe göre listelenir.

## Veri kullanımı

Küçük resimler yalnızca beslemedeki HTTPS adreslerinden yüklenir. Bellek ve
40 MiB disk önbelleği kullanılır. Veri tasarrufu açıkken sadece önbellekteki
görseller gösterilir. Küçük resimler tamamen kapatılabilir.

Gemini başlangıçta kapalıdır. Anahtar eklendikten sonra yalnızca kullanıcı özet
istediğinde, haber içeriğinden sadece herkese açık başlık Google’a gönderilir.
Bağlantılar, özet metni, okuma geçmişi ve tercihler gönderilmez.

## Kullanılan kütüphaneler

| İşlev | Kütüphane | Lisans |
|---|---|---|
| RSS ve Atom ayrıştırma, HTML temizleme | [jsoup](https://jsoup.org/license) | MIT |
| Yerel önbellek | [Room](https://developer.android.com/training/data-storage/room) | Apache-2.0 |
| Koşullu HTTP istekleri | [OkHttp](https://square.github.io/okhttp/) | Apache-2.0 |
| Küçük resimler | [Coil](https://coil-kt.github.io/coil/) | Apache-2.0 |

FreshRSS yalnızca besleme keşfi ve tekilleştirme için fikir kaynağıdır.
Kodu kullanılmaz.
