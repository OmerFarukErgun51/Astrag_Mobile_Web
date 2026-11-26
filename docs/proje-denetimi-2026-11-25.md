# Astrag proje denetimi

25 Kasım 2026 tarihinde çalışma ağacındaki mevcut kod incelendi. Proje Kotlin Multiplatform ve Compose ile Android ve iOS hedefliyor. 26 Kasım 2026 tarihinde Android derleme hatası giderildi. İkinci adımda kullanıcının kendi şantiye onayını değiştirmesi ve yeni hesapta ana admin bayrağı oluşturması depodaki kurallarda engellendi; 60 yerel emulator testi başarılı. Bu kurallar henüz canlıya dağıtılmadı. Diğer yetkilendirme ve iOS bulguları açık; yayın öncesinde açık P1 bulguları giderilmeli.

Denetim, mevcut yerel değişiklikleri ve henüz Git'e eklenmemiş bildirim dosyalarını da kapsar. İlk düzeltmede androidApp modülüne Firebase Auth ve Fragment bağımlılıkları eklendi; Fragment sürümü katalogda tanımlandı. Önceden var olan yerel değişiklikler korundu. Canlı Firebase projesine yazma, veri silme veya kural dağıtımı yapılmadı. Kurallarla ilgili sonuçlar depodaki kuralların analizidir; canlı ortamda hangi sürümün dağıtıldığı doğrulanmadı. iOS derlemesi Windows üzerinde çalıştırılamadı. Cihaz üzerinde ekran, kamera, bildirim teslimi ve erişilebilirlik doğrulaması ayrıca gerekir.

P1: yayın öncesi giderilmesi gereken derleme, yetkilendirme, veri kaybı veya temel işlev sorunu. P2: işlev doğruluğu, güvenilirlik ve bakım sorunu.

## Çalıştırılan kontroller

| Kontrol | Sonuç |
| --- | --- |
| Ortak Android kaynaklarının derlenmesi | Başarılı; kullanım dışı API ve bazı tip uyarıları var |
| Android debug uygulaması | 26 Kasım düzeltmesinden sonra başarılı; debug APK üretildi |
| Ortak Android host testleri | 71 test, 0 başarısızlık, 0 hata |
| Android lint | 26 Kasım düzeltmesinden sonra başarılı; engelleyici hata yok, uyarılar sürüyor |
| iOS derleme ve simülatör testleri | Windows ortamında çalıştırılamadı |
| Firebase üyelik kurallarının emulator testleri | 60 test, 0 başarısızlık; gerçek Firebase kural motoru, yalnız demo-astrag-security yerel projesi |

İlk çevrimdışı Gradle denemesi eksik AAPT2 önbelleği nedeniyle durdu. Ağ erişimli denemede bu aşama geçildi ve gerçek Kotlin derleme hatasına ulaşıldı. Eksik önbellek proje hatası olarak sayılmadı. 26 Kasım düzeltmesinden sonraki assembleDebug, testAndroidHostTest ve lintDebug ortak çalıştırması BUILD SUCCESSFUL ile tamamlandı; configuration cache bu doğrulamada kapalıydı.

Kullanılan komutlar:

```text
.\gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:lintDebug --console=plain --no-configuration-cache
.\gradlew.bat :shared:testAndroidHostTest :androidApp:lintDebug --continue --console=plain --no-configuration-cache
firebase.cmd emulators:exec --only firestore --project demo-astrag-security --config firebase.test.json "npm.cmd --prefix tests/firebase test"
```

Test grupları: AdminPermissions 12, ExpenseStats 18, ReceiptOcr 15, RelativeTime 12, WorkspaceMembership 9, WorkspaceRename 3 ve iki örnek test. Bu testlerin geçmesi, Firebase yetkilendirmesinin veya cihazdaki akışların doğru olduğunu göstermiyor.

## Derleme ve güvenlik bulguları

### 1 Android derleme hatası giderildi

**P1 — 26 Kasım 2026 tarihinde çözüldü.** [Bildirim servisi](C:/Projects/Astrag_Mobile_Web/androidApp/src/main/kotlin/com/astrag/mobile/web/notifications/AstragFirebaseMessagingService.kt:5), FirebaseAuth içe aktarıyordu; androidApp modülünde doğrudan auth bağımlılığı olmadığı için derleme başarısızdı. [androidApp bağımlılıklarına](C:/Projects/Astrag_Mobile_Web/androidApp/build.gradle.kts:23) firebase-auth eklendi. Shared modülündeki implementation bağımlılıklarını topluca dışarı açmak yerine, kullanan modülün bağımlılığı açıkça tanımlandı.

