package com.astrag.mobile.web.presentation.workspace

import com.astrag.mobile.web.domain.model.Workspace

/**
 * Şantiye adı/davet kodu güncellemesi başarılı olduğunda oturumdaki currentWorkspace state'ine
 * uygulanacak değişikliği hesaplar. Firestore doküman ID'si HİÇBİR ZAMAN değişmez
 * (WorkspaceRepository.updateWorkspace de aynı ilkeyle çalışır — yalnız name/inviteCode alanlarını
 * .update() eder) — bu yüzden dönen Workspace'in id'si her zaman girdiyle birebir aynıdır.
 */
fun applyWorkspaceRename(
    currentWorkspace: Workspace,
    renamedWorkspaceId: String,
    newName: String,
    newInviteCode: String
): Workspace {
    if (currentWorkspace.id != renamedWorkspaceId) return currentWorkspace
    return currentWorkspace.copy(name = newName.trim(), inviteCode = newInviteCode.trim())
}
