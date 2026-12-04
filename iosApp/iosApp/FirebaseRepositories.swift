import Foundation
import FirebaseFirestore
import FirebaseAuth
import FirebaseCore
import FirebaseFunctions
import FirebaseStorage
import GoogleSignIn
import UIKit
import Shared

class FirebaseRepositories {
    static let shared = FirebaseRepositories()
    private let db = Firestore.firestore()
    private var accountSwitchToken: String?
    private var accountSwitchEmail: String?
    private var activityListener: ListenerRegistration?
    private var listeners: [String: ListenerRegistration] = [:]
    private var stopLeaves: (() -> Void)?
    private var monthlyReceiptListeners: [() -> Void] = []
    private var stopPendingReceipts: (() -> Void)?
    private var stopAllTasks: (() -> Void)?
    
    // MARK: - Collection Names
    private let SANTIYELER = "Santiyeler"
    private let KULLANICILAR = "Kullanicilar"
    private let IZINLER = "Izinler"
    private let CANLI_AKIS = "CanliAkis"
    private let GOREV_KATEGORILERI = "GorevKategorileri"
    private let AKTIF_GOREVLER = "Aktif"
    private let TAMAMLANAN_GOREVLER = "Tamamlanan"
    private let MESAJLAR = "Mesajlar"
    private let BEKLEYEN_FISLER = "BekleyenFisler"
    private let FISLER = "Fisler"
    private let receiptCategories = ["fuel", "meal", "transport", "material", "material_saf", "material_el_aletleri"]
    private let ADMIN_AUDIT_LOG = "adminAuditLog"

    func initialize() {
        // Kotlin registry tarafına bağla
        IosPersonnel.install()
        Shared.IosRepositoryRegistry.shared.activityRepository = createActivityRepository()
        Shared.IosRepositoryRegistry.shared.usersRepository = createUsersRepository()
        Shared.IosRepositoryRegistry.shared.workspaceRepository = createWorkspaceRepository()
        Shared.IosRepositoryRegistry.shared.leavesRepository = createLeavesRepository()
        Shared.IosRepositoryRegistry.shared.receiptsRepository = createReceiptsRepository()
        Shared.IosRepositoryRegistry.shared.tasksRepository = createTasksRepository()
        
        Shared.IosAuthRegistry.shared.signOut = { [weak self] in
            self?.accountSwitchToken = nil
            self?.accountSwitchEmail = nil
            self?.stopSessionListeners()
            GIDSignIn.sharedInstance.signOut()
            try? Auth.auth().signOut()
        }
        Shared.IosAuthRegistry.shared.currentEmail = { Auth.auth().currentUser?.email }
        Shared.IosAuthRegistry.shared.prepareSwitch = { [weak self] onReady in
            self?.accountSwitchToken = nil
            self?.accountSwitchEmail = Auth.auth().currentUser?.email?.lowercased()
            guard let user = Auth.auth().currentUser else {
                _ = onReady()
                return
            }
            user.getIDTokenForcingRefresh(true) { token, error in
                self?.accountSwitchToken = error == nil ? token : nil
                GIDSignIn.sharedInstance.signOut()
                _ = onReady()
            }
        }
        Shared.IosAuthRegistry.shared.signIn = { onResult in
            guard let clientID = FirebaseApp.app()?.options.clientID,
                  let scene = UIApplication.shared.connectedScenes
                    .compactMap({ $0 as? UIWindowScene })
                    .first(where: { $0.activationState == .foregroundActive }),
                  var presenter = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController
            else {
                onResult(nil, "Google giriş ekranı açılamadı.")
                return
            }
            while let presented = presenter.presentedViewController {
                presenter = presented
            }
            GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
            GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { result, error in
                guard let user = result?.user, let token = user.idToken?.tokenString else {
                    onResult(nil, error?.localizedDescription ?? "Google oturumu doğrulanamadı.")
                    return
                }
                let credential = GoogleAuthProvider.credential(
                    withIDToken: token,
                    accessToken: user.accessToken.tokenString
                )
                Auth.auth().signIn(with: credential) { result, error in
                    guard let user = result?.user else {
                        onResult(nil, error?.localizedDescription ?? "Firebase oturumu açılamadı.")
                        return
                    }
                    onResult(Shared.ModelHelpers_iosKt.createAuthUserIos(
                        uid: user.uid,
                        email: user.email ?? "",
                        displayName: user.displayName ?? ""
                    ), nil)
                }
            }
        }
    }

