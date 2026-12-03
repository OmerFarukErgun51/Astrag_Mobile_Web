# Bildirim teslimatı ve hesap geçmişi — 3 Aralık 2026

## Bulgular

- Canlı görev mesajı ve cihaz hazırlık fonksiyonları `Invalid APNs credential` ile HTTP 500 dönüyordu. Tanı satırı `DEFAULT`, HTTP istek kaydı `ERROR` seviyesindeydi; yalnız ERROR mesaj metinlerini aramak APNs sorununu göstermiyordu.
- Gönderim döngüsü ilk geçici hatada duruyordu. Hatalı iPhone kaydı, aynı hesaptaki veya sonraki alıcıdaki Android gönderimini engelleyebiliyordu. Üç regresyon testi bu hatayı eski kodda üretti.
- Uygulama bildirim geçmişi hesap değişiminden sonra bir effect ile yükleniyordu. Eski panel callback'i yeni hesap adına kayıt yazabiliyordu. Görülen bildirimler panel kapanmadan kaydedilmiyordu.
- Android'de FCM soğuk süreçte geldiğinde Firebase Auth henüz hazır değilse mesaj hemen eleniyordu. Token kaydı da arayüz açılışı/yenilenmesine dayanıyordu.

## Değişiklikler

- `delivery.js` her cihazı denedikten sonra başarısız hedefler için yeniden deneme ister. Başarılı cihazın teslimat kaydı korunur; yeniden deneme aynı Android bildirimini çoğaltmaz. Geçersiz APNs anahtarı Android'i durdurmaz; iPhone kaydı sırf sunucu yapılandırması hatalı diye kapatılmaz.
- Bildirim okundu/silindi geçmişi, arayüz gösterilmeden önce ilgili hesap için yüklenir. Callback kendi hesap kimliğini taşır; saklanan eski kimlikler birleştirilerek korunur. Açık panelde görülen bildirimler kapanış beklenmeden okundu kaydedilir. Okunmuş bildirimler geçmiş bölümünde kalabilir; tekrar okunmamış sayılmaz.
- Android, geçerli alıcıya ait mesajın Auth yüklemesini beklemesi gerektiğinde kısa ve hızlandırılmış WorkManager işi oluşturur. İş tekrar hesap eşleşmesini doğrular. Hesap değişimi/çıkış, bozuk fiş payload'ı, 24 saati geçen mesaj ve beş denemeyi aşan Auth beklemesi bırakılır. Tercihlerdeki e-posta tek başına bildirim göstermeye yetmez.
- Süreç başlangıcında Auth dinleyicisi mevcut telefon hesabının FCM kaydını arayüz açılması gerekmeksizin yeniler. Bildirim için mevcut platforma özgü başlık, simge, vurgu ve yönlendirme korunur; fiş bildirimi eklenmez.

## Test ve canlı dağıtım

- Sunucu: **73 test başarılı**, sözdizimi kontrolü başarılı. Üç yeni test APNs arızasının farklı alıcıdaki Android'i, aynı hesabın Android'ini veya başka cihazdaki devam eden teslimatı engellememesini denetler; tekrar gönderim kontrolünü içerir.
- Ortak/Android host: **136 test başarılı**. Beş hesap geçmişi testi ve dört soğuk süreç/hesap/sona erme testi eklendi. Android debug APK derlemesi başarılı.
- Kullanıcının açık onayıyla yalnız `pushLeaveChange`, `pushTaskChange`, `pushTaskMessage`, `pushDeviceReady` güncellendi. Dördü `ACTIVE`; canlı kaynak arşivlerindeki `delivery.js` yerelle birebir eşleşiyor. Kendi görev mesajını bildirme test ayarı açık korundu. `migrateAccount` önceki sürümde kaldı; Firestore/Storage kuralları değiştirilmedi.
- APK bağlı Samsung SM-A325F telefona `install -r` ile kuruldu; veri silinmedi. Bildirim izni açık, paket zorla durdurulmuş değil. Cihazda aktif bildirim hesabı bağlı olmadığı ve canlı Android cihaz kaydı bulunmadığı için fiziksel teslimat testi kullanıcının yeniden girişini bekliyor. Bu aşamada deneme bildirimi gönderilmedi.

## Kalan doğrulama

Android'de bir kez hesaba giriş yapılmalı, ardından çıkış yapılmadan ana ekrana dönülmeli. Arayüz/süreç kapalıyken yalnız bu telefona teslimat ve aynı olayın tekrar gösterilmemesi kontrol edilmeli. Görülen panel bildirimlerinin hesap değiştirip geri dönüldüğünde okunmuş kalması da cihazda denetlenmeli.

iPhone için Firebase Cloud Messaging'deki APNs anahtarı/Key ID/Team ID/Bundle ID eşleşmesi düzeltilmeli; bu değişiklik APNs kimlik bilgisini onarmaz. iOS ortak bildirim geçmişi değişikliği yeni iOS derlemesiyle kullanılabilir; Swift/Xcode derlemesi bu kontrolde yapılmadı.

Yerel kanıtlar: `build/push-isolation-before.log`, `build/push-isolation-after.log`, `build/notification-fix-android-tests.log`, `build/notification-functions-deploy.log`, `build/push-deployed-source-comparison.json`. Telefon bildirimi için uygulamayı ana ekrana almak yeterlidir; hesaptan çıkış cihaz kaydını kaldırır. Android ayarlarından zorla durdurulan uygulamanın yeniden açılması gerekir; kapalı telefon bağlantı kurana kadar teslimat alamaz.
