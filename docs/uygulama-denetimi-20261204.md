# Uygulama denetimi — 4 Aralık 2026

## Kapsam ve doğrulama sınırı

Android ortak iş kuralları, Firestore/Storage güvenliği, bildirim fonksiyonları ve Android debug derleme/lint denetlendi. Bağlı Samsung SM-A325F üzerinde mühendis ve admin oturumlarıyla ekran kontrolleri yapıldı. iOS kaynak kodu incelendi; bu Windows oturumunda Xcode derlemesi veya fiziksel iPhone testi yapılmadı. Otomatik test başarısı tüm cihaz ve ağ koşullarının hatasız olduğunu kanıtlamaz.

3 formen/30 işçi senaryosu yalnız `demo-astrag-security` yerel emülatöründe çalıştırıldı. Canlı şantiyeye örnek işçi/hesap eklenmedi. Telefon kontrolünde rol verme, bakım açma, gerçek izin onaylama, fiş ödeme/silme veya konuşmaya mesaj/fotoğraf gönderme düğmeleri kullanılmadı.

## Uygulama: düzeltilen sorunlar

- **Konuşma taslağı:** Eski mesajın gönderim onayı, gönderim sırasında yazılan sonraki metni temizliyordu. Artık yalnız gönderilen taslak hâlâ aynıysa temizlenir. Gönderim/fotoğraf yükleme/konuşma silme hataları kullanıcıya bildirilir. Konuşma dinleyicisi şantiye, proje, kategori, görev ve hesapla birlikte yenilenir.
- **Android fotoğraf yayını:** Yükleme sonrası görev/mesaj yeniden okunmadan `merge` yazılması kaldırıldı. Transaction, taşınan görevin güncel ve kilitli olmayan konumunu bulur; silinen kayıt yeniden oluşturulmaz. Yeni fotoğrafla değiştirilmiş alanın üzerine eski iş yazmaz. Henüz sunucuya ulaşmamış mesaj için sınırlı tekrar vardır.
- **Fiş fotoğrafı ve bekleyen ayna:** Fotoğraf URL'si ve eşleşen bekleyen kayıt aynı transaction içinde güncellenir. Ödenmiş/silinmiş/değiştirilmiş kayda eski sonuç uygulanmaz; ayna hatası sessizce başarı sayılmaz.
- **Hesap değişiminde kuyruk:** Yeni Android fotoğraf işleri UID ile bağlanır; başka hesap açıkken bekler ve yayın sırasında kimlik tekrar kontrol edilir. İptal edilen coroutine Storage yüklemesini de iptal eder. Eski sürümden UID taşımayan işler mevcut sunucu yetkileriyle çalışmaya devam eder; bu eski işler için yeni bağlama garantisi verilmez. Otomatik fiş fotoğrafı kurtarma yalnız özgün yükleyenin hesabında başlatılır.
- **Fotoğraf belleği:** Çok geniş/dikey görüntülerde eski örnekleme iki eksenin birlikte büyük olmasını bekliyordu. Yeni ortak örnekleme her iki ekseni sınırlar; dört Android sıkıştırma yolu bunu kullanır.
- **Fiş işlem sonucu:** Başarısız silme/ödeme için başarı etkinliği yazılması kaldırıldı. Güncelleme/taşıma hataları gösterilir. Yeni fiş kimliği beklenirken hesap/şantiye değişmişse eski işlem yeni ekrana uygulanmaz.
- **iOS kamera:** Hatırlanan kamera/OCR callback'i güncel callback'i kullanır. Kamera yerine arşiv açılabilen akış için eksik `NSPhotoLibraryUsageDescription` eklendi. Native doğrulaması hâlâ gerekir.

## Admin: düzeltilen sorunlar

