# Codex görevi: Firebase tarafını iOS cihazlara hazırla (kurallar + bildirim gönderimi)

## Bağlam
AstraG, Kotlin Multiplatform bir şantiye uygulaması. Android yayında, iOS uygulaması daha sonra Mac'te yazılacak (`docs/ios-gecis-plani.md`). Firestore/Storage kuralları ve Cloud Functions iki platformda ortak. Şu an sunucu tarafı yalnız Android cihazları tanıyor. Bu görevde, iOS uygulaması hazır olduğunda hiçbir sunucu değişikliği gerekmeyecek hale getir. **iOS istemci koduna (`iosApp/`, `shared/src/iosMain/`) dokunma.**

Bildirim akışı şöyle:
- Uygulama cihazını `PushCihazlari/{installationId}` belgesine kaydeder. Alanlar: `email`, `uid`, `token`, `enabled`, `platform`, `updatedAt`. Android tarafı: `shared/src/androidMain/.../data/PushDeviceManager.android.kt`.
- `functions/src/delivery.js`, izin/görev olaylarında alıcıların cihazlarına FCM gönderir.
- `functions/src/replay.js`, yeni bağlanan cihaza kaçırdığı bildirimleri tekrar gönderir.

Android **yalnız `data` mesajı** alıyor ve bildirimi uygulama içinde kendisi oluşturuyor. iOS'ta uygulama arka plandayken yalnız `data` içeren mesaj gösterilmez, bu yüzden iOS'a `apns` bloğunda görünür bir uyarı (alert) da gönderilmeli.

## Testleri çalıştırma (Windows)
- Kural testleri: `JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"` (JDK 21) ile `firebase.cmd emulators:exec --only firestore,storage --project demo-astrag-security --config firebase.test.json "cd tests/firebase && npm test"`
- Fonksiyon testleri: `cd functions && npm test && npm run check`
- İkisi de tamamen geçmeden commit atma.

## Yapılacaklar (her madde: önce başarısız olan bir test yaz, sonra düzelt)

1. **Cihaz kaydı kuralı** (`firestore.rules`, `match /PushCihazlari/{installationId}`).
   - Şu an `request.resource.data.platform == 'android'` şartı var. Bunu `platform in ['android', 'ios']` yap. Diğer şartlar aynen kalsın: e-posta/uid sahipliği, token uzunluğu, `updatedAt == request.time`, aktif kullanıcı.
   - `tests/firebase/push.test.mjs` satır 32 civarında `{ platform: 'ios' }` şu an **reddedilmesi beklenen** listede. Onu çıkar, yerine bilinmeyen bir platform koy (örneğin `{ platform: 'web' }`).
   - Ayrı bir test ekle: iOS cihaz kaydı oluşturma ve güncelleme kabul edilir.

2. **iOS cihazlara gönderim** (`functions/src/delivery.js`).
   - Satır 40'taki `registration.platform !== "android"` filtresi iOS'u da kabul etsin: `android` veya `ios`, başka değer atlanır.
   - `messaging.send` yükü platforma göre kurulsun:
     - Android: yük birebir aynı kalsın (`data` + `android` bloğu). Android davranışını değiştirme.
     - iOS: aynı `data` alanları korunsun. `android` bloğu yerine şunlar gönderilsin:
       ```
       apns: {
         headers: { "apns-priority": urgent ? "10" : "5", "apns-push-type": "alert",
                    "apns-expiration": <şimdi + 24 saat, saniye cinsinden> },
         payload: { aps: { alert: { title, body }, sound: "default",
                           "thread-id": workspaceId, "mutable-content": 1 } }
       }
       ```
     - `title` ve `body`, `plan.title`/`plan.body` ile aynı olsun.
   - Yük kurulumunu saf bir fonksiyona ayır (örneğin `buildMessage(registration, payloadData, plan)`) ve test et:
     - Android yükü şimdikiyle aynı kalmalı (regresyon testi).
     - iOS yükünde `android` bloğu olmamalı, `apns.payload.aps.alert` dolu olmalı, `data` alanları korunmalı.
     - Bilinmeyen platformlu cihaza hiç gönderim yapılmamalı.
   - Geçersiz token işleme (`invalidTokenCodes`) iOS'ta da aynı çalışmalı. APNs kaynaklı `messaging/registration-token-not-registered` ve `messaging/invalid-argument` zaten listedeyse dokunma, yoksa ekleme yapmadan önce mevcut listeyi kontrol et.

