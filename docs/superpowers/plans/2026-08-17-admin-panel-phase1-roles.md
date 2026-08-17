# Admin Paneli — Faz 1: Rol Yönetimi + Audit Log Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add an app-wide `isAdmin` flag (independent of the per-workspace role hierarchy) that lets admins view every user across every workspace, change any user's role, grant/revoke admin status on others, and see an audit trail of those actions.

**Architecture:** Kotlin Multiplatform (Android target only is actually built — iOS source sets exist but have no `UsersRepository` actual). Firestore-backed, callback-style repository (`UsersRepository` in `commonMain` is a concrete class of lambdas; `androidMain` supplies the real Firebase implementation). UI is Jetpack Compose, following the existing `presentation/<feature>/` screen pattern with plain state hoisted in `App.kt` and threaded down through `MainLayout.kt` via props/callbacks — no new architectural layer (no ViewModel) is introduced, matching how `WorkspacesScreen`/`WorkersScreen` already work.

**Tech Stack:** Kotlin, Jetpack Compose Multiplatform, Firebase Firestore (Android SDK), `kotlin.test` for pure-function unit tests.

**Spec:** `docs/superpowers/specs/2026-08-17-admin-panel-phase1-roles-design.md`

## Global Constraints

- `isAdmin` is a boolean field on `User`, fully independent of the `role` field and the `boss > manager > hr > engineer > foreman > worker` hierarchy in `RolePermissions.kt`.
- Role changes made through the admin panel are NOT restricted by `assignableRolesFor`/rank — an admin may set any user to any of the six role values.
- Every Firestore write that changes `role` or `isAdmin` for a user who belongs to N workspaces must update the global `/Kullanicilar/{email}` doc AND every `/Santiyeler/{workspaceId}/Kullanicilar/{email}` mirror doc for `workspaceId` in that user's `workspaceIds` field, atomically, in one `db.runTransaction`. This follows the exact pattern already used by `approveUser` in `UsersRepository.android.kt:172-232` (see the 2026-08-11 root-cause comment there about non-atomic mirror writes).
- An admin can never set their own `isAdmin` to `false` — enforced in the pure domain function, in the repository lambda, AND in `firestore.rules` (defense in depth, matching the project's existing security posture).
- Firestore collection name for the audit trail is `adminAuditLog` (ASCII, consistent with `Kullanicilar`/`Santiyeler` being ASCII-only per the note at `firestore.rules:8-14`).
- No new dependencies, no Cloud Functions, no backend — everything is client + Firestore, consistent with the rest of the app.

---

## Task 1: Add `isAdmin` to the `User` model and Firestore mapping

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt` (`docToUser` at line 58-87, `userToData` at line 90-109)

**Interfaces:**
- Produces: `User.isAdmin: Boolean` (default `false`), used by every later task.

- [ ] **Step 1: Add the field to `User`**

In `User.kt`, add after `val isActive: Boolean = true,` (line 15):

```kotlin
    val isActive: Boolean = true,
    // Uygulama geneli admin yetkisi — şantiye `role` hiyerarşisinden TAMAMEN bağımsız.
    // İlk admin Firestore konsolundan elle atanır (bkz. spec "Veri Modeli").
    val isAdmin: Boolean = false,
```

- [ ] **Step 2: Read the field from Firestore**

In `UsersRepository.android.kt`, inside `docToUser` (around line 76, right after the `uid` line), add:

```kotlin
        uid = doc.getString("uid") ?: "",
        isAdmin = doc.getBoolean("isAdmin") ?: false,
```

- [ ] **Step 3: Write the field to Firestore**

In `UsersRepository.android.kt`, inside `userToData` (around line 93, right after `"uid" to ...`), add:

```kotlin
    "uid" to (FirebaseAuth.getInstance().currentUser?.uid ?: user.uid),
    "isAdmin" to user.isAdmin,
```

- [ ] **Step 4: Compile check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: BUILD SUCCESSFUL (no other code references `isAdmin` yet, so nothing else should break).

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/User.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt
git commit -m "Add isAdmin field to User model and Firestore mapping"
```

---

## Task 2: Domain helpers — assignable role list and self-revoke guard

**Files:**
- Create: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/AdminPermissions.kt`
- Test: `shared/src/commonTest/kotlin/com/astrag/mobile/web/AdminPermissionsTest.kt`

**Interfaces:**
- Consumes: nothing new (plain strings/emails).
- Produces: `ALL_ROLES: List<String>`, `fun canRevokeAdminOf(actorEmail: String, targetEmail: String): Boolean` — used by Task 4 (repository guard) and Task 6 (UI button enablement).

- [ ] **Step 1: Write the failing tests**

Create `AdminPermissionsTest.kt`:

```kotlin
package com.astrag.mobile.web

import com.astrag.mobile.web.domain.ALL_ROLES
import com.astrag.mobile.web.domain.canRevokeAdminOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminPermissionsTest {

    @Test
    fun allRoles_containsExactlySixRolesInRankOrder() {
        assertEquals(listOf("worker", "foreman", "engineer", "hr", "manager", "boss"), ALL_ROLES)
    }

    @Test
    fun canRevokeAdminOf_differentUser_returnsTrue() {
        assertTrue(canRevokeAdminOf("admin@astrag.com", "other@astrag.com"))
    }

    @Test
    fun canRevokeAdminOf_sameUser_returnsFalse() {
        assertFalse(canRevokeAdminOf("admin@astrag.com", "admin@astrag.com"))
    }

    @Test
    fun canRevokeAdminOf_sameUserDifferentCase_returnsFalse() {
        assertFalse(canRevokeAdminOf("Admin@Astrag.com", "admin@astrag.com"))
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat :shared:testDebugUnitTest --tests "com.astrag.mobile.web.AdminPermissionsTest"`
Expected: FAIL — `Unresolved reference: ALL_ROLES` / `Unresolved reference: canRevokeAdminOf` (file doesn't exist yet).

- [ ] **Step 3: Implement**

Create `AdminPermissions.kt`:

```kotlin
package com.astrag.mobile.web.domain

/**
 * Admin panelinin rol seçim listesinde gösterilen roller, rütbe sırasına göre
 * (düşükten yükseğe). Admin, RolePermissions.assignableRolesFor'un rütbe kısıtına
 * tabi DEĞİLDİR — bu listedeki herhangi bir role herhangi bir kullanıcıyı atayabilir.
 */
val ALL_ROLES = listOf("worker", "foreman", "engineer", "hr", "manager", "boss")

/**
 * Bir admin, BAŞKA bir kullanıcının admin yetkisini her zaman açıp kapatabilir.
 * KENDİ admin yetkisini asla kapatamaz — yanlışlıkla sistemde admin'siz kalmayı
 * önler (bkz. spec "Admin Yetkisi Verme / Alma"). E-posta karşılaştırması
 * büyük/küçük harf duyarsız (Firestore doküman kimlikleri lowercase tutulur).
 */
fun canRevokeAdminOf(actorEmail: String, targetEmail: String): Boolean =
    !actorEmail.equals(targetEmail, ignoreCase = true)
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat :shared:testDebugUnitTest --tests "com.astrag.mobile.web.AdminPermissionsTest"`
Expected: PASS (4 tests).

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/AdminPermissions.kt shared/src/commonTest/kotlin/com/astrag/mobile/web/AdminPermissionsTest.kt
git commit -m "Add ALL_ROLES and canRevokeAdminOf domain helpers with tests"
```

---

## Task 3: `AdminAuditEntry` domain model

**Files:**
- Create: `shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/AdminAuditEntry.kt`

**Interfaces:**
- Produces: `AdminAuditEntry` data class, consumed by Task 4 (`observeAuditLog` return type) and Task 6 (UI list).

- [ ] **Step 1: Create the model**

```kotlin
package com.astrag.mobile.web.domain.model

/**
 * Admin panelinden yapılan bir rol değişikliği veya admin ver/al işleminin kaydı.
 * Firestore `adminAuditLog` koleksiyonundaki bir dokümanın karşılığı — koleksiyon
 * yalnız admin'ler tarafından create edilebilir, kimse update/delete edemez
 * (bkz. firestore.rules).
 */
data class AdminAuditEntry(
    val id: String = "",
    val adminEmail: String = "",
    val targetEmail: String = "",
    val action: String = "", // "role_change" | "admin_grant" | "admin_revoke"
    val oldValue: String = "",
    val newValue: String = "",
    val timestampMillis: Long = 0L
)
```

- [ ] **Step 2: Compile check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/domain/model/AdminAuditEntry.kt
git commit -m "Add AdminAuditEntry domain model"
```

---

## Task 4: Extend `UsersRepository` — role change, admin toggle, audit log (interface + Android implementation)

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt`
- Modify: `shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt`

**Interfaces:**
- Consumes: `User.isAdmin` (Task 1), `AdminAuditEntry` (Task 3), `canRevokeAdminOf` (Task 2).
- Produces:
  - `UsersRepository.updateUserRole: (email: String, newRole: String, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit`
  - `UsersRepository.setAdminStatus: (email: String, isAdmin: Boolean, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit`
  - `UsersRepository.observeAuditLog: (limit: Int, onEntries: (List<AdminAuditEntry>) -> Unit) -> Unit`
  These are consumed by Task 7 (App.kt wiring).

This task has no automated test (Firestore transactions require a running Firestore instance; the project has no emulator test setup — consistent with `approveUser`/`updateUserWorkspace` above, which are also untested). Step 4 below is a manual verification against the Firebase emulator or a test project.

- [ ] **Step 1: Add the new lambda parameters to the `UsersRepository` class**

In `UsersRepository.kt` (commonMain), add these imports and constructor parameters. First add the import:

```kotlin
import com.astrag.mobile.web.domain.model.AdminAuditEntry
```

Then add, right after `val bossExists: (onResult: (Boolean) -> Unit) -> Unit` (currently the last parameter, line 49), change that line to end with a comma and add:

```kotlin
    val bossExists: (onResult: (Boolean) -> Unit) -> Unit,
    // Admin panelinden: bir kullanıcının rolünü, üye olduğu TÜM şantiye mirror'larıyla
    // birlikte atomik değiştirir. Rütbe kısıtı YOK (assignableRolesFor admin'e uygulanmaz).
    // adminEmail: işlemi yapan admin — audit log kaydına yazılır.
    val updateUserRole: (email: String, newRole: String, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // Admin panelinden: bir kullanıcının isAdmin bayrağını açar/kapatır. Kendi kendine
    // kapatma repository seviyesinde de engellenir (bkz. canRevokeAdminOf).
    val setAdminStatus: (email: String, isAdmin: Boolean, adminEmail: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    // adminAuditLog koleksiyonunu en yeniden eskiye dinler (ilk `limit` kayıt).
    val observeAuditLog: (limit: Int, onEntries: (List<AdminAuditEntry>) -> Unit) -> Unit
```

- [ ] **Step 2: Implement the three lambdas in the Android actual**

In `UsersRepository.android.kt`, add a new private constant near the other collection constants (after `SILINEN_CALISANLAR` at line 26):

```kotlin
private const val ADMIN_AUDIT_LOG = "adminAuditLog"
```

Then, inside the `UsersRepository(...)` constructor call in `rememberUsersRepository()`, add these three entries right after `bossExists = { ... }` (currently the last entry, lines 466-471 — add a trailing comma to that block and append):

```kotlin
            bossExists = { onResult ->
                db.collection(KULLANICILAR).whereEqualTo("role", "boss").limit(1).get()
                    .addOnSuccessListener { snap -> onResult(!snap.isEmpty) }
                    .addOnFailureListener { onResult(true) }
            },
            updateUserRole = { email, newRole, adminEmail, onDone ->
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                docRef.get().addOnSuccessListener { doc ->
                    if (!doc.exists()) {
                        onDone(false, "Kullanıcı bulunamadı")
                        return@addOnSuccessListener
                    }
                    val oldRole = doc.getString("role") ?: ""
                    val workspaceIds = (doc.getString("workspaceIds") ?: "")
                        .split(",").filter { it.isNotBlank() }
                    val auditRef = db.collection(ADMIN_AUDIT_LOG).document()

                    // KÖK NEDEN (bkz. approveUser 2026-08-11 yorumu): global doküman ile şantiye
                    // mirror kopyaları ayrı, atomik olmayan yazılırsa senkron bozulur. Burada da
                    // aynı desen: TEK transaction, kullanıcının ÜYE OLDUĞU TÜM şantiye mirror'ları
                    // (yalnız aktif workspaceId değil) + audit log kaydı birlikte yazılır.
                    db.runTransaction { txn ->
                        txn.update(docRef, mapOf("role" to newRole))
                        workspaceIds.forEach { wsId ->
                            val profile = HashMap(doc.data ?: hashMapOf())
                            profile["role"] = newRole
                            val profileRef = db.collection(SANTIYELER).document(wsId)
                                .collection(KULLANICILAR).document(email.lowercase())
                            txn.set(profileRef, profile)
                        }
                        txn.set(auditRef, hashMapOf(
                            "adminEmail" to adminEmail.lowercase(),
                            "targetEmail" to email.lowercase(),
                            "action" to "role_change",
                            "oldValue" to oldRole,
                            "newValue" to newRole,
                            "timestamp" to FieldValue.serverTimestamp()
                        ))
                        null
                    }.addOnSuccessListener { onDone(true, null) }
                     .addOnFailureListener { e -> onDone(false, e.message) }
                }.addOnFailureListener { e -> onDone(false, e.message) }
            },
            setAdminStatus = { email, isAdminValue, adminEmail, onDone ->
                if (!com.astrag.mobile.web.domain.canRevokeAdminOf(adminEmail, email) && !isAdminValue) {
                    onDone(false, "Kendi admin yetkinizi kapatamazsınız")
                    return@UsersRepository
                }
                val docRef = db.collection(KULLANICILAR).document(email.lowercase())
                val auditRef = db.collection(ADMIN_AUDIT_LOG).document()
                db.runTransaction { txn ->
                    val doc = txn.get(docRef)
                    if (!doc.exists()) {
                        throw com.google.firebase.firestore.FirebaseFirestoreException(
                            "Kullanıcı bulunamadı",
                            com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND
                        )
                    }
                    val oldValue = doc.getBoolean("isAdmin") ?: false
                    txn.update(docRef, mapOf("isAdmin" to isAdminValue))
                    txn.set(auditRef, hashMapOf(
                        "adminEmail" to adminEmail.lowercase(),
                        "targetEmail" to email.lowercase(),
                        "action" to (if (isAdminValue) "admin_grant" else "admin_revoke"),
                        "oldValue" to oldValue.toString(),
                        "newValue" to isAdminValue.toString(),
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                    null
                }.addOnSuccessListener { onDone(true, null) }
                 .addOnFailureListener { e -> onDone(false, e.message) }
            },
            observeAuditLog = { limit, onEntries ->
                db.collection(ADMIN_AUDIT_LOG)
                    .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(limit.toLong())
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) return@addSnapshotListener
                        onEntries(snapshot.documents.map { doc ->
                            com.astrag.mobile.web.domain.model.AdminAuditEntry(
                                id = doc.id,
                                adminEmail = doc.getString("adminEmail") ?: "",
                                targetEmail = doc.getString("targetEmail") ?: "",
                                action = doc.getString("action") ?: "",
                                oldValue = doc.getString("oldValue") ?: "",
                                newValue = doc.getString("newValue") ?: "",
                                timestampMillis = doc.getTimestamp("timestamp")?.toDate()?.time ?: 0L
                            )
                        })
                    }
            }
```

**Note on `return@UsersRepository`:** this label works because the lambda is passed as a trailing constructor argument inside `UsersRepository(...)`; if the compiler rejects that label, replace it with an early-return guard using a named local function instead — wrap the body in `run { ... }` and `return@run`.

- [ ] **Step 3: Compile check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Manual verification (no automated test available)**

Using the Firebase console (or emulator) on a test project:
1. Create two user docs under `/Kullanicilar`: `a@test.com` (role `worker`, `workspaceIds: "ws1,ws2"`, `isAdmin: false`) and `admin@test.com` (`isAdmin: true`).
2. Also create `/Santiyeler/ws1/Kullanicilar/a@test.com` and `/Santiyeler/ws2/Kullanicilar/a@test.com` mirror docs with `role: "worker"`.
3. Temporarily call `updateUserRole("a@test.com", "engineer", "admin@test.com") { ok, err -> println("$ok $err") }` from a debug button or test harness.
4. Confirm: global doc `role` is now `engineer`, BOTH mirror docs are now `role: engineer`, and a new `adminAuditLog` doc exists with `action: "role_change"`, `oldValue: "worker"`, `newValue: "engineer"`.
5. Call `setAdminStatus("admin@test.com", false, "admin@test.com") { ok, err -> println("$ok $err") }` — confirm `onDone(false, "Kendi admin yetkinizi kapatamazsınız")` and Firestore is unchanged.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/data/UsersRepository.kt shared/src/androidMain/kotlin/com/astrag/mobile/web/data/UsersRepository.android.kt
git commit -m "Add updateUserRole, setAdminStatus, observeAuditLog to UsersRepository"
```

---

## Task 5: Firestore security rules — admin bypass and isAdmin field lockdown

**Files:**
- Modify: `firestore.rules`

**Interfaces:**
- Consumes: `isAdmin` field written by Task 1/4.
- Produces: none consumed by later Kotlin tasks — this is a deploy-time artifact, verified manually (Firestore Rules Playground has no CLI unit-test harness configured in this repo).

This task closes two things: (a) a pre-existing gap where `isAdmin` isn't mentioned anywhere in the current rules, so a user could set it on themselves during account creation or self-profile-update; (b) adds the actual admin bypass so `updateUserRole`/`setAdminStatus` from Task 4 are permitted.

- [ ] **Step 1: Add the `amAdmin()` helper function**

In `firestore.rules`, right after the `myRole()` function (line 38-42), add:

```
    function amAdmin() {
      return exists(userDoc(myEmail()))
        && get(userDoc(myEmail())).data.get('isAdmin', false) == true;
    }
```

- [ ] **Step 2: Close the isAdmin loophole in `create`**

Replace the `allow create` block (line 74-76):

```
      allow create: if signedIn()
        && email == myEmail()
        && request.resource.data.get('role', '') in ['', 'boss'];
```

with:

```
      // isAdmin YALNIZ false olarak oluşturulabilir — kimse kendi hesabını admin olarak
      // yaratamaz (ilk admin bootstrap'i her zaman Firebase Console'dan elle yapılır).
      allow create: if signedIn()
        && email == myEmail()
        && request.resource.data.get('role', '') in ['', 'boss']
        && request.resource.data.get('isAdmin', false) == false;
```

- [ ] **Step 3: Add the admin bypass to `update`, close the isAdmin loophole in self-update**

Replace the `allow update` block (line 81-87):

```
      allow update: if signedIn() && (
        (email == myEmail()
          && request.resource.data.get('role', '') == resource.data.get('role', ''))
        ||
        (rank(myRole()) > rank(resource.data.get('role', ''))
          && rank(request.resource.data.get('role', '')) < rank(myRole()))
      );
```

with:

```
      allow update: if signedIn() && (
        // Admin: HERKESİ günceller (rütbe kısıtı yok), AMA kendi isAdmin alanını değiştiremez —
        // kendi kendine admin yetkisini kapatamaz (bkz. canRevokeAdminOf, aynı kural client'ta da var).
        (amAdmin() && !(
          email == myEmail()
          && request.resource.data.get('isAdmin', false) != resource.data.get('isAdmin', false)
        ))
        ||
        // Kendi profilini düzenleme: rol VE isAdmin SABİT kalmalı (yalnız ad/telefon/foto gibi
        // profil alanları serbest).
        (email == myEmail()
          && request.resource.data.get('role', '') == resource.data.get('role', '')
          && request.resource.data.get('isAdmin', false) == resource.data.get('isAdmin', false))
        ||
        // Mevcut şantiye-hiyerarşisi kuralı — değişmedi.
        (rank(myRole()) > rank(resource.data.get('role', ''))
          && rank(request.resource.data.get('role', '')) < rank(myRole()))
      );
```

- [ ] **Step 4: Add `adminAuditLog` collection rules**

At the end of the file, right before the closing `  }` of `service cloud.firestore` (before line 185's final `  }`), add a new top-level match block:

```
    // ---- Admin panel işlem günlüğü — yalnız admin yazar, yalnız admin okur, kimse silemez ----
    match /adminAuditLog/{entryId} {
      allow read: if signedIn() && amAdmin();
      allow create: if signedIn() && amAdmin();
      allow update, delete: if false;
    }
```

- [ ] **Step 5: Manual verification**

Open Firebase Console → Firestore → Rules → Rules Playground for this project and run these scenarios (documented inline in the file per the existing `⚠️ YAYINLAMADAN ÖNCE ... TEST ET` convention at line 31):
1. A non-admin `worker` tries to `update` another user's `role` field directly → simulate DENY (unchanged from before).
2. A user with `isAdmin: true` updates another user's `role` from `worker` to `boss` → simulate ALLOW.
3. That same admin tries to update their OWN `isAdmin` from `true` to `false` → simulate DENY.
4. A non-admin tries to `create` their own account doc with `isAdmin: true` → simulate DENY.
5. A non-admin tries to `create` a doc in `/adminAuditLog` → simulate DENY.

Do not deploy the rules until all five checks match the expected result.

- [ ] **Step 6: Commit**

```bash
git add firestore.rules
git commit -m "Add admin bypass and close isAdmin loopholes in Firestore rules"
```

---

## Task 6: `AdminScreen.kt` — user list, role change, admin toggle, audit log UI

**Files:**
- Create: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/admin/AdminScreen.kt`

**Interfaces:**
- Consumes: `User` (+ `isAdmin`, Task 1), `AdminAuditEntry` (Task 3), `ALL_ROLES` (Task 2), `roleDisplayName` (existing, `RolePermissions.kt:15`), `AppCard` (existing, `presentation/components/AppCard.kt`), `Localization.t` (existing).
- Produces: `@Composable fun AdminScreen(currentUserEmail: String, users: List<User>, auditLog: List<AdminAuditEntry>, lang: String, errorMessage: String?, onDismissError: () -> Unit, onUpdateUserRole: (String, String) -> Unit, onSetAdminStatus: (String, Boolean) -> Unit)` — consumed by Task 7 (`MainLayout.kt` dispatch). `errorMessage`/`onDismissError` implement the spec's "Hata Yönetimi" section: a failed Firestore transaction must surface a visible message, not fail silently.

No automated test (Compose UI has no test harness in this repo — verified manually in Task 7's final step).

- [ ] **Step 1: Write the screen**

```kotlin
package com.astrag.mobile.web.presentation.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.ALL_ROLES
import com.astrag.mobile.web.domain.canRevokeAdminOf
import com.astrag.mobile.web.domain.model.AdminAuditEntry
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization

private fun roleColor(role: String): Color = when (role) {
    "boss" -> Color(0xFFD81B60)
    "manager" -> Color(0xFFAB47BC)
    "hr" -> Color(0xFF00897B)
    "engineer" -> Color(0xFF1E88E5)
    "foreman" -> Color(0xFFFB8C00)
    "worker" -> Color(0xFF43A047)
    else -> Color(0xFF9E9E9E)
}

private fun fullName(u: User): String = "${u.name} ${u.surname}".trim().ifBlank { u.email }

@Composable
fun AdminScreen(
    currentUserEmail: String,
    users: List<User>,
    auditLog: List<AdminAuditEntry>,
    lang: String,
    errorMessage: String?,
    onDismissError: () -> Unit,
    onUpdateUserRole: (String, String) -> Unit,
    onSetAdminStatus: (String, Boolean) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<User?>(null) }

    val filtered = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else users.filter {
            fullName(it).contains(searchQuery, ignoreCase = true) ||
                it.email.contains(searchQuery, ignoreCase = true) ||
                it.shortId.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = Localization.t("Admin Paneli", lang),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (errorMessage != null) {
            AppCard(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable { onDismissError() },
                accentColor = Color(0xFFD32F2F)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(errorMessage, fontSize = 12.sp, color = Color(0xFFD32F2F), modifier = Modifier.weight(1f))
                    Icon(Icons.Default.Close, contentDescription = Localization.t("Kapat", lang), tint = Color(0xFFD32F2F))
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(Localization.t("Ad, e-posta veya kısa ID ile ara", lang)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.email }) { u ->
                AppCard(modifier = Modifier.fillMaxWidth().clickable { selectedUser = u }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fullName(u), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(u.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (u.isAdmin) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFFFFC107).copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("ADMIN", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF57F17))
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Box(
                            modifier = Modifier
                                .background(roleColor(u.role).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                roleDisplayName(u.role, lang),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = roleColor(u.role)
                            )
                        }
                    }
                }
            }
        }

        if (auditLog.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(
                Localization.t("Son İşlemler", lang),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(auditLog, key = { it.id }) { entry ->
                    val label = when (entry.action) {
                        "role_change" -> "${entry.adminEmail} → ${entry.targetEmail}: ${entry.oldValue} → ${entry.newValue}"
                        "admin_grant" -> "${entry.adminEmail} → ${entry.targetEmail}: admin verildi"
                        "admin_revoke" -> "${entry.adminEmail} → ${entry.targetEmail}: admin alındı"
                        else -> "${entry.adminEmail} → ${entry.targetEmail}: ${entry.action}"
                    }
                    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    val target = selectedUser
    if (target != null) {
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text(fullName(target)) },
            text = {
                Column {
                    Text(Localization.t("Rol", lang), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    ALL_ROLES.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { roleKey ->
                                val isSel = roleKey == target.role
                                Button(
                                    onClick = { onUpdateUserRole(target.email, roleKey) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSel) roleColor(roleKey) else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) { Text(roleDisplayName(roleKey, lang), fontSize = 12.sp) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(Localization.t("Admin Yetkisi", lang), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Switch(
                            checked = target.isAdmin,
                            enabled = canRevokeAdminOf(currentUserEmail, target.email) || !target.isAdmin,
                            onCheckedChange = { onSetAdminStatus(target.email, it) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedUser = null }) { Text(Localization.t("Kapat", lang)) }
            }
        )
    }
}
```

`AppCard`'ın gerçek imzası (`shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/components/AppCard.kt:24-29`): `AppCard(modifier: Modifier = Modifier, cornerRadius: Dp = 16.dp, accentColor: Color? = null, content: @Composable ColumnScope.() -> Unit)` — yukarıdaki kullanım bununla birebir uyumlu.

- [ ] **Step 2: Compile check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/admin/AdminScreen.kt
git commit -m "Add AdminScreen composable for role management and audit log"
```

---

## Task 7: Wire navigation and App.kt state/callbacks

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/ScreenTab.kt`
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/MainLayout.kt` (visibleTabs at line 129-144, tabDisplayTitle at line 42-45, tab title `when` at line 257-264, screen dispatch `when` at line 408-481, constructor params ~line 49-112)
- Modify: `shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt` (state near line 80, MainLayout call near line 741-745)

**Interfaces:**
- Consumes: `AdminScreen` (Task 6), `usersRepo.updateUserRole`/`setAdminStatus`/`observeAuditLog` (Task 4).
- Produces: working `Admin` tab, visible only when `currentUser.isAdmin == true`.

- [ ] **Step 1: Add the `ADMIN` tab**

In `ScreenTab.kt`, add a new entry:

```kotlin
enum class ScreenTab(val title: String, val icon: ImageVector) {
    DASHBOARD("Ana Menü", Icons.Default.Home),
    LEAVES("İzinler", Icons.Default.DateRange),
    RECEIPTS("Fişler", Icons.Default.ShoppingCart),
    WORKSPACES("Şantiyeler", Icons.Default.LocationOn),
    WORKERS("Çalışanlar", Icons.Default.Person),
    TASKS("Görevler", Icons.Default.List),
    SETTINGS("Ayarlar", Icons.Default.Settings),
    ADMIN("Admin", Icons.Default.AdminPanelSettings)
}
```

- [ ] **Step 2: Add new params to `MainLayout`, make it visible, add its title and dispatch case**

In `MainLayout.kt`, add two new parameters right after `onDeleteAccount` (line 90):

```kotlin
    onDeleteAccount: ((Boolean, String?) -> Unit) -> Unit,
    onUpdateUserRole: (String, String) -> Unit = { _, _ -> },
    onSetAdminStatus: (String, Boolean) -> Unit = { _, _ -> },
    adminAuditLog: List<com.astrag.mobile.web.domain.model.AdminAuditEntry> = emptyList(),
    adminActionError: String? = null,
    onDismissAdminActionError: () -> Unit = {},
```

Change the `visibleTabs` computation (line 129-144) to key on `isAdmin` too and add the `ADMIN` branch:

```kotlin
    val visibleTabs = remember(currentUser.role, currentUser.isAdmin) {
        val r = currentUser.role
        ScreenTab.entries.filter { tab ->
            when (tab) {
                ScreenTab.WORKSPACES -> canManageWorkers(r)
                ScreenTab.WORKERS -> r == "boss" || r == "manager" || r == "hr" || r == "engineer" || r == "foreman"
                ScreenTab.LEAVES -> r != "boss"
                ScreenTab.RECEIPTS -> r != "boss"
                ScreenTab.TASKS -> r != "boss" && r != "hr"
                ScreenTab.ADMIN -> currentUser.isAdmin
                else -> true // DASHBOARD, SETTINGS
            }
        }
    }
```

Add the title mapping — in the `when (activeTab)` block that builds `tabTitle` (line 257-264), add:

```kotlin
                                ScreenTab.SETTINGS -> Localization.t("Ayarlar", lang)
                                ScreenTab.ADMIN -> Localization.t("Admin", lang)
```

Add the screen dispatch — in the `when (tab)` block (line 408-481), add a new branch. Match the existing style of the `ScreenTab.SETTINGS ->` branch immediately preceding it and add after it:

```kotlin
                                    ScreenTab.ADMIN -> com.astrag.mobile.web.presentation.admin.AdminScreen(
                                        currentUserEmail = currentUser.email,
                                        users = registeredUsers,
                                        auditLog = adminAuditLog,
                                        lang = lang,
                                        errorMessage = adminActionError,
                                        onDismissError = onDismissAdminActionError,
                                        onUpdateUserRole = onUpdateUserRole,
                                        onSetAdminStatus = onSetAdminStatus
                                    )
```

- [ ] **Step 3: Wire `App.kt` — audit log state and repository callbacks**

In `App.kt`, add a new state variable right after `var registeredUsers by remember { mutableStateOf<List<User>>(emptyList()) }` (line 80):

```kotlin
    var adminAuditLog by remember { mutableStateOf<List<com.astrag.mobile.web.domain.model.AdminAuditEntry>>(emptyList()) }
    // Rol değişikliği/admin ver-al Firestore transaction'ı başarısız olursa buraya yazılır ve
    // Admin ekranında bir hata banner'ı olarak gösterilir (bkz. spec "Hata Yönetimi" — sessiz
    // başarısızlık yok).
    var adminActionError by remember { mutableStateOf<String?>(null) }
```

Right after the existing `usersRepo.observeGlobalUsers { registeredUsers = it; usersLoaded = true }` call (line 117), add:

```kotlin
    LaunchedEffect(currentUser?.email, currentUser?.isAdmin) {
        if (currentUser?.isAdmin == true) {
            usersRepo.observeAuditLog(50) { adminAuditLog = it }
        }
    }
```

In the `MainLayout(...)` call (around line 741-745), add the three new arguments right after `onDeleteAccount = ...` (find that line inside the call and add after it):

```kotlin
                    onUpdateUserRole = { email, newRole ->
                        usersRepo.updateUserRole(email, newRole, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Rol değiştirilemedi"
                        }
                    },
                    onSetAdminStatus = { email, isAdminValue ->
                        usersRepo.setAdminStatus(email, isAdminValue, currentUser?.email ?: "") { ok, err ->
                            if (!ok) adminActionError = err ?: "Admin yetkisi güncellenemedi"
                        }
                    },
                    adminAuditLog = adminAuditLog,
                    adminActionError = adminActionError,
                    onDismissAdminActionError = { adminActionError = null },
```

- [ ] **Step 4: Full compile check**

Run: `.\gradlew.bat :shared:compileDebugKotlinAndroid :androidApp:compileDebugKotlin`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/ScreenTab.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/presentation/navigation/MainLayout.kt shared/src/commonMain/kotlin/com/astrag/mobile/web/App.kt
git commit -m "Wire Admin tab into navigation and App state"
```

---

## Task 8: End-to-end manual verification

**Files:** none (verification only).

- [ ] **Step 1: Run the full test suite**

Run: `.\gradlew.bat :shared:testDebugUnitTest`
Expected: all tests pass, including the new `AdminPermissionsTest`.

- [ ] **Step 2: Build the debug APK**

Run: `.\gradlew.bat :androidApp:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Deploy the updated Firestore rules to a TEST project**

Deploy `firestore.rules` to a non-production Firebase project first (or verify entirely via Rules Playground per Task 5 Step 5) — do not deploy directly to production without the user's explicit go-ahead, since this changes access control for the live user base.

- [ ] **Step 4: Bootstrap the first admin**

In the Firestore console for the target project, open `/Kullanicilar/{your-email}` and add the field `isAdmin: true` (boolean).

- [ ] **Step 5: Manual walkthrough on a device/emulator**

1. Log in as the bootstrapped admin. Confirm the "Admin" tab appears in the drawer (and does NOT appear for a non-admin test account).
2. Open the Admin tab. Confirm it lists users from more than one workspace (not just your own).
3. Search by a partial name/email and confirm the list filters.
4. Tap a user who is in 2+ workspaces, change their role, confirm the dialog closes and the badge updates; independently verify in Firestore console that BOTH their global doc and every workspace mirror doc now show the new role, and a new `adminAuditLog` doc was created.
5. Toggle admin ON for a second test user; confirm they can now see the Admin tab after logging in as them.
6. Try to toggle YOUR OWN admin switch off; confirm it's disabled/blocked and no Firestore write happens.
7. Confirm the "Son İşlemler" list at the bottom of the Admin screen reflects the actions from steps 4-5 in reverse-chronological order.

- [ ] **Step 6: Report results to the user**

Summarize pass/fail for each of the six walkthrough points before considering Phase 1 done.
