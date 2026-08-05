package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.Receipt

class ReceiptsRepository(
    val saveReceipt: (receipt: Receipt, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeReceipts: (onReceipts: (List<Receipt>) -> Unit) -> Unit,
    // category: fişin kategorisi — Storage'daki fotoğraf kategori klasöründe (receipts/<kategori>/<id>.jpg) durur.
    val deleteReceipt: (id: String, category: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Öde: ağır fotoğrafı Storage'dan siler (yer açılır), Firestore kaydını paid=true + photoPath="" yapar.
    // Küçük kayıt "Ödendi" olarak kalır (muhasebe izi). category: Storage foto yolu için.
    val payReceipt: (id: String, category: String, onDone: (Boolean, String?) -> Unit) -> Unit
)

@Composable
expect fun rememberReceiptsRepository(): ReceiptsRepository
