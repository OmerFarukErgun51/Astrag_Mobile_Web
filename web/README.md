# AstraG gizlilik ve destek sayfaları

Durum: 3 Aralık 2026 tarihinde hazırlanıp kullanıcı onayıyla Firebase Hosting'e yayımlandı. Kullanıcı gizlilik, veri silme ve destek iletişimi olarak **omer.f.ergun51@gmail.com** adresini seçti. Politika metni uygulamanın incelenen Android/iOS kaynaklarına göre yazıldı; App Store'a gönderilecek gerçek derlemeyle tekrar eşleştirilmelidir. Kullanıcı, sayfanın giriş gerektirmeden linkle açılması ve arama motorlarında listelenmemesi koşuluyla Hosting yayımını onayladı. Canlı doğrulama kaydı aşağıdaki yayım bölümündedir.

## Görünürlük ve erişim

Tüm sayfalarda `robots: noindex, nofollow` metası, Hosting yanıtlarında da `X-Robots-Tag: noindex, nofollow` var. `robots.txt` ile tarama engellenmiyor; aksi halde botlar noindex talimatını okuyamayabilir. Bu ayarlar bunları destekleyen arama motorlarının listelemesini önlemeye yöneliktir; bir erişim kontrolü veya bütün botlara karşı gizlilik garantisi değildir. Linki bilen herkes sayfayı ve iletişim adresini okuyabilir. Apple'ın gizlilik politikası bağlantısı da giriş gerektirmeden açılmalıdır.

Yayımlanan klasör yalnız statik politika/destek metinlerini, CSS ve logoyu içerir. Firebase istemci SDK'sı, kullanıcı/personel kayıtları, çalışan PDF'leri, görev mesajları ve kimlik bilgileri bu klasöre dahil edilmedi. Bu Hosting yayımı uygulamanın Firestore/Storage kurallarını veya hesap/şantiye onaylarını değiştirmez.

## Dosyalar ve adresler

- `public/privacy.html`: gizlilik politikası; `/privacy`.
- `public/support.html`: destek ve veri talepleri; `/support`.
- `public/index.html`: bu iki sayfaya bağlantılar.
- `../firebase.privacy.json`: yalnız bu statik dosyaları yayımlayan ayrı Hosting yapılandırması. Ana `firebase.json`, Firestore/Storage kuralları ve Cloud Functions değiştirilmedi.

Dağıtım öncesi Firebase CLI'nin salt okunur kontrolünde `astrag-4768a` varsayılan Hosting sitesinin live kanalında bir release bilgisi dönmedi. İlk statik yayım bu siteye yapıldı. Sonraki dağıtımlarda mevcut release tekrar kontrol edilmeli; başka içerik eklenmişse üzerine yazılmamalı.

## Metnin sürdürülmesi ve şirkette netleştirilecek noktalar

1. İşletmeci unvanı ASTRAG TEKNOLOJİ ANONİM ŞİRKETİ olarak şirketin alan adı/iletişim bilgileri, Hacettepe Teknokent firma kaydı ve ATO kaydı üzerinden eşleştirildi. İşlenen çalışan kayıtlarında veri sorumlusu/işveren ilişkisinin bu şirketle örtüştüğü şirket tarafından teyit edilmeli.
2. İşten ayrılmış personel, izin, gider ve belge arşivlerinin somut saklama süreleri, uygulanacak hukuki sebepler ve uluslararası aktarım dayanakları şirket tarafından belirlenmeli. Kod genel bir otomatik arşiv silme süresi uygulamıyor; taslakta belirli bir süre sonunda otomatik silme sözü verilmedi. Bu taslak, şirkete özel KVKK aydınlatma metninin doğrulandığı anlamına gelmez.
3. Mevcut “Hesabımı sil” akışı profil belgesini siler; Firebase Auth kimliği, tüm içerikler ve personel/PDF arşivinin tamamının silindiği iddia edilmemeli. App Store'un hesap silme gerekliliği ayrı olarak gerçek derlemede doğrulanmalı; bu destek sayfası uygulama içi hesap silme özelliğinin yerine geçtiği şeklinde sunulmamalı.
4. Android hava durumu gerçek konumu Open-Meteo ve cihazın adres çözümleme servisine iletir; çevrim içi çeviri Google'a metin gönderir. İncelenen iOS implementasyonları bunları yapmıyor. Son iOS derlemesinde bu davranışların değişip değişmediği kontrol edilmeli.
5. Form, JavaScript, reklam/analitik betiği veya harici font eklenmedi. Destek başvuruları kullanıcının e-posta uygulamasını açar; bu sayfalarda otomatik e-posta gönderimi veya talepleri işleyen bir backend kurulmadı.
6. Hosting'e yüklemek, uygulamanın içine politika bağlantısı eklemez ve App Store Connect veri beyanını doldurmaz. Bu adımlar ayrıca tamamlanmalı. Apple beyanı yalnız yayımlanacak sürümün veri kullanımını yansıtmalı.

## Yayımlama ve doğrulama

Kullanıcı onayıyla yalnız Hosting aşağıdaki komutla dağıtıldı. Sonraki içerik değişikliklerinde de kapsam bu yapılandırmayla sınırlı tutulur:

```powershell
firebase.cmd deploy --only hosting --config firebase.privacy.json --project astrag-4768a
```

Yayımdan sonra aşağıdaki adresler oturum açmadan HTTP 200 ile doğrulandı; gizlilik sayfası ayrıca gerçek tarayıcıda açılarak kontrol edildi. Her iki sayfada ve ana sayfada `X-Robots-Tag: noindex, nofollow` yanıt başlığı ve eşleşen HTML metası doğrulandı:

- Privacy Policy URL: `https://astrag-4768a.web.app/privacy`
- Support URL: `https://astrag-4768a.web.app/support`

Hosting sürümü: `projects/364606190020/sites/astrag-4768a/versions/66deffca73c08ea2`. HTTP sonuçları ve yayımlanan statik dosyaların SHA-256 özetleri [yayım kaydında](deployment-20261203.json). Firestore/Storage kuralları ve Cloud Functions bu işlemde yayımlanmadı.

## Kaynaklar

- [Şirket iletişim bilgileri](https://astrag.com.tr/iletisim/)
- [Hacettepe Teknokent firma kaydı](https://www.hacettepeteknokent.com.tr/tr/firma/astrag_teknoloji_anonim_sirketi-3086)
- [ATO firma kaydı](https://www.atonet.org.tr/meslek-komitesi/22-yangin-trafik-ve-guvenlik-sistemleri-meslek-komitesi/uye-listesi/?sayfa=3)
- [Apple App Privacy](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy/)
- [KVKK aydınlatma yükümlülüğü](https://www.kvkk.gov.tr/Icerik/2033/Aydinlatma-Yukumlulugu-)
- [Firebase gizlilik bilgileri](https://firebase.google.com/support/privacy)
- [Open-Meteo gizlilik açıklaması](https://open-meteo.com/en/terms#privacy)
