# Personel ve PDF kayıtları

## Kapsam

Çalışan bir Firebase Authentication hesabı değildir. `Personeller/{employeeId}` altında, şantiye ve formen değişse de aynı kimliği koruyan ayrı bir personel dosyasıdır. Giriş yapan görevliler `Kullanicilar` altında kalır. Yeni `worker` giriş rolü atanamaz; eski worker hesapları uygulama ekranlarına ve şantiye alt verilerine alınmaz. Eski kullanıcılar, izinler ve fişler otomatik silinmez veya tahmine dayalı biçimde personel kayıtlarına dönüştürülmez.

Bu aşama personel kaydı, ekip ataması, arşiv ve PDF dosyasını kapsar. Personel kimliğinin mevcut izin/fiş ekranlarına bağlanması ayrı aşamadır. Telefon bildirimi, SMS girişi veya sunucuda çalışan bir Functions hizmeti eklenmez.

## Yetkiler

| Rol | Personel bilgisi | Oluşturma / düzenleme / ekip atama | PDF ve geçmiş okuma | PDF ekleme / yeni sürüm / arşiv |
| --- | --- | --- | --- | --- |
| İK | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri |
| Mühendis | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri |
| Formen | Yalnız kendisine atanmış personel, onaylı şantiyeleri | Yok | Yok | Yok |
| Yönetici | Onaylı şantiyeleri | Yok | Onaylı şantiyeleri | Yok |
| Müdür | Tümü | Yok | Tümü | Yok |
| İşçi / atanmadı / oturum kapalı | Yok | Yok | Yok | Yok |

Formene atama yapılırken ilgili kullanıcının halen aktif, formen rolünde ve işçinin şantiyelerinden en az birinde onaylı olması doğrulanır. Formen yalnız kendi atandığı işçileri ve kendisinin onaylı olduğu şantiye gruplarını görür. Bir işçinin tek bir formen ataması vardır; her şantiye için ayrı formen ataması bu kapsamda yoktur.

Paylaşılan işçi kimliğinin düzenlenmesi, arşivlenmesi veya şantiye atamalarının değiştirilmesi için işlemi yapan kişinin eski ve yeni atamalardaki tüm şantiyelerde İK/mühendis yetkisi bulunmalıdır. Onaylı şantiyelerden en az birinde İK/mühendis olan kişi ortak işçi dosyasına PDF ekleyebilir. Yönetici, İK ve mühendis ortak şantiyeleri üzerinden bilgileri ve belgeleri okuyabilir; müdür tümünü okuyabilir. Son ortak şantiye ataması kaldırıldığında eski şantiye yetkilisinin erişimi biter. Genel sistem adminliği bu personel yetki matrisini tek başına aşmaz.

## Veri ve dosya yolları

```text
Firestore
  Personeller/{employeeId}                       temel personel bilgisi, atama, arşiv
  Personeller/{employeeId}/Belgeler/{versionId}   PDF metadatası; her sürüm ayrı kayıt
  Personeller/{employeeId}/Gecmis/{eventId}        oluşturan/güncelleyen, tarih, ekip ve şantiye

Storage
  Personeller/{employeeId}/Belgeler/{versionId}.pdf
```

Temel kayıt; ad, soyad, meslek, telefon, doğum/işe giriş tarihi, şantiyeler, formen, arşiv durumu ve sunucu zamanlarını içerir. `workspaceIds` seçilen şantiye kimliklerinin listesidir; `workspaceId` eski kayıtları okumak için korunur ve listedeki bir kimliktir. `workspaceIds` bulunmayan eski kayıt tek `workspaceId` üzerinden görünür; kaydedilince liste alanı da yazılır. Hem eski tek şantiye sorgusu hem liste üyeliği sorgusu dinlenir ve işçi kimliğiyle tekilleştirilir. İşçi ve PDF'leri şantiye başına kopyalanmaz. Kimlik/sağlık PDF içeriği genel personel dokümanına konmaz. Dosya yollarında ad, telefon veya kimlik numarası kullanılmaz.

PDF metadatası; başlık, kategori, belge/geçerlilik tarihi, özgün dosya adı, boyut, yükleyen, sunucu zamanı ve Storage yolunu içerir. `groupId` sürümleri bir araya getirir; `previousVersionId` yenilenen sürümü belirtir. Yeni sürüm, eski PDF'nin üzerine yazmaz. Arşivleme dosyayı silmez, dolayısıyla kapladığı alan devam eder. İstemciden PDF nesnesini veya personel kaydını kalıcı silmek engellenir.

## Android akışı

