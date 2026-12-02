# Denetim düzeltmeleri — 2 Aralık 2026

## Kapsam

| Bulgu | Uygulanan düzeltme |
|---|---|
| Canlı Storage fazla geniş yetki veriyor | Dosya türü, şantiye, rol ve sahiplik kuralları hazır; canlıya yayımlama bekliyor. |
| İzin onayında rütbe denetimi eksik | Sunucu gerçek kullanıcı rütbesini ve karar verenin yetkisini doğrular; kişinin kendini onaylaması engellenir. |
| iOS şantiyeden çıkarılınca yetki kalıyor | Tüm üyelik alanları ve şantiye aynası transaction içinde güncellenir; diğer şantiyeler korunur. |
| Çok mesajlı görev taşıması reddediliyor | Kaynak kilidi, 8 mesajlık kopyalar, son atomik görev taşıması ve hata bildirimi eklendi. |
| Katkı transaction hatası veriyi ezebiliyor | Android ve iOS eski listeyi yazan fallback yerine hatayı döndürür. |
| iOS şantiye silme alt kayıtları bırakıyor | İki istemci tekrar denenebilir sunucu temizliğini kullanır; üst belge en son silinir. |
| Hesap taşıma sahiplikleri kaybediyor | Görev/mesaj/izin/fiş/işçi bağlantıları taşınır; doğrulanmış eski dosya kimliği korunur. |
| Eski mesaj kopyası yeni bildirim üretiyor | Taşınmış mesajlar gönderim ve tekrar gönderim planına alınmaz. |
| iOS başarısız fiş fotoğrafını kaybediyor | Özel yerel kopya ve kalıcı, hesaba bağlı tekrar yükleme kuyruğu eklendi. |
| iOS uygulamaya dönüşte cihaz kaydı yenilenmiyor | SwiftUI sahnesinin aktifleşme bildirimi kayıt yenilemeyi tetikler. |

Önceki bekleyen kategori bildirim metni ile görev veren/atanan kişi görünümü de ayrı commitlere alındı. Geçici rol/test menüsü commit dışında bırakıldı.

## Doğrulama

- Firestore/Storage demo emülatörleri: 246/246 kural testi.
- Node sunucu testleri: 70/70; JavaScript sözdizimi kontrolü başarılı.
- Gerçek Firestore transaction + istemci güvenlik kurallarıyla hesap taşıma bütünleşik testi: 1/1. Eksik eski personel alanları ve fotoğraf sahipliği de doğrulandı.
- Ortak/Android host testleri: 118/118.
- Android debug ve release derlemeleri başarılı (`:shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:assembleRelease --offline`).
- iOS derlemesi ve fiziksel iPhone/APNs teslimatı Windows'ta doğrulanmadı; Mac kontrol sırası [iOS planında](ios-gecis-plani.md).

## Sınırlar ve canlıya geçiş

Yeni düzeltmeler henüz canlıda değil. Canlı Storage kuralları önceki denetimde yerelden farklı ve fazla geniş bulundu; yerel testlerin geçmesi canlı erişimi değiştirmez.

Yayımlama kapsamı: Firestore kuralları, Storage kuralları ve altı Cloud Function (dört bildirim fonksiyonu, `migrateAccount`, yeni `deleteWorkspace`). Önce güncel canlı kuralların yedeği alınmalı. [Görev belgesindeki](codex-prompt-ios-firebase.md) canlıya dağıtım bölümü onay gerektirir.

Yeni Android/iOS istemcilerindeki şantiye silme akışı `deleteWorkspace` yayımlanana kadar çalışmaz. Sunucu güncellemesi istemci dağıtımından önce yapılmalı.

Hesap taşıma tek transaction içinde en fazla 450 yazma/silme planlar. Daha büyük işlem kısmen taşınmaz; açık hatayla durur ve yönetici desteği ister. Personel PDF'leri şantiye silmeyle silinmez. iOS fotoğraf kuyruğu uygulama yeniden etkinleştiğinde/ağ geldiğinde tekrar dener; sürekli arka plan yürütmesi vaat etmez.
