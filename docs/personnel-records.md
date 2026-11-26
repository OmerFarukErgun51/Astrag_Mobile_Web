# Personel ve PDF kayıtları

## Kapsam

Çalışan bir Firebase Authentication hesabı değildir. `Personeller/{employeeId}` altında, şantiye ve formen değişse de aynı kimliği koruyan ayrı bir personel dosyasıdır. Giriş yapan görevliler `Kullanicilar` altında kalır. Yeni `worker` giriş rolü atanamaz; eski worker hesapları uygulama ekranlarına ve şantiye alt verilerine alınmaz. Eski kullanıcılar, izinler ve fişler otomatik silinmez veya tahmine dayalı biçimde personel kayıtlarına dönüştürülmez.

Personel kaydı, ekip ataması, arşiv ve PDF dosyaları desteklenir. İzin ve fişler sabit işçi kimliğiyle bu dosyaya bağlanır; işçinin giriş hesabı olması gerekmez. Android izin/görev telefon bildirimleri ayrı [telefon bildirimi modülünde](phone-notifications.md) açıklanır. SMS girişi eklenmez.

## Yetkiler

| Rol | Personel bilgisi | Oluşturma / düzenleme / ekip atama | PDF ve geçmiş okuma | PDF ekleme / yeni sürüm / arşiv |
| --- | --- | --- | --- | --- |
| İK | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri |
| Mühendis | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri |
| Formen | Yalnız kendisine atanmış personel, onaylı şantiyeleri | Yok | Yok | Yok |
| Yönetici | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri | Onaylı şantiyeleri |
| Müdür | Tümü | Tümü | Tümü | Tümü |
| İşçi / atanmadı / oturum kapalı | Yok | Yok | Yok | Yok |

Formene atama yapılırken ilgili kullanıcının halen aktif, formen rolünde ve işçinin şantiyelerinden en az birinde onaylı olması doğrulanır. Formen yalnız kendi atandığı işçileri ve kendisinin onaylı olduğu şantiye gruplarını görür. Bir işçinin tek bir formen ataması vardır; her şantiye için ayrı formen ataması bu kapsamda yoktur.

Paylaşılan işçi kimliğinin düzenlenmesi, arşivlenmesi veya şantiye atamalarının değiştirilmesi için yönetici/İK/mühendisin eski ve yeni atamalardaki tüm şantiyelerde onaylı olması gerekir. Müdür tüm şantiyelerde düzenleme yapabilir. Onaylı şantiyelerden en az birinde yönetici/İK/mühendis olan kişi ortak işçi dosyasına PDF ekleyebilir; müdürün belge yetkisi tüm şantiyeleri kapsar. Son ortak şantiye ataması kaldırıldığında eski şantiye yetkilisinin dosyaya erişimi biter. Genel sistem adminliği bu personel yetki matrisini tek başına aşmaz.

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
- Müdür/yönetici/İK/mühendis, yukarıdaki şantiye kapsamına göre işçi ekler; yeni kayıt formunda formen ataması yoktur. İşçi kaydedildikten sonra `Düzenle / Ekip ata` ile formen atanır.
- Doğum tarihi ve işe giriş tarihi, Türkçe ay/hafta adları ve yıl/ay seçimi olan takvimden seçilir; ekranda gün.ay.yıl biçiminde gösterilir. Doğum tarihi isteğe bağlıdır; eski kayıtlarda boş kabul edilir. İstemci geçersiz/gelecek doğum tarihini ve doğumdan önce işe giriş tarihini reddeder.
- Firebase/Storage hata kodları Türkçe kullanıcı mesajlarına dönüştürülür. Yetki hatası metninin çevrilmesi erişim izni vermez; gerçek şantiye üyeliği ve İK/mühendis yetkisi yine gereklidir.
- Detayda `Bilgiler`, `Belgeler`, `Geçmiş` bulunur. Formende yalnız temel bilgiler vardır.
- Android dosya seçicisinden PDF seçilir. Boyut ve PDF başlığı istemcide kontrol edilir; dosya başına üst sınır 10 MiB'dir. Storage kuralları boyut, MIME türü ve rol/kapsamı ayrıca doğrular. Bu kontroller tam PDF içerik doğrulaması veya virüs taraması değildir.
- Önce `uploading` metadatası ayrılır, dosya yüklenir, başarılı tamamlamadan sonra `ready` yapılır. Yükleme hatası `failed` olarak görünür; başarı mesajı verilmez. Dosya yüklenip son metadata yazımı başarısız olursa `Tamamla`, Storage metadatasını kontrol ederek kaydı tamamlar.
- PDF, oturum yetkisiyle tekrar indirilip Android PDF görüntüleyicisinde açılır. Kalıcı token içeren paylaşım URL'si kaydedilmez. Kullanıcının belge açıldıktan sonra dosyayı dış uygulamada paylaşabilmesi ayrıca işletim sistemi/görüntüleyici davranışına bağlıdır.
- Belge listesi tüm saklanan sürümlerin boyutunu gösterir; bu sayı Firebase hesabının toplam faturası, toplam bucket kullanımı veya bir harcama sınırı değildir.
- Personel geçmişinde son 100 kayıt işlemi gösterilir. Personel güncellemesi, sunucu zamanı ve son işlem kimliğiyle eşleşen değişmez geçmiş kaydıyla aynı batch/transaction içinde zorunludur. Geçmiş kaydı eski ve yeni şantiye listelerini içerir. Belge sürümlerinin yükleyeni ve zamanı belge listesinde korunur.

