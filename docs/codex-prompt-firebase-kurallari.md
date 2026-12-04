# Codex görevi: Firebase güvenlik kurallarını tamamla ve canlıya hazırla

## Bağlam
- Proje: `C:\Projects\Astrag_Mobile_Web` (Kotlin Multiplatform + Compose, Android öncelikli). Firebase projesi `astrag-4768a`, Blaze planı.
- Kurallar: `firestore.rules`, `storage.rules`. Testler: `tests/firebase/*.test.mjs` (emulator, `@firebase/rules-unit-testing`).
- Rol sırası: boss(6) > manager(5) > hr(4) > engineer(3) > foreman(2) > worker(1). İşçiler artık uygulamaya girmiyor; formen işçi adına personel (`Personeller/{id}`) üzerinden izin/fiş kaydı tutuyor.
- Görev onay kuralı yeni eklendi (`firestore.rules` içinde `isTaskApprover`, testleri `tests/firebase/tasks.test.mjs`). Formen kendine verdiği işi onaylayamaz; onaylayan Müdür/Yönetici/Mühendis ya da görevde çalışmayan oluşturucudur.

## Testleri çalıştırma (Windows)
```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'   # JDK 21 şart
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
npm.cmd --prefix tests/firebase ci --ignore-scripts
firebase.cmd emulators:exec --only firestore,storage --project demo-astrag-security --config firebase.test.json "npm.cmd --prefix tests/firebase test"
```
Başlangıç durumu: 147 test, hepsi geçiyor. Her değişiklikten sonra tamamı tekrar geçmeli. Android tarafına dokunursan:
`.\gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug` de geçmeli.

## Yapılacaklar (her madde: önce başarısız olan bir emulator testi yaz, sonra kuralı düzelt)

1. **Görevden kendini çıkarıp onaylama açığı.** Formen, görevi oluşturan ve atanan kişiyse, önce kendini `activeAssigneeEmails` listesinden çıkarıp sonra görevi Tamamlanan'a taşıyarak onay kuralını aşabiliyor. Aktif görev güncellemesinde boss/manager/engineer olmayan biri kendi e-postasını `activeAssigneeEmails`'ten çıkaramasın (başkalarını çıkarabilir). Test: formen kendini çıkaramaz; mühendis formeni çıkarabilir; formen başka bir atananı çıkarabilir.

2. **Canlı akışta kimlik taklidi** (`match /CanliAkis/{eventId}`). Şu an onaylı her üye istediği `actorEmail` ile olay oluşturabiliyor. Oluşturmada `actorEmail` (alan adını uygulamadaki `ActivityRepository` yazımından doğrula) çağıranın e-postasına eşit olmalı. Test: başkası adına olay oluşturma reddedilir, kendi adına kabul edilir.

3. **Storage'da başkasının dosyasını silme/değiştirme** (`storage.rules`, `match /Santiyeler/{workspaceId}/{allPaths=**}`). Şu an onaylı her üye şantiyedeki her dosyayı silebilir ve üzerine yazabilir. Fiş fotoğrafları, görev kanıtı ve sohbet fotoğrafları için yolları uygulamadaki gerçek yollardan çıkar (`ReceiptsRepository.android.kt`, `ReceiptSyncWorker.kt`, `TasksRepository.android.kt`, `TaskPhotoSyncWorker.kt`). Hedef:
   - Ödenmiş fişin fotoğrafını yalnız boss/manager silebilir; ödenmemiş fişinkini yükleyen kişi de silebilir.
   - Görev kanıt/sohbet fotoğraflarını yalnız görev yetkilileri (canAssignRole) silebilir.
   - Var olan dosyanın üzerine yazma (update) yalnız aynı kişiye ya da yetkiliye açık olsun.
   Storage kuralları Firestore'u `firestore.get` ile okuyabilir, ama her kural en fazla birkaç belge okumalı. Uygulamanın gerçek yükleme/silme akışlarını bozmadığını testle göster.

4. **Global kullanıcı yönetimi kapsamı** (`match /Kullanicilar/{email}` update/delete). Denetim raporundaki 4. bulguyu (`docs/proje-denetimi-2026-11-25.md`) mevcut kurala göre yeniden doğrula. Hâlâ açıksa, başka şantiyedeki kullanıcıyı değiştirme veya silme, aktörün o şantiyede yetkili olmasını şart koşsun. Kapalıysa bunu kanıtlayan bir test ekle ve geç.

5. **İzin onayında rütbe matrisi** (denetim raporu 6. bulgu). Hesaplı kullanıcı izinleri için sunucu kuralı `canApproveLeaveOf` matrisine (`shared/src/commonMain/.../domain/RolePermissions.kt`) uymalı. Örneğin mühendis, İK'nın iznini onaylayamamalı. Personel (worker record) izin kuralları zaten testli. Onlara dokunma, yalnız hesaplı kullanıcı kolunu kontrol et.

6. **Kural karmaşıklık sınırı.** Firestore bir istekte en fazla 1000 ifade değerlendirir. Daha önce üyelik onayında bu sınıra takılındı. Eklediğin koşullar `myRole()`/`get()` çağrılarını gereksiz tekrarlamasın. Toplu işlem testleri (batch) bu sınıra takılmamalı.

## Canlıya dağıtım (testler geçtikten sonra, kullanıcıya SORARAK)
- Kurallar uygulamanın yeni sürümüyle birlikte dağıtılmalı. Eski uygulama sürümleri bazı yeni kısıtlara takılabilir. Önce bunu kullanıcıya özetle.
- Onay alınca: `firebase.cmd deploy --only firestore:rules,storage --project astrag-4768a`
- Dağıtımdan önce Firebase Console'daki mevcut kuralları `docs/` altına yedek olarak kaydet (geri dönüş için).

## Kurallar
- Commit mesajı: tek satır, kısa, İngilizce, önek yok (`feat:`/`fix:` yok), Co-Authored-By veya araç imzası yok. Push YAPMA, kullanıcı kendisi push'lar.
- `iosMain` ve `iosApp` tarafına dokunma.
- Çalışma klasöründe "TEMPORARY LOCAL TEST HOOK — do not commit" içeren yerel debug değişiklikleri var (`presentation/debug/`, `TasksRepository.android.kt` başındaki iki satır, `App.kt` vb.). Bunları commit'e KATMA. Yalnız kendi değiştirdiğin dosyaları ekle (`git add <dosya>`).
- Her maddeyi ayrı commit'le. Sonunda hangi testlerin eklendiğini ve hangi açığın kapandığını tek listede raporla.
