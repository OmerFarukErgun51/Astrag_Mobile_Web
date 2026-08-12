# Google Sheets'ten Otomatik Görev İçe Aktarma — Tasarım

**Durum:** Taslak — kullanıcı onayı bekleniyor (henüz implementasyon planına geçilmedi).

## Amaç

AstraG Mobile Web (Kotlin Multiplatform + Compose Multiplatform, Firebase Firestore/Storage backend,
inşaat sahası yönetim uygulaması) içinde, yöneticilerin Google E-Tablolar'da yazdığı görevlerin
uygulamaya **otomatik olarak** (elle tek tek girmeden) görev kaydı olarak aktarılmasını sağlamak.
Yön **tek yönlüdür**: Excel → Uygulama. Uygulamadan Excel'e geri yazma bu tasarımın kapsamında değildir
(ayrı bir gelecek iş olabilir, bkz. "Kapsam Dışı").

## Arka Plan / Neden Bu Tasarım

- Proje daha önce (bu oturumun erken bir aşamasında) Firebase Cloud Functions / Blaze faturalandırma
  planını kapsam dışı bıraktı (maliyet nedeniyle) — bu yüzden **gerçek zamanlı push bildirimi**
  (birisi Excel'e yazar yazmaz anında tetiklenen bir sunucu tarafı webhook) mimari olarak mevcut
  değil. Bu tasarım bunun yerine **periyodik kontrol (polling)** kullanır: uygulama Görevler ekranı
  açıldığında veya aşağı çekip yenilendiğinde tabloyu kontrol eder. Gerçek "anlık" değil ama pratikte
  yakın bir deneyim sağlar, ek sunucu altyapısı/maliyeti gerektirmez.
- Google Sheets API ücretsizdir (faturalandırma hesabı bağlamaya gerek yok), dakikada 300 okuma
  isteği kotası bu kullanım için fazlasıyla yeterlidir.

## Bağlantı Yöntemi

**Basit API Key + herkese açık salt-okunur paylaşım** (Servis Hesabı DEĞİL):

- Google Cloud Console'da ücretsiz bir proje açılır, "Google Sheets API" etkinleştirilir, bir API
  key üretilir.
- Bu API key, Google Cloud Console'da **sadece Sheets API'ye VE bu Android uygulamasının paket
  adı + imza sertifikasına (SHA-1)** kısıtlanır — anahtarın başka bir uygulamada/scriptte
  kopyalanıp kullanılmasını engeller.
- Her şantiyenin Google E-Tablo dosyası "Bağlantıya sahip herkes görüntüleyebilir" (view-only)
  olarak paylaşılır.
- API key uygulamanın içine gömülür (tıpkı Firebase'in kendi `apiKey`'inin gömülü olması gibi —
  güvenlik gizlilikle değil, kapsam kısıtlamasıyla sağlanır).

**Bilinen sınır (kullanıcıya açıkça anlatıldı, kabul edildi):** Bu, kriptografik olarak kırılamaz
bir engelleme DEĞİLDİR — biri APK'yı decompile edip anahtarı çıkarırsa ve uygulamanın dışında kendi
isteğini atarsa, rol kontrolü onu durduramaz. Kesin/kırılamaz engelleme ancak bir arka uç sunucu
(Cloud Function) ile mümkün olur, ki bu kapsam dışı bırakıldı. Uygulama-seviyesinde rol kısıtlaması
(aşağıya bkz.) bu projenin HER YERDE zaten kullandığı güvenlik modeliyle tutarlıdır.

## Erişim / Rol Kısıtlaması

Bu özellik SADECE `manager` (Yönetici), `boss` (Müdür), `engineer` (Mühendis) rolleri için
görünür ve tetiklenir. `foreman` (Formen) ve `worker` (İşçi) rolleri bu özelliği hiç görmez, hiç
tetiklemez — mevcut uygulamadaki diğer rol-bazlı ekran/özellik kısıtlamalarıyla (ör. "Çalışanlar"
sekmesinin işçiye görünmemesi) aynı desen.

## Şantiye ↔ Tablo İlişkisi

- **Her şantiyenin KENDİ AYRI Google E-Tablo dosyası vardır** (paylaşılan tek bir tablo değil).
- Şantiye modeline yeni bir alan eklenir: `googleSheetId: String = ""` — Yönetici/Müdür/Mühendis
  şantiye düzenleme ekranından bu ID'yi (tablo linkinden çıkarılan ID, ya da tam link yapıştırılıp
  uygulama içinde ID'nin ayrıştırılması) girer/günceller. Boşsa özellik o şantiye için devre dışıdır
  (sessizce, hata göstermeden).

## Proje (Sekme) ↔ Görev Kategorisi İlişkisi

- Bir şantiyenin Google E-Tablo dosyası içinde **birden fazla sekme (tab)** olabilir.
- **Her sekme = uygulamadaki bir Görev Kategorisi (`TaskCategory`).**
- Sekme adı, o şantiyede mevcut bir kategoriyle eşleşmiyorsa, uygulama **otomatik olarak yeni bir
  kategori oluşturur** (kullanıcının önceden elle kategori açması gerekmez) — mevcut
  `addCategory`/kategori-oluşturma mantığı yeniden kullanılır.

## Sütun Düzeni

Her sekmede 1. satır başlık satırıdır (atlanır), veri 2. satırdan başlar:

| Sütun | Alan | Zorunlu mu? |
|---|---|---|
| A | Görev Başlığı | Evet |
| B | Açıklama | Hayır |
| C | Atanan Kişinin E-postası | Evet |
| D | Son Teslim Tarihi (gg.aa.yyyy) | Hayır |
| E | Öncelik (düşük/orta/yüksek/acil) | Hayır (varsayılan: orta) |
| F | Konum | Hayır |

Not: ayrı bir "Kategori" sütunu YOKTUR — kategori zaten sekme adından gelir.

## Veri Akışı

1. `manager`/`boss`/`engineer` rolündeki kullanıcı Görevler ekranını açtığında VEYA aşağı çekip
   yenilediğinde, VE aktif şantiyenin `googleSheetId`'si doluysa → içe aktarma akışı tetiklenir.
2. Google Sheets API'den tablo meta verisi (sekme adları listesi) çekilir.
3. Her sekme için tüm satırlar (`values.get`) çekilir.
4. Şantiyenin daha önce içe aktarılmış satırların "içerik imzası" listesi Firestore'dan okunur
   (bkz. "Mükerrer Önleme" — tek bir okuma, tüm şantiye için).
5. Mevcut Görev Kategorileri (zaten Görevler ekranında yüklü) ile sekme adları karşılaştırılır;
   eşleşmeyen her sekme adı için yeni kategori oluşturulur.
6. Her satır (başlık satırı hariç) için:
   - Başlık VE Atanan E-postası boşsa → satır atlanır (zorunlu alan eksik).
   - İçerik imzası (aşağıya bkz.) daha önce görülmüşse → satır atlanır (mükerrer).
   - Atanan e-posta, şantiyenin onaylı (approved) üyeleriyle eşleştirilir; bulunamazsa → satır
     atlanır (bilinmeyen kullanıcı).
   - Atanan kişinin rütbesi, işlemi tetikleyen kullanıcının rütbesinden düşük DEĞİLSE → satır
     atlanır (yetkisiz atama — mevcut görev oluşturma ekranındaki `roleLevel(assignee) <
     roleLevel(creator)` kuralıyla aynı).
   - Geçerliyse: yeni `Task` oluşturulur (`creatorEmail`/`creatorName`/`creatorRole` = akışı
     tetikleyen kullanıcı), mevcut `saveTask` çağrılır, içerik imzası Firestore'a kaydedilir.
7. Sonuç özeti kullanıcıya gösterilir: "X görev eklendi, Y satır atlandı" — atlanan satırların
   nedenleri (hangi sekme/satır, hangi sebep) bir dokunuşla görülebilir bir listede.

## Mükerrer Önleme (İçerik Bazlı İmza)

Tek yönlü bir akış olduğu için (Excel'e geri yazamıyoruz — "içe aktarıldı" işareti tabloya
konamaz), her satırın "daha önce görülüp görülmediği" **uygulama tarafında** takip edilir:

- İmza = `Başlık (trim+lowercase) + "|" + AtananE-posta (lowercase) + "|" + SonTarih` metninin
  SHA-256 hash'i (hex string olarak saklanır — Android'de `java.security.MessageDigest` ile,
  ek bağımlılık gerekmez).
