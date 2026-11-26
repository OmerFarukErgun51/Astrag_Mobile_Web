# Commitlenmemiş değişikliklerin incelemesi — 26 Kasım 2026

`git fetch origin` sonrasında başlangıçtaki `main` ve `origin/main` aynıydı: `8bf00dc`. Önceden oluşturulmuş ve GitHub'a gönderilmeyi bekleyen bir commit yoktu. Çalışma ağacındaki değişiklikler henüz yerel dosyalardaydı.

## Ayrı kaydedilen önceki düzeltmeler

- `Fix Android auth and fragment dependencies`: Android uygulamasının doğrudan Auth bağımlılığı, Fragment derleme/çalışma sürümü uyumu.
- `Prevent workspace membership escalation`: kendi kendine üyelik/onay kazanma ve üyelik kopyası üzerinden yetki değiştirme açıkları; Android transaction uyumu; üyelik emülatör testleri ve denetim raporu.

## Mevcut bildirim taslağı — korunuyor, commit kapsamına alınmadı

Başlangıçta mevcut olan değişiklikler Android bildirim izni, kanal, FCM servisi ve cihaz kimliği yazma yardımcılarını ekliyor. `UsersRepository.syncFcmToken`, Android/iOS eşlemesi ve Messaging bağımlılıkları da bu taslağın parçası.

İncelemede görülen eksikler:

1. `FcmTokenManager.syncFcmTokenForUser` ve `UsersRepository.syncFcmToken` tanımlanmış; uygulamanın başarılı giriş akışında çağrılmıyor. Token girişten önce üretilirse kullanıcı profiline bağlanması garanti değil.
2. Kullanıcı dokümanında tek `fcmToken` alanı var. İkinci cihaz birincinin değerini değiştirir; çoklu cihaz modeli yok.
3. Çıkış/hesap değişiminde eski kullanıcıdan token kaldırma akışı yok. Aynı cihazı farklı kullanıcı kullandığında eski kullanıcıya yönelik mesajların yanlış kişiye görünme riski değerlendirilmelidir.
4. Sunucudan izin/fiş/sorun olayları için otomatik FCM gönderimi yok; Functions kurulmamış. Servis tanımı tek başına otomatik bildirim sağlamaz.
5. Tıklama verileri Intent'e ekleniyor; MainActivity'de ilgili kaydı açacak `onNewIntent`/soğuk başlangıç yönlendirmesi tamamlanmamış.
6. Token değerleri debug loglarına yazılıyor; üretim öncesi bu loglar kaldırılmalı veya hassas değerler maskelenmeli.

Kullanıcının bildirim işini erteleme kararı nedeniyle bu taslak silinmedi, yeni personel/PDF commitlerine dahil edilmedi ve tamamlanmış özellik olarak sunulmadı. Firebase'e herhangi bir değişiklik dağıtılmadı; GitHub'a push yapılmadı.

## Yeni personel/PDF aşaması

- `Add scoped personnel records and PDF storage`: ayrı personel kimliği, İK/mühendis düzenleme yetkisi, formen ekibi ayrımı, sürümlü PDF dosyaları, değişmez işlem geçmişi ve emülatör testleri.
- `Add personnel files and foreman crew screens`: Personel/Ekibim ekranları, belge seçimi/görüntüleme, ekip ataması, arşiv, sürüm/geçmiş ekranları ve yeni personel sayıları.
- Android debug APK derlendi. 78 birim testi geçti. Lint: 0 hata, 41 mevcut uyarı.
- Firestore/Storage emülatörlerinde 104 güvenlik testi geçti. Gerçek Firebase hesabına test verisi yazılmadı.
- iOS Firebase/PDF entegrasyonu ve gerçek cihaz testi yapılmadı. Personel kimliğini mevcut izin/fiş akışlarına bağlama sonraki aşamadır.

Commitler mevcut Git yazar kimliğiyle oluşturuldu. Ek imza, `Signed-off-by` veya `Co-authored-by` satırı eklenmedi. Çalışma dalı `codex/personnel-documents`; `main` değiştirilmedi.
