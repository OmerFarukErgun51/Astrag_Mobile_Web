# Android telefon bildirimleri

Firebase Cloud Messaging cihazda; Cloud Functions ikinci nesil tetikleyiciler sunucuda çalışır. Gönderim için uygulama arayüzünün açık olması gerekmez. Fiş koleksiyonları veya ödeme işlemleri için hiçbir push tetikleyicisi yoktur. SMS eklenmez. iOS'ta APNs/FCM entegrasyonu bu değişikliğin kapsamına girmez; iOS cihaz kaydı no-op kalır.

## Olaylar

| Olay | Alıcı |
| --- | --- |
| Yeni / yeniden onaya dönen kişisel izin | Şantiyedeki onay verebilecek üst rütbeler |
| İzin onayı / reddi / karar değişikliği | Talep sahibi; işçi kaydında kaydı başlatan görevli; yetkili üst rütbeler |
| Yeni görev / yeni atanan kişi | Yeni aktif atananlar |
| Acil önceliğe geçiş | Görev tarafları ve şantiyenin mühendis/yönetim kadrosu |
| Görevde sorun | Görev tarafları ve şantiyenin mühendis/yönetim kadrosu |
| Görevdeki sorunun çözülmesi | Görev tarafları ve şantiyenin mühendis/yönetim kadrosu |
| Görev durumu / tamamlanma | Görev tarafları ve mühendis/yönetim kadrosu |
| Görev konuşmasında yeni mesaj | Görevin oluşturucusu, aktif atananlar ve konuşmaya katılmış, şantiye yetkisi süren kişiler |
| Fiş ekleme / güncelleme / ödeme | Telefon bildirimi gönderilmez |

Normal ayarda işlemi yapan kişi kendi bildiriminin alıcısı olmaz; aşağıdaki geçici test ayarı yalnız görev mesajları, sorun raporları ve sorun çözümü için istisnadır. Aktiflik ve onaylı şantiye üyeliği planlama ve gönderim sırasında kontrol edilir. İşçi için giriş hesabı/token oluşturulmaz. İzin gerekçesi ve işçi sağlık bilgisi push yüküne eklenmez. Görev mesajında görev başlığı, gönderen ve en fazla 180 karakterlik mesaj önizlemesi gösterilir; fotoğraf mesajında buna ilişkin kısa bilgi yazılır. Bildirimde olayın saati Android sisteminin tek saat alanında, telefonun yerel saat ayarına göre görünür; alt başlıkta ikinci kez yazılmaz. Sunucu olay zamanını kuyruğa kaydeder; yeniden gönderim veya sonraki giriş zamanı bunun yerine geçmez. Görev sorunu bildiriminde görev adı, bildiren kişinin adı ve sorun açıklaması yer alır; ayrı acil kanalı ve kırmızı vurgu kullanılır. Tüm olaylar aynı standart Android bildirim düzenini ve sistem temasının arka planını kullanır. Sorun/acil başlığı ve metni kırmızı-kalın, çözüm/tamamlanma başlığı ve metni yeşil-kalın vurgulanır; normal metin varsayılan biçimdedir. Solda tek AstraG amblemi bulunur; Android durum çubuğu ve bildirim simgesinde tek renkli sürümü kullanılır; bildirim simgesi için uygulama logosunun kırmızısı (`#FF1B02`) sabit marka vurgusudur. Sağdaki ikinci büyük logo kaldırılmıştır. Android `VISIBILITY_PRIVATE` kilit ekranında hassas içeriğin gizlenmesini talep eder; telefonun kullanıcı ayarları bu görünürlüğü etkileyebilir. Admin genel duyuruları kapsam dışıdır; acil olay burada acil görev veya görev sorunu anlamındadır.

Görünüm standart `NotificationCompat.BigTextStyle` kullanır. Özel `RemoteViews` düzenleri ve arka plan şekilleri kaldırılmıştır; kart arka planı veya simge vurgusu olay türüne göre boyanmaz; simge tüm olaylarda sabit AstraG kırmızısını kullanır. Başlık ve metindeki kırmızı/yeşil vurgu `ForegroundColorSpan`, kalınlık `StyleSpan` ile uygulanır; sistem koyu modda okunabilirlik için yazı renklerini uyarlayabilir. AstraG amblemi yalnız `setSmallIcon` ile solda gösterilir. Olay saati yalnız sistem saat alanında gösterilir; AstraG ile saat arasındaki ek olay etiketi kaldırılmıştır. Sorun çözümü `task_resolved` olayıdır; bunu göstermek ve göreve yönlendirmek için güncel APK gerekir.