    // MARK: - Users Repository
    private func createUsersRepository() -> Shared.UsersRepository {
        return Shared.UsersRepository(
            saveUser: { [weak self] user, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(user.email.lowercased())
                self.db.runTransaction({ transaction, errorPointer -> Any? in
                    do {
                        let existing = try transaction.getDocument(ref)
                        if existing.exists {
                            // Completing a partial registration must not reset identity, roles or timestamps.
                            transaction.updateData([
                                "adSoyad": "\(user.name) \(user.surname)".trimmingCharacters(in: .whitespacesAndNewlines),
                                "name": user.name, "surname": user.surname, "phone": user.phone
                            ], forDocument: ref)
                        } else {
                            transaction.setData(self.userToData(user, isServerTimestamp: true), forDocument: ref)
                        }
                        return nil
                    } catch {
                        errorPointer?.pointee = error as NSError
                        return nil
                    }
                }) { _, error in
                    onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            observeUsers: { [weak self] workspaceId, onUsers in
                guard let self = self else { return }
                self.listeners["members"]?.remove()
                self.listeners["members"] = self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.KULLANICILAR)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUsers([])
                            return
                        }
                        let users = documents.compactMap { self.docToUser(doc: $0) }
                        onUsers(users)
                    }
            },
            observeGlobalUsers: { [weak self] onUsers in
                guard let self = self else { return }
                self.listeners["users"]?.remove()
                self.listeners["users"] = self.db.collection(self.KULLANICILAR)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUsers([])
                            return
                        }
                        let users = documents.compactMap { self.docToUser(doc: $0) }
                        onUsers(users)
                    }
            },
            setStatus: { [weak self] email, status, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                ref.updateData(["status": status]) { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            approveUser: { [weak self] email, role, approver, onDone in
                self?.approveUser(email: email, role: role, approver: approver, workspace: nil) {
                    _ = onDone(KotlinBoolean(value: $0), $1)
                }
            },
            deleteUser: { [weak self] email, onDone in
                guard let self = self else { return }
                self.db.collection(self.KULLANICILAR).document(email.lowercased()).delete { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            getUser: { [weak self] email, onResult in
                guard let self = self else { return }
                self.db.collection(self.KULLANICILAR).document(email.lowercased()).getDocument(source: .server) { doc, err in
                    if let err = err {
                        onResult(nil, err.localizedDescription)
                    } else if let doc = doc, doc.exists {
                        onResult(self.docToUser(doc: doc), nil)
                    } else {
                        onResult(nil, nil)
                    }
                }
            },
            migrateUser: { [weak self] _, _, onDone in
                guard let self = self, let token = self.accountSwitchToken else {
                    onDone(KotlinBoolean(value: false), "Eski hesabın oturumu doğrulanamadı. Tekrar deneyin.")
                    return
                }
                self.accountSwitchToken = nil
                let oldEmail = self.accountSwitchEmail
                self.accountSwitchEmail = nil
                Functions.functions(region: "europe-west1").httpsCallable("migrateAccount")
                    .call(["oldIdToken": token]) { _, error in
                        if error == nil, let oldEmail = oldEmail, let user = Auth.auth().currentUser {
                            IosReceiptPhotoQueue.shared.rebind(from: oldEmail, to: user)
                        }
                        onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                    }
            },
            updateUserWorkspace: { [weak self] email, workspaceId, status, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                let joinedAt = Int64(Date().timeIntervalSince1970 * 1000)
                self.db.runTransaction({ transaction, errorPointer -> Any? in
                    do {
                        let snapshot = try transaction.getDocument(ref)
                        guard let user = self.docToUser(doc: snapshot), var profile = snapshot.data() else {
                            throw NSError(domain: "AstraG", code: 404, userInfo: [NSLocalizedDescriptionKey: "Kullanıcı kaydı bulunamadı. Kaydınızı tamamlayıp tekrar deneyin."])
                        }
                        let membership = Shared.WorkspaceMembershipKt.addWorkspaceReference(user: user, workspaceId: workspaceId, status: status)
                        var updates: [AnyHashable: Any] = [
                            "workspaceId": membership.workspaceId, "status": status,
                            "workspaceIds": membership.workspaceIds, "approvedWorkspaceIds": membership.approvedWorkspaceIds
                        ]
                        profile["workspaceId"] = membership.workspaceId
                        profile["status"] = status
                        profile["workspaceIds"] = membership.workspaceIds
                        profile["approvedWorkspaceIds"] = membership.approvedWorkspaceIds
                        let wasApproved = user.approvedWorkspaceIds.split(separator: ",").contains(Substring(workspaceId))
                        if !workspaceId.isEmpty && (status == "pending" || (status == "approved" && !wasApproved)) {
                            let key = status == "pending" ? "pendingSinceMillis" : "workspaceJoinedAt"
                            var stamps = profile[key] as? [String: Any] ?? [:]
                            stamps[workspaceId] = joinedAt
                            profile[key] = stamps
                            updates[FieldPath([key, workspaceId])] = joinedAt
                        }
                        transaction.updateData(updates, forDocument: ref)
                        if !workspaceId.isEmpty {
                            let mirror = self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.KULLANICILAR).document(email.lowercased())
                            transaction.setData(profile, forDocument: mirror)
                        }
                        return nil
                    } catch {
                        errorPointer?.pointee = error as NSError
                        return nil
                    }
                }) { _, error in
                    onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            removeUserFromWorkspace: { [weak self] email, workspaceId, reason, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                self.db.runTransaction({ transaction, errorPointer in
                    do {
                        guard let user = self.docToUser(doc: try transaction.getDocument(ref)) else {
                            throw self.taskMoveError("Kullanıcı bulunamadı.")
                        }
                        let cleared = Shared.WorkspaceMembershipKt.removeWorkspaceReference(user: user, workspaceId: workspaceId)
                        let status = user.workspaceId == workspaceId
                            ? (cleared.workspaceId.isEmpty ? "" : "approved") : user.workspaceStatus
                        var updates: [AnyHashable: Any] = ["workspaceId": cleared.workspaceId, "workspaceIds": cleared.workspaceIds,
                                                          "approvedWorkspaceIds": cleared.approvedWorkspaceIds, "status": status]
                        if !reason.isEmpty { updates[FieldPath(["bannedWorkspaces", workspaceId])] = reason }
                        transaction.updateData(updates, forDocument: ref)
                        transaction.deleteDocument(self.db.collection(self.SANTIYELER).document(workspaceId)
                            .collection(self.KULLANICILAR).document(email.lowercased()))
                        return nil
                    } catch {
                        errorPointer?.pointee = error as NSError
                        return nil
                    }
                }) { _, error in
                    onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            removeUserFromAllWorkspaces: { [weak self] email, reason, onDone in
                guard let self = self else { return }
                let SILINEN_CALISANLAR = "SilinenCalisanlar"
                
                func deleteGlobalRecord() {
                    self.db.collection(self.KULLANICILAR).document(email.lowercased()).delete { err in
                        if let err = err {
                            onDone(KotlinBoolean(value: false), err.localizedDescription)
                        } else {
                            onDone(KotlinBoolean(value: true), nil)
                        }
                    }
                }
                
                let reasonRef = self.db.collection(SILINEN_CALISANLAR).document(email.lowercased())
                let completion: (Error?) -> Void = { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                        return
                    }
                    
                    // Her şantiyenin Kullanıcılar alt-koleksiyonundaki kaydı silinir
                    self.db.collection(self.SANTIYELER).getDocuments { snap, err in
                        guard let documents = snap?.documents, !documents.isEmpty else {
                            deleteGlobalRecord()
                            return
                        }
                        
                        let group = DispatchGroup()
                        for doc in documents {
                            group.enter()
                            self.db.collection(self.SANTIYELER).document(doc.documentID)
                                .collection(self.KULLANICILAR).document(email.lowercased()).delete { _ in
                                    group.leave()
                                }
                        }
                        
                        group.notify(queue: .main) {
                            deleteGlobalRecord()
                        }
                    }
                }
                
                if !reason.isEmpty {
                    reasonRef.setData([
                        "reason": reason,
                        "email": email,
                        "deletedAt": Int64(Date().timeIntervalSince1970 * 1000)
                    ], completion: completion)
                } else {
                    reasonRef.delete(completion: completion)
                }
            },
            getRemovalReason: { [weak self] email, onResult in
                guard let self = self else { return }
                let SILINEN_CALISANLAR = "SilinenCalisanlar"
                self.db.collection(SILINEN_CALISANLAR).document(email.lowercased()).getDocument { doc, err in
                    if let doc = doc, doc.exists {
                        onResult(doc.data()?["reason"] as? String)
                    } else {
                        onResult(nil)
                    }
                }
            },
            bossExists: { [weak self] onResult in
                guard let self = self else { return }
                self.db.collection(self.KULLANICILAR).whereField("role", isEqualTo: "boss").getDocuments { snapshot, err in
                    if let docs = snapshot?.documents, !docs.isEmpty {
                        onResult(KotlinBoolean(value: true))
                    } else {
                        onResult(KotlinBoolean(value: false))
                    }
                }
            },
            updateUserRole: { [weak self] email, newRole, adminEmail, onDone in
                guard let self = self else { return }
                let docRef = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                let auditRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                
                docRef.getDocument { docSnapshot, err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                        return
                    }
                    guard let doc = docSnapshot, doc.exists, let data = doc.data() else {
                        onDone(KotlinBoolean(value: false), "Kullanıcı bulunamadı")
                        return
                    }
                    
                    let oldRole = data["role"] as? String ?? ""
                    let workspaceIds = (data["workspaceIds"] as? String ?? "")
                        .split(separator: ",").map(String.init).filter { !$0.isEmpty }
                    
                    self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                        transaction.updateData(["role": newRole], forDocument: docRef)
                        for wsId in workspaceIds {
                            var profile = data
                            profile["role"] = newRole
                            let profileRef = self.db.collection(self.SANTIYELER).document(wsId)
                                .collection(self.KULLANICILAR).document(email.lowercased())
                            transaction.setData(profile, forDocument: profileRef)
                        }
                        
                        let auditData: [String: Any] = [
                            "adminEmail": adminEmail.lowercased(),
                            "targetEmail": email.lowercased(),
                            "action": "role_change",
                            "oldValue": oldRole,
                            "newValue": newRole,
                            "timestamp": FieldValue.serverTimestamp()
                        ]
                        transaction.setData(auditData, forDocument: auditRef)
                        return nil
                    }) { (_, transactionErr) in
                        if let transactionErr = transactionErr {
                            onDone(KotlinBoolean(value: false), transactionErr.localizedDescription)
                        } else {
                            onDone(KotlinBoolean(value: true), nil)
                        }
                    }
                }
            },
            setAdminStatus: { [weak self] email, isAdminValue, adminEmail, onDone in
                guard let self = self else { return }
                let isAdminBool = isAdminValue.boolValue
                let docRef = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                let auditRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                
                self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                    let docSnapshot: DocumentSnapshot
                    do {
                        try docSnapshot = transaction.getDocument(docRef)
                    } catch let fetchError as NSError {
                        errorPointer?.pointee = fetchError
                        return nil
                    }
                    guard docSnapshot.exists else {
                        errorPointer?.pointee = NSError(domain: "Firestore", code: 404, userInfo: [NSLocalizedDescriptionKey: "Kullanıcı bulunamadı"])
                        return nil
                    }
                    
                    let actorSnapshot: DocumentSnapshot
                    do {
                        actorSnapshot = try transaction.getDocument(self.db.collection(self.KULLANICILAR).document(adminEmail.lowercased()))
                    } catch {
                        errorPointer?.pointee = error as NSError
                        return nil
                    }
                    let actor = actorSnapshot.data() ?? [:]
                    let target = docSnapshot.data() ?? [:]
                    guard actor["isPrimaryAdmin"] as? Bool == true, actor["isAdmin"] as? Bool == true,
                          actor["isActive"] as? Bool != false, target["isPrimaryAdmin"] as? Bool != true,
                          adminEmail.lowercased() != email.lowercased() else {
                        errorPointer?.pointee = NSError(domain: "Firestore", code: 403, userInfo: [NSLocalizedDescriptionKey: "Yalnızca birincil admin yetkileri yönetebilir ve kendi admin yetkiniz kapatılamaz"])
                        return nil
                    }
                    if isAdminBool && !Shared.AdminPermissionsKt.canGiveAdminTo(role: target["role"] as? String ?? "") {
                        errorPointer?.pointee = NSError(domain: "Firestore", code: 403, userInfo: [NSLocalizedDescriptionKey: "Admin yetkisi için önce geçerli bir yönetim rolü atayın."])
                        return nil
                    }
                    
                    let oldValue = docSnapshot.data()?["isAdmin"] as? Bool ?? false
                    transaction.updateData(["isAdmin": isAdminBool], forDocument: docRef)
                    
                    let auditData: [String: Any] = [
                        "adminEmail": adminEmail.lowercased(),
                        "targetEmail": email.lowercased(),
                        "action": isAdminBool ? "admin_grant" : "admin_revoke",
                        "oldValue": String(oldValue),
                        "newValue": String(isAdminBool),
                        "timestamp": FieldValue.serverTimestamp()
                    ]
                    transaction.setData(auditData, forDocument: auditRef)
                    return nil
                }) { (_, transactionErr) in
                    if let transactionErr = transactionErr {
                        onDone(KotlinBoolean(value: false), transactionErr.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            observeAuditLog: { [weak self] limit, onEntries in
                guard let self = self else { return }
                self.listeners["audit"]?.remove()
                self.listeners["audit"] = self.db.collection(self.ADMIN_AUDIT_LOG)
                    .order(by: "timestamp", descending: true)
                    .limit(to: Int(limit))
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onEntries([])
                            return
                        }
                        let entries = documents.map { doc -> Shared.AdminAuditEntry in
                            let data = doc.data()
                            let timestamp = data["timestamp"] as? Timestamp
                            let timeMillis = Int64(timestamp?.dateValue().timeIntervalSince1970 ?? 0) * 1000
                            return Shared.AdminAuditEntry(
                                id: doc.documentID,
                                adminEmail: data["adminEmail"] as? String ?? "",
                                targetEmail: data["targetEmail"] as? String ?? "",
                                action: data["action"] as? String ?? "",
                                oldValue: data["oldValue"] as? String ?? "",
                                newValue: data["newValue"] as? String ?? "",
                                timestampMillis: timeMillis
                            )
                        }
                        onEntries(entries)
                    }
            },
            observeMaintenanceMode: { [weak self] onUpdate in
                guard let self = self else { return }
                self.listeners["maintenance"]?.remove()
                self.listeners["maintenance"] = self.db.collection("SistemAyarlari").document("bakimModu")
                    .addSnapshotListener { snapshot, error in
                        let active = snapshot?.data()?["aktif"] as? Bool ?? false
                        let message = snapshot?.data()?["mesaj"] as? String ?? ""
                        let primary = snapshot?.data()?["primaryAdminEmail"] as? String ?? ""
                        let until = snapshot?.data()?["bitisZamani"] as? Int64 ?? 0
                        onUpdate(KotlinBoolean(value: active), message, primary, KotlinLong(value: until))
                    }
            },
            setMaintenanceMode: { [weak self] aktif, mesaj, bitisZamani, adminEmail, onDone in
                guard let self = self else { return }
                let aktifBool = aktif.boolValue
                let data: [String: Any] = [
                    "aktif": aktifBool,
                    "mesaj": mesaj,
                    "bitisZamani": bitisZamani.int64Value,
                    "updatedBy": adminEmail.lowercased(),
                    "updatedAt": FieldValue.serverTimestamp()
                ]
                let settingsRef = self.db.collection("SistemAyarlari").document("bakimModu")
                let logRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                self.db.runTransaction({ transaction, errorPointer -> Any? in
                    do {
                        let before = try transaction.getDocument(settingsRef)
                        let logData: [String: Any] = [
                        "adminEmail": adminEmail.lowercased(),
                        "targetEmail": "system",
                        "action": aktifBool ? "maintenance_enable" : "maintenance_disable",
                        "oldValue": String(before.data()?["aktif"] as? Bool ?? false),
                        "newValue": String(aktifBool),
                        "timestamp": FieldValue.serverTimestamp()
                    ]
                        transaction.setData(data, forDocument: settingsRef, merge: true)
                        transaction.setData(logData, forDocument: logRef)
                        return nil
                    } catch {
                        errorPointer?.pointee = error as NSError
                        return nil
                    }
                }) { _, error in
                    onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            observeAnnouncements: { [weak self] onUpdate in
                guard let self = self else { return }
                self.listeners["announcements"]?.remove()
                self.listeners["announcements"] = self.db.collection("SistemDuyurulari")
                    .order(by: "timestamp", descending: true)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUpdate([])
                            return
                        }
                        let announcements = documents.compactMap { doc -> Shared.Announcement in
                            let data = doc.data()
                            return Shared.Announcement(
                                id: doc.documentID,
                                title: data["title"] as? String ?? "",
                                message: data["message"] as? String ?? "",
                                senderEmail: data["senderEmail"] as? String ?? "",
                                timestamp: data["timestamp"] as? Int64 ?? 0
                            )
                        }
                        onUpdate(announcements)
                    }
            },
            sendAnnouncement: { [weak self] title, message, adminEmail, onDone in
                guard let self = self else { return }
                let docRef = self.db.collection("SistemDuyurulari").document()
                let data: [String: Any] = [
                    "title": title,
                    "message": message,
                    "senderEmail": adminEmail.lowercased(),
                    "timestamp": Int64(Date().timeIntervalSince1970 * 1000)
                ]
                let auditRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                
                self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                    transaction.setData(data, forDocument: docRef)
                    
                    let auditData: [String: Any] = [
                        "adminEmail": adminEmail.lowercased(),
                        "targetEmail": "broadcast",
                        "action": "broadcast_send",
                        "oldValue": "",
                        "newValue": title,
                        "timestamp": FieldValue.serverTimestamp()
                    ]
                    transaction.setData(auditData, forDocument: auditRef)
                    return nil
                }) { (_, transactionErr) in
                    if let transactionErr = transactionErr {
                        onDone(KotlinBoolean(value: false), transactionErr.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            unbanUser: { [weak self] email, workspaceId, adminEmail, onDone in
                guard let self = self else { return }
                let docRef = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                let auditRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                
                self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                    transaction.updateData(["bannedWorkspaces.\(workspaceId)": FieldValue.delete()], forDocument: docRef)
                    
                    let auditData: [String: Any] = [
                        "adminEmail": adminEmail.lowercased(),
                        "targetEmail": email.lowercased(),
                        "action": "user_unban",
                        "oldValue": workspaceId,
                        "newValue": "",
                        "timestamp": FieldValue.serverTimestamp()
                    ]
                    transaction.setData(auditData, forDocument: auditRef)
                    return nil
                }) { (_, transactionErr) in
                    if let transactionErr = transactionErr {
                        onDone(KotlinBoolean(value: false), transactionErr.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            assignWorkspaceManager: { [weak self] userEmail, wsId, adminEmail, onDone in
                guard let self = self else { return }
                let docRef = self.db.collection(self.KULLANICILAR).document(userEmail.lowercased())
                let wsUserRef = self.db.collection(self.SANTIYELER).document(wsId)
                    .collection(self.KULLANICILAR).document(userEmail.lowercased())
                let auditRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                
                self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                    let userDocSnapshot: DocumentSnapshot
                    do {
                        try userDocSnapshot = transaction.getDocument(docRef)
                    } catch let fetchError as NSError {
                        errorPointer?.pointee = fetchError
                        return nil
                    }
                    guard userDocSnapshot.exists, let userData = userDocSnapshot.data() else {
                        errorPointer?.pointee = NSError(domain: "Firestore", code: 404, userInfo: [NSLocalizedDescriptionKey: "Kullanıcı bulunamadı"])
                        return nil
                    }
                    
                    let currentWsIds = userData["workspaceIds"] as? String ?? ""
                    let currentApprWsIds = userData["approvedWorkspaceIds"] as? String ?? ""
                    
                    let updatedWsIds: String
                    if currentWsIds.isEmpty {
                        updatedWsIds = wsId
                    } else {
                        let list = currentWsIds.components(separatedBy: ",")
                        updatedWsIds = list.contains(wsId) ? currentWsIds : "\(currentWsIds),\(wsId)"
                    }
                    
                    let updatedApprWsIds: String
                    if currentApprWsIds.isEmpty {
                        updatedApprWsIds = wsId
                    } else {
                        let list = currentApprWsIds.components(separatedBy: ",")
                        updatedApprWsIds = list.contains(wsId) ? currentApprWsIds : "\(currentApprWsIds),\(wsId)"
                    }
                    
                    let oldRole = userData["role"] as? String ?? ""
                    let oldWsId = userData["workspaceId"] as? String ?? ""
                    
                    transaction.updateData([
                        "role": "manager",
                        "workspaceId": wsId,
                        "workspaceStatus": "approved",
                        "workspaceIds": updatedWsIds,
                        "approvedWorkspaceIds": updatedApprWsIds
                    ], forDocument: docRef)
                    
                    let wsUserData: [String: Any] = [
                        "email": userEmail.lowercased(),
                        "name": userData["name"] as? String ?? "",
                        "surname": userData["surname"] as? String ?? "",
                        "role": "manager",
                        "workspaceStatus": "approved",
                        "isActive": true,
                        "isAdmin": userData["isAdmin"] as? Bool ?? false,
                        "workspaceId": wsId,
                        "shortId": userData["shortId"] as? String ?? "",
                        "createdAt": userData["createdAt"] as? Int64 ?? Int64(Date().timeIntervalSince1970 * 1000)
                    ]
                    transaction.setData(wsUserData, forDocument: wsUserRef)
                    
                    let auditData: [String: Any] = [
                        "adminEmail": adminEmail.lowercased(),
                        "targetEmail": userEmail.lowercased(),
                        "action": "workspace_recover",
                        "oldValue": "ws:\(oldWsId),role:\(oldRole)",
                        "newValue": "ws:\(wsId),role:manager",
                        "timestamp": FieldValue.serverTimestamp()
                    ]
                    transaction.setData(auditData, forDocument: auditRef)
                    return nil
                }) { (_, transactionErr) in
                    if let transactionErr = transactionErr {
                        onDone(KotlinBoolean(value: false), transactionErr.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            reconcilePrimaryAdmin: { [weak self] winnerEmail, stampWinner, losers, actorEmail, onDone in
                guard let self = self else { return }
                let users = self.db.collection(self.KULLANICILAR)
                let winner = winnerEmail.lowercased()
                let batch = self.db.batch()
                var fields: [String: Any] = ["isPrimaryAdmin": true]
                if stampWinner.boolValue { fields["primaryAdminSince"] = FieldValue.serverTimestamp() }
                batch.updateData(fields, forDocument: users.document(winner))
                for loser in losers {
                    let email = loser.lowercased()
                    batch.updateData(["isPrimaryAdmin": false, "isAdmin": false], forDocument: users.document(email))
                    batch.setData([
                        "adminEmail": actorEmail.lowercased(), "targetEmail": winner,
                        "action": "primary_transfer", "oldValue": email, "newValue": winner,
                        "timestamp": FieldValue.serverTimestamp()
                    ], forDocument: self.db.collection(self.ADMIN_AUDIT_LOG).document())
                }
                batch.commit { error in onDone(KotlinBoolean(value: error == nil), error?.localizedDescription) }
            },
            syncFcmToken: { IosPushDevice.shared.bind(email: $0) },
            releasePushDevice: { onDone in IosPushDevice.shared.release { _ = onDone() } },
            approveUserInWorkspace: { [weak self] email, role, approver, workspace, onDone in
                self?.approveUser(email: email, role: role, approver: approver, workspace: workspace) {
                    _ = onDone(KotlinBoolean(value: $0), $1)
                }
            }
        )
    }
    
    private func approveUser(
        email: String, role: String, approver: String, workspace: String?,
        completion: @escaping (Bool, String?) -> Void
    ) {
        let email = email.lowercased()
        let approver = approver.lowercased()
        let user = db.collection(KULLANICILAR).document(email)
        db.runTransaction({ transaction, errorPointer in
            do {
                guard var data = try transaction.getDocument(user).data() else {
                    throw NSError(domain: "Firestore", code: 404, userInfo: [NSLocalizedDescriptionKey: "Kullanıcı bulunamadı."])
                }
                let active = data["workspaceId"] as? String ?? ""
                let target = workspace ?? active
                let requested = (data["workspaceIds"] as? String ?? "").split(separator: ",").map(String.init)
                guard target.isEmpty || target == active || requested.contains(target) else {
                    throw NSError(domain: "Firestore", code: 400, userInfo: [NSLocalizedDescriptionKey: "Bu kişinin bu şantiye için bir başvurusu yok."])
                }
                var approved = (data["approvedWorkspaceIds"] as? String ?? "").split(separator: ",").map(String.init)
                var fields: [AnyHashable: Any] = ["role": role, "approvedAt": FieldValue.serverTimestamp()]
                if target == active { fields["status"] = "approved" }
                if !target.isEmpty && !approved.contains(target) {
                    approved.append(target)
                    fields[FieldPath(["workspaceJoinedAt", target])] = Int64(Date().timeIntervalSince1970 * 1000)
                }
                fields["approvedWorkspaceIds"] = approved.joined(separator: ",")
                if !target.isEmpty && !approver.isEmpty {
                    fields[FieldPath(["approvedByEmail", target])] = approver
                    var approvers = data["approvedByEmail"] as? [String: Any] ?? [:]
                    approvers[target] = approver
                    data["approvedByEmail"] = approvers
                }
                transaction.updateData(fields, forDocument: user)
                if !target.isEmpty {
                    data["status"] = "approved"
                    data["role"] = role
                    data["workspaceId"] = target
                    let member = self.db.collection(self.SANTIYELER).document(target)
                        .collection(self.KULLANICILAR).document(email)
                    transaction.setData(data, forDocument: member)
                }
                return nil
            } catch {
                errorPointer?.pointee = error as NSError
                return nil
            }
        }) { _, error in completion(error == nil, error?.localizedDescription) }
    }

    // MARK: - Workspace Repository
    private func createWorkspaceRepository() -> Shared.WorkspaceRepository {
        return Shared.WorkspaceRepository(
            createWorkspace: { [weak self] name, creatorEmail, onDone in
                guard let self = self else { return }
                let id = "ws_\(Int.random(in: 100000...999999))"
                let inviteCode = "INV-\(Int.random(in: 1000...9999))"
                let ws = Shared.ModelHelpers_iosKt.createWorkspaceIos(
                    id: id,
                    name: name,
                    inviteCode: inviteCode,
                    creatorEmail: creatorEmail,
                    createdAt: Int64(Date().timeIntervalSince1970 * 1000),
                    maintenanceActive: false, maintenanceMessage: "", maintenanceUntil: 0
                )
                let data: [String: Any] = [
                    "id": id,
                    "name": name,
                    "inviteCode": inviteCode,
                    "creatorEmail": creatorEmail,
                    "createdAt": FieldValue.serverTimestamp()
                ]
                self.db.collection(self.SANTIYELER).document(id).setData(data) { err in
                    if let err = err {
                        onDone(nil, err.localizedDescription)
                    } else {
                        onDone(ws, nil)
                    }
                }
            },
            getWorkspaceByInviteCode: { [weak self] code, onResult in
                guard let self = self else { return }
                let normalized = Shared.AccountOnboardingKt.normalizeWorkspaceInviteCode(code: code)
                self.db.collection(self.SANTIYELER).whereField("inviteCode", isEqualTo: normalized).getDocuments(source: .server) { snapshot, err in
                    if let err = err {
                        onResult(nil, err.localizedDescription)
                    } else if let doc = snapshot?.documents.first {
                        onResult(self.docToWorkspace(doc: doc), nil)
                    } else {
                        onResult(nil, nil)
                    }
                }
            },
            getWorkspaceById: { [weak self] id, onResult in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(id).getDocument { doc, err in
                    if let err = err {
                        onResult(nil, err.localizedDescription)
                    } else if let doc = doc, doc.exists {
                        onResult(self.docToWorkspace(doc: doc), nil)
                    } else {
                        onResult(nil, "Şantiye bulunamadı.")
                    }
                }
            },
            observeWorkspaces: { [weak self] onUpdate in
                guard let self = self else { return }
                self.listeners["workspaces"]?.remove()
                self.listeners["workspaces"] = self.db.collection(self.SANTIYELER).addSnapshotListener { snapshot, error in
                    guard let documents = snapshot?.documents else {
                        onUpdate([])
                        return
                    }
                    onUpdate(documents.compactMap { self.docToWorkspace(doc: $0) })
                }
            },
            deleteWorkspace: { id, _, onDone in
                Functions.functions(region: "europe-west1").httpsCallable("deleteWorkspace").call(["workspaceId": id]) { _, error in
                    onDone(KotlinBoolean(value: error == nil), error?.localizedDescription ?? "")
                }
            },
            updateWorkspace: { [weak self] id, name, inviteCode, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(id).updateData([
                    "name": name,
                    "inviteCode": inviteCode
                ]) { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            setWorkspaceMaintenance: { [weak self] workspace, active, message, until, adminEmail, onDone in
                guard let self = self else { return }
                let enabled = active.boolValue
                let batch = self.db.batch()
                batch.setData([
                    "maintenanceActive": enabled, "maintenanceMessage": message,
                    "maintenanceUntil": until.int64Value
                ], forDocument: self.db.collection(self.SANTIYELER).document(workspace), merge: true)
                batch.setData([
                    "adminEmail": adminEmail.lowercased(), "targetEmail": workspace,
                    "action": enabled ? "ws_maintenance_enable" : "ws_maintenance_disable",
                    "oldValue": String(!enabled), "newValue": String(enabled),
                    "timestamp": FieldValue.serverTimestamp()
                ], forDocument: self.db.collection(self.ADMIN_AUDIT_LOG).document())
                batch.commit { error in onDone(KotlinBoolean(value: error == nil), error?.localizedDescription) }
            }
        )
    }

    private func stopSessionListeners() {
        listeners.values.forEach { $0.remove() }
        listeners.removeAll()
        activityListener?.remove()
        activityListener = nil
        stopLeaves?()
        stopLeaves = nil
        stopPendingReceipts?()
        stopPendingReceipts = nil
        monthlyReceiptListeners.forEach { $0() }
        monthlyReceiptListeners.removeAll()
        stopAllTasks?()
        stopAllTasks = nil
    }

    private func observeWorkerRecords(
        _ source: Query, workspace: String, ownerField: String,
        onDocuments: @escaping ([QueryDocumentSnapshot]) -> Void
    ) -> () -> Void {
        guard let email = Auth.auth().currentUser?.email?.lowercased(), !email.isEmpty else {
            onDocuments([])
            return {}
        }
        var records: [ListenerRegistration] = []
        var crew: [ListenerRegistration] = []
        var crewIDs: [Int: [String]] = [:]
        var activeKeys: Set<String>?
        var generation = 0
        var role: String?
        var stopped = false

        func observe(_ queries: [String: Query]) {
            let keys = Set(queries.keys)
            guard keys != activeKeys else { return }
            activeKeys = keys
            generation += 1
            let version = generation
            records.forEach { $0.remove() }
            var sources: [String: [QueryDocumentSnapshot]] = [:]
            onDocuments([])
            records = queries.map { key, query in
                query.addSnapshotListener(includeMetadataChanges: true) { snapshot, _ in
                    guard !stopped, generation == version else { return }
                    sources[key] = snapshot?.documents ?? []
                    var seen: Set<String> = []
                    onDocuments(sources.values.flatMap { $0 }.filter { seen.insert($0.reference.path).inserted })
                }
            }
        }

        func observeCrewRecords() {
            var queries = ["personal": source.whereField(ownerField, isEqualTo: email)]
            for id in Set(crewIDs.values.flatMap { $0 }) {
                queries["employee:\(id)"] = source.whereField("employeeId", isEqualTo: id)
            }
            observe(queries)
        }

        let profile = db.collection(KULLANICILAR).document(email).addSnapshotListener { snapshot, _ in
            guard !stopped else { return }
            let data = snapshot?.data()
            let approved = (data?["approvedWorkspaceIds"] as? String ?? "").split(separator: ",")
            let current = data?["role"] as? String
            let allowed = data != nil && data?["isActive"] as? Bool != false &&
                (current == "boss" || approved.contains(Substring(workspace)))
            let next = allowed ? current : nil
            guard role != next || activeKeys == nil else { return }
            role = next
            crew.forEach { $0.remove() }
            crew.removeAll()
            crewIDs.removeAll()
            guard let next = next else { observe([:]); return }
            if next != "foreman" {
                observe(["all": source])
                return
            }
            observeCrewRecords()
            let personnel = self.db.collection("Personeller").whereField("foremanEmail", isEqualTo: email)
            let scopes = [personnel.whereField("workspaceId", isEqualTo: workspace),
                          personnel.whereField("workspaceIds", arrayContains: workspace)]
            crew = scopes.enumerated().map { index, query in
                query.addSnapshotListener { snapshot, _ in
                    guard !stopped, role == "foreman" else { return }
                    crewIDs[index] = snapshot?.documents.map { $0.documentID } ?? []
                    observeCrewRecords()
                }
            }
        }
        return {
            stopped = true
            profile.remove()
            crew.forEach { $0.remove() }
            records.forEach { $0.remove() }
        }
    }

    private func createActivityRepository() -> Shared.ActivityRepository {
        Shared.ActivityRepository(
            logActivity: { workspace, event, onDone in
                self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.CANLI_AKIS).document(event.id).setData([
                        "id": event.id, "kind": event.kind, "message": event.message,
                        "timeMillis": event.timeMillis, "actorEmail": event.actorEmail,
                        "dayKey": event.dayKey, "stamp": event.stamp, "targetEmail": event.targetEmail
                    ]) { error in onDone(KotlinBoolean(value: error == nil), error?.localizedDescription) }
            },
            observeActivity: { workspace, onEvents in
                self.activityListener?.remove()
                self.activityListener = self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.CANLI_AKIS).addSnapshotListener { snapshot, error in
                        guard error == nil, let documents = snapshot?.documents else { return }
                        onEvents(documents.compactMap { document in
                            let data = document.data()
                            guard let id = data["id"] as? String else { return nil }
                            return Shared.ActivityEvent(
                                id: id, kind: data["kind"] as? String ?? "",
                                message: data["message"] as? String ?? "",
                                timeMillis: Self.milliseconds(data["timeMillis"]),
                                actorEmail: data["actorEmail"] as? String ?? "",
                                dayKey: data["dayKey"] as? String ?? "",
                                stamp: data["stamp"] as? String ?? "",
                                targetEmail: data["targetEmail"] as? String ?? ""
                            )
                        })
                    }
            },
            purgeOldEvents: { workspace, today in
                self.db.collection(self.SANTIYELER).document(workspace).collection(self.CANLI_AKIS)
                    .whereField("dayKey", isNotEqualTo: today).whereField("targetEmail", isEqualTo: "")
                    .getDocuments { snapshot, _ in snapshot?.documents.forEach { $0.reference.delete() } }
            },
            stopObservingActivity: {
                self.activityListener?.remove()
                self.activityListener = nil
            }
        )
    }

    // MARK: - Leaves Repository
    private func createLeavesRepository() -> Shared.LeavesRepository {
        return Shared.LeavesRepository(
            saveLeave: { [weak self] workspaceId, leave, onDone in
                guard let self = self else { return }
                let data: [String: Any] = [
                    "id": leave.id,
                    "workerName": leave.workerName,
                    "workerEmail": leave.workerEmail.lowercased(),
                    "employeeId": leave.employeeId,
                    "recordedByEmail": leave.recordedByEmail,
                    "recordedByName": leave.recordedByName,
                    "role": leave.role,
                    "startDate": leave.startDate,
                    "endDate": leave.endDate,
                    "reason": leave.reason,
                    "status": leave.status,
                    "leaveType": leave.leaveType,
                    "totalDays": Int64(leave.totalDays),
                    "rejectionReason": leave.rejectionReason,
                    "decidedBy": leave.decidedBy,
                    "decidedByEmail": leave.decidedByEmail,
                    "decidedByRole": leave.decidedByRole,
                    "decidedAt": leave.decidedAt,
                    "createdAt": leave.createdAt == 0 ? Int64(Date().timeIntervalSince1970 * 1000) : leave.createdAt
                ]
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.IZINLER).document(leave.id).setData(data) { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            observeLeaves: { [weak self] workspace, onLeaves in
                guard let self = self else { return }
                self.stopLeaves?()
                let source = self.db.collection(self.SANTIYELER).document(workspace).collection(self.IZINLER)
                self.stopLeaves = self.observeWorkerRecords(source, workspace: workspace, ownerField: "workerEmail") { documents in
                    _ = onLeaves(documents.compactMap { self.docToLeaveRequest(doc: $0) })
                }
            },
            deleteLeave: { [weak self] workspaceId, id, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.IZINLER).document(id).delete { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            getNextLeaveId: { [weak self] workspaceId, onResult in
                guard let self = self else { return }
                let counterRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection("Sayaclar").document("izinSayaci")
                self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                    let docSnapshot: DocumentSnapshot
                    do {
                        try docSnapshot = transaction.getDocument(counterRef)
                    } catch let fetchError as NSError {
                        errorPointer?.pointee = fetchError
                        return nil
                    }
                    
                    let current = docSnapshot.data()?["sonNumara"] as? Int64 ?? 0
                    let next = current + 1
                    transaction.setData(["sonNumara": next], forDocument: counterRef)
                    return next
                }) { (object, error) in
                    if let error = error {
                        let formatter = DateFormatter()
                        formatter.dateFormat = "yyMMddHHmmss"
                        let dateStr = formatter.string(from: Date())
                        let random = Int.random(in: 100...999)
                        onResult("IZN-\(dateStr)\(random)")
                    } else if let next = object as? Int64 {
                        let formatted = String(format: "%05d", next)
                        onResult("IZN-\(formatted)")
                    } else {
                        onResult("IZN-\(Int64(Date().timeIntervalSince1970 * 1000))")
                    }
                }
            },
            stopObservingLeaves: { [weak self] in
                self?.stopLeaves?()
                self?.stopLeaves = nil
            }
        )
    }

    // MARK: - Receipts Repository
    private func createReceiptsRepository() -> Shared.ReceiptsRepository {
        return Shared.ReceiptsRepository(
            getNextReceiptId: { [weak self] workspaceId, onResult in
                guard let self = self else { return }
                let counterRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection("Sayaclar").document("fisSayaci")
                self.db.runTransaction({ (transaction, errorPointer) -> Any? in
                    let docSnapshot: DocumentSnapshot
                    do {
                        try docSnapshot = transaction.getDocument(counterRef)
                    } catch let fetchError as NSError {
                        errorPointer?.pointee = fetchError
                        return nil
                    }
                    
                    let current = docSnapshot.data()?["sonNumara"] as? Int64 ?? 0
                    let next = current + 1
                    transaction.setData(["sonNumara": next], forDocument: counterRef)
                    return next
                }) { (object, error) in
                    if let error = error {
                        let formatter = DateFormatter()
                        formatter.dateFormat = "yyMMddHHmmss"
                        let dateStr = formatter.string(from: Date())
                        let random = Int.random(in: 100...999)
                        onResult("FIS-\(dateStr)\(random)")
                    } else if let next = object as? Int64 {
                        let formatted = String(format: "%05d", next)
                        onResult("FIS-\(formatted)")
                    } else {
                        onResult("FIS-\(Int64(Date().timeIntervalSince1970 * 1000))")
                    }
                }
            },
            saveReceipt: { [weak self] workspaceId, _, receipt, onDone in
                guard let self = self else { return }
                let monthFolder = self.receiptMonthFolder(dateStr: receipt.date)
                let data: [String: Any] = [
                    "id": receipt.id,
                    "category": receipt.category,
                    "date": receipt.date,
                    "amount": receipt.amount,
                    "uploadedBy": receipt.uploadedBy,
                    "uploaderEmail": receipt.uploaderEmail.lowercased(),
                    "uploaderRole": receipt.uploaderRole,
                    "employeeId": receipt.employeeId,
                    "employeeName": receipt.employeeName,
                    "vendor": receipt.vendor,
                    "photoPath": receipt.photoPath,
                    "paid": receipt.paid,
                    "createdAt": receipt.createdAt == 0 ? Int64(Date().timeIntervalSince1970 * 1000) : receipt.createdAt
                ]
                
                let batch = self.db.batch()
                let monthRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.FISLER).document(receipt.category.isEmpty ? "diger" : receipt.category)
                    .collection(monthFolder).document(receipt.id)
                
                batch.setData(data, forDocument: monthRef)
                
                let pendingRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.BEKLEYEN_FISLER).document(receipt.id)
                
                if !receipt.paid {
                    batch.setData(data.merging(["monthFolder": monthFolder]) { _, new in new }, forDocument: pendingRef)
                } else {
                    batch.deleteDocument(pendingRef)
                }
                
                batch.commit { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        do {
                            try IosReceiptPhotoQueue.shared.enqueue(receipt.photoPath, receipt: monthRef.path, mirror: pendingRef.path, month: monthFolder)
                            onDone(KotlinBoolean(value: true), nil)
                        } catch {
                            onDone(KotlinBoolean(value: false), "Fiş kaydedildi; fotoğraf kuyruğa alınamadı. \(error.localizedDescription)")
                        }
                    }
                }
            },
            observeReceiptsForMonth: { [weak self] workspace, month, onReceipts in
                guard let self = self else { return }
                self.monthlyReceiptListeners.forEach { $0() }
                var byCategory: [String: [Shared.Receipt]] = [:]
                self.monthlyReceiptListeners = self.receiptCategories.map { category in
                    let source = self.receiptCollection(workspace: workspace, category: category, month: month)
                    return self.observeWorkerRecords(source, workspace: workspace, ownerField: "uploaderEmail") { documents in
                        byCategory[category] = documents.compactMap { self.docToReceipt(doc: $0) }
                        _ = onReceipts(byCategory.values.flatMap { $0 }.sorted { $0.createdAt > $1.createdAt })
                    }
                }
            },
            deleteReceipt: { [weak self] workspace, id, category, month, deleteStorage, onDone in
                self?.removeReceipt(workspace: workspace, id: id, category: category, month: month, removePhoto: deleteStorage.boolValue) { error in
                    _ = onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            deleteReceiptsBulk: { [weak self] workspace, receipts, onDone in
                guard let self = self else { return }
                let pending = DispatchGroup()
                var failure: Error?
                for receipt in receipts {
                    pending.enter()
                    self.removeReceipt(
                        workspace: workspace, id: receipt.id, category: receipt.category,
                        month: self.receiptMonthFolder(dateStr: receipt.date), removePhoto: true
                    ) { error in
                        failure = failure ?? error
                        pending.leave()
                    }
                }
                pending.notify(queue: .main) {
                    onDone(KotlinBoolean(value: failure == nil), failure?.localizedDescription)
                }
            },
            payReceipt: { [weak self] workspaceId, id, category, monthFolder, onDone in
                guard let self = self else { return }
                let batch = self.db.batch()
                let monthRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.FISLER).document(category.isEmpty ? "diger" : category)
                    .collection(monthFolder).document(id)
                let pendingRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.BEKLEYEN_FISLER).document(id)
                
                batch.updateData(["paid": true], forDocument: monthRef)
                batch.deleteDocument(pendingRef)
                
                batch.commit { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            observePendingReceipts: { [weak self] workspace, onReceipts in
                guard let self = self else { return }
                self.stopPendingReceipts?()
                let source = self.db.collection(self.SANTIYELER).document(workspace).collection(self.BEKLEYEN_FISLER)
                self.stopPendingReceipts = self.observeWorkerRecords(source, workspace: workspace, ownerField: "uploaderEmail") { documents in
                    _ = onReceipts(documents.compactMap { self.docToReceipt(doc: $0) })
                }
            },
            fetchReceiptsForWorkspacesMonth: { [weak self] workspaces, month, onResult in
                guard let self = self else { return }
                let pending = DispatchGroup()
                var results: [String: [Shared.Receipt]] = [:]
                for workspace in Set(workspaces) {
                    results[workspace] = []
                    for category in self.receiptCategories {
                        pending.enter()
                        self.receiptCollection(workspace: workspace, category: category, month: month)
                            .getDocuments { snapshot, _ in
                                defer { pending.leave() }
                                if let documents = snapshot?.documents {
                                    results[workspace, default: []].append(contentsOf: documents.compactMap { self.docToReceipt(doc: $0) })
                                }
                            }
                    }
                }
                pending.notify(queue: .main) {
                    onResult(results.mapValues { $0.sorted { $0.createdAt > $1.createdAt } })
                }
            },
            fetchAllReceiptsAllTime: { [weak self] workspaceId, onResult in
                guard let self = self else { return }
                let months = self.candidateMonthFolders()
                let categories = self.receiptCategories
                
                var acc: [Shared.Receipt] = []
                var pending = months.count * categories.count
                if pending == 0 {
                    onResult([])
                    return
                }
                
                let lock = NSLock()
                let done = {
                    lock.lock()
                    pending -= 1
                    let isZero = (pending == 0)
                    lock.unlock()
                    if isZero {
                        let sorted = acc.sorted { $0.date > $1.date }
                        onResult(sorted)
                    }
                }
                
                for monthFolder in months {
                    for cat in categories {
                        self.db.collection(self.SANTIYELER).document(workspaceId)
                            .collection(self.FISLER).document(cat)
                            .collection(monthFolder).getDocuments { snapshot, error in
                                if let documents = snapshot?.documents {
                                    let receipts = documents.compactMap { self.docToReceipt(doc: $0) }
                                    lock.lock()
                                    acc.append(contentsOf: receipts)
                                    lock.unlock()
                                }
                                done()
                            }
                    }
                }
            },
            repairAllPendingReceiptMirrors: { [weak self] workspaceId, onDone in
                guard let self = self else { return }
                let months = self.candidateMonthFolders()
                let categories = self.receiptCategories
                
                var repaired = 0
                var pending = months.count * categories.count
                if pending == 0 {
                    onDone(KotlinInt(value: 0))
                    return
                }
                
                let lock = NSLock()
                let done = {
                    lock.lock()
                    pending -= 1
                    let isZero = (pending == 0)
                    let currentRepaired = repaired
                    lock.unlock()
                    if isZero {
                        onDone(KotlinInt(value: Int32(currentRepaired)))
                    }
                }
                
                for monthFolder in months {
                    for cat in categories {
                        self.db.collection(self.SANTIYELER).document(workspaceId)
                            .collection(self.FISLER).document(cat)
                            .collection(monthFolder).getDocuments { snapshot, error in
                                guard let documents = snapshot?.documents else {
                                    done()
                                    return
                                }
                                
                                let unpaid = documents.compactMap { self.docToReceipt(doc: $0) }.filter { !$0.paid }
                                if unpaid.isEmpty {
                                    done()
                                    return
                                }
                                
                                var innerPending = unpaid.count
                                let innerDone = {
                                    lock.lock()
                                    innerPending -= 1
                                    let isInnerZero = (innerPending == 0)
                                    lock.unlock()
                                    if isInnerZero {
                                        done()
                                    }
                                }
                                
                                for r in unpaid {
                                    let mirrorRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                                        .collection(self.BEKLEYEN_FISLER).document(r.id)
                                    mirrorRef.getDocument { docSnap, err in
                                        if let doc = docSnap, !doc.exists {
                                            lock.lock()
                                            repaired += 1
                                            lock.unlock()
                                            
                                            let data: [String: Any] = [
                                                "id": r.id,
                                                "category": r.category,
                                                "date": r.date,
                                                "amount": r.amount,
                                                "uploadedBy": r.uploadedBy,
                                                "uploaderEmail": r.uploaderEmail,
                                                "uploaderRole": r.uploaderRole,
                                                "vendor": r.vendor,
                                                "photoPath": r.photoPath,
                                                "paid": false,
                                                "createdAt": r.createdAt
                                            ]
                                            mirrorRef.setData(data) { _ in
                                                innerDone()
                                            }
                                        } else {
                                            innerDone()
                                        }
                                    }
                                }
                            }
                    }
                }
            },
            receiptErrors: [:],
            stopObservingPendingReceipts: { [weak self] in
                self?.stopPendingReceipts?()
                self?.stopPendingReceipts = nil
                self?.monthlyReceiptListeners.forEach { $0() }
                self?.monthlyReceiptListeners.removeAll()
            }
        )
    }

    // MARK: - Tasks Repository
    private func createTasksRepository() -> Shared.TasksRepository {
        return Shared.TasksRepository(
            observeProjects: { [weak self] workspaceId, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let listener = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUpdate([])
                            return
                        }
                        let projects = documents.compactMap { self.docToProject(doc: $0) }
                            .sorted { $0.order < $1.order }
                        onUpdate(projects)
                    }
                return {
                    listener.remove()
                    return Shared.KotlinUnit()
                }
            },
            addProject: { [weak self] workspaceId, name, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document()
                let now = Int64(Date().timeIntervalSince1970 * 1000)
                ref.setData([
                    "id": ref.documentID, "name": name.trimmingCharacters(in: .whitespacesAndNewlines),
                    "order": now, "createdAt": now
                ]) { error in onDone(KotlinBoolean(value: error == nil), error?.localizedDescription) }
            },
            deleteProject: { [weak self] workspace, project, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.GOREV_KATEGORILERI).document(project)
                self.performTaskWrite(onDone) {
                    let categories = try await ref.collection("Kategoriler").getDocuments()
                    for category in categories.documents {
                        try await self.deleteTaskCategory(category.reference)
                    }
                    try await ref.delete()
                }
            },
            renameProject: { [weak self] workspaceId, projectId, newName, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .updateData(["name": newName.trimmingCharacters(in: .whitespacesAndNewlines)]) { err in
                        if let err = err {
                            onDone(KotlinBoolean(value: false), err.localizedDescription)
                        } else {
                            onDone(KotlinBoolean(value: true), nil)
                        }
                    }
            },
            observeCategories: { [weak self] workspaceId, projectId, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let listener = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId).collection("Kategoriler")
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUpdate([])
                            return
                        }
                        let categories = documents.compactMap { self.docToTaskCategory(doc: $0, projectId: projectId) }
                            .sorted { $0.order < $1.order }
                        onUpdate(categories)
                    }
                return {
                    listener.remove()
                    return Shared.KotlinUnit()
                }
            },
            addCategory: { [weak self] workspaceId, projectId, name, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId).collection("Kategoriler").document()
                let now = Int64(Date().timeIntervalSince1970 * 1000)
                ref.setData([
                    "id": ref.documentID, "name": name.trimmingCharacters(in: .whitespacesAndNewlines),
                    "order": now, "createdAt": now
                ]) { error in onDone(KotlinBoolean(value: error == nil), error?.localizedDescription) }
            },
            deleteCategory: { [weak self] workspace, project, category, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.GOREV_KATEGORILERI).document(project)
                    .collection("Kategoriler").document(category)
                self.performTaskWrite(onDone) { try await self.deleteTaskCategory(ref) }
            },
            renameCategory: { [weak self] workspaceId, projectId, categoryId, newName, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                    .updateData(["name": newName]) { err in
                        if let err = err {
                            onDone(KotlinBoolean(value: false), err.localizedDescription)
                        } else {
                            onDone(KotlinBoolean(value: true), nil)
                        }
                    }
            },
            observeTasks: { [weak self] workspaceId, projectId, categoryId, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let activeRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId).collection("Kategoriler").document(categoryId).collection(self.AKTIF_GOREVLER)
                let completedRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId).collection("Kategoriler").document(categoryId).collection(self.TAMAMLANAN_GOREVLER)
                
                var activeList: [Shared.Task] = []
                var completedList: [Shared.Task] = []
                
                let activeListener = activeRef.addSnapshotListener { snapshot, error in
                    guard let documents = snapshot?.documents else { return }
                    activeList = documents.compactMap { self.docToTask(doc: $0) }
                    onUpdate(activeList + completedList)
                }
                
                let completedListener = completedRef.addSnapshotListener { snapshot, error in
                    guard let documents = snapshot?.documents else { return }
                    completedList = documents.compactMap { self.docToTask(doc: $0) }
                    onUpdate(activeList + completedList)
                }
                
                return {
                    activeListener.remove()
                    completedListener.remove()
                    return Shared.KotlinUnit()
                }
            },
            observeAllTasks: { [weak self] workspaceId, onUpdate in
                guard let self = self else { return }
                
                self.stopAllTasks?()
                var projectListeners: [String: ListenerRegistration] = [:]
                var taskListeners: [String: ListenerRegistration] = [:]
                
                var tasksMap: [String: [Shared.Task]] = [:]
                
                func triggerUpdate() {
                    let allTasks = tasksMap.values.flatMap { $0 }.sorted { $0.createdAt > $1.createdAt }
                    onUpdate(allTasks)
                }
                
                let projectsListener = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).addSnapshotListener { snapshot, error in
                        guard let docs = snapshot?.documents else { return }
                        let currentProjectIds = Set(docs.map { $0.documentID })
                        
                        for projId in Array(projectListeners.keys) {
                            if !currentProjectIds.contains(projId) {
                                projectListeners.removeValue(forKey: projId)?.remove()
                                for taskKey in Array(taskListeners.keys) where taskKey.hasPrefix("\(projId)/") {
                                    taskListeners.removeValue(forKey: taskKey)?.remove()
                                    tasksMap.removeValue(forKey: taskKey)
                                }
                            }
                        }
                        
                        for doc in docs {
                            let projId = doc.documentID
                            if projectListeners[projId] == nil {
                                let projRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                                    .collection(self.GOREV_KATEGORILERI).document(projId)
                                    
                                let pListener = projRef.collection("Kategoriler").addSnapshotListener { catSnap, _ in
                                    guard let catDocs = catSnap?.documents else { return }
                                    let currentCatIds = Set(catDocs.map { $0.documentID })
                                    
                                    let catPrefix = "\(projId)/"
                                    for key in Array(taskListeners.keys) where key.hasPrefix(catPrefix) {
                                        let categoryID = key.split(separator: "/")[1]
                                        if !currentCatIds.contains(String(categoryID)) {
                                            taskListeners.removeValue(forKey: key)?.remove()
                                            tasksMap.removeValue(forKey: key)
                                        }
                                    }
                                    triggerUpdate()

                                    for catDoc in catDocs {
                                        let catId = catDoc.documentID
                                        
                                        let activeKey = "\(projId)/\(catId)/aktif"
                                        let compKey = "\(projId)/\(catId)/completed"
                                        
                                        let catRef = projRef.collection("Kategoriler").document(catId)
                                        
                                        if taskListeners[activeKey] == nil {
                                            taskListeners[activeKey] = catRef.collection(self.AKTIF_GOREVLER).addSnapshotListener { taskSnap, _ in
                                                tasksMap[activeKey] = (taskSnap?.documents ?? []).compactMap { self.docToTask(doc: $0) }
                                                triggerUpdate()
                                            }
                                        }
                                        if taskListeners[compKey] == nil {
                                            taskListeners[compKey] = catRef.collection(self.TAMAMLANAN_GOREVLER).addSnapshotListener { taskSnap, _ in
                                                tasksMap[compKey] = (taskSnap?.documents ?? []).compactMap { self.docToTask(doc: $0) }
                                                triggerUpdate()
                                            }
                                        }
                                    }
                                }
                                projectListeners[projId] = pListener
                            }
                        }
                        triggerUpdate()
                    }
                self.stopAllTasks = {
                    projectsListener.remove()
                    projectListeners.values.forEach { $0.remove() }
                    taskListeners.values.forEach { $0.remove() }
                    projectListeners.removeAll()
                    taskListeners.removeAll()
                }
            },
            saveTask: { [weak self] workspaceId, projectId, categoryId, task, onDone in
                guard let self = self else { return }
                
                let targetColl = task.status == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let sourceColl = task.status == "completed" ? self.AKTIF_GOREVLER : self.TAMAMLANAN_GOREVLER
                let refCat = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                let target = refCat.collection(targetColl)
                let docId = task.id.isEmpty ? target.document().documentID : task.id
                var data = self.taskToData(task)
                data["id"] = docId
                data["projectId"] = projectId
                data["categoryId"] = categoryId
                if task.id.isEmpty {
                    target.document(docId).setData(data) { error in
                        onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                    }
                    return
                }

                let batch = self.db.batch()
                batch.setData(data, forDocument: refCat.collection(targetColl).document(docId))
                batch.deleteDocument(refCat.collection(sourceColl).document(docId))
                
                batch.commit { err in
                    if let err = err {
                        onDone(KotlinBoolean(value: false), err.localizedDescription)
                    } else {
                        self.migrateTaskMessages(refCat: refCat, sourceColl: sourceColl, targetColl: targetColl, taskId: docId)
                        onDone(KotlinBoolean(value: true), nil)
                    }
                }
            },
            deleteTask: { [weak self] workspace, project, category, task, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.GOREV_KATEGORILERI).document(project)
                    .collection("Kategoriler").document(category)
                self.performTaskWrite(onDone) {
                    for collection in [self.AKTIF_GOREVLER, self.TAMAMLANAN_GOREVLER] {
                        let taskSnapshot = try await ref.collection(collection).document(task).getDocument()
                        if taskSnapshot.exists { try await self.deleteTaskTree(taskSnapshot) }
                    }
                }
            },
            uploadEvidencePhoto: { workspace, _, project, category, task, _, localPath, subfolder, onDone in
                self.uploadTaskPhoto(localPath, to: "\(self.SANTIYELER)/\(workspace)/GörevKanıtı/\(subfolder)/\(project)/\(category)/\(task).jpg") {
                    _ = onDone($0, $1)
                }
            },
            deleteEvidencePhoto: { workspace, project, category, task, subfolder, onDone in
                let base = Storage.storage().reference().child("\(self.SANTIYELER)/\(workspace)/GörevKanıtı")
                let paths = ["\(subfolder)/\(project)/\(category)/\(task).jpg", "\(category)/\(task).jpg"]
                self.deleteStorageFiles(paths.map { base.child($0) }) { error in
                    _ = onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            observeProgressUpdates: { [weak self] workspaceId, projectId, categoryId, taskId, taskStatus, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let current = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let previous = taskStatus == "completed" ? self.AKTIF_GOREVLER : self.TAMAMLANAN_GOREVLER
                let category = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                var history: [String: [Shared.ProgressUpdate]] = [:]
                let listeners = [previous, current].map { collection in
                    category.collection(collection).document(taskId).collection(self.MESAJLAR)
                        .addSnapshotListener { snapshot, error in
                            if let error = error {
                                NSLog("Task conversation listener failed: %@", error.localizedDescription)
                                return
                            }
                            guard let documents = snapshot?.documents else { return }
                            history[collection] = documents.compactMap { self.docToProgressUpdate(doc: $0) }
                            var messages: [String: Shared.ProgressUpdate] = [:]
                            for message in (history[previous] ?? []) + (history[current] ?? []) {
                                messages[message.id] = message
                            }
                            onUpdate(messages.values.sorted {
                                ($0.timestamp, $0.id) < ($1.timestamp, $1.id)
                            })
                        }
                }
                return {
                    listeners.forEach { $0.remove() }
                    return Shared.KotlinUnit()
                }
            },
            addProgressUpdate: { [weak self] workspaceId, projectId, categoryId, taskId, taskStatus, update, senderRole, onDone in
                guard let self = self else { return }
                let coll = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let data: [String: Any] = [
                    "authorEmail": update.authorEmail,
                    "authorName": update.authorName,
                    "text": update.text,
                    "photoUrl": update.photoUrl,
                    "timestamp": update.timestamp,
                    "stamp": update.stamp
                ]
                
                let refCat = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                
                let taskRef = refCat.collection(coll).document(taskId)
                let batch = self.db.batch()
                batch.setData(data, forDocument: taskRef.collection(self.MESAJLAR).document(update.id))
                batch.updateData([
                    "lastMessageAt": update.timestamp,
                    "lastMessageByEmail": update.authorEmail,
                    "lastMessageByName": update.authorName,
                    "lastMessageByRole": senderRole,
                    "conversationEmails": FieldValue.arrayUnion([update.authorEmail.lowercased()])
                ], forDocument: taskRef)
                batch.commit { error in
                    onDone(KotlinBoolean(value: error == nil), error?.localizedDescription)
                }
            },
            newMessageId: { [weak self] workspaceId, projectId, categoryId, taskId, taskStatus in
                guard let self = self else { return UUID().uuidString }
                let collection = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                return self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                    .collection(collection).document(taskId).collection(self.MESAJLAR).document().documentID
            },
            clearTaskConversation: { [weak self] workspace, project, category, task, status, onDone in
                guard let self = self else { return }
                let categoryRef = self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.GOREV_KATEGORILERI).document(project)
                    .collection("Kategoriler").document(category)
                self.performTaskWrite(onDone) {
                    for collection in [self.AKTIF_GOREVLER, self.TAMAMLANAN_GOREVLER] {
                        try await self.deleteMessages(from: categoryRef.collection(collection).document(task))
                    }
                }
            },
            uploadProgressPhoto: { workspace, _, project, category, task, _, message, localPath, onDone in
                self.uploadTaskPhoto(localPath, to: "\(self.SANTIYELER)/\(workspace)/GörevKanıtı/ilerlemeler/\(project)/\(category)/\(task)/\(message).jpg") {
                    _ = onDone($0, $1)
                }
            },
            unassignUserFromActiveTasks: { [weak self] workspace, email, onDone in
                guard let self = self else { return }
                _Concurrency.Task { @MainActor in
                    var count: Int32 = 0
                    do {
                        let projects = try await self.db.collection(self.SANTIYELER).document(workspace)
                            .collection(self.GOREV_KATEGORILERI).getDocuments()
                        let key = email.lowercased()
                        for project in projects.documents {
                            let categories = try await project.reference.collection("Kategoriler").getDocuments()
                            for category in categories.documents {
                                let tasks = try await category.reference.collection(self.AKTIF_GOREVLER).getDocuments()
                                for task in tasks.documents {
                                    let data = task.data()
                                    let primary = data["assigneeEmail"] as? String ?? ""
                                    let old = data["assignees"] as? [[String: Any]] ?? []
                                    let remaining = old.filter { ($0["email"] as? String)?.lowercased() != key }
                                    let removePrimary = primary.lowercased() == key
                                    guard removePrimary || remaining.count != old.count else { continue }
                                    var fields: [String: Any] = [
                                        "assignees": remaining,
                                        "activeAssigneeEmails": remaining.filter { $0["isActive"] as? Bool ?? true }
                                            .compactMap { $0["email"] as? String }
                                    ]
                                    if removePrimary {
                                        fields["assigneeEmail"] = ""
                                        fields["assigneeName"] = ""
                                    }
                                    if (removePrimary || primary.isEmpty) && remaining.isEmpty {
                                        fields["status"] = "pending"
                                    }
                                    try await task.reference.updateData(fields)
                                    count += 1
                                }
                            }
                        }
                        _ = onDone(KotlinInt(value: count), nil)
                    } catch {
                        _ = onDone(KotlinInt(value: count), error.localizedDescription)
                    }
                }
            },
            taskErrors: [:],
            messageErrors: [:],
            updateTask: { [weak self] workspace, project, category, original, updated, onDone in
                guard let self = self else { return }
                let collection = original.status == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let ref = self.db.collection(self.SANTIYELER).document(workspace)
                    .collection(self.GOREV_KATEGORILERI).document(project)
                    .collection("Kategoriler").document(category)
                self.updateTask(in: ref, source: collection, original: original, updated: updated) {
                    _ = onDone(KotlinBoolean(value: $0), $1)
                }
            },
            stopObservingAllTasks: { [weak self] in
                self?.stopAllTasks?()
                self?.stopAllTasks = nil
            }
        )
    }
    
    private func uploadTaskPhoto(_ path: String, to destination: String, completion: @escaping (String?, String?) -> Void) {
        let local = URL(string: path).flatMap { $0.isFileURL ? $0 : nil } ?? URL(fileURLWithPath: path)
        guard FileManager.default.fileExists(atPath: local.path) else {
            completion(nil, "Fotoğraf dosyası bulunamadı.")
            return
        }
        let reference = Storage.storage().reference().child(destination)
        let metadata = StorageMetadata()
        metadata.contentType = "image/jpeg"
        metadata.customMetadata = ["uploadedBy": Auth.auth().currentUser?.email?.lowercased() ?? ""]
        reference.putFile(from: local, metadata: metadata) { _, error in
            if let error = error { completion(nil, error.localizedDescription); return }
            reference.downloadURL { url, error in completion(url?.absoluteString, error?.localizedDescription) }
        }
    }

    private func deleteStorageFiles(_ files: [StorageReference], completion: @escaping (Error?) -> Void) {
        guard let file = files.first else { completion(nil); return }
        file.delete { error in
            if let error = error, (error as NSError).code != StorageErrorCode.objectNotFound.rawValue {
                completion(error)
                return
            }
            self.deleteStorageFiles(Array(files.dropFirst()), completion: completion)
        }
    }

    private func updateTask(
        in category: DocumentReference, source: String, original: Shared.Task, updated: Shared.Task,
        completion: @escaping (Bool, String?) -> Void
    ) {
        var fields = Shared.TaskFieldsKt.changedTaskFields(original: original, updated: updated)
        guard !fields.isEmpty else { completion(true, nil); return }
        fields["updatedBy"] = Auth.auth().currentUser?.email?.lowercased() ?? ""
        let previous = category.collection(source).document(original.id)
        let target = updated.status == "completed" ? TAMAMLANAN_GOREVLER : AKTIF_GOREVLER
        if source == target {
            let update = {
                previous.updateData(fields) { error in completion(error == nil, error?.localizedDescription) }
            }
            guard fields["assignees"] != nil || fields["currentValue"] != nil else { update(); return }
            db.runTransaction({ transaction, errorPointer in
                do {
                    let snapshot = try transaction.getDocument(previous)
                    guard let server = self.docToTask(doc: snapshot) else {
                        throw NSError(domain: "Firestore", code: 404, userInfo: [NSLocalizedDescriptionKey: "Görev bulunamadı."])
                    }
                    let merged = Shared.TaskFieldsKt.mergeContribution(server: server, original: original, updated: updated)
                    var changes = fields
                    changes["assignees"] = Shared.TaskFieldsKt.assigneeMaps(assignees: merged.assignees)
                    changes["activeAssigneeEmails"] = merged.assignees.filter { $0.isActive }.map { $0.email }
                    changes["currentValue"] = merged.currentValue
                    changes["status"] = merged.status
                    transaction.updateData(changes, forDocument: previous)
                    return nil
                } catch {
                    errorPointer?.pointee = error as NSError
                    return nil
                }
            }) { _, error in
                completion(error == nil, error?.localizedDescription)
            }
            return
        }
        let destination = category.collection(target).document(original.id)
        _Concurrency.Task { @MainActor in
            let actor = Auth.auth().currentUser?.email?.lowercased() ?? ""
            var moved = false
            do {
                _ = try await self.db.runTransaction { transaction, errorPointer in
                    do {
                        guard let data = try transaction.getDocument(previous).data() else { throw self.taskMoveError("Görev bulunamadı.") }
                        let started = (data["moveStartedAt"] as? Timestamp)?.dateValue() ?? .distantPast
                        guard (data["moveTarget"] as? String ?? "").isEmpty || data["moveOwner"] as? String == actor
                                || Date().timeIntervalSince(started) > 300 else { throw self.taskMoveError("Görev başka bir aktarımda. Biraz sonra tekrar deneyin.") }
                        transaction.updateData(["moveTarget": target, "moveOwner": actor, "moveStartedAt": FieldValue.serverTimestamp()], forDocument: previous)
                        return nil
                    } catch { errorPointer?.pointee = error as NSError; return nil }
                }
                let messages = try await previous.collection(self.MESAJLAR).getDocuments().documents
                for start in stride(from: 0, to: messages.count, by: 8) {
                    let batch = self.db.batch()
                    for message in messages[start..<min(start + 8, messages.count)] {
                        var copy = message.data()
                        copy["_movedFrom"] = source
                        batch.setData(copy, forDocument: destination.collection(self.MESAJLAR).document(message.documentID))
                    }
                    try await batch.commit()
                }
                _ = try await self.db.runTransaction { transaction, errorPointer in
                    do {
                        guard var data = try transaction.getDocument(previous).data(), data["moveOwner"] as? String == actor,
                              data["moveTarget"] as? String == target else { throw self.taskMoveError("Görevin aktarım durumu değişti. Tekrar deneyin.") }
                        ["moveTarget", "moveOwner", "moveStartedAt"].forEach { data.removeValue(forKey: $0) }
                        fields.forEach { data[$0.key] = $0.value }
                        transaction.setData(data, forDocument: destination)
                        transaction.deleteDocument(previous)
                        return nil
                    } catch { errorPointer?.pointee = error as NSError; return nil }
                }
                moved = true
                for start in stride(from: 0, to: messages.count, by: 8) {
                    let cleanup = self.db.batch()
                    messages[start..<min(start + 8, messages.count)].forEach { cleanup.deleteDocument($0.reference) }
                    try await cleanup.commit()
                }
                completion(true, nil)
            } catch {
                if !moved {
                    _ = try? await self.db.runTransaction { transaction, errorPointer in
                        do {
                            let data = try transaction.getDocument(previous).data()
                            if data?["moveOwner"] as? String == actor {
                                transaction.updateData(["moveTarget": "", "moveOwner": ""], forDocument: previous)
                            }
                            return nil
                        } catch { errorPointer?.pointee = error as NSError; return nil }
                    }
                }
                completion(false, moved ? "Görev taşındı; eski mesaj kopyaları temizlenemedi. \(error.localizedDescription)" : error.localizedDescription)
            }
        }
    }

    private func taskMoveError(_ message: String) -> NSError {
        NSError(domain: "AstraG", code: 409, userInfo: [NSLocalizedDescriptionKey: message])
    }

    private static func milliseconds(_ value: Any?) -> Int64 {
        if let number = value as? NSNumber { return number.int64Value }
        if let timestamp = value as? Timestamp { return Int64(timestamp.dateValue().timeIntervalSince1970 * 1000) }
        return 0
    }

    // MARK: - Mappers
    private func docToUser(doc: DocumentSnapshot) -> Shared.User? {
        guard doc.exists, let data = doc.data() else { return nil }
        let email = data["email"] as? String ?? ""
        if email.isEmpty { return nil }
        
        let username = email.components(separatedBy: "@").first ?? ""
        let name = data["name"] as? String ?? ""
        let surname = data["surname"] as? String ?? ""
        let role = data["role"] as? String ?? ""
        let phone = data["phone"] as? String ?? ""
        let status = data["status"] as? String ?? ""
        let workspaceId = data["workspaceId"] as? String ?? ""
        let workspaceIds = data["workspaceIds"] as? String ?? ""
        let approvedWorkspaceIds = data["approvedWorkspaceIds"] as? String ?? ""
        let uid = data["uid"] as? String ?? ""
        let shortId = data["shortId"] as? String ?? ""
        
        let dateFormatter = DateFormatter()
        dateFormatter.locale = Locale(identifier: "tr_TR")
        dateFormatter.dateFormat = "dd.MM.yyyy HH:mm"
        func formattedDate(_ key: String) -> String {
            if let timestamp = data[key] as? Timestamp { return dateFormatter.string(from: timestamp.dateValue()) }
            return data[key] as? String ?? ""
        }
        let createdAt = formattedDate("createdAt")
        let approvedAt = formattedDate("approvedAt")
        
        let bannedWorkspaces = data["bannedWorkspaces"] as? [String: String] ?? [:]
        let workspaceJoinedAt = data["workspaceJoinedAt"] as? [String: NSNumber] ?? [:]
        let approvedByEmail = data["approvedByEmail"] as? [String: String] ?? [:]
        let pendingSinceMillis = data["pendingSinceMillis"] as? [String: NSNumber] ?? [:]
        
        return Shared.ModelHelpers_iosKt.createUserIos(
            username: username,
            email: email,
            name: name,
            surname: surname,
            role: role,
            phone: phone,
            hireDate: "",
            totalLeaveDays: 14,
            usedLeaveDays: 0,
            dailyWage: 0.0,
            profilePictureUrl: "",
            isActive: data["isActive"] as? Bool ?? true,
            workspaceId: workspaceId,
            workspaceStatus: status,
            workspaceIds: workspaceIds,
            approvedWorkspaceIds: approvedWorkspaceIds,
            uid: uid,
            shortId: shortId,
            createdAt: createdAt,
            approvedAt: approvedAt,
            bannedWorkspaces: bannedWorkspaces,
            workspaceJoinedAt: workspaceJoinedAt.mapValues { KotlinLong(value: $0.int64Value) },
            approvedByEmail: approvedByEmail,
            pendingSinceMillis: pendingSinceMillis.mapValues { KotlinLong(value: $0.int64Value) },
            isAdmin: data["isAdmin"] as? Bool ?? false,
            isPrimaryAdmin: data["isPrimaryAdmin"] as? Bool ?? false,
            primaryAdminSince: Self.milliseconds(data["primaryAdminSince"])
        )
    }
    
    private func userToData(_ user: Shared.User, isServerTimestamp: Bool = false) -> [String: Any] {
        var data: [String: Any] = [
            "adSoyad": "\(user.name) \(user.surname)".trimmingCharacters(in: .whitespacesAndNewlines),
            "uid": Auth.auth().currentUser?.uid ?? user.uid,
            "isAdmin": user.isAdmin,
            "isPrimaryAdmin": user.isPrimaryAdmin,
            "primaryAdminSince": user.primaryAdminSince,
            "shortId": user.shortId,
            "email": user.email,
            "name": user.name,
            "surname": user.surname,
            "role": user.role,
            "phone": user.phone,
            "status": user.workspaceStatus,
            "workspaceId": user.workspaceId,
            "workspaceIds": user.workspaceIds,
            "approvedWorkspaceIds": user.approvedWorkspaceIds,
            "bannedWorkspaces": user.bannedWorkspaces,
            "workspaceJoinedAt": user.workspaceJoinedAt.mapValues { ($0 as? KotlinLong)?.int64Value ?? 0 },
            "approvedByEmail": user.approvedByEmail,
            "pendingSinceMillis": user.pendingSinceMillis.mapValues { ($0 as? KotlinLong)?.int64Value ?? 0 }
        ]
        if isServerTimestamp {
            data["createdAt"] = FieldValue.serverTimestamp()
        } else {
            data["createdAt"] = user.createdAt
        }
        return data
    }
    
    private func docToWorkspace(doc: DocumentSnapshot) -> Shared.Workspace? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let name = data["name"] as? String ?? ""
        let inviteCode = data["inviteCode"] as? String ?? ""
        let creatorEmail = data["creatorEmail"] as? String ?? ""
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = (data["createdAt"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createWorkspaceIos(
            id: id,
            name: name,
            inviteCode: inviteCode,
            creatorEmail: creatorEmail,
            createdAt: createdAt,
            maintenanceActive: data["maintenanceActive"] as? Bool ?? false,
            maintenanceMessage: data["maintenanceMessage"] as? String ?? "",
            maintenanceUntil: Self.milliseconds(data["maintenanceUntil"])
        )
    }
    
    private func docToLeaveRequest(doc: DocumentSnapshot) -> Shared.LeaveRequest? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let workerName = data["workerName"] as? String ?? ""
        let workerEmail = data["workerEmail"] as? String ?? ""
        let role = data["role"] as? String ?? ""
        let startDate = data["startDate"] as? String ?? ""
        let endDate = data["endDate"] as? String ?? ""
        let reason = data["reason"] as? String ?? ""
        let status = data["status"] as? String ?? ""
        let leaveType = data["leaveType"] as? String ?? "Yıllık İzin"
        let totalDays = data["totalDays"] as? Int32 ?? 1
        let rejectionReason = data["rejectionReason"] as? String ?? ""
        let decidedBy = data["decidedBy"] as? String ?? ""
        let decidedByEmail = data["decidedByEmail"] as? String ?? ""
        let decidedByRole = data["decidedByRole"] as? String ?? ""
        let decidedAt = data["decidedAt"] as? Int64 ?? 0
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = (data["createdAt"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createLeaveRequestIos(
            id: id,
            workerName: workerName,
            workerEmail: workerEmail,
            role: role,
            startDate: startDate,
            endDate: endDate,
            reason: reason,
            status: status,
            leaveType: leaveType,
            totalDays: totalDays,
            rejectionReason: rejectionReason,
            decidedBy: decidedBy,
            decidedByEmail: decidedByEmail,
            decidedByRole: decidedByRole,
            decidedAt: decidedAt,
            createdAt: createdAt,
            employeeId: data["employeeId"] as? String ?? "",
            recordedByEmail: data["recordedByEmail"] as? String ?? "",
            recordedByName: data["recordedByName"] as? String ?? ""
        )
    }

    private func docToReceipt(doc: DocumentSnapshot) -> Shared.Receipt? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let category = data["category"] as? String ?? ""
        let date = data["date"] as? String ?? ""
        let amount = data["amount"] as? Double ?? 0.0
        let uploadedBy = data["uploadedBy"] as? String ?? ""
        let uploaderEmail = data["uploaderEmail"] as? String ?? ""
        let uploaderRole = data["uploaderRole"] as? String ?? ""
        let vendor = data["vendor"] as? String ?? ""
        let photoPath = data["photoPath"] as? String ?? ""
        let paid = data["paid"] as? Bool ?? false
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = (data["createdAt"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createReceiptIos(
            id: id,
            category: category,
            date: date,
            amount: amount,
            uploadedBy: uploadedBy,
            uploaderEmail: uploaderEmail,
            uploaderRole: uploaderRole,
            vendor: vendor,
            photoPath: photoPath,
            paid: paid,
            createdAt: createdAt,
            isPending: doc.metadata.hasPendingWrites,
            employeeId: data["employeeId"] as? String ?? "",
            employeeName: data["employeeName"] as? String ?? ""
        )
    }

    private func docToProject(doc: DocumentSnapshot) -> Shared.Project? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let name = data["name"] as? String ?? ""
        let order = (data["order"] as? NSNumber)?.int32Value ?? 0
        let ts = data["createdAt"] as? Timestamp
        let createdAt = (data["createdAt"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        return Shared.Project(id: id, name: name, order: order, createdAt: createdAt)
    }

    private func migrateTaskMessages(refCat: DocumentReference, sourceColl: String, targetColl: String, taskId: String) {
        if sourceColl == targetColl { return }
        let sourceMsgs = refCat.collection(sourceColl).document(taskId).collection(self.MESAJLAR)
        let targetTaskDoc = refCat.collection(targetColl).document(taskId)
        sourceMsgs.getDocuments { snap, _ in
            guard let docs = snap?.documents, !docs.isEmpty else { return }
            let batch = self.db.batch()
            for doc in docs {
                batch.setData(doc.data(), forDocument: targetTaskDoc.collection(self.MESAJLAR).document(doc.documentID))
                batch.deleteDocument(doc.reference)
            }
            batch.commit()
        }
    }

    private func performTaskWrite(
        _ callback: @escaping (KotlinBoolean, String?) -> KotlinUnit,
        operation: @escaping () async throws -> Void
    ) {
        _Concurrency.Task { @MainActor in
            do {
                try await operation()
                _ = callback(KotlinBoolean(value: true), nil)
            } catch {
                _ = callback(KotlinBoolean(value: false), error.localizedDescription)
            }
        }
    }

    private func deleteTaskCategory(_ reference: DocumentReference) async throws {
        for collection in [AKTIF_GOREVLER, TAMAMLANAN_GOREVLER] {
            let tasks = try await reference.collection(collection).getDocuments()
            for task in tasks.documents { try await deleteTaskTree(task) }
        }
        try await reference.delete()
    }

    private func deleteTaskTree(_ task: DocumentSnapshot) async throws {
        let segments = task.reference.path.split(separator: "/")
        if segments.count == 8 {
            let storage = Storage.storage().reference()
            let base = "\(SANTIYELER)/\(segments[1])/GörevKanıtı"
            for folder in ["sorunlar", "tamamlanan_görevler"] {
                try? await storage.child("\(base)/\(folder)/\(segments[3])/\(segments[5])/\(task.documentID).jpg").delete()
            }
        }
        await removeMedia(task.get("evidencePhotoUrl") as? String)
        try await deleteMessages(from: task.reference)
        try await task.reference.delete()
    }

    private func deleteMessages(from reference: DocumentReference) async throws {
        let messages = try await reference.collection(MESAJLAR).getDocuments().documents
        for message in messages { await removeMedia(message.get("photoUrl") as? String) }
        for start in stride(from: 0, to: messages.count, by: 450) {
            let batch = db.batch()
            for message in messages[start..<min(start + 450, messages.count)] {
                batch.deleteDocument(message.reference)
            }
            try await batch.commit()
        }
    }

    private func removeMedia(_ path: String?) async {
        guard let path = path, let url = URL(string: path),
              url.scheme == "gs" || url.host == "firebasestorage.googleapis.com" || url.host == "storage.googleapis.com" else { return }
        try? await Storage.storage().reference(forURL: path).delete()
    }

    private func docToTaskCategory(doc: DocumentSnapshot, projectId: String) -> Shared.TaskCategory? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let name = data["name"] as? String ?? ""
        let order = (data["order"] as? NSNumber)?.int32Value ?? 0
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = (data["createdAt"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createTaskCategoryIos(
            id: id,
            projectId: projectId,
            name: name,
            order: order,
            createdAt: createdAt
        )
    }

    private func docToTask(doc: DocumentSnapshot) -> Shared.Task? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let title = data["title"] as? String ?? ""
        let projectId = data["projectId"] as? String ?? ""
        let categoryId = data["categoryId"] as? String ?? ""
        let category = data["category"] as? String ?? ""
        let description = Shared.TaskDescriptionKt.taskDescriptionFromStorage(value: data["description"] as? String ?? "")
        let location = data["location"] as? String ?? ""
        let assigneeEmail = data["assigneeEmail"] as? String ?? ""
        let assigneeName = data["assigneeName"] as? String ?? ""
        let priority = data["priority"] as? String ?? "low"
        let status = data["status"] as? String ?? "pending"
        
        let deadline = data["deadline"] as? String ?? ""
        let startedAt = data["startedAt"] as? String ?? ""
        let completedAt = data["completedAt"] as? String ?? ""
        let progressPercent = data["progressPercent"] as? Int32 ?? 0
        let isNumerical = data["isNumerical"] as? Bool ?? false
        let targetValue = data["targetValue"] as? Double ?? 0.0
        let currentValue = data["currentValue"] as? Double ?? 0.0
        let unit = data["unit"] as? String ?? ""
        
        let note = data["note"] as? String ?? ""
        let blockedReason = data["blockedReason"] as? String ?? ""
        let evidencePhotoUrl = data["evidencePhotoUrl"] as? String ?? ""
        let creatorEmail = data["creatorEmail"] as? String ?? ""
        let creatorName = data["creatorName"] as? String ?? ""
        let creatorRole = data["creatorRole"] as? String ?? ""
        
        let resolvedByName = data["resolvedByName"] as? String ?? ""
        let resolvedByEmail = data["resolvedByEmail"] as? String ?? ""
        let resolvedAt = data["resolvedAt"] as? String ?? ""
        let revisionNote = data["revisionNote"] as? String ?? ""
        
        let lastMessageAt = data["lastMessageAt"] as? Int64 ?? 0
        let lastMessageByEmail = data["lastMessageByEmail"] as? String ?? ""
        let lastMessageByName = data["lastMessageByName"] as? String ?? ""
        let lastMessageByRole = data["lastMessageByRole"] as? String ?? ""
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = (data["createdAt"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        // Checklist mapping
        let checklistData = data["checklist"] as? [[String: Any]] ?? []
        let checklist = checklistData.compactMap { dict -> Shared.ChecklistItem? in
            guard let text = dict["text"] as? String else { return nil }
            let itemId = dict["id"] as? String ?? UUID().uuidString
            let isDone = dict["isDone"] as? Bool ?? false
            return Shared.ModelHelpers_iosKt.createChecklistItemIos(id: itemId, text: text, isDone: isDone)
        }
        
        // Assignees mapping
        let assigneesData = data["assignees"] as? [[String: Any]] ?? []
        let assignees = assigneesData.compactMap { dict -> Shared.TaskAssignee? in
            guard let email = dict["email"] as? String, let name = dict["name"] as? String else { return nil }
            let contributedValue = dict["contributedValue"] as? Double ?? 0.0
            let itemNote = dict["note"] as? String ?? ""
            let isActive = dict["isActive"] as? Bool ?? true
            return Shared.ModelHelpers_iosKt.createTaskAssigneeIos(email: email, name: name, contributedValue: contributedValue, note: itemNote, isActive: isActive)
        }
        
        return Shared.ModelHelpers_iosKt.createTaskIos(
            id: id,
            title: title,
            projectId: projectId,
            categoryId: categoryId,
            category: category,
            description: description,
            location: location,
            assigneeEmail: assigneeEmail,
            assigneeName: assigneeName,
            priority: priority,
            status: status,
            deadline: deadline,
            startedAt: startedAt,
            completedAt: completedAt,
            progressPercent: progressPercent,
            checklist: checklist,
            isNumerical: isNumerical,
            targetValue: targetValue,
            currentValue: currentValue,
            unit: unit,
            assignees: assignees,
            note: note,
            blockedReason: blockedReason,
            evidencePhotoUrl: evidencePhotoUrl,
            creatorEmail: creatorEmail,
            creatorName: creatorName,
            creatorRole: creatorRole,
            createdAt: createdAt,
            resolvedByName: resolvedByName,
            resolvedByEmail: resolvedByEmail,
            resolvedAt: resolvedAt,
            revisionNote: revisionNote,
            lastMessageAt: lastMessageAt,
            lastMessageByEmail: lastMessageByEmail,
            lastMessageByName: lastMessageByName,
            lastMessageByRole: lastMessageByRole,
            isPending: doc.metadata.hasPendingWrites,
            conversationEmails: data["conversationEmails"] as? [String] ?? []
        )
    }

    private func taskToData(_ task: Shared.Task) -> [String: Any] {
        var checklistData: [[String: Any]] = []
        for item in task.checklist {
            checklistData.append([
                "id": item.id,
                "text": item.text,
                "isDone": item.isDone
            ])
        }
        
        var assigneesData: [[String: Any]] = []
        for assignee in task.assignees {
            assigneesData.append([
                "email": assignee.email,
                "name": assignee.name,
                "contributedValue": assignee.contributedValue,
                "note": assignee.note,
                "isActive": assignee.isActive
            ])
        }
        
        return [
            "id": task.id,
            "title": task.title,
            "projectId": task.projectId,
            "categoryId": task.categoryId,
            "category": task.category,
            "description": task.description_,
            "location": task.location,
            "assigneeEmail": task.assigneeEmail,
            "assigneeName": task.assigneeName,
            "priority": task.priority,
            "status": task.status,
            "deadline": task.deadline,
            "startedAt": task.startedAt,
            "completedAt": task.completedAt,
            "progressPercent": task.progressPercent,
            "isNumerical": task.isNumerical,
            "targetValue": task.targetValue,
            "currentValue": task.currentValue,
            "unit": task.unit,
            "checklist": checklistData,
            "assignees": assigneesData,
            "note": task.note,
            "blockedReason": task.blockedReason,
            "evidencePhotoUrl": task.evidencePhotoUrl,
            "creatorEmail": task.creatorEmail,
            "creatorName": task.creatorName,
            "creatorRole": task.creatorRole,
            "createdAt": task.createdAt == 0 ? Int64(Date().timeIntervalSince1970 * 1000) : task.createdAt,
            "resolvedByName": task.resolvedByName,
            "resolvedByEmail": task.resolvedByEmail,
            "resolvedAt": task.resolvedAt,
            "revisionNote": task.revisionNote,
            "lastMessageAt": task.lastMessageAt,
            "lastMessageByEmail": task.lastMessageByEmail,
            "lastMessageByName": task.lastMessageByName,
            "lastMessageByRole": task.lastMessageByRole,
            "conversationEmails": task.conversationEmails,
            "activeAssigneeEmails": task.assignees.filter { $0.isActive }.map { $0.email },
            "updatedBy": Auth.auth().currentUser?.email?.lowercased() ?? ""
        ]
    }

    private func docToProgressUpdate(doc: DocumentSnapshot) -> Shared.ProgressUpdate? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let authorEmail = data["authorEmail"] as? String ?? ""
        let authorName = data["authorName"] as? String ?? ""
        let text = data["text"] as? String ?? ""
        let photoUrl = data["photoUrl"] as? String ?? ""
        let stamp = data["stamp"] as? String ?? ""
        
        let ts = data["timestamp"] as? Timestamp
        let timestamp = (data["timestamp"] as? NSNumber)?.int64Value
            ?? Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createProgressUpdateIos(
            id: id,
            authorEmail: authorEmail,
            authorName: authorName,
            text: text,
            photoUrl: photoUrl,
            timestamp: timestamp,
            stamp: stamp,
            isPending: false
        )
    }

    private func removeReceipt(
        workspace: String, id: String, category: String, month: String, removePhoto: Bool,
        completion: @escaping (Error?) -> Void
    ) {
        let receipt = receiptCollection(workspace: workspace, category: category, month: month).document(id)
        let mirror = db.collection(SANTIYELER).document(workspace).collection(BEKLEYEN_FISLER).document(id)
        let removeDocuments = {
            self.db.runTransaction({ transaction, errorPointer in
                do {
                    let currentMirror = try transaction.getDocument(mirror).data()
                    transaction.deleteDocument(receipt)
                    if currentMirror?["category"] as? String == category && currentMirror?["monthFolder"] as? String == month {
                        transaction.deleteDocument(mirror)
                    }
                    return nil
                } catch {
                    errorPointer?.pointee = error as NSError
                    return nil
                }
            }) { _, error in completion(error) }
        }
        if removePhoto {
            let path = receipt.path + ".jpg"
            deleteStorageFiles([Storage.storage().reference().child(path)]) { error in
                if let error = error { completion(error) } else { removeDocuments() }
            }
        } else {
            removeDocuments()
        }
    }

    private func receiptCollection(workspace: String, category: String, month: String) -> CollectionReference {
        db.collection(SANTIYELER).document(workspace).collection(FISLER)
            .document(category.isEmpty ? "diger" : category).collection(month)
    }

    private func receiptMonthFolder(dateStr: String) -> String {
        Shared.ReceiptPathsKt.receiptMonthFolder(date: dateStr)
    }

    private func candidateMonthFolders() -> [String] {
        var folders: [String] = []
        let calendar = Calendar.current
        var components = DateComponents()
        components.month = 2
        guard var date = calendar.date(byAdding: components, to: Date()) else { return [] }
        for _ in 0..<27 {
            let year = calendar.component(.year, from: date)
            let month = calendar.component(.month, from: date)
            folders.append(Shared.ReceiptPathsKt.receiptMonthFolder(year: Int32(year), month: Int32(month)))
            folders.append(String(format: "%02d_%04d", month, year))
            if let prevDate = calendar.date(byAdding: .month, value: -1, to: date) {
                date = prevDate
            }
        }
        return folders
    }
}
