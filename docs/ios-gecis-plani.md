# iOS geçiş planı (Mac'te uygulanacak)

Bu belge, iOS sürümünü Android ile aynı seviyeye getirmek için Mac'te yapılacak işi sırasıyla anlatır.
Windows'ta iOS derlenemediği için iOS istemcisine ait adımlar henüz derlenip denenmedi. Ortak Firebase sunucusunun iOS hazırlığı Windows'ta test edildi; kapsamı son bölümde açıklanıyor.

## 1. Mevcut durum (2 Aralık 2026)

Android ve iOS ortak ekranları ve iş kurallarını kullanır; Firebase veri katmanları hâlâ ayrıdır. Mac tarafındaki iOS entegrasyonu main dalına birleştirildi. Swift kodunda ASCII koleksiyon adları, gerçek Google girişi, dosya yükleme, personel bağlantıları ve telefon bildirimi kaydı bulunuyor. Eski sahte uygulama ve eksik özellik listesi mevcut kodun durumunu göstermediği için kaldırıldı.

Windows'ta Android debug/release ve ortak testler doğrulandı. Swift/Xcode derlemesi, Apple imzalama ve gerçek iPhone teslimatı bu ortamda doğrulanamaz. Yeni iOS düzeltmeleri Mac'te aşağıdaki sırayla denenmeli.

## 2. Mac'te doğrulama sırası

1. main dalını güncelle; JDK ve Xcode araçlarını proje sürümleriyle eşleştir. Ortak iOS framework'ünü ve uygulamayı derle. Yeni `IosReceiptPhotoQueue.swift`, Xcode'un senkronize iosApp grubuna dahildir.
2. Gerçek Firebase/Google oturumuyla giriş ve çıkışı dene. Firebase plist, URL şeması, Bundle ID, Team ve provisioning profilini doğrula.
3. İki şantiyeli hesabı bir şantiyeden çıkar; diğer şantiye kalsın, çıkarılan şantiyenin verisi okunamasın.
4. Çok mesajlı görevi tamamla/geri aç; geçmiş mesajlar çoğalmasın veya tekrar bildirim üretmesin. Eşzamanlı katkı güncellemesini dene; transaction hatası eski veriyi sunucuya yazmamalı.
5. Fiş fotoğrafını zayıf ağda yükle; başarısız yükleme yerel kuyrukta kalmalı. Uygulamaya dönünce veya ağ gelince tekrar yüklenmeli; farklı hesap aynı kuyruğu yüklememeli.
6. Canlı sunucu güncellendikten sonra şantiye silme ve hesap taşıma işlemlerini test verileriyle doğrula. Yeni istemcide şantiye silme `deleteWorkspace` callable fonksiyonuna bağlıdır.
7. Bildirimleri gerçek iPhone'da ön plan, arka plan, uygulamaya dönüş ve bildirime dokunma durumlarında dene. APNs anahtarı ve imzalama ayrıca gereklidir.

Veri katmanlarını ileride ortak koda taşımak ayrı bir mimari çalışmadır; bu düzeltme kapsamında yeni bir Firebase kütüphanesine geçilmedi.

## 3. Korunması gereken davranışlar (Android'de yapılan düzeltmeler)