- Boş veya bilinmeyen rolün admin adayı sayılması kapatıldı. Uygun roller yalnız `boss`, `manager`, `hr`, `engineer`. Mevcut uygunsuz bir admin bayrağının kaldırılması engellenmez.
- Pasif hesabın admin bayrağıyla veya eski müdür/yönetici/İK/mühendis rolüyle yetki kullanması sunucuda engellendi; şantiye alt verilerine üyelik kontrolü aktifliği de denetler.
- Global bakım modu sunucuda aktif ana adminle sınırlandı. Şantiye bazlı bakım yetkisi ayrı kaldı.
- iOS admin verme/alma, sabit e-posta/eski sistem ayarı yerine gerçek aktörün `isPrimaryAdmin/isAdmin/isActive` bayraklarını okur; ana adminin kendisini kapatma yolu korunur.
- Android ve iOS bakım ayarı ile audit kaydı aynı transaction içinde yazılır. Audit'teki eski bakım değeri tahmin edilmez; sunucudan okunur. iOS ayar yazımı diğer sistem alanlarını korur.
- Yeni aktiflik kontrolleri bir üyelik senaryosunda Firestore'un 1000 ifade sınırına ulaştı. Aynı kontroller korunarak rol/profil hesaplamalarındaki tekrarlar azaltıldı. Şantiye kurucusunun üyelik ataması regresyon testinde tutuldu.

Yeni admin testleri düzeltme öncesi 4 hatayı doğruladı. Ayrıca pasif farklı roller için negatif testler eklendi.

## Doğrulamalar

| Kontrol | Sonuç |
| --- | --- |
| Ortak/Android host testleri | Birleşme öncesi 144, birleşmiş main üzerinde 147 test; 0 hata |
| Android `assembleDebug` | Başarılı |
| Android `lintDebug` | 0 hata, 46 uyarı |
| Bildirim/taşıma/şantiye silme Node testleri | 73/73 başarılı; JS sözdizimi kontrolü başarılı |
| Firestore/Storage | 270/270 başarılı; `build/full-audit-final-rules-optimized.log` |
| Birleşme sonrası fiş/görev/personel kural testleri | 92/92 başarılı; `build/main-merge-firebase.log` |
| iOS plist XML | Okunabildi; arşiv izin açıklaması mevcut |
| Android kurulum | `adb install -r` başarılı; yeni APK bağlı telefona kuruldu |

Lint uyarıları bağımlılık/SDK sürümü, eski Compose API'leri, simge/monochrome/adaptive icon, orientation/backup ve katalog kullanımını kapsar. Bunların tamamı giderildi diye raporlanmaz; bu denetimde rastgele bağımlılık yükseltmesi yapılmadı.

Telefon üzerinde görülenler:

- Google girişinden sonra GAÜ Metro ve rol bilgisi yüklenir.
- İzin listesi, işçi seçimi ve işçi izin formu açılır.
- Aylık fişler, başka yükleyene ait yetkili fiş görüntüleme, fotoğraf ve büyütme çalışır.
- Proje/görev listesi ve geçmiş konuşma mesajları yüklenir.
- Konuşmadan kamera açılır; çekim yapmadan iptal edildiğinde uygulamaya dönülür.
- Admin kullanıcı listesi, rol penceresi, global/şantiye bakım ekranı ve sistem günlükleri açılır.
- Test sırasında ana ekrana dönüş görüldüğünde Android çıkış kaydı `USER REQUESTED / FORCE STOP` gösterdi. Bu olay için uygulama çökmesi kanıtı bulunmadı.

## Açık bulgular ve kalan cihaz testleri

