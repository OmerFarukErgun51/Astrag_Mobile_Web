package com.astrag.mobile.web.data

import androidx.compose.runtime.Composable
import com.astrag.mobile.web.domain.model.LeaveRequest

class LeavesRepository(
    val saveLeave: (workspaceId: String, leave: LeaveRequest, onDone: (Boolean, String?) -> Unit) -> Unit,
    val observeLeaves: (workspaceId: String, onLeaves: (List<LeaveRequest>) -> Unit) -> Unit,
    val deleteLeave: (workspaceId: String, id: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Atomik, o şantiyeye özel, hiç tekrarlanmayan izin kimliği üretir (bkz. ReceiptsRepository
    // getNextReceiptId ile aynı desen — nextLeaveId(existing) istemcide yüklü listeye bakarak
    // "en büyük + 1" hesaplıyordu; farklı şantiyeler/cihazlar aynı "sıradaki" numarayı bulup
    // ÇAKIŞABİLİYORDU, çünkü observeLeaves tek bir şantiyeyle sınırlı).
    val getNextLeaveId: (workspaceId: String, onResult: (String) -> Unit) -> Unit,
    // Şantiye bırakılınca / oturum kapanınca izin dinleyicisini durdurur.
    val stopObservingLeaves: () -> Unit = {}
)

@Composable
expect fun rememberLeavesRepository(): LeavesRepository
