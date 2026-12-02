# iOS Firebase canlı dağıtımı — 2 Aralık 2026

Kullanıcı onayıyla `astrag-4768a` projesinde Firestore kuralları ve beş fonksiyon yayımlandı. Fonksiyonlar `europe-west1` bölgesinde `ACTIVE`; canlı Firestore dosyası yayımlanan yerel dosyayla eşleşiyor. `migrateAccount` oturumsuz isteği 401 ile reddetti. Gerçek iPhone/APNs teslimatı henüz denenmedi.

- `firestore.rules`, `storage.rules`: dağıtımdan ÖNCE alınan canlı kurallar.
- `releases.json`: dağıtım öncesi sürüm kimlikleri ve zamanları.
- `deployment.json`: dağıtım sonrası doğrulama, yayımlanan kaynakların SHA-256 değerleri ve test sonuçları. Bu, `e9a571e` üstüne bekleyen kullanıcı kapsamı/kategori değişikliklerini de içerir.

Storage ve indeksler bu işlemde yayımlanmadı. Canlı Storage sürümü yerel dosyadan farklı kalıyor. Geçici test menüsü ve iOS istemci dosyaları bu işte değiştirilmedi.

Bu yedekleri mevcut kuralların üzerine otomatik kopyalamayın. Geri dönüş gerektiğinde ilgili hizmetin önceki dosyasını ayrı bir dağıtım yapılandırmasında seçip yalnız hedef kuralları yayımlayın; uygulama sürümüyle uyumu kontrol edin. Bu yedek Cloud Functions kaynak yedeği değildir.