1. **iOS fotoğraflı fişin ay/kategori taşıması:** İlk denetimde iOS kuyruğu HTTP URL'lerini atladığı için eski kayıt temizlenmeden kalabiliyordu. Daha sonra `ios-receipt-task-fixes` dalındaki `c348835` commit'i main'e alınırken uzaktaki fotoğrafı kopyalayan ve eski kaydı temizleyen kuyruk değişikliği birleştirildi. Native iPhone doğrulaması hâlâ gerekir.
2. **iOS görev/konuşma fotoğraf kuyruğu:** `uploadTaskPhoto` doğrudan Storage yüklemesi yapıyor; Android WorkManager benzeri kalıcı görev fotoğraf kuyruğu bulunmuyor. Ağ kesilmesi veya uygulamanın kapanması sonrası aynı dayanıklılık doğrulanmış değil. iOS fiş fotoğraflarının ayrı kalıcı kuyruğu var.
3. **Kullanıcı listesi kapsamı:** Mevcut global `Kullanicilar` okuması tüm Firebase oturumlarına açık; giriş/kurucu ve personel ekranları buna dayanıyor. Şantiye bazlı hassas kayıtların kuralları test edilse de global iletişim/profil verilerinin kapsamını daraltmak ayrıca veri/sorgu tasarımı değişikliği gerektirir.
4. İki gerçek hesap arasında yeni mesaj/atama, kilit ekranına bildirim teslimatı, iPhone APNs teslimatı, gerçek OCR fişi, PDF yükleme/açma, fiziksel Excel/PDF dışa aktarımı ve uçak modu/uygulama kapanmasıyla fotoğraf teslimatı bu turda uçtan uca tamamlanmadı.

## Dağıtım durumu

APK: `output/apk/AstraG-denetim-20261204-debug.apk`.

SHA-256: `08F11696FF197363E599925B9A49670B51B9C3E670BB7E7A88A9029AB0D45D28`.

Yeni Firestore kuralları bu denetimde canlıya yüklenmedi. Dolayısıyla yerel admin güvenlik testlerinin başarısı, canlı projenin bu yeni kısıtları uyguladığı anlamına gelmez. Functions/Storage dağıtımı veya Git push yapılmadı. Önceden çalışma klasöründe bulunan diğer değişiklikler korunmuştur.

## Main birleştirmesi

Kullanıcının son talebiyle değişiklikler ayrı ve açıklamalı konu commitlerine ayrıldı. Önce doğrulanmış birleşmiş dosya ağacı yerel `codex/backup-main-before-split-aa46d0a` dalında korundu. Ayrım sırasında yapılan son fetch, ilk toplu commit `aa46d0a`'nın GitHub'a da gönderildiğini gösterdi. Paylaşılmış commit geçmişten silinmedi; mevcut GitHub geçmişi açıklamalı yerel commitlerle birleştirildi. Force push gerekmez. `6586747` ve `c348835` iOS commit'lerindeki değişiklikler de konu commitlerine dahil edildi; asıl iOS commit kimlikleri main geçmişinde korunur.

Fiş onayında başarı bekleme, tüm kategori/ödeme durumlarını gösterme, eski konuşma konumlarını okuma, iOS fotoğraf görüntüleme/dışa aktarma ve görev açıklaması düzeltmeleri korundu. Yereldeki hesap/şantiye kapsamı, geçmiş fiş görünürlüğü ve mesaj taslağı korumaları da korundu. Ayrılan commitlerin kaynak ağacı doğrulanmış yedekle karşılaştırıldı; kod değişmedi. Birleşmiş sürümde 147 host testi, Android debug derlemesi/lint ve 92 ilgili Firebase testi geçti. Sonuçlar `build/main-merge-verification.log` ve `build/main-merge-firebase.log` dosyalarındadır. Önceki APK ve telefon gözlemleri birleşmeden önceki denetim sürümüne aittir.

Konu commitleri: admin/pasif hesap güvenliği; konuşma taslağı ve hatalar; Android fotoğraf kuyruğu; eski görev konuşmaları/açıklamalar; iOS fotoğraf/kamera; iOS fiş fotoğrafı taşıma; fiş onayı/görünüm/raporlar; native iOS Firebase; hava durumu/çeviri; gizlilik/destek bağlantıları; formen ekip testleri; personel indeksi; denetim/geçiş belgeleri. Her commit neyi ve neden değiştirdiğini açıklayan Türkçe bir gövde içerir. Push işlemi kullanıcıya bırakıldı.
