# iOS giriş ve şantiye katılımı — 3 Aralık 2026

## Bulgu ve değişiklikler

- iOS `updateUserWorkspace` yalnız `workspaceId/status` yazıyordu. Üyelik listesini içermeyen bu yazım güncel Firestore kurallarında reddedilir. Global üyelik alanları, başvuru/onay zamanları ve şantiye kullanıcı aynası artık aynı transaction içinde yazılır. Başarısızlıkta kısmi başvuru kalmaz.
- Kayıt formu daha önce `saveUser` sonucunu beklemeden uygulamaya geçiyordu. Artık bulut yazımı tamamlanır; hata formda gösterilir ve tekrar denenebilir.
- Buluttaki mevcut profilin ad, soyad veya telefonu boşsa Google girişinden sonra kayıt tamamlama formu açılır. Zaten tamamlanmış bir profilin tekrar kayıt formuna yönlendirilmemesi normaldir. Profil tamamlama rolü, üyelikleri, UID'yi, kısa kimliği veya ilk kayıt tarihini sıfırlamaz. Android'in ortak formu kullanması nedeniyle Android kayıt yazımı da aynı şekilde korundu.
- Bulut kullanıcı okuma hatası artık "kayıt yok" kabul edilmez; eski bellek listesinden giriş yapılmaz. iOS profil/davet sorguları sunucudan okunur.
- Kopyalanan davet kodundaki boşluklar ve Unicode tireleri ortak kodda düzeltilir; `CNST-` ve eski `INV-` biçimleri korunur.
- Şantiye bulunamaması, bağlantı/izin hatası ve katılım talebi yazım hatası ayrı mesajlarla gösterilir. Onay bekleyen kullanıcı adına şantiye akışına yetkisiz olay yazımı denenmez.
- iOS Google giriş callback'i Compose yeniden çizildiğinde güncel callback'i kullanır.

## Doğrulama

- Ortak/Android host testleri: 127 test, 0 hata; yeni 9 onboarding testi dahil.
- Demo Firestore üyelik testleri: 65 test, 0 hata. Eski iOS yazımı reddedilir; yeni başvuru kabul edilir; hatalı şantiye aynası transaction'ı geri alır. Onay bekleyen kişinin şantiye verisini okuyamadığı da doğrulanır.
- Firestore/Storage kuralları değiştirilmedi ve canlıya dağıtım yapılmadı.

## Tamamlanması gereken cihaz kontrolü

Windows'taki testler Swift/Xcode derlemesini veya fiziksel iPhone girişini doğrulamaz. Uzak masaüstü penceresi iki denemede `failed to activate captured window` hatası verdi. Canlı Firebase okuması da CLI oturumu doğrulanamadığı için tamamlanamadı. Kullanıcının denediği e-posta/kodun canlı durumu henüz doğrulanmadı.

Sonraki kontrolde Firebase CLI oturumunun geçerli olduğu doğrulandı; önceki okuma aracının hesap bilgilerini yanlış aktarması düzeltildi. Canlı iOS Firebase ve bildirim durumu [3 Aralık yeniden kontrolünde](ios-gecis-plani.md#7-ios-firebase-yeniden-kontrolü--3-aralık-2026) kayıtlıdır. Bu kontrol, kullanıcının giriş/davet hatasını cihaz üzerinde doğrulamış sayılmaz.

Mac'te bu commitleri içeren projede önce simülatör/cihaz derlemesi yapılmalı, ardından yeni TestFlight build'i (mevcut `1.0 (2)` yerine artan build numarası) yüklenmeli. Mevcut TestFlight paketi bu kaynak değişikliklerini içermez.

Fiziksel kontrol: yeni Google hesabı → ad/soyad/telefon kaydı → kayıt başarılı olduktan sonra güncel davet kodu → onay bekleme → yetkili tarafından onay → uygulamaya erişim. Eksik eski profil, yeniden açma, ağ kapalıyken kayıt/davet, başka hesapla giriş ve onaylı hesapla giriş de kontrol edilmeli.

Geçici yerel test menüsü bu düzeltmenin parçası değildir; commit dışında tutulur.