3. **Kaçırılan bildirimlerin tekrarı** (`functions/src/replay.js` satır 6).
   - `platform !== "android"` şartı iOS'u da kabul etsin.
   - Tekrar gönderim de 2. maddedeki aynı yük kurucusunu kullansın, kod kopyalama.
   - Test: iOS cihaz bağlanınca tekrar gönderim yapılır.

4. **Storage kuralları** (`storage.rules`). Platforma özel bir şart var mı kontrol et (contentType, dosya yolu vb.).
   - iPhone kamerası HEIC üretebilir. Uygulama yüklemeden önce JPEG'e çevirecek, o yüzden kuralı **genişletme**.
   - Yalnız `docs/ios-gecis-plani.md` içindeki "Korunması gereken davranışlar" bölümüne şu notu ekle: "Fotoğraflar yüklemeden önce JPEG'e çevrilmeli (Storage kuralı image/jpeg bekliyor)". Bunu ancak kural gerçekten yalnız JPEG kabul ediyorsa yaz. Gerçek kurala göre yaz.

5. **Belgeleme.** `docs/ios-gecis-plani.md` sonuna kısa bir "Firebase tarafı hazır" bölümü ekle. İçeriği:
   - iOS istemcisi cihaz kaydında `platform: "ios"` yazmalı ve FCM token'ını kullanmalı (APNs token'ını değil). FCM token'ını `Messaging.messaging().token` ile almalı.
   - Bildirime dokunma yönlendirmesi `data` alanlarından yapılır (`kind`, `workspaceId`, `referenceId`, `projectId`, `categoryId`), Android'deki `PhoneNotificationRoute` ile aynı.
   - Konsolda elle yapılacaklar (kodla yapılamaz, sadece listele):
     - Firebase Console'da iOS uygulaması ekle. Bundle ID: `iosApp/Configuration/Config.xcconfig` içindeki `PRODUCT_BUNDLE_IDENTIFIER` (TEAM_ID ile birleşik hali).
     - `GoogleService-Info.plist` dosyasını indir.
     - Apple Developer'da APNs Auth Key (.p8) oluştur ve Firebase Console → Project Settings → Cloud Messaging bölümüne yükle (Key ID + Team ID ile).
     - Xcode'da "Push Notifications" ve "Background Modes → Remote notifications" yeteneklerini aç.

## Canlıya dağıtım (testler geçtikten sonra, kullanıcıya SORARAK)
- Önce değişiklikleri kullanıcıya özetle. Android'in etkilenmediğini test sonuçlarıyla göster.
- Onay gelince:
  - `firebase.cmd deploy --only firestore:rules --project astrag-4768a`
  - `firebase.cmd deploy --only functions --project astrag-4768a`
- Fonksiyon dağıtımı `migrateAccount` dahil tüm fonksiyonları günceller. Bu beklenen bir durum; bunu da kullanıcıya söyle.
- Önceki kural görevinde (`docs/codex-prompt-firebase-kurallari.md`) dağıtılmamış değişiklik varsa birlikte dağıtılacaklarını belirt.

## Kurallar
- Commit mesajı: tek satır, kısa, İngilizce, önek yok (`feat:`/`fix:` yok), Co-Authored-By veya araç imzası yok. Her madde ayrı commit. Push YAPMA, kullanıcı kendisi push'lar.
- `iosApp/` ve `shared/src/iosMain/` tarafına dokunma. Android istemci koduna da bu görevde gerek yok.
- Kural karmaşıklığı: Firestore bir istekte en fazla 1000 ifade değerlendirir. Gereksiz `get()` ekleme.
- Çalışma klasöründe "TEMPORARY LOCAL TEST HOOK — do not commit" içeren yerel debug değişiklikleri var (`presentation/debug/`, `TasksRepository.android.kt` başındaki iki satır, `App.kt` vb.). Bunları commit'e KATMA. Yalnız kendi değiştirdiğin dosyaları ekle (`git add <dosya>`).