- Menüde tüm roller için `İşçiler` görünür; formen yalnız kendi ekibini görür. Giriş yapan görevlilerin listesi `Çalışanlar` olarak adlandırılır. Ana menüde ayrı bir işçi kayıtları kartı bulunmaz; İK şantiye dağılımı yeni işçi kayıtlarından gelir.
- İşçiler şantiye başlıkları ve grup sayıları altında listelenir. Birden fazla şantiyeye atanan işçi her ilgili şantiyede görünür. Üstteki aktif işçi toplamı kişiyi bir kez sayar; İK dağılımı her ilgili şantiyeye dahil eder. Arama ad, meslek, işçi no ve şantiye adına göre yapılır.
- Oluşturma/düzenlemede birden fazla şantiye işaretlenebilir. En az bir seçim zorunludur. Şantiye seçimi değiştiğinde formen seçimi temizlenir; düzenleme ekranında ilgili ekibe yeniden atanabilir.
- İK/mühendis işçi ekler; yeni kayıt formunda formen ataması yoktur. İşçi kaydedildikten sonra `Düzenle / Ekip ata` ile formen atanır. Arşivleme ve aktifleştirme yetkileri korunur.
- Doğum tarihi ve işe giriş tarihi, Türkçe ay/hafta adları ve yıl/ay seçimi olan takvimden seçilir; ekranda gün.ay.yıl biçiminde gösterilir. Doğum tarihi isteğe bağlıdır; eski kayıtlarda boş kabul edilir. İstemci geçersiz/gelecek doğum tarihini ve doğumdan önce işe giriş tarihini reddeder.
- Firebase/Storage hata kodları Türkçe kullanıcı mesajlarına dönüştürülür. Yetki hatası metninin çevrilmesi erişim izni vermez; gerçek şantiye üyeliği ve İK/mühendis yetkisi yine gereklidir.
- Detayda `Bilgiler`, `Belgeler`, `Geçmiş` bulunur. Formende yalnız temel bilgiler vardır.
- Android dosya seçicisinden PDF seçilir. Boyut ve PDF başlığı istemcide kontrol edilir; dosya başına üst sınır 10 MiB'dir. Storage kuralları boyut, MIME türü ve rol/kapsamı ayrıca doğrular. Bu kontroller tam PDF içerik doğrulaması veya virüs taraması değildir.
- Önce `uploading` metadatası ayrılır, dosya yüklenir, başarılı tamamlamadan sonra `ready` yapılır. Yükleme hatası `failed` olarak görünür; başarı mesajı verilmez. Dosya yüklenip son metadata yazımı başarısız olursa `Tamamla`, Storage metadatasını kontrol ederek kaydı tamamlar.
- PDF, oturum yetkisiyle tekrar indirilip Android PDF görüntüleyicisinde açılır. Kalıcı token içeren paylaşım URL'si kaydedilmez. Kullanıcının belge açıldıktan sonra dosyayı dış uygulamada paylaşabilmesi ayrıca işletim sistemi/görüntüleyici davranışına bağlıdır.
- Belge listesi tüm saklanan sürümlerin boyutunu gösterir; bu sayı Firebase hesabının toplam faturası, toplam bucket kullanımı veya bir harcama sınırı değildir.
- Personel geçmişinde son 100 kayıt işlemi gösterilir. Personel güncellemesi, sunucu zamanı ve son işlem kimliğiyle eşleşen değişmez geçmiş kaydıyla aynı batch/transaction içinde zorunludur. Geçmiş kaydı eski ve yeni şantiye listelerini içerir. Belge sürümlerinin yükleyeni ve zamanı belge listesinde korunur.

## Doğrulama ve dağıtım

Yerel test projesi `demo-astrag-security` kullanılır. Üyelik testleri yeni worker giriş rolü yerine en düşük giriş rolü olan formen üzerinden yürütülür. Personel/Storage senaryoları ekip ayrımı, şantiye sorguları, belge yetkisi, nakil, arşiv, değişmez sürümler, boyut/tür sınırı ve sunucu zamanlarını kapsar.

```powershell
.\gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest :androidApp:lintDebug --console=plain --no-configuration-cache
firebase.cmd emulators:exec --only firestore,storage --project demo-astrag-security --config firebase.test.json "npm.cmd --prefix tests/firebase test"
```

Bu çalışma Firebase'e dağıtım yapmaz. Yeni istemcinin personel yazmaları için güncel Firestore/Storage kuralları ve `firestore.indexes.json` içindeki `Personeller` / `foremanEmail` + `workspaceIds` bileşik indeksinin ayrıca dağıtılması gerekir. İndeks hazır olmadan formenin çoklu şantiye sorgusu başarısız olabilir; emülatör üretimdeki indeks gereksinimini doğrulamaz. Yeni kayıtlar eski uygulamalarda yalnız `workspaceId` üzerinden görünür; çoklu şantiye için güncel Android sürümü kullanılmalıdır. Eski worker oturumları yeni kurallarla şantiye verisine erişemez. Storage'ın Firestore tabanlı yetki sorguları için mevcut servis izinlerinin korunması gerekir.

iOS veri katmanının mevcut demo sınırı korunur: bu yeni modül iOS'ta desteklenmediğini açıkça bildirir, kaydedilmiş gibi davranmaz. Gerçek iOS Firebase/PDF entegrasyonu ve macOS derlemesi bu aşamada yapılmadı. Gerçek cihazda PDF seçimi/görüntüleyici ve canlı Firebase uçtan uca testi yapılmadan üretim doğrulaması tamamlanmış sayılmaz.