Ortak koda taşırken (ya da Swift'i düzeltirken) bunların her biri aynen korunmalı. Parantez içi: Android'deki yeri.

**Görevler** (`TasksRepository.android.kt`)
- **Rastgele kimlik:** Yeni görev, proje ve kategori Firestore'un rastgele kimliğini alır. Ad, kimlik olarak kullanılmaz.
- **Kısmi güncelleme:** `updateTask` yalnız değişen alanları yazar (`changedTaskFields`, ortak kodda). Katkı (ilerleme) değişikliği transaction içinde sunucudaki listeye fark olarak eklenir (`mergeContribution`). Transaction başarısızsa hata döner; eski katkı listesini düz güncellemeyle yazmaz.
- **Güvenli taşıma:** Aktif↔Tamamlanan taşımada kaynak görev kilitlenir. Mesajlar 8 kayıtlık gruplarla önce hedefe kopyalanır (`_movedFrom` kaynağı belirtir); görev son transaction ile taşınır, eski mesajlar sonra temizlenir. Kopyalanan geçmiş mesajlar bildirim üretmez. Hatalar kullanıcıya döner; kilit sahibi ve zaman aşımı kuralları korunur.
- **Güvenli silme:** Alttan üste silinir: mesajlar → görev → kategori → proje. Hata olursa üst kayıt silinmez. Batch başına 450 işlem. Kanıt fotoğrafının iki sabit yolu da silinir (`deleteTaskTree`).
- **Tek dinleyici ağacı:** Tüm görevler şantiye başına tek dinleyici ağacıyla izlenir (`AllTasksHub`). Şantiye değişince eski ağaç kapanır, `stopObservingAllTasks` ile durur.
- **Doğru durum:** Şantiyeden çıkarılan kişi için `activeAssigneeEmails` alanı da güncellenir.
- **Şantiyeye özel iş adı:** Fotoğraf iş adı `task_photo_{ws}_{proje}_{kategori}_{görev}_{alt}`.

**Şantiye** (`WorkspaceRepository.android.kt`)
- **Ad tekrarı:** Aynı veya benzer adlı şantiye oluşturulamaz (`isEntityNameTaken` + transaction).
- **Tam silme:** Android ve iOS, `europe-west1` içindeki `deleteWorkspace` sunucu fonksiyonunu çağırır. Sunucu gerçek alt koleksiyonları (belgesiz eski ay klasörleri dahil) dolaşır; sabit yıl/ay listesi kullanmaz. Eski istemci davranışı yerine sunucu tüm ağacı temizler: görev projeleri, `Fisler/{kategori}/{Ay_Yıl}` (2024'ten gelecek yıla tüm aylar, eski `yyyy-MM` biçimi de), `ilerlemeler`, `CanliAkis`, `Izinler`, `BekleyenFisler`, `Sayaclar`, `Kullanicilar`. Sonra Storage klasörü, en son şantiye belgesi. Bir adım başarısız olursa şantiye belgesi silinmez.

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

**İlk dağıtım kaydı (2 Aralık 2026, sonraki denetim düzeltmelerinden önce):** Kullanıcı onayıyla Firestore kuralları ve fonksiyonlar `astrag-4768a` projesine yayımlandı. Dört bildirim fonksiyonu ve `migrateAccount`, `europe-west1` bölgesinde `ACTIVE`; canlı Firestore kuralları o tarihteki yerel dosyayla eşleşiyordu. 198 kural ve 58 sunucu testi geçti; dağıtım öncesi 58 test yeniden çalıştı. `migrateAccount` oturumsuz isteği `401 UNAUTHENTICATED` ile reddediyor. iOS istemcisi bu görevde değiştirilmedi, gerçek iPhone/APNs teslimatı henüz denenmedi. Önceki canlı kurallar ve dağıtım kaydı: [Firebase yedeği](firebase-backup-ios-20261202-173114/README.md).

### Mac'te iOS kodunu yazarken

- FirebaseMessaging'i bağla, Firebase'i başlat, bildirim iznini iste ve uzaktan bildirim kaydını yap. AppDelegate yönlendirmesi kapalıysa APNs token'ını `Messaging.messaging().apnsToken` alanına ilet.
- **APNs token'ını değil FCM token'ını** `Messaging.messaging().token` ile al. Token başlangıçta yoksa geldiğinde kaydet; `MessagingDelegate.messaging(_:didReceiveRegistrationToken:)` ile yenilenmesini de işle.
- Kuruluma ait kalıcı, 32–64 karakterli bir kimlikle `PushCihazlari/{installationId}` belgesini yaz. Alanlar yalnız `email`, `uid`, `token`, `enabled`, `platform`, `updatedAt` olmalı: `platform: "ios"`, `email: <oturumdaki küçük harfli e-posta>`, `uid: <Firebase Auth uid>`, `token: <FCM token>`, `enabled: <bildirim iznine göre bool>`, `updatedAt: FieldValue.serverTimestamp()`. Token boş olamaz ve en fazla 4096 karakterdir; aktif, izin verilen bir kullanıcı rolü gerekir. Token'ı genel kullanıcı profiline yazma.
- Kayıt yalnız açık Firebase hesabına bağlanmalı; hesap değişince güncelle, çıkışta oturumu kapatmadan sil (`releasePushDevice`). İzin/token değişiminde ve uygulamaya dönüşte yenile.
- Dokunma yönlendirmesini `PhoneNotificationRoute`/`phoneNotificationTarget` ile aynı yap: `kind`, `workspaceId`, `referenceId`, `projectId`, `categoryId`; ayrıca `schema`, `eventId`, `category`, `recipientEmail` doğrulamalarını koru. Aktif hesap ve Firebase oturumu alıcıyla eşleşmeli. İzinler izin bölümüne, görev mesajları ilgili konuşmaya açılmalı; soğuk açılış hedefini uygulama hazır olana kadar sakla.
- Arka plandaki APNs uyarısını ikinci bir yerel bildirimle çoğaltma. Ön plan/dokunma için `UNUserNotificationCenterDelegate` uygula. Telefon kapalıyken anlık teslimat olmaz; yeni cihazın 24 saatlik kuyruğu güncel yetki/durumu kontrol eder.
- Fiş bildirimi yoktur. Geçici `PUSH_NOTIFY_OWN_TASK_EVENTS` ayarını değiştirme; normalde gönderen kendi mesajının alıcılarından çıkarılır.

### Konsolda ve Xcode'da elle yapılacaklar

1. **Bundle ID'yi koru.** `iosApp/Configuration/Config.xcconfig` içinde değer artık sabit `com.astrag.mobile.web.AstragUygulama`. Team ID bu değere eklenmez; imzalama takımı ayrıca seçilir. Xcode Build Settings'teki çözülmüş değerin Firebase kaydıyla eşleştiğini doğrula.
2. Firebase Console'da `Astrag iOS`, `com.astrag.mobile.web.AstragUygulama` Bundle ID'siyle zaten kayıtlı. Son Xcode Bundle ID'siyle eşleştiğini kontrol et. Bu uygulamadan `GoogleService-Info.plist` dosyasını indir, Xcode'da doğru uygulama hedefine/bundle'a ekle.
3. Apple Developer hesabında APNs Auth Key (`.p8`) oluştur. Firebase Console → Project Settings → Cloud Messaging → ilgili iOS uygulamasına **Key ID ve Team ID ile** yükle. Özel `.p8` anahtarını Git'e koyma.
4. Xcode → Signing & Capabilities içinde doğru takımı seç; **Push Notifications** ve **Background Modes → Remote notifications** aç. İmzalama profilinin push yetkisini doğrula.
5. Canlı dağıtımdan sonra gerçek iPhone'da izin, görev, mesaj, sorun/çözülme; ön plan/arka plan, dokunma, çıkış, hesap değişimi ve tek seferlik tekrar gönderimi dene. Android akışını da kontrol et.

### Canlıya alma sınırı

Onayla çalıştırılan komutlar: `firebase.cmd deploy --only firestore:rules --project astrag-4768a` ve `firebase.cmd deploy --only functions --project astrag-4768a`. Dağıtım, `migrateAccount` yanında önceki görev/canlı akış/kullanıcı kapsamı kurallarını ve bekleyen kategori bildirimi değişikliklerini de içerdi. Yayımlanan kaynakların özetleri yedek klasöründeki `deployment.json` dosyasında. Storage ve indeksler bu dağıtımda yayımlanmadı; canlı Storage sürümü yerel dosyadan hâlâ farklı. Sonraki dağıtımlarda diskteki bekleyen değişiklikler ayrıca incelenmeli. Son kullanıcı talimatıyla kalıcı düzeltmeler main dalına pushlanacak; geçici test menüsü commit dışında kalacak.

## 6. Son denetim düzeltmeleri ve dağıtım durumu

[2 Aralık denetim düzeltmeleri](denetim-duzeltmeleri-20261202.md) değişiklikleri ve test sonuçlarını içerir. Bu bölümdeki yeni düzeltmeler henüz canlıya yayımlanmadı. Önceki dağıtımın başarılı olması yeni Storage, izin ve hesap taşıma düzeltmelerinin canlı olduğu anlamına gelmez.

Hesap taşıma, görev/mesaj/izin/fiş ve formen bağlantılarını tek transaction içinde korur. 450 yazma/silme sınırını aşarsa hiçbir kaydı değiştirmeden durur. Eski fotoğraf sahipliği yalnız sunucunun yazabildiği `UploadIdentities/{uid}` doğrulamasından gelir; istemci `previousEmails` alanını değiştirerek dosya sahiplenemez.

Şantiye silme işlemi özel `WorkspaceDeletions` kaydıyla tekrar denenebilir. Personel PDF'leri korunur; tek şantiyeli personel arşivlenir, ortak personelin diğer şantiyeleri kalır. iOS fiş fotoğrafları kalıcı, hesaba bağlı kuyrukta tutulur; Apple'ın uygulamayı askıya aldığı süre boyunca kesintisiz çalışma garantisi yoktur, uygulamaya dönüş/ağ/oturum tetiklerinde tekrar denenir.

## 7. iOS Firebase yeniden kontrolü — 3 Aralık 2026

Bu kontrolde canlı kaynaklar salt okunur incelendi; kural/fonksiyon dağıtımı veya telefona deneme bildirimi yapılmadı.

- Yerel Firestore/Storage emülatör testleri: **249 başarılı, 0 hata**. Bildirim/fonksiyon testleri: **70 başarılı, 0 hata**; JavaScript sözdizimi kontrolü de başarılı. Bu sonuçlar yerel kaynaklar içindir, eski canlı kaynakların aynı testleri geçtiği anlamına gelmez.
- Canlı Firestore kuralı `PushCihazlari` kaydında `ios` platformunu kabul ediyor. Firebase'deki iOS uygulaması `ACTIVE`, Bundle ID `com.astrag.mobile.web.AstragUygulama`; yerel uygulamayla eşleşiyor.
- Canlı Storage kuralları platformdan bağımsız. Şantiye resimleri/PDF'leri ve yetkili personel PDF erişimi mevcut. Şantiye resmi MIME kontrolü `image/.*`; yalnız JPEG şartı yok. Personel belgeleri ise PDF olmalı. Yerel iOS yükleyicileri fotoğrafları `image/jpeg`, personel belgelerini `application/pdf` ve ilgili sahiplik bilgileriyle gönderiyor.
- Canlı cihaz kayıtlarında iki `ios` kaydı var; biri `enabled: true`, diğeri kapalı. Son iOS kayıt güncellemesi **3 Aralık 2026, 12:13 Türkiye saati**. Bu sayı fiziksel cihaz veya kullanıcı sayısı olarak yorumlanmamalı; kurulum kayıtlarının sayısıdır.
- Dört bildirim fonksiyonu `ACTIVE`; FCM API açık. Her birinin yayımlanan kaynak arşivi okunarak iOS APNs `alert` başlık/metni, varsayılan ses ve iOS tekrar gönderim desteği doğrulandı. Android veri yükü korunuyor. Yerel Release push entitlement değeri `production`, Debug değeri `development`.
- İlk kontrolün yalnız `ERROR` düzeyindeki mesaj metinlerini taraması APNs tanı satırlarını kaçırdı. Aynı gün yapılan ayrıntılı kontrolde `DEFAULT` düzeyinde `Invalid APNs credential` ve HTTP 500 kayıtları bulundu. iPhone APNs kimlik bilgisi düzeltilmeli. [Bildirim teslimatı düzeltmesi](bildirim-teslimati-20261203.md) bu hatanın Android alıcılarını da durdurmasını giderir. Yeni telefona gerçek arka plan bildirimi ilk kontrolde gönderilmedi; yüklü TestFlight paketinin imzalı entitlement'ları da incelenmedi.
- **Canlı ile yerel kaynaklar eşit değil.** Firestore yayımı 2 Aralık, Storage yayımı 26 Kasım tarihli. Son izin onay hiyerarşisi, görev taşıma/mesaj koruması, yükleme sahipliği ve pasif hesap Storage kısıtları henüz canlıya alınmamış. Bildirim kodunda da taşınmış mesajı yeni mesaj gibi göndermeme ve gönderimden hemen önce platform bağını tekrar kontrol etme düzeltmeleri bekliyor. iOS temel desteği canlıda mevcut; güncel güvenlik düzeltmeleri ve cihazda uçtan uca doğrulama ayrı tamamlanmalı.

Kontrolün yerel kanıtları `build/ios-rules-storage-check.log`, `build/ios-push-check-tests.log`, `build/ios-live-rules-status.json`, `build/ios-live-device-source-check.json` ve `build/ios-live-source-comparison.json` dosyalarında tutuldu. Cihaz token'ları rapora yazılmadı.
