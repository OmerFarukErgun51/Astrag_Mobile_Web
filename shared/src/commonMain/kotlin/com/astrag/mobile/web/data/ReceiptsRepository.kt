package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Receipt

class ReceiptsRepository(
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

    // Kayıt anında bir yazma BAŞARISIZ olursa buraya (fiş id -> hata mesajı) yazılır; başarılı
    // bir sonraki yazımda temizlenir. Firestore'a YAZILMAZ (ADIM 29).
    val receiptErrors: Map<String, String>
)

@Composable
expect fun rememberReceiptsRepository(): ReceiptsRepository
