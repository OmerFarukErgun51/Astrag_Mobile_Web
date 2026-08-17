package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.ActivityEvent
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.domain.model.Receipt

/**
 * Cihazda yerel (offline) kalıcı depo — fiş ve izin kayıtlarını uygulama kapanıp
 * açılınca korumak için. Bulut DEĞİL; yalnız bu cihazda tutulur (test amaçlı).
 * Android tarafı SharedPreferences + org.json ile gerçeklenir (ekstra bağımlılık yok).
 */
interface LocalStore {
    fun loadReceipts(): List<Receipt>
    fun saveReceipts(list: List<Receipt>)
    fun loadLeaves(): List<LeaveRequest>
    fun saveLeaves(list: List<LeaveRequest>)
    fun loadActivity(): List<ActivityEvent>
    fun saveActivity(list: List<ActivityEvent>)
    /** Tema tercihi: true = karanlık mod (varsayılan), false = aydınlık. */
    fun loadDarkTheme(): Boolean
    fun saveDarkTheme(dark: Boolean)
    /** Bildirim saklama: silinen ve okunan bildirim id'lerini hesaba özel kaydeder. */
    fun loadDeletedNotifications(email: String): Set<String>
    fun saveDeletedNotifications(email: String, ids: Set<String>)
    fun loadReadNotifications(email: String): Set<String>
    fun saveReadNotifications(email: String, ids: Set<String>)
    /** Görev sohbetinde bu cihazda EN SON okunan mesaj anı (epoch ms) — okunmamış nokta göstergesi için. */
    fun loadTaskMessageReadAt(email: String, taskId: String): Long
    fun saveTaskMessageReadAt(email: String, taskId: String, timestamp: Long)
    /** Çalışma Takvimi notları (gün anahtarı "yyyy-MM-dd" -> not metni), hesaba özel, cihazda kalıcı. */
    fun loadCalendarNotes(email: String): Map<String, String>
    fun saveCalendarNotes(email: String, notes: Map<String, String>)
    /** Tüm yerel test verisini (fiş + izin + şantiye akışı) siler. */
    fun clearAll()
}

@Composable
expect fun rememberLocalStore(): LocalStore
