package com.astrag.mobile.web.domain

import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Workspace

fun needsRegistrationDetails(user: User): Boolean =
    user.name.isBlank() || user.surname.isBlank() || user.phone.isBlank()

/** A failed write must leave the form open; completing a profile must preserve its permissions. */
fun submitRegistration(
    draft: User,
    lookup: (String, (User?, String?) -> Unit) -> Unit,
    save: (User, (Boolean, String?) -> Unit) -> Unit,
    done: (User?, String?) -> Unit
) {
    lookup(draft.email) { existing, readError ->
        if (readError != null) {
            done(null, "Kullanıcı kaydı kontrol edilemedi. $readError")
        } else {
            val profile = existing?.copy(name = draft.name, surname = draft.surname, phone = draft.phone)
                ?: draft.copy(role = "", workspaceStatus = "pending")
            save(profile) { ok, error ->
                if (ok) done(profile, null)
                else done(null, error ?: "Kayıt kaydedilemedi. Tekrar deneyin.")
            }
        }
    }
}

fun normalizeWorkspaceInviteCode(code: String): String = code.trim().uppercase()
    .filterNot { it.isWhitespace() }
    .map { if (it in "‐‑‒–—−") '-' else it }.joinToString("")

/** Lookup, permission and membership failures are not an invalid invitation code. */
fun requestWorkspaceJoin(
    code: String,
    lookup: (String, (Workspace?, String?) -> Unit) -> Unit,
    join: (Workspace, (Boolean, String?) -> Unit) -> Unit,
    done: (Workspace?, String?) -> Unit
) {
    val normalized = normalizeWorkspaceInviteCode(code)
    if (normalized.isBlank()) {
        done(null, "Şantiye davet kodunu girin.")
        return
    }
    lookup(normalized) { workspace, error ->
        when {
            error != null -> done(null, "Şantiye kodu kontrol edilemedi. $error")
            workspace == null -> done(null, "Bu davet koduyla bir şantiye bulunamadı. Güncel kodu yöneticinizden kontrol edin.")
            else -> join(workspace) { ok, joinError ->
                if (ok) done(workspace, null)
                else done(null, "Şantiyeye katılım talebi kaydedilemedi. ${joinError ?: "Tekrar deneyin."}")
            }
        }
    }
}