Son içerik düzeninde sistem başlığı yalnız AstraG ve saati gösterir; `setSubText` ile eklenen olay etiketi kaldırılmıştır. Bildirim başlığı `Şantiye: <ad>` olur. Görev olaylarında içerik `Proje: <ad>`, varsa `Görev: <başlık>`, ardından olay/mesaj metni sırasındadır. Sunucu görünen şantiye ve proje adlarını gerçek üst kayıtlardan okur; kayıt bulunamazsa kimlik kullanılır. Adlar kuyrukta korunur. Görev mesajına dokununca doğru şantiye/proje/kategori/görev seçilip konuşma doğrudan açılır; izin bildirimi İzinler sekmesine, sorun bildirimi ilgili sorun diyaloğuna gider. Aynı adlı görevler proje ve kategoriyle ayırt edilir. Yeni bir mesajın olay kimliği, aynı görevin kapatılmış konuşmasını yeniden açabilir. Uygulama soğuk başlıyorsa doğrulanmış Firebase oturumu ve etkin kullanıcı profiliyle hesap geri yüklenir; oturum veya yetki yoksa otomatik erişim verilmez.

Önceki renkli prototipte 30 sunucu testi ve 100 Android birim testi başarılıydı; Android derleme/lint sıfır hata ve 42 uyarıyla tamamlandı. Kullanıcının ekran görüntüsünde sistem dış çerçevesinin renklendirilmediği görüldü; renkli içerik kartı talep üzerine kaldırılarak standart bildirim düzenine dönüldü. Bu son görünüm değişikliği sunucu olaylarını veya alıcı kurallarını değiştirmez.

Standart görünüme dönüşte Android derleme/lint sıfır hata ve 42 uyarıyla geçti; APK telefona kuruldu. Normal/sorun/çözüm örneklerinin cihazda işlendiği doğrulandı. Standart kartta kırmızı ve yeşil kalın yazı ekranda gözlendi. Son düzeltmede sağdaki büyük simge ve alt başlıktaki ikinci saat kaldırıldı; cihaz kaydında `android.largeIcon=null`, özel içerik düzenleri `null` ve sabit marka rengi `#FF1B02` doğrulandı.

## Geçici kendi bildirimini deneme

Sunucu `PUSH_NOTIFY_OWN_TASK_EVENTS=true` ortam değişkeniyle dağıtıldığında, görev mesajını, sorun raporunu veya sorun çözümünü gönderenin açık Android kurulumları da birer kopya alır. Diğer görev/izin olaylarında göndereni eleme kuralı değişmez. Normal varsayılan `false` değeridir. Yerel `functions/.env.astrag-4768a` dosyası yalnız test sırasında `true` içerir; `.gitignore` bu dosyanın commitlenmesini önler. Test bittiğinde değeri `false` yapıp Functions'ı yeniden yayımlamak yeterlidir; APK değiştirilmez. Kapalı modda daha önce kuyruğa alınmış kendi mesajı, sorun raporu veya çözüm bildirimi de yeniden gönderilmez. Bu ayarın açık/kapalı davranışı, alıcıların korunması, aynı kişiye tek kopya ve yetki kaybında kuyruğun iptali test edilir. Yerel rol test menüsü bu ayardan bağımsızdır ve commit dışında kalır.

2 Aralık sorun raporu doğrulaması: ilk test ayarı yalnız sohbet mesajını kapsadığı için kendi bildirdiği sorunda raporu gönderen eleniyordu. Ayar sorun raporunu da kapsayacak şekilde genişletildi; normal modda kendi raporunu eleme kuralı sürer. 29 sunucu testi başarılıdır ve dört fonksiyon yayımlandı. Kaçırılan gerçek rapor, görev kaydı değiştirilmeden yalnız bağlı telefonun hesabı için kurtarma kuyruğuna alındı. Kullanıcı telefon bildirimini aldığını, bildiren kişi, sorun açıklaması ve saatin göründüğünü teyit etti.

## Cihaz kaydı ve çıkış

`PushCihazlari/{installationId}` tek uygulama kurulumunun aktif hesabını tutar: email, Firebase uid, token, enabled, platform, updatedAt. Token `Kullanicilar` genel profiline yazılmaz. Cihaz kaydı yalnız ilgili oturum tarafından okunabilir; diğer kişiler cihaz listesini alamaz. Hesap değişiminde aynı kurulum yeni hesaba bağlanır; çıkışta kayıt kaldırılır. İnternet yokken kaldırılamasa dahi yerelde aktif hesap boşaltılır ve gelen bildirim bastırılır. Alıcı servis ayrıca mevcut Firebase Auth hesabıyla eşleşme arar.

Bildirim sabit bir telefon numarasına gönderilmez. Alıcının hesabıyla açık, bildirim izni verilmiş Android kurulumlarına gönderilir; aynı hesap iki telefonda açıksa ikisi de alabilir. Hesap değiştirildiğinde önceki hesaba ait olay yeni hesaba gönderilmez. Bu davranış sunucu teslimat testinde iki alıcı telefonu, yabancı hesap, hesap değişimi ve devre dışı cihazla doğrulanır.

