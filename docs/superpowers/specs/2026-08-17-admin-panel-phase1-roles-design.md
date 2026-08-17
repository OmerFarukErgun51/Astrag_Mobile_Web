# Admin Paneli — Faz 1: Rol Yönetimi + Audit Log — Tasarım

**Durum:** Taslak — kullanıcı onayı bekleniyor (henüz implementasyon planına geçilmedi).

## Amaç

AstraG Mobile Web'e, şantiye-bazlı rol hiyerarşisinden (`boss/manager/hr/engineer/foreman/worker`)
tamamen bağımsız, **uygulama geneli** bir "admin" yetkisi eklemek. Admin, herhangi bir şantiyeye
üye olmasına gerek kalmadan TÜM şantiyelerdeki TÜM kullanıcıları görebilir, rollerini
değiştirebilir ve başka kullanıcılara admin yetkisi verebilir/alabilir. Bu doküman yalnızca
**Faz 1**'i kapsar; genel yol haritası "Sonraki Fazlar" bölümünde listelenir.

## Arka Plan / Neden Bu Tasarım

- Mevcut `role` alanı ve `RolePermissions.kt`'deki hiyerarşi (`roleLevel`, `assignableRolesFor` vb.)
  şantiye-bazlı çalışır: her şantiyenin kendi müdürü/yöneticisi kendi çalışanlarını yönetir,
  farklı şantiyelerin yetkilileri birbirine karışamaz (bkz. `WorkspacesScreen.kt:722-726`).
  Admin ihtiyacı bundan farklı — tek bir kişinin (uygulama sahibi/geliştirici) şantiye sınırı
  olmadan her şeyi görüp müdahale edebilmesi. Bu yüzden admin, hiyerarşiye yeni bir rol değeri
  olarak eklenmedi; `role` alanından bağımsız ayrı bir `isAdmin: Boolean` bayrağı olarak tasarlandı.
- Rol atama zaten kısmen var ama sadece **onay anında** (`UsersRepository.android.kt:172-229`,
  `approveUser`): bir kullanıcı bir şantiyeye katılmak için onaylanırken kendisine rol verilir.
  Bu tasarımın eklediği yeni yetenek, **zaten onaylanmış/aktif bir kullanıcının rolünü sonradan
  değiştirebilmek**.
- `approveUser` fonksiyonu geçmişte (2026-08-11, bkz. kod içi yorum satır 200-206) global doküman
  ile şantiye alt-koleksiyon kopyası arasında senkron bozukluğu yaşadı; çözüm tek bir atomik
  Firestore transaction'dı. Bu tasarım aynı deseni izler ve genişletir (bkz. "Rol Değiştirme").

## Veri Modeli

`User.kt`'ye yeni alan:

```kotlin
val isAdmin: Boolean = false, // Uygulama geneli admin yetkisi — şantiye rolünden bağımsız
```

