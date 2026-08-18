# Admin Paneli — Faz 1: Doğrulama Raporu

Bu belge, Admin Paneli Faz 1'in (rol yönetimi + audit log) doğrulama durumunu ve
YAYINLAMADAN ÖNCE elle yapılması gereken adımları özetler.

## Otomatik doğrulama (yapıldı — geçti)

| Adım | Komut | Sonuç |
|------|-------|-------|
| Birim testleri (yeni `AdminPermissionsTest` dahil) | `./gradlew.bat :shared:testAndroidHostTest` | ✅ BUILD SUCCESSFUL |
| Debug APK derlemesi | `./gradlew.bat :androidApp:assembleDebug` | ✅ BUILD SUCCESSFUL |

Ayrıca her görevde `:shared:compileAndroidMain` (ve Task 7'de `:androidApp:compileDebugKotlin`)
temiz derlendi.

## Elle yapılması gereken adımlar (SEN yapacaksın — burada otomatikleştirilemez)

Bu üç adım canlı bir Firebase projesi / gerçek cihaz gerektirir; bu ortamda yapılamaz.

### 1. Firestore güvenlik kurallarını ÖNCE bir TEST projesine deploy et
`firestore.rules` değişti (admin bypass + `isAdmin` alan kilidi + `adminAuditLog` koleksiyon
kuralları). **Doğrudan prod'a deploy etme** — bu, canlı kullanıcı tabanının erişim kontrolünü
değiştirir. Önce Firebase Console → Firestore → Rules → **Rules Playground**'da şu 5 senaryoyu
test et (hepsi beklenen sonucu vermeden yayınlama):

1. Admin olmayan bir `worker`, başka bir kullanıcının `role` alanını doğrudan `update` etmeye
   çalışır → **DENY** (eskisi gibi).
2. `isAdmin: true` olan bir kullanıcı, başka birinin rolünü `worker`→`boss` yapar → **ALLOW**.
3. Aynı admin KENDİ `isAdmin`'ini `true`→`false` yapmaya çalışır → **DENY**.
4. Admin olmayan biri kendi hesap dokümanını `isAdmin: true` ile `create` etmeye çalışır → **DENY**.
5. Admin olmayan biri `/adminAuditLog`'a doküman yazmaya çalışır → **DENY**.
6. (Bu turda eklenen ek koruma) Yeterli rütbeli bir NON-admin (ör. `boss`), alt rütbeli birinin
   rolünü değiştirirken aynı yazımda `isAdmin: true` de vermeye çalışır → **DENY** (rank branch'i
   artık isAdmin'i sabit tutuyor).

### 2. İlk admin'i elle ata (bootstrap)
Hedef Firebase projesinde Firestore Console → `/Kullanicilar/{senin-email}` dokümanını aç,
`isAdmin: true` (boolean) alanını elle ekle. Uygulama içinde ilk admin atama akışı YOKTUR
(bilinçli tasarım — "kim admin verir" çıkmazını önlemek için).

### 3. Cihazda/emülatörde uçtan uca gezinti
1. Bootstrap edilen admin ile giriş yap. Menüde **"Admin"** sekmesi görünmeli (admin OLMAYAN bir
   test hesabında görünmemeli).
2. Admin sekmesini aç. Birden fazla şantiyedeki kullanıcıları listelemeli (yalnız kendi şantiyeni
   değil).
3. Kısmi ad/e-posta ile ara → liste filtrelenmeli.
4. 2+ şantiyede olan bir kullanıcıya dokun, rolünü değiştir. Diyalog anında yeni rolü göstermeli
   (canlı state düzeltmesiyle). Firestore Console'da bağımsız doğrula: hem global dokümanı hem HER
   şantiye ayna dokümanı yeni rolü göstermeli, VE yeni bir `adminAuditLog` dokümanı oluşmalı.
5. İkinci bir test kullanıcısı için admin'i AÇ; o kullanıcıyla giriş yapınca Admin sekmesini
   görebilmeli.
6. KENDİ admin anahtarını kapatmayı dene → devre dışı/engelli olmalı, hiçbir Firestore yazımı
   olmamalı.
7. Admin ekranının altındaki "Son İşlemler" listesi, 4-5. adımlardaki işlemleri en yeniden eskiye
   yansıtmalı.

## Faz 1'de kasıtlı olarak elle bırakılan / sonraki fazlara ertelenen konular

- **İlk admin ataması** her zaman Firestore Console'dan elle (yukarıda #2). Uygulama içi bootstrap yok.
- **Firestore transaction'ları** için otomatik test yok (projede Firebase emulator test altyapısı
  yok — mevcut `approveUser`/`updateUserWorkspace` de test edilmiyor). `updateUserRole`/
  `setAdminStatus`/`observeAuditLog` yalnız derleme + yukarıdaki elle gezintiyle doğrulanır.

## İnceleme sürecinde alınan kararlar (rulings) ve ertelenen küçük bulgular

Tam liste SDD ledger'ında (`.superpowers/sdd/2026-08-17-admin-panel-phase1-roles/progress.md`).
Öne çıkanlar:

- **Task 4 (parked, Important):** `updateUserRole` transaction'ı besleyen okumayı transaction
  DIŞINDA yapıyor ve her ayna dokümanı tam-snapshot ile üzerine yazıyor. Planın Global Constraint'i
  bunu KASITLI olarak mandate etti ("approveUser desenini birebir izler") ve kod tabanının her
  mirror-yazan metodu aynı şekli kullanıyor. Atomiklik (tek transaction) sağlanıyor; eş-zamanlılık
  penceresi düşük olasılıklı ve geri alınabilir. Bilinçli bir karar olarak korundu.
- **Task 5 (düzeltildi, Critical):** rank-bazlı update branch'i `isAdmin`'i korumuyordu → yeterli
  rütbeli non-admin, rol değiştirirken yan etki olarak başkasına admin verebiliyordu. Düzeltildi.
- **Task 7 (deferred minors):** (a) `adminActionError` başarıda temizlenmiyor; (b) çıkışta
  `adminAuditLog` sıfırlanmıyor; (c) admin sekmesi ikonu — plan `AdminPanelSettings` istedi ama o
  ikon bu projede yok (extended paket bağımlı değil), `Icons.Default.Lock` ile değiştirildi.