- Bu imzalar, şantiyenin altında küçük, ay-bağımsız bir alt-koleksiyonda saklanır (bu projede zaten
  kurulmuş "küçük işaret dokümanı" desenine uygun — ör. `ŞantiyeAdIndeksi`, `BekleyenFişler`
  desenleriyle aynı ruhta): `/Şantiyeler/{workspaceId}/ExcelIceAktarilanSatirlar/{imza}`.
- Satır sırası değişse (araya satır eklense/silinse) bile bu yöntem çalışır — imza içeriğe bağlıdır,
  satır numarasına değil.
- **Bilinen sınır:** aynı başlık + aynı atanan + aynı tarihle GERÇEKTEN iki farklı görev
  oluşturulmak istenirse (nadir), ikincisi yanlışlıkla mükerrer sayılıp atlanır. Bu, satır numarası
  bazlı takibin "satır eklenince/silinince hepsi kayar" sorununa göre çok daha küçük ve kabul
  edilebilir bir risktir.

## Hata Yönetimi

- Şantiyede `googleSheetId` tanımlı değilse → özellik sessizce devreye girmez, hata gösterilmez.
- Google Sheets API'ye ulaşılamazsa (geçersiz ID, paylaşım ayarı kapalı, ağ hatası) → tek bir hata
  bildirimi (snackbar), Görevler ekranının geri kalanı etkilenmez.