Android 13+ bildirim izni sorulur. İzin durumu değişince veya uygulama ön plana gelince cihaz kaydı yenilenir. İzinler, Görevler ve Acil Görev/Sorunlar ayrı Android kanallarıdır; kullanıcı telefon ayarlarından ses/titreşimi yönetebilir. Uygulama Rahatsız Etmeyin modunu aşmaz ve tam ekran alarm açmaz.

## Teslimat

Sunucu `data-only`, Android high priority ve 24 saat TTL gönderir. Ekran kapalı/kilitli, başka uygulama açık veya uygulama son kullanılanlardan kapatılmış olsa da Play Hizmetleri mesajı alabilir. Kullanıcı uygulamayı Android ayarlarından **Zorla durdurursa**, tekrar açana kadar teslimat engellenebilir. Telefon tamamen kapalı veya internetsizse anlık teslim mümkün değildir; 24 saat içinde yeniden bağlandığında bekleyen mesajlar ulaşabilir. Android pil kısıtlamaları, kapatılmış bildirim izni, Google Play Hizmetleri veya ağ durumu teslimatı etkiler; tam zaman garantisi yoktur.

Cloud Functions olayları en az bir kez çalışabilir. Olay/kişi/kurulum anahtarlı `PushDeliveryLog` tekrarları durdurur; geçici hatalar yeniden denenir. `PushPending` olayı cihaz sorgusundan önce 24 saatlik sunucu kuyruğuna kaydeder. Atama ilk cihaz kaydından önce gerçekleşirse `pushDeviceReady`, cihaz ilk kaydolduğunda veya bildirim izni açıldığında bekleyen bildirimi gönderir. Yeniden gönderimde güncel şantiye üyeliği, görev ataması, izin kararı ve kaynak kaydın varlığı yeniden doğrulanır; artık atanmadığı görevin eski atama uyarısı gönderilmez. İki koleksiyon da istemcilere kapalıdır ve TTL ile temizlenir. Telefonda aynı olay ikinci kez gösterilmez; aynı pending intent başka bir bildirimin hedefiyle karışmaz. Geçersiz cihaz token'ları devre dışı bırakılır. Teslimat günlüğü 7 gün sonra temizlenir. Gönderim onayı, kişinin bildirimi gördüğü/okuduğu anlamına gelmez.

Bildirime dokununca doğru hesap ve şantiye üyeliği yeniden kontrol edilir; gerekirse şantiye değişir. Görev bildirimi Görevler ekranındaki ilgili karta, izin bildirimi İzinler ekranına gider. Uygulama oturumu açık değilse gerçek giriş tamamlanana kadar yönlendirme bekler. Yetki kaybolduysa o şantiyeye geçilmez.

## Dağıtım ve doğrulama

`functions` Node.js 22 kullanır; `europe-west1`, sıfır minimum instance, en fazla 3 instance ve 120 saniye sınırı vardır. FCM gönderimi yanında Functions, Firestore okuma/yazma, Eventarc, derleme ve Artifact Registry kaynakları Blaze kullanımına tabidir; uygulamadaki bildirim kanalları bir harcama sınırı değildir.

```powershell
cd functions
npm.cmd ci --ignore-scripts
npm.cmd run check
npm.cmd test
cd ..
.\gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest :androidApp:lintDebug --console=plain --no-configuration-cache
firebase.cmd emulators:exec --only firestore,storage --project demo-astrag-security --config firebase.test.json "npm.cmd --prefix tests/firebase test"
firebase.cmd deploy --only "firestore:rules,firestore:indexes" --project astrag-4768a --non-interactive
firebase.cmd deploy --only "functions:astrag-push" --project astrag-4768a --non-interactive --force
```

Dört canlı fonksiyon: `pushLeaveChange`, `pushTaskChange`, `pushTaskMessage`, `pushDeviceReady`. Gerçek test için güncel APK kurulur, gerçek Google hesabıyla giriş yapılır ve bildirim izni verilir. İkinci yetkili hesap izin/görev olayı oluşturur; alıcı uygulama arka planda ve ekran kilitliyken bildirim gözlenir. Kayıt ve alıcı değiştirilerek çıkış/hesap değişimi ve ekipten çıkarılma da denenmelidir. Yerel rol test menüsü gerçek FCM token üretmez veya gerçek bildirim göndermez. Testler alıcı matrisi, fişlerin sessizliği, ilk kayıttan önce oluşan atamanın kuyruğa alınması, eski atamanın gönderilmemesi, tekrar denetimi ve token erişim kurallarını kapsar; fiziksel telefonda teslimatın ayrıca gözlenmesi gerekir.