Derleme geçince lint, MainActivity.registerForActivityResult çağrısında InvalidFragmentVersionForActivityResult hatası bildirdi. dependencyInsight ile debugCompileClasspath'te Fragment 1.1.0, debugRuntimeClasspath'te 1.5.7 seçildiği doğrulandı. Fragment 1.5.7 katalogda tanımlanıp androidApp modülüne doğrudan eklendi; çalışma zamanında zaten kullanılan sürüm derleme sırasında da görünür oldu. Lint hatası bastırılmadan giderildi.

Doğrulama: assembleDebug başarılı, 71 ortak testte 0 başarısızlık/0 hata, lintDebug başarılı. Cihazda gerçek Google girişi ve bildirim teslimi bu bağımlılık doğrulamasının kapsamına dahil değildir.

### 2 Kullanıcının kendi şantiye erişimini onaylaması engellendi

**P1 — 26 Kasım 2026 tarihinde depoda düzeltildi; canlı dağıtım bekliyor.** Kullanıcının kendi profilinde değiştirebildiği alanlar sınırlandırıldı. Yeni üyelik onayı, ban silme, onaylayan/tarih/kimlik alanlarını değiştirme ve şantiye kopyası üzerinden sahte yetki yazma engellendi. Onaylı şantiyeler arasında geçiş ve pending katılım isteği korunuyor. Şantiye kurucusunun ilk üyeliği ile müdürün genel erişimi açıkça tanımlı istisnalar; görevden alınan veya banlanan kurucu ilk katılım istisnasını yeniden kullanamıyor. Yetkilinin başkasının onay listesini değiştirmesi, değişen şantiyedeki yetkisine bağlı.

Android üyelik transaction'ında yeni katılım damgaları hem global profile hem ayna kaydına aynı değerle yazılıyor. İK'nın oturum açınca kendini tüm şantiyelere onaylı eklemesi kaldırıldı; mevcut üyelikleri korunur, yeni atamayı yetkili yapar. Şantiye kurucusu alanı ilk yazımda doğrulanır ve sonradan değiştirilemez. Bu alan kontrolü, kurucu kimliği değiştirilerek ilk üyelik istisnasının aşılmasını önler.