- Satır bazlı hatalar (Bölüm "Veri Akışı" adım 6) → o satır atlanır, nedeniyle özet listesine
  eklenir; TÜM içe aktarma işlemini durdurmaz.

## Test Kısıtı

Bu geliştirme ortamında (Windows, Firestore/Storage emulator'ı yok) gerçek bir Google E-Tablo
bağlantısı kurup uçtan uca test etmek mümkün değil — internet erişimi olan gerçek bir test tablosu
ve gerçek bir Android cihaz/emulator gerekiyor. Doğrulama derleme başarısı + mantık incelemesiyle
olacak; gerçek uçtan uca doğrulama canlı ortamda (uygulama gerçek cihazda çalışırken) yapılmalı.

## Kapsam Dışı (Bu Tasarımın Parçası Değil)

- **Excel'e geri yazma** (görev tamamlanınca durumun tabloya yazılması) — kullanıcı bunu sordu,
  ama Servis Hesabı (düzenleme yetkili) kurulumu gerektirdiği ve satır-görev eşleşmesi takibi
  eklediği için, kullanıcı şimdilik SADECE tek yönlü (Excel → Uygulama) ile ilerlemeye karar
  verdi. Çift yönlü senkron ayrı bir gelecek tasarım/iş olarak ele alınabilir.
- Gerçek zamanlı (anlık/push) bildirim — Cloud Functions gerektirdiği için kapsam dışı; periyodik
  kontrol (ekran açılışı + yenileme) kullanılıyor.
- Microsoft Excel Online / OneDrive entegrasyonu — kullanıcı Google E-Tablolar'ı seçti, bu
  tasarım sadece onu kapsar.

## Yeni/Değişen Veri Modeli (Özet)

- `Workspace`: yeni alan `googleSheetId: String = ""`.
- Yeni Firestore alt-koleksiyonu: `/Şantiyeler/{workspaceId}/ExcelIceAktarilanSatirlar/{imza}`
  (mükerrer önleme için, küçük işaret dokümanları).
- Yeni oluşturulan `Task` kayıtları, mevcut `Task` modelini ve `saveTask` akışını AYNEN kullanır —
  yeni bir alan gerekmez (görev, Excel'den mi elle mi girildi bilgisi şimdilik tutulmuyor; istenirse
  ileride `source: String = "manual"` gibi bir alan eklenebilir, ama bu tasarımın kapsamında değil).
