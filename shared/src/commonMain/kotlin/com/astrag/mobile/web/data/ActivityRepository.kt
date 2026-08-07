package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.ActivityEvent

/**
 * Canlı Şantiye Akışı olaylarını Firestore 'canli_akis' koleksiyonunda tutar.
 * Olay, ilgili işlem yapıldığı ANDA (o anki tarih/saat/dakika) yazılır; akış buradan okunur.
 * Böylece fişin/iznin kendi tarihinden bağımsız olarak "ne zaman yapıldı" doğru görünür ve
 * başka cihaz/aydan yapılan işlemler de anında akışa düşer.
 *
 * - logActivity: olayı yazar (id, kind, message, timeMillis = işlem anı, actorEmail, dayKey = o günün anahtarı).
 * - observeActivity: koleksiyonu canlı dinler.
 * - purgeOldEvents: dayKey'i bugüne ait OLMAYAN (günü bitmiş) olayları siler → veri birikmez.
 */
class ActivityRepository(
    val logActivity: (workspaceId: String, event: ActivityEvent, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeActivity: (workspaceId: String, onEvents: (List<ActivityEvent>) -> Unit) -> Unit,
    val purgeOldEvents: (workspaceId: String, todayKey: String) -> Unit
)

@Composable
expect fun rememberActivityRepository(): ActivityRepository