İlk admin (uygulama sahibi), Firestore konsolundan `/Kullanıcılar/{email}` dokümanına elle
`isAdmin: true` yazılarak bootstrap edilir — bunun için uygulama içinde bir akış YOK (bilinçli
olarak; ilk admin'i UI üzerinden atamak bir "kim admin verebilir" çıkmazı yaratır).

## Navigasyon / Erişim

- `ScreenTab` enum'a `ADMIN` eklenir.
- `App.kt`'deki `visibleTabs` hesaplamasına `user.isAdmin == true` koşulu eklenir — mevcut rol
  filtresinden **bağımsız, ek** bir görünürlük kuralı (bir "worker" hem worker sekmelerini hem
  admin olduğu için Admin sekmesini görebilir).
- `MainLayout.kt`'ye `ScreenTab.ADMIN` için yeni bir case eklenir.
- Admin ekranının kendisi ayrıca UI seviyesinde de `if (!user.isAdmin) return` koruması taşır
  (URL/state manipülasyonuyla erişimi engellemek için, mevcut projede diğer korumalı ekranlarda
  kullanılan desenle tutarlı).

## Admin Ekranı — Kullanıcı Listesi

Yeni dosya: `presentation/admin/AdminScreen.kt` (+ gerekirse `AdminViewModel.kt`).

- Firestore `/Kullanıcılar` (global koleksiyon) üzerinden TÜM kullanıcıları çeker — tek bir
  şantiyeyle sınırlı değil (mevcut `WorkspacesScreen`'deki şantiye-içi çalışan listesinden farklı).
- Arama kutusu: ad, e-posta, `shortId` ile filtreleme (mevcut `WorkspacesScreen.kt:510-514`
  deseniyle aynı).
- Her satırda: ad-soyad, e-posta, mevcut rol (rozet, `roleColor`/`roleName` desenleriyle tutarlı
  renklendirme), üyesi olduğu şantiye(ler) (`workspaceIds`'ten çözümlenip isimleri gösterilir),
  admin rozeti (varsa).
- Satıra tıklayınca detay/aksiyon paneli açılır (rol değiştirme + admin ver/al, aşağıda).

## Rol Değiştirme

- Admin, listelenen bir kullanıcı için **rütbe kısıtı olmaksızın** herhangi bir role
  (`worker/foreman/engineer/hr/manager/boss`) geçiş yapabilir — `assignableRolesFor` kısıtı
  admin'e uygulanmaz (admin zaten hiyerarşinin dışında/üstünde).
- Firestore yazımı, `approveUser`'daki atomik transaction desenini izler ama kapsamı genişler:
  hedef kullanıcının **`workspaceIds` alanındaki TÜM şantiye ID'leri** için hem global
  `/Kullanıcılar/{email}` dokümanı hem de her `/Şantiyeler/{workspaceId}/Kullanıcılar/{email}`
  mirror dokümanı **tek bir transaction içinde** güncellenir (yalnızca aktif `workspaceId` değil —
  çünkü admin işlemi şantiyeye özgü değil). Biri başarısız olursa hepsi geri alınır.
- Kendi kendine rol değiştirme engellenmez (admin kendi rolünü de değiştirebilir) ama kendi
  `isAdmin` bayrağını KENDİSİ kapatamaz (aşağıya bkz.) — yanlışlıkla tüm admin erişimini
  kaybetmeyi önlemek için.

## Admin Yetkisi Verme / Alma

- Aynı detay panelinden, admin başka bir kullanıcının `isAdmin` alanını açabilir/kapatabilir.
- Kısıtlama: bir admin **kendi** `isAdmin` bayrağını `false` yapamaz (UI'da bu aksiyon kendi
  hesabı için devre dışı bırakılır) — sistemde admin'siz kalma veya kendini kilitleme riskini
  önler. Başka bir admin gerekirse onu kapatabilir.

## Audit Log

- Yeni Firestore koleksiyonu: `adminAuditLog`. Her rol değişikliği veya admin ver/al işlemi, rol
  değişikliğiyle **aynı transaction'da** (fire-and-forget değil) bu koleksiyona bir doküman ekler:
  `{ timestamp, adminEmail, targetEmail, action: "role_change" | "admin_grant" | "admin_revoke",
  oldValue, newValue }`.
- Admin ekranında, kullanıcı listesinin yanında/altında basit bir "Son İşlemler" listesi
  (yeniden-eskiye, sayfalama olmadan ilk N kayıt) bu koleksiyondan okunur. Filtreleme/arama Faz 1
  kapsamında değil.

## Hata Yönetimi

- Transaction başarısız olursa (ağ/kurallar), UI'da mevcut projede kullanılan hata gösterme
  deseniyle tutarlı bir mesaj gösterilir (bkz. `ReceiptsScreen.kt:152-153` — hata state'i karta
  bağlı gösterim). Sessiz başarısızlık yok.

## Firestore Güvenlik Kuralları

- `isAdmin` alanına yazma ve `adminAuditLog` koleksiyonuna yazma, Firestore security rules
  seviyesinde de `request.auth.token.email`'in mevcut bir admin dokümanına karşılık gelmesiyle
  kısıtlanmalı (yalnız client-side UI koruması yeterli değil — bir kullanıcı Firestore'a doğrudan
  istek atarak kendine admin veremesin). Bu, implementasyon planında ayrı bir adım olarak ele
  alınacak.

## Kapsam Dışı (Faz 1'de YOK)

- Kullanıcı izleme (aktivite/canlı akış admin görünümü) — Faz 2.
- Hata izleme & çözme (crash/error reporting altyapısı) — Faz 3.
- İstatistik/dashboard — Faz 4.
- Şantiye (workspace) yönetimi (dondurma/silme) — Faz 5.
- Duyuru gönderme + kullanıcı banlama — Faz 6.
- Audit log'da arama/filtreleme/sayfalama — ileride gerekirse eklenir.

## Sonraki Fazlar (Yol Haritası — bilgi amaçlı, bu spec'in kapsamı değil)

1. **Faz 1 (bu doküman):** Admin paneli iskeleti + Rol Yönetimi + temel Audit Log.
2. **Faz 2:** Kullanıcı izleme (mevcut `ActivityRepository`/canlı akış üzerine admin görünümü).
3. **Faz 3:** Hata izleme & çözme (şu an hiç crash-reporting altyapısı yok, sıfırdan kurulacak).
4. **Faz 4:** İstatistik/dashboard (aktif kullanıcı, şantiye, bekleyen onay sayıları vb.).
5. **Faz 5:** Şantiye yönetimi (listeleme, dondurma/silme).
6. **Faz 6:** Duyuru gönderme + kullanıcı banlama.

## Test Planı

- `RolePermissions.kt` tarzı saf fonksiyonlar eklenirse (ör. bir `isAdmin` yardımcı fonksiyonu
  gerekirse) birim testle kapsanır.
- Rol değiştirme transaction'ının: (a) tek şantiyeli kullanıcıda, (b) çok şantiyeli kullanıcıda
  tüm mirror'ları güncellediği; (c) transaction başarısız olduğunda hiçbir alanın kısmen
  güncellenmediği manuel/emulator testle doğrulanır.
- Admin, kendi `isAdmin` bayrağını kapatamıyor mu — manuel doğrulama.
