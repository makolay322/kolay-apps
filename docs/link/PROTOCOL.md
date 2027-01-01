# Kolay Link protokolü, sürüm 1

Bu belge tek kaynaktır: Mac (Swift: Network.framework, Security, CryptoKit) ve Windows tarafı yalnız buna bakarak yazılabilir. "ZORUNLU" yazmayan her şey de zorunludur; serbest olanlar açıkça belirtilir. Bağımsız örnek karşı taraf: `tools/link/peer.py`.

## 1. Roller
- **Bilgisayar dinler** (TLS sunucusu), **telefon bağlanır** (TLS istemcisi). Android'de sürekli çalışan bir servis gerekmez ve telefonda açık kapı olmaz.
- Telefon her işlem için yeni bir bağlantı açar, işlem bitince kapatır.
- Bilgisayar → telefon gönderimi: bilgisayarda "Panoyu gönder" metni bellekte **bekletir** (tek öğe, yenisi eskisinin üstüne yazar, 120 sn sonra silinir, diske yazılmaz). Telefonda "Mac'ten al" denince `pull` ile alınır.

## 2. Keşif
- mDNS / DNS-SD servis tipi `_kolaylink._tcp`, TXT kaydı `v=1`. Servis adı serbesttir (bilgisayar adı olabilir).
- Varsayılan TCP portu **47821** (serbest; mDNS gerçek portu duyurur).
- Keşif çalışmazsa telefonda elle `adres` veya `adres:port` girilir (IPv6 için `[adres]:port`).
- mDNS'ten gelen hiçbir şeye güvenilmez; kimlik yalnız sertifikadır.

