# Kolay Link — plan (2026-12-24)

Durum:
- Adım 0: **yalnız emülatörde** kabul edildi (API 34). Gerçek telefonda denenmedi; sahibin kararı.
- Adım 1: `kolay-mac` deposunda `tek-uygulama` dalında yazıldı (derleniyor, öz testler geçiyor; Mac üzerinde kuruldu, elle deneme sürüyor, yayınlanmadı). Eski uygulamaların güncelleyici yönlendirmesi yapılmadı.
- Adım 2, Android: yazıldı ve emülatörde sahte bilgisayarla (`tools/link/peer.py`) denendi: eşleştirme, ret, sabitlenmemiş sertifika, iki yönlü pano, 30 sn temizleme, bozuk/büyük çerçeve, eşleşme kaldırma. Gerçek telefonda ve gerçek Mac ile denenmedi; mDNS keşfi emülatörde denenemedi (elle adresle denendi). Yayınlanmadı.
- Adım 2, Mac (2027-01-01): `kolay-mac` `tek-uygulama` dalında `KolayLink` modülü yazıldı, Mac'te sahte telefonla denendi (eşleştirme, iki yönlü pano ve dosya, bildirim, hatalı girdi). Gerçek telefon, arayüz düğmeleri ve bildirim görünümü denenmedi. Dosya boyutu ve toplam süre sınırı kaldırıldı.

## Mac tarafında yapılacaklar
Kaynak: `docs/link/PROTOCOL.md`.
- [x] P-256 anahtar + kendinden imzalı sertifika, yalnız kullanıcının okuyabildiği dosyada (Keychain her güncellemede parola sorduğu için); sertifika uygulamada üretiliyor, `openssl` gerekmez.
- [x] `NWListener` (port 47821, Bonjour `_kolaylink._tcp`), TLS 1.2+, istemci sertifikası zorunlu, doğrulama bloğunda DER sabitleme.
- [x] "Cihaz ekle": taahhüt/açıklama, 6 haneli kod, onay/ret; test vektörleri.
- [x] Menü ve kısayol: "Panoyu gönder" (120 sn bekletme), gelen `clip`'i `ConcealedType` ile yazma, 30 sn sonra `changeCount` değişmediyse temizleme.
- [x] Eşleşmeyi kaldırma; çerçeve ve zaman sınırları.
- [ ] Risk 4: Xcode'suz imzalanan pakette bildirim izni, pano okuma uyarısı, ayrıca yerel ağ izni (`NSLocalNetworkUsageDescription`, `NSBonjourServices`) ve güvenlik duvarı sorusu denenmeli.
- [ ] Gerçek telefon + Mac ile uçtan uca ve mDNS keşfi.
- [x] Bildirimleri yerel olarak gösterme ve İndirilenler klasörüne iki yönlü dosya aktarımı (protokol §9).

## Android yayın hazırlığı
Link için ikon, 12 dil, ayarlar, güncelleyici, sürüm, imza, CI ve depo kataloğu eklendi. İlk sürüm 2027.01.01 yayınlandı (`link-latest`); gerçek telefonda doğrulama bekleniyor.

Geliştirme ortamı: Android ve protokol işi Linux sunucuda yürür. Mac her zaman açık değildir; derleme, test ve protokol çalışması Mac'e bağlı olmamalı. Mac modülü yalnız Mac'te derlenir (AppKit), Mac açıkken ele alınır. O zamana kadar protokol, `PROTOCOL.md` ve sunucuda çalışan küçük bir deneme karşı ucu ile doğrulanabilir.

## Amaç
KDE Connect'in sade hali: Android ↔ Mac pano paylaşımı, telefon bildirimlerini Mac'e gönderme, ara sıra dosya. İleride Windows.

## Depo yerleşimi
| Parça | Yer |
|---|---|
| Android uygulaması ("Link", `io.github.makolay322.link`) | bu depo, `apps/link` (kurallar: `YENI-UYGULAMA.md`) |
| Protokol belgesi (tek kaynak, Windows da buna uyar) | bu depo, `docs/link/PROTOCOL.md` |
| Mac tarafı | `kolay-mac` deposu, birleşik uygulamanın Link modülü |

