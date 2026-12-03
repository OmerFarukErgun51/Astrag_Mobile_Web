package com.astrag.mobile.web

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class AstragApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // ADIM 7: Firestore'un yerel disk önbelleğini açıkça yapılandırıyoruz. Android SDK'sı
        // varsayılan olarak zaten kalıcılığı etkin tutar, ama boyut/GC stratejisini elle
        // belirtmezsek ileride sürüm değişikliklerinde davranış sessizce değişebilir. Bu ayar,
        // herhangi bir repository FirebaseFirestore.getInstance() çağırmadan ÖNCE (Application
        // başlangıcında) uygulanmalı — aksi halde "already started" hatası fırlatır.
        val settings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(
                PersistentCacheSettings.newBuilder()
                    // Sınırsız önbellek telefonda zamanla büyüyordu; 200 MB çevrimdışı çalışma için
                    // fazlasıyla yeterli. Bekleyen (gönderilmemiş) yazımlar bu sınırdan etkilenmez.
                    .setSizeBytes(200L * 1024 * 1024)
                    .build()
            )
            .build()
        FirebaseFirestore.getInstance().firestoreSettings = settings

        // Bildirim kanalını uygulama açılır açılmaz oluştur
        com.astrag.mobile.web.notifications.AstragNotificationHelper.createNotificationChannel(this)
        com.astrag.mobile.web.data.PushDeviceManager.initialize(this)
    }
}
