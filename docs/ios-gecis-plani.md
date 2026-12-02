# iOS geçiş planı (Mac'te uygulanacak)

Bu belge, iOS sürümünü Android ile aynı seviyeye getirmek için Mac'te yapılacak işi sırasıyla anlatır.
Windows'ta iOS derlenemediği için iOS istemcisine ait adımlar henüz derlenip denenmedi. Ortak Firebase sunucusunun iOS hazırlığı Windows'ta test edildi; kapsamı son bölümde açıklanıyor.

## 1. Mevcut durum (2 Aralık 2026)

**Ortak kod iOS'ta da geçerli.** Ekranlar ve iş kuralları `shared/src/commonMain` içinde. Görev onayı (`canApproveTask`), ad tekrarı kontrolü, liste anahtarları, durum etiketleri, `changedTaskFields` ve `mergeContribution` gibi düzeltmeler iOS'a kendiliğinden geçer.

**Veri katmanı iki ayrı kopya.**

| Platform | Veri katmanı | Durum |
|---|---|---|
| Android | `shared/src/androidMain/.../data/*.android.kt` (Firebase Android SDK) | Güncel |
| iOS | `iosApp/iosApp/FirebaseRepositories.swift` (2.016 satır Swift). Kotlin'e `IosRepositoryRegistry` ile bağlanıyor | Çok geride |

iOS veri katmanındaki sorunlar:
- **Yanlış koleksiyonlar:** Türkçe karakterli koleksiyon adları kullanıyor (`Şantiyeler`, `Kullanıcılar`, `İzinler`, `CanlıAkış`, `GörevKategorileri`, `Fişler`). Android ve kurallar ASCII adlar kullanıyor. Sonuç: iOS, Android'in verisini görmüyor.
- **Derlenmiyor:** Swift kurucuları güncel Kotlin arayüzlerinin gerisinde. Örneğin `UsersRepository`'de `reconcilePrimaryAdmin` ve `syncFcmToken` eksik. Kotlin'deki varsayılan parametreler Swift'ten görünmediği için şu yeni parametreler de geçilmeli: `updateTask`, `releasePushDevice`, `approveUserInWorkspace`, `stopObserving*`.
- **Sahte giriş:** Google girişi gerçek oturum açmıyor (`mock_ios_uid`). GoogleSignIn paketi Xcode'a bağlı değil.
- **Sahte veya eksik özellikler:**
  - Fotoğraf yükleme `picsum.photos` adresi döndürüyor, fiş fotoğrafı yükleyici `null` döndürüyor.
  - Fiş, görev ve izin dışa aktarma "İndirme simüle edildi" diyor.
  - Personel sistemi "desteklenmiyor" diyor (`PersonnelRepository.ios.kt`).
  - iOS istemcisinde telefon bildirimi yok. Ortak sunucu iOS kaydı, görünür APNs uyarısı ve kaçırılan bildirimlerin tekrarı için canlıya alındı; APNs ayarı ve iOS istemcisinin uygulanması ayrıca gerekli (bölüm 5).
  - Hava durumu sabit (İstanbul 24,5°), çeviri metnin başına `[EN]` ekliyor.
- **Eksik izin açıklaması:** `Info.plist` içinde `NSCameraUsageDescription` yok. App Store bu yüzden reddeder.

## 2. Önerilen yol: veri katmanını ortak koda taşımak