## 3. Kimlik ve TLS
- Her cihaz bir kez ECDSA **P-256** anahtarı ve kendinden imzalı X.509 sertifikası (SHA-256 imza) üretir. Özel anahtar cihazdan çıkmaz (Android Keystore; macOS'ta yalnız kullanıcının okuyabildiği dosya, çünkü Apple geliştirici kimliği olmayan uygulamada Keychain her güncellemede parola sorar). Konu adı ve geçerlilik tarihleri anlamsızdır, denetlenmez.
- Parmak izi: `fp = SHA-256(sertifikanın DER baytları)` (32 bayt).
- TLS **1.2 veya üstü**, **karşılıklı** kimlik doğrulama. Sunucu her zaman istemci sertifikası ister (CertificateRequest, `certificate_authorities` listesi boş). SNI, ALPN, ana bilgisayar adı doğrulaması ve CA zinciri yoktur.
- Sabitleme (pinning): eşleşmiş cihazda karşı sertifikanın DER baytları kayıtlı olanla **birebir** aynı olmalıdır.
  - Telefon: farklı sertifikada TLS el sıkışmasını keser; kendi sertifikasını ve hiçbir veriyi göndermez.
  - Bilgisayar: eşleştirme penceresi ("Cihaz ekle") kapalıyken tanımadığı sertifikaya `error/unpaired` yollar ve kapatır; o bağlantıdan başka mesaj kabul etmez.
- TLS 1.3'te istemci el sıkışmayı sunucudan önce bitmiş sayar; ret ilk okumada görülür.

## 4. Çerçeve ve sınırlar
```
çerçeve = uzunluk (4 bayt, big-endian, işaretsiz) || yük (uzunluk bayt, UTF-8 JSON nesnesi)
```
| Sınır | Değer |
|---|---|
| Uzunluk 0 | geçersiz |
| En büyük yük, `hello` ve eşleştirme boyunca | 4096 bayt |
| En büyük yük, eşleşmiş bağlantıda `hello`'dan sonra | 2 097 152 bayt |
| `text` | en çok 262 144 bayt (UTF-8), boş olamaz |
| `name` | en çok 64 karakter |
| JSON iç içelik derinliği | en çok 4 |
| `id` | 1–64 karakter |

Uzunluk sınırı **bellek ayrılmadan önce** denetlenir. Sınır aşımı, bozuk JSON, eksik/yanlış tipte alan veya beklenmeyen `type` durumunda bağlantı kapatılır (istenirse önce `error` yollanır). Bilinmeyen **alanlar** yok sayılır.

Her ikili değer küçük harfli onaltılık yazılır (32 bayt = 64 karakter).

## 5. Zaman aşımları
| Ne | Süre |
|---|---|
| TCP bağlantısı | 5 sn |
| TLS el sıkışması ve her okuma | 10 sn |
| Eşleşmiş bir işlemin tamamı (dosya hariç) | 20 sn |
| Dosya aktarımının tamamı | sınır yok (yalnız okuma zaman aşımı) |
| Eşleştirmede kullanıcı onayı (kod göründükten sonra) | 60 sn |

## 6. Mesajlar
Her mesajda `type` (metin) vardır.

### 6.1 `hello` (TLS'ten hemen sonra; önce telefon, sonra bilgisayar)
```json
{"type":"hello","protocol":1,"capabilities":["clipboard","notification","file"],"name":"Telefon","intent":"session"}
```
- `protocol`: tam sayı, bu belge 1. Farklıysa `error/version` ve kapat.
- `capabilities`: metin dizisi. Bilinmeyenler yok sayılır. Değerler: `clipboard`, `notification`, `file`.
- `intent`: yalnız telefonunkinde; `"pair"` veya `"session"`.

### 6.2 `error`
```json
{"type":"error","code":"unpaired"}
```
Gönderen ardından bağlantıyı kapatır. Kodlar: `version`, `unpaired`, `not_pairing` (eşleştirme penceresi kapalı), `busy`, `too_large`, `bad_message`, `rejected` (kod veya dosya reddedildi), `timeout`.

### 6.3 Eşleştirme (`intent: "pair"`)
`fpP` telefon, `fpD` bilgisayar parmak izi; ikisi de **TLS oturumunda görülen** sertifikalardan hesaplanır (mesajla taşınmaz). `nP`, `nD`: 32 rastgele bayt, her denemede yeni. `||` art arda ekleme; etiketler ASCII, sonlandırıcısız.

| # | Yön | Mesaj |
|---|---|---|
| 1 | T→B | `hello` (`intent: "pair"`) |
| 2 | B→T | `hello` |
| 3 | T→B | `{"type":"pair_commit","commit":hex}` |
| 4 | B→T | `{"type":"pair_nonce","nonce":hex(nD)}` |
| 5 | T→B | `{"type":"pair_reveal","nonce":hex(nP)}` |
| 6 | iki yön | kullanıcı onaylayınca `{"type":"pair_confirm"}`, reddedince `{"type":"error","code":"rejected"}` |

```
commit = SHA-256("kolaylink-commit-v1" || fpP || fpD || nP)
d      = SHA-256("kolaylink-code-v1"  || fpP || fpD || nP || nD)
kod    = (d'nin ilk 8 baytı, big-endian işaretsiz 64 bit) mod 1 000 000, başı sıfırla 6 haneye tamamlanır
```
- Bilgisayar 5. adımda commit'i yeniden hesaplar; tutmazsa `error/bad_message` ve kodu **göstermez**.
- İki taraf da kodu gösterir; kullanıcı ikisinde de "aynı" demelidir. `pair_confirm` sırası serbesttir; taraflar kendi kullanıcısını beklerken karşıdan gelen `pair_confirm`/`error` mesajını okuyabilmelidir.
- Bir taraf karşı sertifikayı ancak **hem** kendi kullanıcısı onayladıysa **hem** karşıdan `pair_confirm` geldiyse kaydeder. Sonra bağlantı kapatılır.
- Bilgisayar aynı anda tek eşleştirme yürütür (`error/busy`); pencere başarı, ret veya süre sonunda kapanır.
- Neden güvenli: araya giren, kendi değerini sabitlemek zorunda kaldığı anda karşı nonce'u bilmez (bir yönde taahhüt, öbür yönde gizli `nP`); deneme başına tutturma olasılığı 10⁻⁶'dır.

### 6.4 Eşleşmiş işlemler (`intent: "session"`, `hello` değişiminden sonra)
| İşlem | Telefon | Bilgisayar |
|---|---|---|
| Telefon → bilgisayar | `{"type":"clip","id":"…","text":"…"}` | `{"type":"ack","id":"…"}` |
| Bilgisayar → telefon | `{"type":"pull"}`, sonra alınan için `{"type":"ack","id":"…"}` | `{"type":"clip","id":"…","text":"…"}` ya da `{"type":"empty"}` |
| Eşleşmeyi kaldır | `{"type":"unpair"}` | `{"type":"ack","id":""}` ve sertifikayı siler |

- `ack` gelince bilgisayar bekleyen öğeyi siler.
- `ack.id`, `clip.id` ile aynıdır (`unpair` yanıtında boş).
- Bilgisayarda eşleşme kaldırılırsa mesaj gerekmez; telefon sonraki denemede `error/unpaired` alır.
- Telefon kaldırırken bilgisayara ulaşamazsa kaydı yine siler.

## 7. Alınan panoyu işleme (iki tarafta da)
- Yalnız elle gönderim; otomatik eşitleme yok.
- Alınan metin hassas işaretlenir (Android `EXTRA_IS_SENSITIVE`; macOS `org.nspasteboard.ConcealedType`).
- 30 sn sonra, **yalnız pano hâlâ bizim yazdığımız öğeyse** temizlenir (Android: benzersiz etiket ve aynı metin; macOS: `changeCount` değişmemiş). Emin olunamıyorsa dokunulmaz.
- Pano içeriği ve anahtarlar hiçbir yere loglanmaz.

## 8. Test vektörleri
Sertifika yerine sabit ASCII baytlar kullanılır: `certP = "phone-certificate"`, `certD = "desktop-certificate"`, `nP = 00 01 … 1f`, `nD = 20 21 … 3f`. Doğrulama: `python3 tools/link/peer.py vectors`.

| Ad | Değer |
|---|---|
| `fpP` | `e83dc6621a725ebb1ccf39108ac75d3da8324c336fcdadd6e895d0bbbbdc7ff9` |
| `fpD` | `57c60f8e9c4b4dcc0beacd513034249d9b98e5a85f8d5038535a387d804d1043` |
| `commit` | `4d4fa41bfee572e7cb02e41c0e3341e93f41daf1da908cb68097fd8a6a68a3ed` |
| `kod` | `592454` |
| çerçeve, `{"type":"pull"}` | `0000000f7b2274797065223a2270756c6c227d` |

## 9. Bildirim ve dosya uzantıları (protocol 1)

İki uç da `hello.capabilities` içinde desteklediklerini bildirir. Yeni işlemler yalnız ilgili yetenek **iki tarafta da** varsa başlatılır. Her işlem ayrı bir sabitlenmiş `session` kullanır. Uzunluklar aksi belirtilmedikçe UTF-16 kod birimi sayısıdır. İçerik, dosya adı ve bildirim alanları loglanmaz.

### 9.1 `notification` (yalnız T→B)

```json
{"type":"notification","id":"n1","package":"example.chat","title":"Mesaj","body":"Merhaba"}
```

Alanların tümü zorunlu metindir. `package` Android paket adı (1–255), `title` 0–256, `body` 0–2048. En az birinin (başlık veya gövde) boşluk dışında içeriği olmalı. Telefon uzun alanları keser. Bilgisayar düz metin olarak yerel bildirim gösterir ve `{"type":"ack","id":"n1"}` döner. Eylem, yanıt, geçmiş eşitleme ve yeniden deneme yoktur. Telefon yalnız izin ve açık seçim varsa gönderir. Sürekli bildirimler, ön plan servisleri, grup özetleri, önem düzeyi DEFAULT altındakiler, yalnız özeti seslendiren grupların alt bildirimleri ve Rahatsız Etmeyin filtresini geçemeyenler atlanır.

### 9.2 `file` (iki yön)

- T→B paylaşımında ilk mesaj telefondan `file` olur. B→T için bilgisayar menü veya sürükle-bırak ile **tek** dosyayı bekletir (yeni seçim eskisinin yerine geçer, 120 sn içinde çekilmeli, eşleşme değişince silinir). Telefonda Dosya al işlemi `{"type":"pull_file"}` yollar. Bilgisayar `{"type":"empty"}` ile bitirir veya `file` gönderir. Pano kuyruğu ayrıdır.
- Bir bağlantıda tek dosya. Toplam süre sınırı yoktur; yalnız her okuma için 10 sn. Aşağıdaki JSON mesajları normal çerçevedir. Aradaki **ham veri** uzunluk öneki veya Base64 içermez.

| Sıra | Yön | İçerik |
|---|---|---|
| 1 | Gönderen → alan | `{"type":"file","id":"f1","filename":"rapor.pdf","size":3}` |
| 2 | Alan → gönderen | Doğrulama ve hedef hazırlığından sonra `{"type":"ready","id":"f1"}` |
| 3 | Gönderen → alan | Tam `size` bayt (örnekte üç bayt), hemen ardından `{"type":"end","id":"f1"}` |
| 4 | Alan → gönderen | Yazma, kapatma ve İndirilenler içinde görünür kılma başarılıysa `{"type":"ack","id":"f1"}` |

- `size` negatif olmayan JSON tam sayısı (64 bit); boyut sınırı yoktur, alan taraf yer yoksa reddeder. Sıfırda da `end` zorunlu. Kaynak boyutu değişirse gönderici bağlantıyı keser. Belleğe toplu okuma yapılmaz.
- `filename` tek bir geçerli Unicode dosya adı, UTF-8 1–180 bayt. Baştaki veya sondaki boşluk, başta veya sonda nokta, Unicode Cc/Cf ve şu karakterler yasak: `/ \ : * ? " < > |`. Yol, URL veya kaçış dizisi olarak yorumlanmaz. Uzantıya güvenilmez, otomatik açılmaz. Sabit İndirilenler dizini dışına yazılmaz, bağlantılar izlenmez, mevcut dosyanın üzerine yazılmaz (benzersiz ad veya ret).
- Her adımda aynı 1–64 uzunluklu metin `id` zorunludur. Ret için `error/rejected`, diğer hatalarda `error/bad_message` veya bağlantıyı kapatma. Hatalı üstveride `ready` gönderilmez. Eksik/fazla veri, yanlış `end`, zaman aşımı veya kopmada tamamlanmamış hedef kaldırılır. Gönderen yalnız doğru `ack` ile başarılı sayar ve bekleyen seçimi kaldırır. Kaynak dosya asla silinmez. ACK kaybolursa yeniden çekmek kopya oluşturabilir.
