# Firebase üyelik, personel ve PDF güvenliği testleri

Bu paket, depodaki Firestore ve Storage kurallarını yerel Firebase Emulator üzerinde sınar. `demo-astrag-security` proje kimliği kullanılır; gerçek hesap veya canlı proje bilgisi gerekmez. Test verileri her senaryodan önce temizlenir. 8089 ve 9199 numaralı portlar boş olmalıdır.

Gereksinimler: Node.js 22, Java 21 ve Firebase CLI (15.27.0 ile doğrulandı). `java -version` çıktısının Java 21 olduğunu kontrol edin. Android Studio'nun `jbr` klasörü uygun bir JDK sağlayabilir.

Proje kökünde PowerShell ile:

```powershell
npm.cmd --prefix tests/firebase ci --ignore-scripts
firebase.cmd emulators:exec --only firestore,storage --project demo-astrag-security --config firebase.test.json "npm.cmd --prefix tests/firebase test"
```

İlk emulator çalıştırmasında Firebase CLI gerekli emulator dosyasını indirebilir. Test ortamının Java 21'i bulamadığı Windows kurulumlarında, kurulu JDK'nın gerçek yolunu kullanarak komuttan önce `JAVA_HOME` ve `PATH` ayarlayın:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
```

Senaryolar; yeni kayıt, korunan kimlik/admin alanları, katılım isteği, onaylı şantiyeye geçiş, yetkili onayı/üyelik iptali, sahte global ve ayna onayı, şantiye kurucusunun ilk katılımı, kurucu yetkisinin iptali ve müdür geçişini kapsar. Personel/PDF testleri, formen ekibi ayrımı, İK/mühendis şantiye yetkisi, müdür okuması, nakil, arşiv, sunucu zamanları, PDF sürümlerinin değişmezliği, boyut ve dosya türü sınırlarını da doğrular. Çoklu şantiye senaryoları; ikincil şantiyeden sorgu/PDF erişimi, tüm eski ve yeni şantiyelerde düzenleme yetkisi, geçersiz üyelik listeleri, erişimin kaldırılması ve şantiye listelerinin geçmişte korunmasını kapsar. Emülatör üretimde gerekli bileşik indekslerin varlığını doğrulamaz. Tüm eski görev/fiş koleksiyonlarının bütün yetki matrisi bu paketin kapsamına dahil değildir.

Test yapılandırması `firebase.test.json`, gerçek dağıtım yapılandırması ise `firebase.json` dosyasıdır. Test komutu kuralları canlıya dağıtmaz. Canlıya geçişte güncel Android istemcisini de kullanın: yeni katılım damgaları global profil ve şantiye kopyasında aynı transaction içinde yazılır. İK'nın kendi kendini bütün şantiyelere onaylama işlemi kaldırılmıştır; mevcut onaylar korunur, yeni üyelikleri yetkili atar.

İşçi izin/fiş testleri; formen/İK/mühendisin yalnız aktif ve kapsamındaki işçilere kayıt açması, kişisel iznin ayrı kalması, kayıt sahibinin değiştirilememesi, üst rütbe kararının korunması, ekip naklinden sonra yazma yetkisinin bitmesi ve bekleyen fiş aynasının gerçek fişle eşleşmesini doğrular. Formen koleksiyonun tamamını okuyamaz; kişisel sahiplik ve atanmış sabit işçi kimliği sorguları ayrıca sınanır. Müdür/yönetici için personel/PDF yazma kapsamları da test edilir.