İlk Functions dağıtımında `--force`, Firebase CLI'nin tekrar deneme politikasını onaylar. İndeks dağıtımında `--force` kullanılmaz; böylece dosyada olmayan mevcut indeksler silinmez. İlk Eventarc kurulumunda servis rolünün yayılması birkaç dakika sürebilir; rol hazırlandıktan sonra Functions dağıtımı yeniden denenir. Windows'ta localhost kod keşfi hata verirse Firebase CLI'nin desteklediği `FIREBASE_FUNCTIONS_DISCOVERY_OUTPUT_PATH=true` ortam değişkeni manifest üzerinden keşif sağlar.

26 Kasım 2026 canlı doğrulaması: üç fonksiyon `ACTIVE`, FCM API `ENABLED`; cihaz güvenlik kuralları ve teslimat günlüğü TTL yapılandırması yayımlandı. Yerel sonuçlar: 99 Android birim testi, 15 sunucu testi ve 136 Firebase güvenlik testi başarılı; Android derleme/lint sıfır hata. Gerçek telefon teslimat testi için henüz kayıtlı cihaz yoktu; bu nedenle cihazda görüldü/okundu doğrulaması yapılmadı. Artifact Registry'de bir günden eski derleme imajları için temizlik politikası etkinleştirildi.

Aynı gün yapılan ilk gerçek atama incelemesinde, atama olayının cihaz kaydından 17 saniye önce işlendiği ve teslimat kaydı oluşmadığı görüldü. Dört fonksiyonlu kuyruk güncellemesi bu yarışı giderir. 18 sunucu testi ve 136 güvenlik testi başarılıdır. Kaçırılan son gerçek atama, kaynak göreve dokunmadan yalnız kayıtlı tek cihaz için kurtarma kuyruğuna alındı; `PushDeliveryLog` kaydı `sent` olarak doğrulandı. Bu, FCM gönderim onayıdır; telefonda görünmesi kullanıcı tarafından ayrıca doğrulanır.

Son fiziksel telefon kontrolü: uygulama arka plandayken yalnız bağlı telefonun güncel hesabına, gerçek görev kayıtlarını değiştirmeyen bir FCM deneme bildirimi gönderildi. Uygulamanın olay kimliğini işlediği cihazdan doğrulandı; kullanıcı açılır bildirimin geldiğini teyit etti. Bu kontrol FCM → Android servis → bildirim gösterimi yolunu doğrular; iki gerçek kullanıcı arasındaki mesaj tetikleyicisinin uçtan uca testi yerine geçmez. Aynı hesapla gönderilen mesajın kendi telefonuna bildirim üretmemesi beklenen davranıştır: gönderen alıcılardan çıkarılır. Gerçek konuşma testi için biri gönderen, diğeri görevin oluşturucusu/aktif atananı/önceki konuşma katılımcısı olan iki ayrı Google hesabı kullanılmalıdır; alıcı gerçek giriş yapmış ve bildirim izni vermiş olmalıdır. Geçici yerel rol menüsü bu testi karşılamaz.

2 Aralık 2026 incelemesi: son gerçek görev mesajında kayıtlı tek telefon gönderen yönetici hesabına bağlıydı; mühendis alıcının kayıtlı cihazı yoktu. Canlı planlama sayacı sıfır alıcı bildirirken aynı kayıtlarla yerel planlayıcı bir alıcı üretti. Gen2 başlık parametrelerinde Türkçe karakterlerin bozulmasına ilişkin [Firebase kaydı](https://github.com/firebase/firebase-functions/issues/1459) ve SDK kaynak kodu incelendi. Şantiye/proje/kategori/görev kimlikleri artık olay başlığından değil, Firestore snapshot referansının gerçek yolundan türetilir; başlık ile yol eşleşmesi yalnız boolean olarak loglanır. Bozuk başlıklarla Halkalı Metro, GAÜ Metro ve gerçek yüzde karakterli kimlikler; mesajdan alıcı cihazına tüm sunucu yolu; yanlış hesaba bağlı telefonun sessiz kalması test edilir. Toplam 24 sunucu testi başarılıdır. Bu değişikliğin canlı mesaj üzerindeki etkisi ve iki gerçek hesap arasındaki fiziksel teslimat ayrıca gözlenmelidir; yapay FCM denemesi bunları tek başına doğrulamaz.

Resmî referanslar: [Android teslimat davranışı](https://firebase.google.com/docs/cloud-messaging/android/receive-messages), [Mesaj önceliği](https://firebase.google.com/docs/cloud-messaging/android-message-priority), [Firestore tetikleyicileri](https://firebase.google.com/docs/functions/firestore-events).
