package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Receipt

class ReceiptsRepository(
    // Fiş kaydedilir: yapı receipts/{kategori}/{Ay_Yıl}/{id} (Ay_Yıl fişin tarihinden türetilir).
    val saveReceipt: (receipt: Receipt, onDone: (Boolean, String?) -> Unit) -> Unit,
    // YALNIZ seçili ayın fişlerini (4 kategori) canlı dinler. monthFolder ör. "Temmuz_2026".
    val observeReceiptsForMonth: (monthFolder: String, onReceipts: (List<Receipt>) -> Unit) -> Unit,
    // category + monthFolder: Firestore yolu ve Storage foto yolu için gerekli.
    val deleteReceipt: (id: String, category: String, monthFolder: String, deleteStorage: Boolean, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Öde: ağır fotoğrafı Storage'dan siler (yer açılır), Firestore kaydını paid=true + photoPath="" yapar.
    // Küçük kayıt "Ödendi" olarak kalır (muhasebe izi).
    val payReceipt: (id: String, category: String, monthFolder: String, onDone: (Boolean, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberReceiptsRepository(): ReceiptsRepository