Doğrulama: 60 Firestore emulator testi başarılı. İlk 40 test eski kurallarda 24 güvenlik başarısızlığı gösteriyordu; düzeltmelerden sonra tamamı geçti. Storage aynı korunan global approvedWorkspaceIds alanını kullanmayı sürdürüyor; Storage emulator testi bu adımda çalıştırılmadı. Test komutları ve istemci geçiş notları [test README dosyasında](C:/Projects/Astrag_Mobile_Web/tests/firebase/README.md). Alan sınırlama yöntemi [Firebase alan güvenliği belgelerinde](https://firebase.google.com/docs/firestore/security/rules-fields) açıklanıyor. Mevcut veritabanındaki geçmiş onayların kaynağı bu değişiklikle otomatik denetlenmez veya geri alınmaz.

### 3 Yeni hesapta sahte ana admin bayrağı engellendi

**P1 — 26 Kasım 2026 tarihinde depoda düzeltildi; canlı dağıtım bekliyor.** [Hesap oluşturma kuralı](C:/Projects/Astrag_Mobile_Web/firestore.rules:186) isPrimaryAdmin=false, primaryAdminSince=0, boş rol ve boş onay listesi gerektiriyor. Belge e-postası ve varsa UID, oturumla eşleşmeli. İlk kayıt ve kişinin normal profil güncellemeleri üzerinden sahte admin/ana admin, kimlik veya onay metadatası oluşturulması emulator testleriyle reddediliyor. Yetkili admin yönetim işlemleri korunuyor.

### 4 Kullanıcı yönetimi şantiye sınırına bağlı değil

**P1 — Kısmen düzeltildi; açık.** İkinci adımda onay listesindeki ekleme/çıkarma işlemleri ve şantiye üye aynaları ilgili şantiyedeki yetkiye bağlandı; formen global kullanıcı güncelleme kolundan çıkarıldı. Manager'ın yabancı şantiyeyi değiştirmesi/silmesi ve kurucu kimliğini değiştirmesi de engellendi. Ancak [global kullanıcı güncelleme ve silme](C:/Projects/Astrag_Mobile_Web/firestore.rules:216) için tüm alanları kapsayan şantiye yetki modeli henüz tamamlanmadı: onay listesini değiştirmeyen rol/profil güncellemeleri ile global hesap silme rütbe ağırlıklı kalıyor. Bu işlemler sonraki yetkilendirme adımında ele alınmalı; bu bulgu kapatılmış sayılmıyor.

### 5 Hassas verilerin görünürlüğü yalnız arayüzde sınırlandırılmış

**P1 — Kural analizi.** [Global kullanıcı okuma](C:/Projects/Astrag_Mobile_Web/firestore.rules:181) tüm oturum açmış hesaplara açık; [izinler](C:/Projects/Astrag_Mobile_Web/firestore.rules:325) ve fişler tüm onaylı şantiye üyelerine okunabiliyor. Uygulamadaki canSeeLeaveOf ve fiş sahibine göre filtreleme bu indirme yetkisini daraltmıyor. Telefon, üyelik, çıkarılma gerekçesi ve aynı global belgede saklanan FCM token gibi alanlar da global belgeyle birlikte okunur. Davet kodları da bütün oturum açmış hesapların okuyabildiği şantiye belgelerinde.

Özel profil, cihaz tokenları ve yönetim alanları ayrı belgelerde tutulmalı. İzin/fiş sorguları ve kuralları gerçek görünürlük matrisiyle uyumlu olmalı. Firestore okuma izni belge düzeyindedir; aynı belgenin belirli alanlarını istemciden gizlemek için ayrı belge gerekir. [Firebase açıklaması](https://firebase.google.com/docs/firestore/security/rules-fields).

### 6 İzin onayında rütbe matrisi sunucuda uygulanmıyor

**P1 — Kural analizi.** [İzin güncelleme kuralı](C:/Projects/Astrag_Mobile_Web/firestore.rules:338), canManageWorkersRole olan herkese başkasının iznini değiştirme izni veriyor. Böylece mühendis, uygulamadaki canApproveLeaveOf matrisine aykırı olarak daha üst rütbenin talebini onaylayabilir veya onayını bozabilir. Talep sahibinin pending kaydını güncelleme kolu da workerEmail gibi sahiplik alanlarını sabitlemiyor. Create kolunda yetkilinin kendi adına doğrudan approved talep oluşturmasını engelleyen aynı kontrol yok. Sunucu kuralı hedefin güvenilir rolünü, sahipliğin değişmezliğini ve geçerli durum geçişlerini doğrulamalı.

### 7 Sohbet ve canlı akışta kimlik taklidi yapılabiliyor

**P1 — Kural analizi.** [Mesaj kuralı](C:/Projects/Astrag_Mobile_Web/firestore.rules:468), her onaylı üyeye tüm mesajlarda read/write veriyor. Başkasının mesajı değiştirilebilir veya silinebilir; authorEmail çağıran kullanıcıya bağlı değil. [Canlı akış oluşturma](C:/Projects/Astrag_Mobile_Web/firestore.rules:411) da actorEmail doğrulamıyor. Başkası adına olay/mesaj üretilebilir. Mesaj oluşturma sahiplikle, değiştirme/silme ise sahiplik ve yetkiyle sınırlandırılmalı; sistem olaylarının güvenilir süreç tarafından üretilmesi tercih edilmeli.

### 8 Her onaylı üye başkasının kanıt dosyasını silebiliyor

**P1 — Kural analizi.** [Storage kuralı](C:/Projects/Astrag_Mobile_Web/storage.rules:48), bütün şantiye ağacında üyeye create/update/delete veriyor. Firestore ödenmiş fişi işçinin değiştirmesini engellese bile o fişin fotoğrafı Storage üzerinden silinebilir veya değiştirilebilir. Boyut ve MIME sınırlaması sahipliği korumuyor. Fiş/görev/mesaj dosyalarının değiştirme ve silme yetkisi ilgili kaydın sahibi, ödeme durumu ve rolüyle tutarlı olmalı.

## iOS bulguları

### 9 iOS farklı Firebase koleksiyonlarına bağlanıyor

**P1 — Kaynakta doğrulandı.** [Swift koleksiyon sabitleri](C:/Projects/Astrag_Mobile_Web/iosApp/iosApp/FirebaseRepositories.swift:11) Şantiyeler, Kullanıcılar, İzinler, CanlıAkış, GörevKategorileri ve Fişler kullanıyor. Android ve kurallar Santiyeler, Kullanicilar, Izinler, CanliAkis, GorevKategorileri ve Fisler kullanıyor. Bunlar ayrı Firestore yollarıdır. Depodaki kurallar dağıtıldığında Swift'in bu yolları izin kapsamı dışında kalır; Android verisi de okunmaz. Platformların şeması birleştirilmeli ve varsa eski verinin taşınması planlanmalı.

### 10 iOS Google girişi gerçek giriş başlatmıyor

**P1 — Kaynakta doğrulandı.** [Swift giriş köprüsü](C:/Projects/Astrag_Mobile_Web/iosApp/iosApp/FirebaseRepositories.swift:32), mevcut Firebase kullanıcısı yoksa mock_ios_uid ve test hesabı döndürüyor. Firebase üzerinde oturum açmıyor. [Kotlin fallback](C:/Projects/Astrag_Mobile_Web/shared/src/iosMain/kotlin/com/astrag/mobile/web/presentation/auth/GoogleAuth.ios.kt:24) de sahte kullanıcı döndürüyor. Xcode projesinde GoogleSignIn ürünü bağlı değil. Temiz kurulumda gerçek hesapla giriş ve kural korumalı veri erişimi bu kodla tamamlanamaz. Gerçek Google/Firebase giriş akışı uygulanmalı.

### 11 Swift repository kurucusu ortak arayüzün gerisinde

**P1 — Statik arayüz uyuşmazlığı; macOS derlemesi gerekli.** [UsersRepository](C:/Projects/Astrag_Mobile_Web/shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt:78), varsayılan değeri olmayan reconcilePrimaryAdmin ve syncFcmToken parametrelerini içeriyor. [Swift kurucu çağrısı](C:/Projects/Astrag_Mobile_Web/iosApp/iosApp/FirebaseRepositories.swift:52) bu parametreleri sağlamadan kapanıyor. Güncel Shared framework ile Swift derlemesinin bu eksikleri bildirmesi beklenir. Köprü güncellenip temiz Xcode derlemesi alınmalı.

### 12 iOS şantiye katılımı ve onayı ortak üyelik modelini güncellemiyor

**P1 — Kaynakta doğrulandı.** [Swift approveUser](C:/Projects/Astrag_Mobile_Web/iosApp/iosApp/FirebaseRepositories.swift:100) yalnız status, role ve approvedByEmail yazıyor; approvedWorkspaceIds eklemiyor ve şantiye üye aynasını güncellemiyor. approvedByEmail alanını ortak modeldeki map yerine String yapıyor. [updateUserWorkspace](C:/Projects/Astrag_Mobile_Web/iosApp/iosApp/FirebaseRepositories.swift:153) de workspaceIds/approvedWorkspaceIds listelerini yönetmiyor. Koleksiyon adları düzeltilse bile üyelik yetkisi, listeleme ve bildirimler tutarsız kalır. Android ile aynı üyelik geçişi atomik uygulanmalı.

### 13 iOS admin alanları model köprüsünde kayboluyor

**P1 — Kaynakta doğrulandı.** [createUserIos](C:/Projects/Astrag_Mobile_Web/shared/src/iosMain/kotlin/com/astrag/mobile/web/data/ModelHelpers.ios.kt:6), isAdmin, isPrimaryAdmin ve primaryAdminSince almıyor. Swift docToUser bu yardımcıyı kullanıyor; dolayısıyla gerçek admin bile varsayılan false bayraklarıyla oluşur. Swift userToData da bu yönetim alanlarını içermiyor. Tam belge yazımında korunan admin alanları silinmeye çalışılabilir ve kurallara takılabilir. Okuma ve yazma şeması birlikte düzeltilmeli.

### 14 iOS fotoğraf ve dışa aktarma işlevleri tamamlanmamış

**P1 — Kaynakta doğrulandı.** [Swift fotoğraf yükleme](C:/Projects/Astrag_Mobile_Web/iosApp/iosApp/FirebaseRepositories.swift:1470), gerçek dosya yerine picsum.photos adresi döndürüyor; ilerleme fotoğrafında da aynı davranış var. Receipt save, yerel photoPath değerini olduğu gibi buluta yazıyor. [TaskNetworkImage](C:/Projects/Astrag_Mobile_Web/shared/src/iosMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.ios.kt:13) yalnız “Görsel” metni çiziyor; [fiş resmi yükleyici](C:/Projects/Astrag_Mobile_Web/shared/src/iosMain/kotlin/com/astrag/mobile/web/presentation/receipts/ReceiptExport.ios.kt:9) null döndürüyor. Fiş, görev ve izin exporter'ları dosya üretmeden “İndirme simüle edildi” ile başarılı sonuç döndürüyor. Gerçek Storage, resim gösterimi ve dosya paylaşımı uygulanmalı; tamamlanana kadar başarı mesajı gösterilmemeli.

### 15 iOS kamera kullanım açıklaması eksik

**P1 — Statik yapılandırma bulgusu; cihaz doğrulaması gerekli.** [Kamera açma kodu](C:/Projects/Astrag_Mobile_Web/shared/src/iosMain/kotlin/com/astrag/mobile/web/presentation/receipts/ReceiptOcr.ios.kt:128) UIImagePickerController ile kamerayı açıyor. Info.plist ve Xcode build settings içinde NSCameraUsageDescription yok. Kamera erişimi için gerekli açıklama eklenmeli; galeri fallback davranışının gerektirdiği gizlilik alanları da cihazda kontrol edilmeli. Bu açıklama gereksinimi [Apple kamera izinleri belgesinde](https://developer.apple.com/documentation/avfoundation/requesting-authorization-to-capture-and-save-media) belirtiliyor.

### 16 iOS hava durumu ve çeviri sabit test sonuçları döndürüyor

**P2 — Kaynakta doğrulandı.** [Hava durumu](C:/Projects/Astrag_Mobile_Web/shared/src/iosMain/kotlin/com/astrag/mobile/web/presentation/dashboard/Weather.ios.kt:10) her zaman İstanbul, 24.5 derece ve açık hava gösteriyor; konum açık kabul ediliyor ve ayar açma işlemi boş. Localization.ios.kt çeviri yerine metnin başına [EN] ekliyor. activityRepository de Swift initialize içinde bağlanmadığı için bellek içi fallback kullanılıyor. Bu özellikler gerçek platform işlevleriyle tamamlanmalı veya durumları kullanıcıya doğru gösterilmeli.

## Veri bütünlüğü ve oturum bulguları

### 17 Şantiye silme gerçek veri ağacını temizlemiyor

**P1 — Kaynakta doğrulandı.** [deleteGorevKategorileri](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt:311), proje belgesinin hemen altında Aktif/Tamamlanan arıyor. Gerçek yol proje/Kategoriler/kategori/Aktif veya Tamamlanan. [Fiş silme](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt:362), yyyy-MM aylarını tarıyor; gerçek kayıtlar Kasım_2026 biçiminde. BekleyenFisler ve Sayaclar da düz silme listesinde yok. Birçok alt silme hatası onComplete ile başarı gibi geçiliyor, üst şantiye silinebiliyor.

Sonuç: görevler, mesajlar ve fişler yetim kalabilir. Aynı şantiye kimliği yeniden kullanılırsa eski verilere yeniden erişim riski oluşur. Sunucu tarafında gerçek ağacı izleyen, hataları raporlayan silme işi uygulanmalı. Firestore SDK ile üst belge silmek alt koleksiyonları otomatik silmez. [Firebase silme davranışı](https://firebase.google.com/docs/firestore/manage-data/delete-data).

### 18 Aynı isimli şantiye oluşturma mevcut şantiyenin üzerine yazıyor

**P1 — Kaynakta doğrulandı.** [createWorkspace](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/WorkspaceRepository.android.kt:48), belge kimliğini görünen addan türetiyor ve varlık kontrolü yapmadan set(data) çağırıyor. Aynı adla veya A/B ile A-B gibi temizleme sonrası aynı kimliğe gelen iki adla oluşturma mevcut belgeyi günceller. Davet kodu ve kurucu alanı değişir, alt veriler kalır. Otomatik belge kimliği ve ad tekilliği gerekiyorsa transaction ile ayrı indeks kullanılmalı.

### 19 Şantiye ve hesap değişince eski dinleyiciler çalışmaya devam ediyor

**P1 — Kaynakta doğrulandı.** [App ana dinleyicileri](C:/Projects/Astrag_Mobile_Web/shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt:143) LaunchedEffect içinde kuruluyor; repository gözlem fonksiyonlarının çoğu iptal fonksiyonu döndürmüyor. [observeAllTasksImpl](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt:728) kök ve iç dinleyicilerini kapatacak dış arayüz sunmuyor. Coroutine bitmesi Firebase listener'ını kaldırmaz. Yenileme dinleyici sayısını artırabilir; eski şantiyeden gelen callback yeni ekranın listesini değiştirebilir. Gözlem API'leri iptal fonksiyonu veya callbackFlow sunmalı; App yaşam döngüsünde kapatılmalı. [Firebase dinleyici kapatma gereği](https://firebase.google.com/docs/firestore/query-data/listen).

### 20 Çıkış Firebase oturumunu kapatmıyor

**P1 — Kaynakta doğrulandı.** [Çıkış callback'i](C:/Projects/Astrag_Mobile_Web/shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt:911) currentUser=null yapıyor. FirebaseAuth.signOut ve FCM kullanıcı bağını kaldırma akışı yok. Firebase oturumu ve arka plan işleri eski kimlikle çalışabilir. Global kullanıcı belgesi silindiğinde de taze kullanıcı bulunamaması yalnız return ile geçiliyor; açık oturum hemen düşürülmüyor. Gerçek auth çıkışı, gözlemlerin iptali, hesapla ilgili işlerin yönetimi ve yerel ekran durumunun temizliği birlikte uygulanmalı.

### 21 Hesap taşıma mevcut güvenlik kurallarıyla tamamlanamıyor

**P1 — Kod ve kural uyuşmazlığı.** [migrateUser](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt:302), eski profili rol ve onaylarıyla yeni e-posta belgesine set ediyor. Yeni belge create kuralı role boş ve isAdmin false istiyor. Rol atanmış kullanıcının taşıması bu aşamada reddedilir. Yeni Google hesabıyla oturum açıldıktan sonra eski belgeyi silmek için de güvenilir yetki devri yok. İki kimliğin sahipliği doğrulanan sunucu işlemi veya email yerine sabit UID temelli profil modeli gerekir.

### 22 Çoklu çalışan ilerlemesi eşzamanlı kayıtta kaybolabilir

**P1 — Eşzamanlılık riski kaynakta açık.** [Katkı hesaplama](C:/Projects/Astrag_Mobile_Web/shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/tasks/TasksScreen.kt:1301), ekrandaki task.assignees kopyasından toplamı hesaplıyor. [saveTask](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt:359), tam belgeyi batch.set ile yazıyor; transaction ile güncel kaydı okumuyor. İki cihaz aynı sürümden farklı kişilerin katkısını yazarsa son yazım öncekinin katkısını silebilir. Katkılar kişi bazında ayrı belgeler veya transaction ile güncellenmeli. Aynı durum mesaj özetinin eski task kopyasıyla ezilmesine de yol açabilir.

### 23 Şantiye onayı hedef şantiye kimliğini taşımıyor

**P1 — Kaynakta doğrulandı.** [Şantiye detayındaki onay](C:/Projects/Astrag_Mobile_Web/shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/workspace/WorkspacesScreen.kt:683), yalnız person ve role gönderiyor. [approveUser](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt:198), hedef olarak kişinin global workspaceId alanını okuyor. Yetkilinin açtığı şantiye ile çalışanın aktif şantiyesi farklıysa yanlış şantiye onaylanabilir. Ayrıca PersonCard pending durumunu o şantiye üyeliği yerine global workspaceStatus üzerinden çıkarıyor; başka şantiyede approved kişi burada pending olsa da onay düğmesi görünmeyebilir. Onay API'si açıkça workspaceId almalı, durum seçili şantiyedeki onay listesinden türetilmeli.

### 24 Fiş yükleme işleri şantiye bazında benzersiz değil

**P1 — Kaynakta doğrulandı.** [WorkManager adı](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt:198) sync_FIS-00001 gibi yalnız receipt.id içeriyor. Sayaç her şantiyeye özel olduğu için A ve B şantiyelerinde aynı fiş kimliği normaldir. ExistingWorkPolicy.REPLACE ile ikinci şantiyenin işi birincinin fotoğraf yüklemesini iptal eder; silmede de aynı çakışma vardır. İş anahtarı workspaceId ve receipt.id içermeli; eski iş adlarından geçiş ele alınmalı.

### 25 Fiş taşıma önce eski kaydı siliyor

**P1 — Kaynakta doğrulandı.** [Kategori veya tarih değişikliği](C:/Projects/Astrag_Mobile_Web/shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt:985), önce deleteReceipt, ardından saveReceipt çağırıyor ve silme sonucunu yok sayıyor. Silme başarılı, yeni yazma başarısız olursa fiş kaybolur. Tersi durumda kopya kayıt oluşabilir. Kaynak ve hedef Firestore belgeleriyle bekleyen fiş aynası aynı batch içinde taşınmalı; Storage taşıma durumu ayrı izlenmeli.

### 26 Bekleyen fiş aynası ana kayıtla atomik değil

**P2 — Kaynakta doğrulandı.** [saveReceipt](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt:165), asıl belgeyi ve aynayı ayrı yazıyor; onDone(true) sunucu sonucu gelmeden çağrılıyor. payReceipt ve deleteReceipt de asıl belgeyle aynayı ayrı değiştiriyor. Kısmi başarısızlıkta yönetim sayaçları ve ödeme listeleri ayrışabilir. [ReceiptSyncWorker](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptSyncWorker.kt:108) photoPath alanını yalnız asıl belgede güncelliyor; ayna yerel cihaz yolu taşımaya devam edebilir. Aynı Firestore işleminin parçaları batch ile yazılmalı; yerel kuyruk kabulü ile sunucu başarısı farklı durumlar olmalı.

### 27 Tüm zamanlar raporu yalnız sınırlı ayları kapsıyor

**P2 — Kaynakta doğrulandı.** [candidateMonthFolders](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/ReceiptsRepository.android.kt:48), geçmiş 24 ve gelecek 2 ayı içeren 27 klasör üretiyor. fetchAllReceiptsAllTime ve bekleyen fiş onarımı bununla çalışıyor. Daha eski kayıtlar genel rapordan ve onarımdan sessizce dışarıda kalır. Ay indeksi veya sorgulanabilir ortak fiş koleksiyonu kullanılmalı; o zamana kadar tarih kapsamı ekranda açıkça belirtilmeli. Her tam tarama ayrıca 27 × 6 = 162 koleksiyon sorgusu başlatıyor.

### 28 Mevcut kullanıcı tokenı girişte senkronlanmıyor

**P1 — Kaynakta doğrulandı.** [syncFcmToken](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt:803) ve FcmTokenManager tanımlanmış, fakat giriş akışında çağrılmıyor. onNewToken kullanıcı girişinden önce çalışırsa token yalnız yerel saklanıyor; sonradan girişte bu değer buluta taşınmıyor. Hesap değiştirince eski kullanıcı belgesinden token kaldırma da yok. Aynı tokenın hesaplar arasında yanlış bağlanması ve bildirimin hiç ulaşmaması olasılığı var. Auth durumuna bağlı cihaz kaydı ve çoklu cihaz token koleksiyonu kullanılmalı. Depoda bildirimleri gönderen sunucu işlevi de görünmüyor; bu nedenle uçtan uca push teslimi ayrıca doğrulanmalı.

### 29 İstemci eksik tarihleri uydurarak buluta yazıyor

**P2 — Kaynakta doğrulandı.** [Global kullanıcı gözlemcisi](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt:166), approvedAt eksikse e-posta hash'inden 0–9 gün öncesine yapay tarih üretiyor ve kaydediyor. LeavesRepository eski createdAt için yılı 365, ayı 30 gün varsayan yaklaşık hesap yapıp belgeyi değiştiriyor. Bunlar gerçek kayıt/onay zamanı değildir. Dinleyici sırasında veri değiştirmek ek yazım ve izin hataları da doğurur. Bilinmeyen tarih bilinmiyor kalmalı; geçmiş kayıt onarımı açık ve güvenilir bir veri göçüyle yapılmalı.

### 30 İşçi mesajı görev bildirim özetini güncelleyemiyor

**P2 — Kod ve kural uyuşmazlığı.** [addProgressUpdate](C:/Projects/Astrag_Mobile_Web/shared/src/androidMain/kotlin/com/astrag/mobile/web/data/TasksRepository.android.kt:529), mesajdan ayrı olarak task üzerindeki lastMessageAt ve lastMessageBy alanlarını yazıyor. İşçi için [izin verilen değişiklikler](C:/Projects/Astrag_Mobile_Web/firestore.rules:457) bu alanları içermiyor. Mesaj kaydı başarılı olurken özet yazımı reddedilir; hata dinlenmiyor. Böylece okunmamış mesaj ve bildirim göstergeleri eksik kalabilir. Özet güvenilir sunucu tetikleyicisiyle veya gönderen doğrulamalı sınırlı bir kural ve atomik işlemle güncellenmeli.

## Yapılandırma ve bakım değerlendirmesi

Android Manifest'te allowBackup=false ve FileProvider exported=false ayarları olumlu. Storage dosya boyutu ve MIME kısıtları içeriyor. Rol matrisi ve bazı saf işlevler için anlamlı ortak testler bulunuyor. Görev ekranındaki proje/kategori gözlemlerinin bir kısmı DisposableEffect ile doğru kapatılıyor; sorun özellikle App düzeyindeki uzun ömürlü gözlemlerde.

Firestore disk önbelleği CACHE_SIZE_UNLIMITED olarak ayarlanmış; fotoğraf işçileri yerel dosyaları kalıcı tutuyor. Uzun süreli kullanımda disk büyümesi için sınır ve temizlik politikası gerekir. Release küçültmesi kapalı; bu doğrudan güvenlik bulgusu sayılmadı, ancak paket boyutu ve yayın süreci kapsamında değerlendirilmeli. Lifecycle beta ve Material3 alpha bağımlılıkları var; yükseltme önermeden önce sürüm uyumluluğu cihaz matrisiyle doğrulanmalı.

App.kt ve TasksScreen.kt içinde iş akışı, veri erişimi ve UI yoğun şekilde birleşmiş. TasksViewModel boş. Bu yapı özellikle hesap/şantiye geçişleri ve eşzamanlı kayıtların bağımsız testini zorlaştırıyor. Önce güvenlik ve veri bütünlüğü düzeltmeleri yapılmalı; ardından gözlemler ve iş kuralları test edilebilir katmanlara taşınmalı.

README genel proje şablonu düzeyinde. Firebase bootstrap, ana admin atama, kural dağıtımı, Android imzalama, iOS giriş yapılandırması ve test ortamı adımları belgeye eklenmeli. Depoda bu denetimde CI yapılandırması veya otomatik Firebase kural test paketi bulunmadı. Kamuya açık Firebase istemci API anahtarları tek başına gizli sunucu anahtarı olarak değerlendirilmedi.

## Düzeltme sırası ve kabul kontrolleri

1. **Tamamlandı:** Android firebase-auth bağımlılığı ve Fragment classpath uyumsuzluğu düzeltildi; assembleDebug, 71 host testi ve lintDebug başarılı.
2. **Kısmen tamamlandı:** Kendi kendini onaylama, sahte ana admin oluşturma, üyelik metadatası taklidi ve farklı şantiyenin onay listesine müdahale için 60 yerel test başarılı. Güncel istemciyle birlikte kural dağıtımı gerekli. Global kullanıcı yönetiminin kalan kapsam kontrolleri, izin rütbesi, mesaj taklidi ve dosya sahipliği hâlâ açık.
3. Şantiye silme ve oluşturma çakışmasını düzelt. Silme sonrası bütün görev/mesaj/fiş/ayna/sayaç ve Storage yollarının temizlendiğini, aynı adla yeni şantiyede eski verinin görünmediğini test et.
4. Oturum çıkışı ve listener yaşam döngüsünü düzelt. A → B şantiye, A → B hesap ve ardışık yenilemelerde eski callback'lerin yeni ekranı değiştiremediğini doğrula.
5. Katkı ve fiş işlemlerini atomik yap. İki cihazın eşzamanlı katkısını, ağ kesintisinde fiş taşımayı ve aynı FIS kimliğinin iki şantiyede yüklenmesini test et.
6. iOS köprüsünü güncel ortak arayüz ve aynı Firebase şemasıyla tamamla. Temiz kurulumdan gerçek Google girişi, üyelik, admin görünürlüğü, kamera, fotoğraf yükleme/gösterme ve gerçek dosya dışa aktarmayı Mac ve cihazda doğrula.
7. FCM kaydını auth durumuna bağla. İlk kurulumda token girişten önce oluştuğunda, hesap değişince ve bildirim izni reddedildiğinde davranışı doğrula; gerçek göndericiyle ön plan/arka plan teslimini test et.

Bu kontroller tamamlanmadan “her ayrıntı doğrulandı” veya “yayına hazır” sonucu verilemez. Mevcut 71 test, ağırlıklı olarak saf yardımcı işlevleri kapsıyor; yukarıdaki üretim akışları için yeterli güvence sağlamıyor.