## İşçi izinleri ve fişleri

- Formen, mühendis ve İK izin ekranında iki ayrı işlem görür: `Kendi İznim` kendi hesabına onay bekleyen talep açar; `Çalışan İzni` yalnız `Personeller` işçi kayıtlarından seçim yaptırır. Formen kendi aktif ekibinden, mühendis/İK seçili ve onaylı şantiyelerindeki aktif işçilerden seçim yapar. Başka giriş rollerinin kişisel izinleri bu seçim listesine girmez.
- Çalışan izni doğrudan onaylı kaydedilir. `employeeId` işçiyi, `workerName` o andaki işçi adını, `recordedByEmail/Name` işlemi başlatanı, `decidedByEmail/Role/At` kararı vereni tutar. İşçi için sahte giriş e-postası üretilmez; `workerEmail` boştur. İzin kararı bildiriminde muhatap kaydı başlatan hesaptır.
- İşçi izni, kaydı başlatanın `Benim İzinlerim` bölümüne girmez ve onun kişisel izin açmasını engellemez. İşçi izinleri ekip bölümünde/takvimde görünür. İşçi izin tarihlerini düzenleme doğrudan yeni karar kaydeder; kişisel izin düzenleme mevcut onay akışına döner. Alt rütbe, üst rütbenin işçi izni kararını değiştiremez. Formende başka ekibe atanan veya arşivlenen işçiye yeni kayıt/düzenleme kapanır.
- Yeni izin penceresi aynı işçinin yüklü onaylı/bekleyen izinleriyle çakışan tarihleri engeller. Bu istemci kontrolüdür; farklı cihazlardan eşzamanlı oluşturmayı engelleyen sunucu kilidi değildir.
- Fiş ekranında `İşçi Fişi Ekle` aynı işçi seçim kapsamını kullanır. `employeeId/employeeName` fişin ait olduğu işçiyi; mevcut `uploadedBy/uploaderEmail/uploaderRole` yükleyen hesabı tutar. Aylık fiş, bekleyen fiş aynası, yerel depo, kart/detay ve Android Excel/PDF raporu işçi bağlantısını korur. Arama işçi ve yükleyen adıyla da yapılır.
- Ödenmemiş işçi fişini kendi yükleyeni, işçi üzerinde kayıt yetkisi sürüyorsa düzenleyebilir. Ödeme işaretleme yönetici/müdür veya mevcut sistem admini yetkisidir. İşçi bağlantısı ve yükleyen kimliği güncellemede değiştirilemez. Bekleyen fiş aynası, kalıcı aylık fişle eşleşmelidir; asıl fiş yazımı tamamlandıktan sonra oluşturulur.
- Yeni işçi izin/fiş yazmaları Firestore'da işçi ataması, aktiflik, şantiye ve gerçek giriş rolüyle doğrulanır. Eski kişisel kayıtlar işçi kaydına dönüştürülmez. Firestore izin, aylık fiş ve bekleyen fiş okumalarında aktif yönetim rolleri şantiye kapsamının tamamını okuyabilir. Formen kişisel kayıtlarını ve kendisine halen atanmış işçilere ait kayıtları ayrı sorgularla alır; işçi başına sabit kimlik sorgusu sunucunun güncel atamayı doğrulamasını sağlar. Başka ekibin toplu listesi kapalıdır. Fişin özgün yükleyeni kendi yüklediği geçmiş fişi sunucudan okuyabilir; uygulamanın işçi filtresi ise mevcut ekibi esas alır. Profil/ekip değişince ilgili dinleyiciler yenilenir. Mevcut fiş fotoğrafı Storage yolu ve token URL modeli değiştirilmez; personel PDF'lerinin ayrı yetki kuralları korunur.