Swift kopyasını Android'e yetiştirmek yerine veri katmanı bir kez `commonMain`'de yazılır. Kütüphane olarak [GitLive firebase-kotlin-sdk](https://github.com/GitLiveApp/firebase-kotlin-sdk) kullanılır (Kotlin Multiplatform Firebase). Android ve iOS aynı kodu çalıştırır, bundan sonraki her düzeltme iki platforma birden gider.

Platforma özel kalacak küçük parçalar (expect/actual):
- **Fotoğraf yükleme kuyruğu:** Android'de WorkManager (`ReceiptSyncWorker`, `TaskPhotoSyncWorker`). iOS'ta uygulama açıkken yükle, başarısızsa yerel kuyrukta tutup açılışta tekrar dene.
- **Telefon bildirimi kaydı:** Android'de `PushDeviceManager`. iOS'ta APNs + FCM token, `PushCihazlari` belgesi `platform: "ios"`.
- **Google girişi:** Android'de Credential Manager / GoogleSignIn. iOS'ta GoogleSignIn-iOS.
- **Diğerleri:** Kamera, OCR (iOS'ta Vision zaten var), dosya paylaşımı, ağ durumu.

### Adımlar

1. **Mac hazırlığı:** Xcode (güncel), JDK 17, Android Studio veya IntelliJ, Claude Code. Projeyi `git clone`, `local.properties` dosyasını oluştur, `./gradlew :shared:compileKotlinIosSimulatorArm64` çalıştır.
2. **GitLive bağımlılıkları:** `gradle/libs.versions.toml` ve `shared/build.gradle.kts` içinde `commonMain`'e `dev.gitlive:firebase-auth`, `firebase-firestore` ve `firebase-storage` eklenir (güncel sürüm). iOS tarafında Firebase iOS SDK Xcode'a SPM ile bağlı olmalı. FirebaseAuth zaten bağlı; FirebaseFirestore, FirebaseStorage, FirebaseMessaging ve GoogleSignIn ürünlerini ekle.
3. **Depoları tek tek ortak koda taşı.** Sıra: Workspace → Users → Leaves → Activity → Receipts → Tasks → Personnel. Her biri için:
   - `androidMain/.../XRepository.android.kt` içindeki mantığı `commonMain/.../XRepository.common.kt` içine GitLive API'siyle yaz (`Firebase.firestore.collection(...)`, `snapshots` Flow'u, `runTransaction`, `batch`).
   - `rememberXRepository()` artık `expect/actual` değil, ortak olsun.
   - Android'de derle, unit testleri ve kural testlerini çalıştır, telefonda o ekranı dene. Sonra commit'le.
   - Mantığı **birebir** koru: aşağıdaki "Korunması gereken davranışlar" listesine bak.
4. **Platforma özel parçalar:** Fotoğraf kuyruğu, bildirim kaydı ve Google girişi için `expect/actual`. Android'deki mevcut sınıfları `actual` olarak kullan.
5. **Swift'i sadeleştir:** `FirebaseRepositories.swift` içinde yalnız `FirebaseApp.configure()`, GoogleSignIn sunumu ve APNs kaydı kalsın. `IosRepositoryRegistry` ve `IosDatabase` (bellek içi sahte veri) silinsin.
6. **iOS'a özel eksikler:**
   - `Info.plist`: `NSCameraUsageDescription`, `NSPhotoLibraryUsageDescription`, GoogleSignIn için `REVERSED_CLIENT_ID` URL şeması.
   - Dışa aktarma: Excel/PDF dosyasını gerçekten üret, `UIActivityViewController` ile paylaş. Başarı mesajını ancak dosya oluşunca göster.
   - Telefon bildirimi: Bölüm 5'teki Firebase/APNs ayarlarını tamamla; iOS'ta izin, FCM cihaz kaydı ve bildirime dokunma yönlendirmesini uygula. Sunucudaki platform desteği hazır; canlıya alınmış olduğunu ayrıca doğrula.
   - Hava durumu ve çeviri: Ya gerçek uygula ya da ekranda "iOS'ta henüz yok" de. Sahte veri gösterme.
7. **Doğrulama (Mac ve iPhone):**
   - Temiz kurulumdan gerçek Google hesabıyla giriş.
   - Android'de girilen şantiye, görev, izin ve fişin iPhone'da görünmesi ve tersi.
   - Fotoğraf çekip yükleme, Android'de görünmesi.
   - Görev onay akışı: formen kendi işini onaylayamamalı.
   - Çıkış yapınca bildirimin gelmemesi.
   - Excel/PDF paylaşımı.
   - TestFlight'a yükleme (Apple Developer hesabı gerekli, yıllık 99 $).

### Hızlı yol (zaman çok azsa)

GitLive'a geçmeden yalnız Swift'i düzeltmek de mümkün, ama her Android değişikliğinin Swift'te tekrar yazılması gerekir ve iki taraf yine kopar. Gerekirse:
1. Swift'teki koleksiyon sabitlerini ASCII adlara çevir.
2. Swift kurucularına eksik tüm parametreleri ekle.
3. Aşağıdaki listeyi Swift'te tek tek uygula.

## 3. Korunması gereken davranışlar (Android'de yapılan düzeltmeler)

Ortak koda taşırken (ya da Swift'i düzeltirken) bunların her biri aynen korunmalı. Parantez içi: Android'deki yeri.

**Görevler** (`TasksRepository.android.kt`)
- **Rastgele kimlik:** Yeni görev, proje ve kategori Firestore'un rastgele kimliğini alır. Ad, kimlik olarak kullanılmaz.
- **Kısmi güncelleme:** `updateTask` yalnız değişen alanları yazar (`changedTaskFields`, ortak kodda). Katkı (ilerleme) değişikliği transaction içinde sunucudaki listeye fark olarak eklenir (`mergeContribution`). Transaction başarısızsa düz güncellemeye düşer.
- **Atomik taşıma:** Aktif↔Tamamlanan taşımada görev ve mesajları **aynı batch'te** taşınır (`moveTask`). Batch başına 240 mesaj, fazlası ek batch'lerle.
- **Güvenli silme:** Alttan üste silinir: mesajlar → görev → kategori → proje. Hata olursa üst kayıt silinmez. Batch başına 450 işlem. Kanıt fotoğrafının iki sabit yolu da silinir (`deleteTaskTree`).
- **Tek dinleyici ağacı:** Tüm görevler şantiye başına tek dinleyici ağacıyla izlenir (`AllTasksHub`). Şantiye değişince eski ağaç kapanır, `stopObservingAllTasks` ile durur.
- **Doğru durum:** Şantiyeden çıkarılan kişi için `activeAssigneeEmails` alanı da güncellenir.
- **Şantiyeye özel iş adı:** Fotoğraf iş adı `task_photo_{ws}_{proje}_{kategori}_{görev}_{alt}`.

**Şantiye** (`WorkspaceRepository.android.kt`)
- **Ad tekrarı:** Aynı veya benzer adlı şantiye oluşturulamaz (`isEntityNameTaken` + transaction).
- **Tam silme:** Silme tüm ağacı temizler: görev projeleri, `Fisler/{kategori}/{Ay_Yıl}` (2024'ten gelecek yıla tüm aylar, eski `yyyy-MM` biçimi de), `ilerlemeler`, `CanliAkis`, `Izinler`, `BekleyenFisler`, `Sayaclar`, `Kullanicilar`. Sonra Storage klasörü, en son şantiye belgesi. Bir adım başarısız olursa şantiye belgesi silinmez.

**Fişler** (`ReceiptsRepository.android.kt`, Codex'in son sürümü)
- **Tek seferde yazma:** Fiş ve bekleyen fiş aynası (`BekleyenFisler`) **aynı batch'te** yazılır.
- **Silme sırası:** Silme `removeReceipt` ile: önce Storage, sonra belge ve ayna. Taşınan fişte ayna korunur.
- **Taşıma:** Önce yeni konuma yazılır, sonra eski kayıt silinir. Fotoğrafı taşınan fişte eski kayıt, fotoğraf kopyalanana kadar kalır.
- **Ödeme sırası:** Ödemede ayna, ancak ödeme kaydı kabul edildikten sonra silinir.
- **Fotoğraf adresi:** Fotoğraf yüklenince aynadaki `photoPath` de güncellenir (`ReceiptSyncWorker`).
- **Şantiyeye özel iş adı:** Yükleme iş adı `sync_{ws}_{fişId}` (`receiptSyncWorkName`).

**Kullanıcı ve oturum** (`UsersRepository.android.kt`, `App.kt`)
- **Onay şantiyesi:** Onay, açıkça verilen şantiyeye yazılır (`approveUserInWorkspace`). Genel `status` alanı yalnız hedef kişinin aktif şantiyesiyse değişir. Kişi kartındaki bekleme durumu `isPendingInWorkspace` ile hesaplanır (ortak kodda).
- **Çıkış sırası:** Önce telefon bildirim kaydı silinir (`releasePushDevice`, oturum gerektirir), bitince Firebase oturumu kapanır (`signOutFromFirebase`). iOS kancası hazır: `IosAuthRegistry.signOut` ve `currentEmail` (`FirebaseRepositories.swift`).
- **Hesap değiştirme sunucuda yapılır:** Yeni Google girişinden ÖNCE açık oturumun ID token'ı alınır (`prepareAccountSwitch`; iOS kancası `IosAuthRegistry.prepareSwitch`, `Auth.auth().currentUser?.getIDTokenForcingRefresh(true)` ile doldurulmalı), girişten sonra `migrateAccount` callable fonksiyonu (`europe-west1`) `{ oldIdToken }` ile çağrılır. İstemci artık `Kullanicilar` belgelerini kendisi taşımaz.
- **Bildirimden geri yükleme:** Bildirime dokununca oturum, yalnız Firebase'de aynı hesap açıksa geri yüklenir (`signedInAuthEmail`).
- **Sahte tarih yok:** Eksik onay veya kayıt tarihi buluta uydurulup yazılmaz. Eski izinlerde eksik `createdAt` yalnız ekranda, başlangıç tarihinden türetilir.

**Dinleyiciler** (`ListenerSlots.kt`)
- Aynı dinleyici tekrar kurulunca eskisi kapanır: genel kullanıcılar, şantiyeler, bakım modu, duyurular, denetim kaydı, canlı akış.
- Şantiye bırakılınca izin, canlı akış, görev ve bekleyen fiş dinleyicileri durdurulur (`stopObserving*`).

**Güvenlik kuralları** (`firestore.rules`, `storage.rules`)
- Kurallar iki platform için ortak, iOS'a özel bir şey gerekmez. Ama iOS da Android ile **aynı yazım biçimini** kullanmalı. Örneğin görev onayı, Aktif belgesini silip Tamamlanan'a yazan tek bir batch olmalı. Mesaj taşıma, mesajın birebir kopyası olmalı.
- Testler: `tests/firebase` (bkz. `tests/firebase/README.md`). iOS değişikliği kuralları gerektirirse önce test yaz.

**Fotoğraf ve PDF yükleme** (`storage.rules`)
- Storage'da Android/iOS ayrımı yok. Şantiye dosyalarının mevcut MIME kontrolü `image/.*` veya `application/pdf` kabul eder; **yalnız JPEG şartı yoktur**, `image/heic` de bu kontrole uyar. iOS hazırlığı için kural genişletilmedi. İzinler yine şantiye üyeliğine, role ve dosyanın sahibine bağlıdır.
- iPhone fotoğraflarını yüklemeden önce gerçekten JPEG'e dönüştür; yalnız dosya uzantısını değiştirme. Böylece Android'deki görüntüleme ve mevcut `.jpg` yollarıyla uyum korunur. Yüklemede `contentType: image/jpeg` ve `uploadedBy: <oturumdaki küçük harfli e-posta>` özel metadata alanını kullan; mevcut dosyanın sahibini değiştirme. Fiş belgesi yüklemeden önce kaydedilmiş olmalı. Şantiye dosyaları boş olamaz ve **10 MiB'tan küçük** olmalıdır.
- `Personeller/{id}/Belgeler/{dosya}.pdf` yolu yalnız `application/pdf`, 1 bayt–10 MiB ve kurala uygun PDF dosya adı kabul eder. Önceki PDF değiştirilemez veya silinemez; yeni sürüm yeni dosyadır. Bu yola HEIC/JPEG gönderme.

## 4. Firestore yapısı (iOS'un kullanması gereken adlar)

```
Kullanicilar/{email}
Santiyeler/{wsId}
  Kullanicilar/{email}          (üye aynası)
  Izinler/{id}
  Fisler/{kategori}/{Ay_Yıl}/{id}   kategori: fuel, meal, transport, material, material_saf, material_el_aletleri
  BekleyenFisler/{id}
  CanliAkis/{id}
  Sayaclar/{fisSayaci|izinSayaci}
  GorevKategorileri/{projeId}
    Kategoriler/{kategoriId}
      Aktif|Tamamlanan/{görevId}
        Mesajlar/{mesajId}
Personeller/{id}  (+ Gecmis, Belgeler)
PushCihazlari/{kurulumId}
SistemAyarlari/bakimModu, SistemDuyurulari, adminAuditLog, SilinenCalisanlar
```

Storage: `Santiyeler/{wsId}/...` (fiş: `Fisler/{kategori}/{Ay_Yıl}/{id}.jpg`, görev kanıtı: `GörevKanıtı/...`), `Personeller/{id}/Belgeler/{dosya}.pdf`.

## 5. Firebase tarafı hazır

**Kapsam:** Cihaz kuralı, gönderim ve tekrar gönderim `android`/`ios` destekler. Ortak `buildMessage`, Android'in yalnız `data` içeren yükünü korur. iOS aynı veriye ek olarak görünür APNs `plan.title`/`plan.body`, varsayılan ses, şantiye ile gruplama ve `mutable-content: 1` alır. Öncelik acilde `10`, diğerlerinde `5`; geçerlilik gönderimden itibaren 24 saattir.

**Durum (2 Aralık 2026):** Kullanıcı onayıyla Firestore kuralları ve fonksiyonlar `astrag-4768a` projesine yayımlandı. Dört bildirim fonksiyonu ve `migrateAccount`, `europe-west1` bölgesinde `ACTIVE`; canlı Firestore kuralları yerel dosyayla eşleşiyor. 198 kural ve 58 sunucu testi geçti; dağıtım öncesi 58 test yeniden çalıştı. `migrateAccount` oturumsuz isteği `401 UNAUTHENTICATED` ile reddediyor. iOS istemcisi bu görevde değiştirilmedi, gerçek iPhone/APNs teslimatı henüz denenmedi. Önceki canlı kurallar ve dağıtım kaydı: [Firebase yedeği](firebase-backup-ios-20261202-173114/README.md).

### Mac'te iOS kodunu yazarken

- FirebaseMessaging'i bağla, Firebase'i başlat, bildirim iznini iste ve uzaktan bildirim kaydını yap. AppDelegate yönlendirmesi kapalıysa APNs token'ını `Messaging.messaging().apnsToken` alanına ilet.
- **APNs token'ını değil FCM token'ını** `Messaging.messaging().token` ile al. Token başlangıçta yoksa geldiğinde kaydet; `MessagingDelegate.messaging(_:didReceiveRegistrationToken:)` ile yenilenmesini de işle.
- Kuruluma ait kalıcı, 32–64 karakterli bir kimlikle `PushCihazlari/{installationId}` belgesini yaz. Alanlar yalnız `email`, `uid`, `token`, `enabled`, `platform`, `updatedAt` olmalı: `platform: "ios"`, `email: <oturumdaki küçük harfli e-posta>`, `uid: <Firebase Auth uid>`, `token: <FCM token>`, `enabled: <bildirim iznine göre bool>`, `updatedAt: FieldValue.serverTimestamp()`. Token boş olamaz ve en fazla 4096 karakterdir; aktif, izin verilen bir kullanıcı rolü gerekir. Token'ı genel kullanıcı profiline yazma.
- Kayıt yalnız açık Firebase hesabına bağlanmalı; hesap değişince güncelle, çıkışta oturumu kapatmadan sil (`releasePushDevice`). İzin/token değişiminde ve uygulamaya dönüşte yenile.
- Dokunma yönlendirmesini `PhoneNotificationRoute`/`phoneNotificationTarget` ile aynı yap: `kind`, `workspaceId`, `referenceId`, `projectId`, `categoryId`; ayrıca `schema`, `eventId`, `category`, `recipientEmail` doğrulamalarını koru. Aktif hesap ve Firebase oturumu alıcıyla eşleşmeli. İzinler izin bölümüne, görev mesajları ilgili konuşmaya açılmalı; soğuk açılış hedefini uygulama hazır olana kadar sakla.
- Arka plandaki APNs uyarısını ikinci bir yerel bildirimle çoğaltma. Ön plan/dokunma için `UNUserNotificationCenterDelegate` uygula. Telefon kapalıyken anlık teslimat olmaz; yeni cihazın 24 saatlik kuyruğu güncel yetki/durumu kontrol eder.
- Fiş bildirimi yoktur. Geçici `PUSH_NOTIFY_OWN_TASK_EVENTS` ayarını değiştirme; normalde gönderen kendi mesajının alıcılarından çıkarılır.

### Konsolda ve Xcode'da elle yapılacaklar

1. **Bundle ID'yi kesinleştir.** `iosApp/Configuration/Config.xcconfig` içinde değer `com.astrag.mobile.web.AstragUygulama$(TEAM_ID)`. `TEAM_ID` şu an boş; dolayısıyla mevcut çözülmüş değer `com.astrag.mobile.web.AstragUygulama`. Team ID girildiğinde sonuna eklenerek değişir. Gerçek Apple takımını ve Xcode hedefini ayarladıktan sonra Build Settings'teki çözülmüş `PRODUCT_BUNDLE_IDENTIFIER` değerini kontrol et; Firebase'e `$(TEAM_ID)` metnini veya Android paket adını kopyalama.
2. Firebase Console'da `Astrag iOS`, `com.astrag.mobile.web.AstragUygulama` Bundle ID'siyle zaten kayıtlı. Son Xcode Bundle ID'siyle eşleştiğini kontrol et. Bu uygulamadan `GoogleService-Info.plist` dosyasını indir, Xcode'da doğru uygulama hedefine/bundle'a ekle.
3. Apple Developer hesabında APNs Auth Key (`.p8`) oluştur. Firebase Console → Project Settings → Cloud Messaging → ilgili iOS uygulamasına **Key ID ve Team ID ile** yükle. Özel `.p8` anahtarını Git'e koyma.
4. Xcode → Signing & Capabilities içinde doğru takımı seç; **Push Notifications** ve **Background Modes → Remote notifications** aç. İmzalama profilinin push yetkisini doğrula.
5. Canlı dağıtımdan sonra gerçek iPhone'da izin, görev, mesaj, sorun/çözülme; ön plan/arka plan, dokunma, çıkış, hesap değişimi ve tek seferlik tekrar gönderimi dene. Android akışını da kontrol et.

### Canlıya alma sınırı

Onayla çalıştırılan komutlar: `firebase.cmd deploy --only firestore:rules --project astrag-4768a` ve `firebase.cmd deploy --only functions --project astrag-4768a`. Dağıtım, `migrateAccount` yanında önceki görev/canlı akış/kullanıcı kapsamı kurallarını ve bekleyen kategori bildirimi değişikliklerini de içerdi. Yayımlanan kaynakların özetleri yedek klasöründeki `deployment.json` dosyasında. Storage ve indeksler bu dağıtımda yayımlanmadı; canlı Storage sürümü yerel dosyadan hâlâ farklı. Sonraki dağıtımlarda diskteki bekleyen değişiklikler ayrıca incelenmeli. Git push kullanıcı tarafından yapılacak.
