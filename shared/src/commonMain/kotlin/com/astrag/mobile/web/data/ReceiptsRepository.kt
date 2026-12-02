package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Receipt

class ReceiptsRepository(
    // Sıralı, hiç çakışmayan, hiç tekrar KULLANILMAYAN bir fiş kimliği üretir (ör. "FIS-00042")
    // — atomik bir Firestore transaction'ıyla artan bir sayaçtan gelir; ay/kategoriden ve o an
    // istemcide yüklü olan listeden tamamen bağımsızdır. Ağ yoksa (transaction çalışamazsa)
    // zaman damgalı benzersiz bir yedek kimliğe düşer — çevrimdışı fiş eklemeyi bozmaz.
    val getNextReceiptId: (workspaceId: String, onResult: (String) -> Unit) -> Unit,
    val saveReceipt: (workspaceId: String, workspaceName: String, receipt: Receipt, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeReceiptsForMonth: (workspaceId: String, monthFolder: String, onReceipts: (List<Receipt>) -> Unit) -> Unit,
    val deleteReceipt: (workspaceId: String, id: String, category: String, monthFolder: String, deleteStorage: Boolean, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Aynı anda çok sayıda fişi (ör. tüm "Ödenenler" listesi) tek çağrıda siler — Firestore
    // dokümanları toplu (batch) silinir, Storage fotoğrafları arka planda tek tek silinir.
    val deleteReceiptsBulk: (workspaceId: String, receipts: List<Receipt>, onDone: (Boolean, String?) -> Unit) -> Unit,
    val payReceipt: (workspaceId: String, id: String, category: String, monthFolder: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Ödenmemiş TÜM fişleri, ay sınırı olmadan, canlı dinler (Yönetim Paneli'ndeki "Onay Bekleyen
    // Gider Fişi" sayacı için) — geçmiş ayda yüklenmiş ödenmemiş bir fiş de bu sayaca dahil olur.
    // saveReceipt/payReceipt/deleteReceipt bu ayrı, düz (ay bağımsız) index'i otomatik günceller.
    val observePendingReceipts: (workspaceId: String, onReceipts: (List<Receipt>) -> Unit) -> Unit,
    // Müdür panosu: BİRDEN ÇOK şantiyenin, bir ayın fişlerini toplar (tek seferlik).
    // Sonuç: şantiyeId → o şantiyenin fişleri.
    val fetchReceiptsForWorkspacesMonth: (workspaceIds: List<String>, monthFolder: String, onResult: (Map<String, List<Receipt>>) -> Unit) -> Unit,
    // Fişler ay ay AYRI alt-koleksiyonlarda tutulduğundan (Ay_Yıl), "tüm zamanların tüm fişleri"
    // tek bir sorguyla alınamaz — bu, makul bir geçmiş aralığındaki (son ~24 ay) her ay×kategori
    // kombinasyonunu tek seferlik tarayıp birleştirir. Genel (tüm zamanlar) dışa aktarma ve
    // "Bekleyen Fişler" aynasının eksiksiz onarımı için kullanılır.
    val fetchAllReceiptsAllTime: (workspaceId: String, onResult: (List<Receipt>) -> Unit) -> Unit,
    // Aynı ay aralığını tarayıp, ödenmemiş ama "Bekleyen Fişler" aynası eksik olan her kayıt için
    // aynayı geriye dönük tamamlar (bkz. observeReceiptsForMonth'taki tekil-ay kendiliğinden onarım
    // ile aynı mantık — burada TÜM aylar için tek seferlik çalışır). onDone: kaç kayıt onarıldı.
    val repairAllPendingReceiptMirrors: (workspaceId: String, onDone: (Int) -> Unit) -> Unit,

    // Kayıt anında bir yazma BAŞARISIZ olursa buraya (fiş id -> hata mesajı) yazılır; başarılı
    // bir sonraki yazımda temizlenir. Firestore'a YAZILMAZ (ADIM 29).
    val receiptErrors: Map<String, String>,
    // Kategori veya tarih (ay klasörü) değişen fişi yeni yerine taşır: ÖNCE yeni konuma yazılır,
    // sunucu kabul edince eski kayıt silinir. Yazma başarısız olursa eski kayıt yerinde kalır
    // (eskiden önce silinip sonra yazıldığı için hata durumunda fiş kayboluyordu). Varsayılan
    // (taşıma desteği henüz olmayan platformlar) aynı güvenli sırayı saveReceipt/deleteReceipt ile kurar.
    val moveReceipt: (
        workspaceId: String,
        workspaceName: String,
        original: Receipt,
        updated: Receipt,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit = { workspaceId, workspaceName, original, updated, onDone ->
        saveReceipt(workspaceId, workspaceName, updated) { ok, err ->
            if (!ok) onDone(false, err)
            else deleteReceipt(workspaceId, original.id, original.category, receiptMonthFolderOf(original.date), false, onDone)
        }
    },
    // Şantiye bırakılınca / oturum kapanınca bekleyen fiş dinleyicisini durdurur.
    val stopObservingPendingReceipts: () -> Unit = {}
)

private fun receiptMonthFolderOf(date: String): String =
    com.astrag.mobile.web.presentation.receipts.receiptMonthFolder(date)

@Composable
expect fun rememberReceiptsRepository(): ReceiptsRepository