## Ana menü ve yönetim paneli

Üst çubukta aktif şantiyenin adını taşıyan tek seçim butonu bulunur. Açılır liste bu butonla aynı genişlik ve renktedir; seçili şantiye işaretlenir. Yan menüde marka başlığı ve e-posta gösterilmez; kullanıcı adının altında rütbe, sağında aktif şantiye baloncuğu bulunur.

Yönetim panelindeki `Şantiye Çalışanları` kartı yalnız üst çubukta seçili şantiyenin sayılarını gösterir; seçim değiştiğinde kapsam da değişir. Seçim yoksa başka şantiyenin sayıları yerine seçim açıklaması gösterilir. `Onay Bekleyen Gider Fişi` satırı bu karttan kaldırılmıştır. Sayılan giriş rolleri görüntüleyenden düşük rütbededir: müdür yönetici/İK/mühendis/formen/işçi; yönetici İK/mühendis/formen/işçi; İK mühendis/formen/işçi; mühendis formen/işçi; formen yalnız kendi işçileri. Toplam, seçili şantiyede bu yetki kapsamındaki kişilerin toplamıdır.

Giriş yapan aktif görevliler `approvedWorkspaceIds` üzerinden, aktif işçiler ise `Personeller.workspaceIds` üzerinden sayılır. Eski `worker` giriş hesapları ikinci kez işçi sayılmaz. Ortak çalışan her ilgili şantiyede bir kez yer alır; şantiye toplamlarını toplamak benzersiz kişi toplamı vermez. İşçi verisi yüklenirken veya hata oluştuğunda sıfır kişi izlenimi verilmez: İşçiler başlığında yükleme/hata durumu yazılır; yönetim paneli bilinen görevli sayılarını göstermeye devam ederken işçi ve toplam sayısını `—` ile belirtir. İK panelindeki mesaj listesi, ana menünün dikey kaydırmasına uyumlu normal bir sütun kullanır.

## Doğrulama ve dağıtım

Yerel test projesi `demo-astrag-security` kullanılır. Üyelik testleri yeni worker giriş rolü yerine en düşük giriş rolü olan formen üzerinden yürütülür. Personel/Storage senaryoları ekip ayrımı, şantiye sorguları, belge yetkisi, nakil, arşiv, değişmez sürümler, boyut/tür sınırı ve sunucu zamanlarını kapsar.

```powershell
.\gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest :androidApp:lintDebug --console=plain --no-configuration-cache
firebase.cmd emulators:exec --only firestore,storage --project demo-astrag-security --config firebase.test.json "npm.cmd --prefix tests/firebase test"
```

Bu çalışma Firebase'e dağıtım yapmaz. Yeni istemcinin personel yazmaları için güncel Firestore/Storage kuralları ve `firestore.indexes.json` içindeki `Personeller` / `foremanEmail` + `workspaceIds` bileşik indeksinin ayrıca dağıtılması gerekir. İndeks hazır olmadan formenin çoklu şantiye sorgusu başarısız olabilir; emülatör üretimdeki indeks gereksinimini doğrulamaz. Yeni kayıtlar eski uygulamalarda yalnız `workspaceId` üzerinden görünür; çoklu şantiye için güncel Android sürümü kullanılmalıdır. Eski worker oturumları yeni kurallarla şantiye verisine erişemez. Storage'ın Firestore tabanlı yetki sorguları için mevcut servis izinlerinin korunması gerekir.

iOS veri katmanının mevcut demo sınırı korunur: bu yeni modül iOS'ta desteklenmediğini açıkça bildirir, kaydedilmiş gibi davranmaz. Gerçek iOS Firebase/PDF entegrasyonu ve macOS derlemesi bu aşamada yapılmadı. Gerçek cihazda PDF seçimi/görüntüleyici ve canlı Firebase uçtan uca testi yapılmadan üretim doğrulaması tamamlanmış sayılmaz.