## Bağlantı ve güvenlik
- Sunucu yok, hesap yok. Cihazlar doğrudan konuşur.
- Her cihaz kendi anahtar çiftini üretir (Android Keystore / macOS Keychain).
- Keşif: mDNS (`_kolaylink._tcp`); bulunamazsa elle adres (ör. VPN adresi).
- Taşıma: karşılıklı TLS; yalnız eşleşmiş cihazın sertifikası kabul edilir.
- Eşleştirme (bir kez): Mac'te "Cihaz ekle" açılır, iki ekranda aynı 6 haneli kod görünür, ikisinde de onaylanır. Kod iki sertifikadan türetilir; önce taahhüt, sonra açıklama (araya giren kodu uyduramaz). Başkaları da aynı adımla kullanır.
- Mesajlar: uzunluk önekli JSON + dosya için ikili veri; `protocol` sürüm alanı ve yetenek listesi.

## Özellikler
**Pano**
- Android → Mac: Hızlı Ayarlar kutucuğu "Panoyu gönder" (görünmez bir ekran açılır, panoyu okur, gönderir). Paylaş menüsünde "Mac'e gönder".
- Mac → Android: menüden "Panoyu gönder" ve kısayol; metin Mac'te en çok 120 sn bekler, telefonda "Mac'ten al" kutucuğuyla alınır (telefonda sürekli servis yok). Adım 3'te bildirim dinleyicisi süreci ayakta tutunca anlık itme eklenebilir.
- Alan cihaz 30 sn sonra panoyu temizler; arada başka şey kopyalandıysa dokunmaz. Veri hassas işaretlenir (önizleme/pano geçmişi için).
- Yalnız elle gönderim; otomatik eşitleme yok.

**Bildirimler** — varsayılan kapalı; `NotificationListenerService`; uygulama başına seçim; sürekli/sessiz bildirimler elenir. Tek yön (telefon → bilgisayar), yanıtlama yok.

**Dosya** — Android paylaş menüsünden Mac'e (İndirilenler); Mac'ten menü/sürükle-bırak ile telefona. Yalnız eşleşmiş cihazdan alınır.

## Bilinen riskler (önce denenecek)
1. Android 10+ arka planda pano **okutmuyor**. 30 sn sonraki "değişti mi?" kontrolü için "diğer uygulamaların üzerinde göster" izniyle anlık, görünmez bir odak penceresi gerekiyor. Çalışmazsa telefonda otomatik temizleme yapılmaz (kullanıcının yeni kopyasını silme riski alınmaz).
2. Sideload uygulamada bildirim erişimi için "Kısıtlı ayarlara izin ver" adımı gerekir; Android 15 tek kullanımlık kod içeren bildirimleri gizleyebilir.
3. Android yerel ağ izni ileride (hedef SDK 37+) zorunlu olacak; hedef yükseltilirken eklenmeli. Arka planda bağlantı için kalıcı bildirimli ön plan servisi ve pil kısıtlaması muafiyeti gerekebilir.
4. macOS bildirim izni ve pano okuma uyarısı, Xcode'suz imzalanan paketle denenmeli.

## Sıra
0. **Deneme:** kutucuktan pano okuma, 30 sn temizleme, Mac bildirimi (risk 1 ve 4).
1. **Mac uygulamalarını birleştir:** dört menü bar uygulaması tek "Kolay Mac" olur (tek simge, modül aç/kapa, tek güncelleyici). Arayüz zaten SwiftUI; modüller taşınır, yeniden yazılmaz. Ayarlar aktarılır; izinler bir kez yeniden verilir; eski uygulamaların güncelleyicisi yenisine yönlendirilir.
2. Protokol + eşleştirme + iki yönlü pano.
3. Bildirimler.
4. Dosya gönderimi.
5. Windows (protokol belgesine göre).

Her adım gerçek telefon + Mac üzerinde doğrulanmadan sonraki başlamaz (adım 0 için istisna yukarıda).
