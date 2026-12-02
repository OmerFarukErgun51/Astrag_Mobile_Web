import Foundation
import FirebaseFirestore
import FirebaseAuth
import Shared

class FirebaseRepositories {
    static let shared = FirebaseRepositories()
    private let db = Firestore.firestore()
    
    // MARK: - Collection Names
    private let SANTIYELER = "Şantiyeler"
    private let KULLANICILAR = "Kullanıcılar"
    private let IZINLER = "İzinler"
    private let CANLI_AKIS = "CanlıAkış"
    private let GOREV_KATEGORILERI = "GörevKategorileri"
    private let AKTIF_GOREVLER = "Aktif"
    private let TAMAMLANAN_GOREVLER = "Tamamlanan"
    private let MESAJLAR = "Mesajlar"
    private let BEKLEYEN_FISLER = "BekleyenFişler"
    private let FISLER = "Fişler"
    private let ADMIN_AUDIT_LOG = "adminAuditLog"

    func initialize() {
        // Kotlin registry tarafına bağla
        Shared.IosRepositoryRegistry.shared.usersRepository = createUsersRepository()
        Shared.IosRepositoryRegistry.shared.workspaceRepository = createWorkspaceRepository()
        Shared.IosRepositoryRegistry.shared.leavesRepository = createLeavesRepository()
        Shared.IosRepositoryRegistry.shared.receiptsRepository = createReceiptsRepository()
        Shared.IosRepositoryRegistry.shared.tasksRepository = createTasksRepository()
        
        // Google Giriş köprüsünü bağla
        Shared.IosAuthRegistry.shared.signOut = {
            try? Auth.auth().signOut()
        }
        Shared.IosAuthRegistry.shared.currentEmail = {
            return Auth.auth().currentUser?.email
        }
        Shared.IosAuthRegistry.shared.signIn = { onResult in
            if let currentUser = Auth.auth().currentUser {
                let authUser = Shared.ModelHelpers_iosKt.createAuthUserIos(
                    uid: currentUser.uid,
                    email: currentUser.email ?? "",
                    displayName: currentUser.displayName ?? ""
                )
                onResult(authUser, nil)
            } else {
                let authUser = Shared.ModelHelpers_iosKt.createAuthUserIos(
                    uid: "mock_ios_uid",
                    email: "test@astrag.com",
                    displayName: "iOS Test Kullanıcısı"
                )
                onResult(authUser, nil)
            }
        }
    }
    
    // MARK: - Users Repository
    private func createUsersRepository() -> Shared.UsersRepository {
        return Shared.UsersRepository(
            saveUser: { [weak self] user, onDone in
                guard let self = self else { return }
                let data = self.userToData(user, isServerTimestamp: true)
                self.db.collection(self.KULLANICILAR).document(user.email.lowercased()).setData(data) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            observeUsers: { [weak self] workspaceId, onUsers in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.KULLANICILAR)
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
                self.db.collection(self.KULLANICILAR)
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
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            approveUser: { [weak self] email, role, approverEmail, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                ref.updateData([
                    "status": "approved",
                    "role": role,
                    "approvedByEmail": approverEmail
                ]) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            deleteUser: { [weak self] email, onDone in
                guard let self = self else { return }
                self.db.collection(self.KULLANICILAR).document(email.lowercased()).delete { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            getUser: { [weak self] email, onResult in
                guard let self = self else { return }
                self.db.collection(self.KULLANICILAR).document(email.lowercased()).getDocument { doc, err in
                    if let err = err {
                        onResult(nil, err.localizedDescription)
                    } else if let doc = doc, doc.exists {
                        onResult(self.docToUser(doc: doc), nil)
                    } else {
                        onResult(nil, nil)
                    }
                }
            },
            migrateUser: { [weak self] oldEmail, newUser, onDone in
                guard let self = self else { return }
                let data = self.userToData(newUser)
                let batch = self.db.batch()
                let oldRef = self.db.collection(self.KULLANICILAR).document(oldEmail.lowercased())
                let newRef = self.db.collection(self.KULLANICILAR).document(newUser.email.lowercased())
                batch.setData(data, forDocument: newRef)
                batch.deleteDocument(oldRef)
                batch.commit { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            updateUserWorkspace: { [weak self] email, workspaceId, status, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                ref.updateData([
                    "workspaceId": workspaceId,
                    "status": status
                ]) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            removeUserFromWorkspace: { [weak self] email, workspaceId, reason, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                var updates: [String: Any] = [
                    "workspaceId": "",
                    "status": ""
                ]
                if !reason.isEmpty {
                    updates["bannedWorkspaces.\(workspaceId)"] = reason
                }
                ref.updateData(updates) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            removeUserFromAllWorkspaces: { [weak self] email, reason, onDone in
                guard let self = self else { return }
                let SILINEN_CALISANLAR = "SilinenCalisanlar"
                
                func deleteGlobalRecord() {
                    self.db.collection(self.KULLANICILAR).document(email.lowercased()).delete { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
                        }
                    }
                }
                
                let reasonRef = self.db.collection(SILINEN_CALISANLAR).document(email.lowercased())
                let completion: (Error?) -> Void = { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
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
                        onDone(false, err.localizedDescription)
                        return
                    }
                    guard let doc = docSnapshot, doc.exists, let data = doc.data() else {
                        onDone(false, "Kullanıcı bulunamadı")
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
                            onDone(false, transactionErr.localizedDescription)
                        } else {
                            onDone(true, nil)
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
                    
                    var defaultAdminDoc: DocumentSnapshot? = nil
                    do {
                        defaultAdminDoc = try transaction.getDocument(self.db.collection(self.KULLANICILAR).document("omer.f.ergun51@gmail.com"))
                    } catch {}
                    
                    var primaryAdmin = "omer.f.ergun51@gmail.com"
                    if let defaultAdminDoc = defaultAdminDoc, defaultAdminDoc.exists, let defaultAdminData = defaultAdminDoc.data(), defaultAdminData["isAdmin"] as? Bool == true {
                        primaryAdmin = "omer.f.ergun51@gmail.com"
                    } else {
                        let settingsRef = self.db.collection("SistemAyarlari").document("bakimModu")
                        do {
                            let settingsDoc = try transaction.getDocument(settingsRef)
                            if settingsDoc.exists, let settingsData = settingsDoc.data(), let pri = settingsData["primaryAdminEmail"] as? String {
                                primaryAdmin = pri
                            }
                        } catch {}
                    }
                    
                    if !Shared.AdminPermissionsKt.canRevokeAdminOf(actorEmail: adminEmail, targetEmail: email, primaryAdminEmail: primaryAdmin) {
                        errorPointer?.pointee = NSError(domain: "Firestore", code: 403, userInfo: [NSLocalizedDescriptionKey: "Yalnızca birincil admin yetkileri yönetebilir ve kendi admin yetkiniz kapatılamaz"])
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
                        onDone(false, transactionErr.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            observeAuditLog: { [weak self] limit, onEntries in
                guard let self = self else { return }
                self.db.collection(self.ADMIN_AUDIT_LOG)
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
                self.db.collection("SistemAyarlari").document("bakimModu")
                    .addSnapshotListener { snapshot, error in
                        let active = snapshot?.data()?["aktif"] as? Bool ?? false
                        let message = snapshot?.data()?["mesaj"] as? String ?? ""
                        let primary = snapshot?.data()?["primaryAdminEmail"] as? String ?? "omer.f.ergun51@gmail.com"
                        onUpdate(KotlinBoolean(value: active), message, primary)
                    }
            },
            setMaintenanceMode: { [weak self] aktif, mesaj, adminEmail, onDone in
                guard let self = self else { return }
                let aktifBool = aktif.boolValue
                let data: [String: Any] = [
                    "aktif": aktifBool,
                    "mesaj": mesaj,
                    "updatedBy": adminEmail.lowercased(),
                    "updatedAt": FieldValue.serverTimestamp()
                ]
                self.db.collection("SistemAyarlari").document("bakimModu").setData(data) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                        return
                    }
                    let logRef = self.db.collection(self.ADMIN_AUDIT_LOG).document()
                    let logData: [String: Any] = [
                        "adminEmail": adminEmail.lowercased(),
                        "targetEmail": "system",
                        "action": aktifBool ? "maintenance_enable" : "maintenance_disable",
                        "oldValue": String(!aktifBool),
                        "newValue": String(aktifBool),
                        "timestamp": FieldValue.serverTimestamp()
                    ]
                    self.db.collection(self.ADMIN_AUDIT_LOG).document(logRef.documentID).setData(logData) { logErr in
                        onDone(true, nil)
                    }
                }
            },
            observeAnnouncements: { [weak self] onUpdate in
                guard let self = self else { return }
                self.db.collection("SistemDuyurulari")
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
                        onDone(false, transactionErr.localizedDescription)
                    } else {
                        onDone(true, nil)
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
                        onDone(false, transactionErr.localizedDescription)
                    } else {
                        onDone(true, nil)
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
                        onDone(false, transactionErr.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            }
        )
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
                    createdAt: Int64(Date().timeIntervalSince1970 * 1000)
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
                self.db.collection(self.SANTIYELER).whereField("inviteCode", isEqualTo: code).getDocuments { snapshot, err in
                    if let err = err {
                        onResult(nil, err.localizedDescription)
                    } else if let doc = snapshot?.documents.first {
                        onResult(self.docToWorkspace(doc: doc), nil)
                    } else {
                        onResult(nil, "Şantiye bulunamadı.")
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
                self.db.collection(self.SANTIYELER).addSnapshotListener { snapshot, error in
                    guard let documents = snapshot?.documents else {
                        onUpdate([])
                        return
                    }
                    onUpdate(documents.compactMap { self.docToWorkspace(doc: $0) })
                }
            },
            deleteWorkspace: { [weak self] id, name, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(id).delete { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, "")
                    }
                }
            },
            updateWorkspace: { [weak self] id, name, inviteCode, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(id).updateData([
                    "name": name,
                    "inviteCode": inviteCode
                ]) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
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
                    "workerEmail": leave.workerEmail,
                    "role": leave.role,
                    "startDate": leave.startDate,
                    "endDate": leave.endDate,
                    "reason": leave.reason,
                    "status": leave.status,
                    "leaveType": leave.leaveType,
                    "totalDays": leave.totalDays,
                    "rejectionReason": leave.rejectionReason,
                    "decidedBy": leave.decidedBy,
                    "decidedByEmail": leave.decidedByEmail,
                    "decidedByRole": leave.decidedByRole,
                    "decidedAt": leave.decidedAt,
                    "createdAt": leave.createdAt == 0 ? FieldValue.serverTimestamp() : leave.createdAt
                ]
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.IZINLER).document(leave.id).setData(data) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            observeLeaves: { [weak self] workspaceId, onLeaves in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.IZINLER)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onLeaves([])
                            return
                        }
                        onLeaves(documents.compactMap { self.docToLeaveRequest(doc: $0) })
                    }
            },
            deleteLeave: { [weak self] workspaceId, id, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.IZINLER).document(id).delete { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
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
            saveReceipt: { [weak self] workspaceId, workspaceName, receipt, onDone in
                guard let self = self else { return }
                let monthFolder = self.receiptMonthFolder(dateStr: receipt.date)
                let data: [String: Any] = [
                    "id": receipt.id,
                    "category": receipt.category,
                    "date": receipt.date,
                    "amount": receipt.amount,
                    "uploadedBy": receipt.uploadedBy,
                    "uploaderEmail": receipt.uploaderEmail,
                    "uploaderRole": receipt.uploaderRole,
                    "vendor": receipt.vendor,
                    "photoPath": receipt.photoPath,
                    "paid": receipt.paid,
                    "createdAt": receipt.createdAt == 0 ? FieldValue.serverTimestamp() : receipt.createdAt
                ]
                
                let batch = self.db.batch()
                let monthRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.FISLER).document(receipt.category.isEmpty ? "diger" : receipt.category)
                    .collection(monthFolder).document(receipt.id)
                
                batch.setData(data, forDocument: monthRef)
                
                let pendingRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.BEKLEYEN_FISLER).document(receipt.id)
                
                if !receipt.paid {
                    batch.setData(data, forDocument: pendingRef)
                } else {
                    batch.deleteDocument(pendingRef)
                }
                
                batch.commit { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            observeReceiptsForMonth: { [weak self] workspaceId, monthFolder, onReceipts in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.BEKLEYEN_FISLER)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onReceipts([])
                            return
                        }
                        onReceipts(documents.compactMap { self.docToReceipt(doc: $0) })
                    }
            },
            deleteReceipt: { [weak self] workspaceId, id, category, monthFolder, deleteStorage, onDone in
                guard let self = self else { return }
                let batch = self.db.batch()
                let monthRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.FISLER).document(category.isEmpty ? "diger" : category)
                    .collection(monthFolder).document(id)
                let pendingRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.BEKLEYEN_FISLER).document(id)
                
                batch.deleteDocument(monthRef)
                batch.deleteDocument(pendingRef)
                
                batch.commit { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            deleteReceiptsBulk: { [weak self] workspaceId, receiptsToDelete, onDone in
                guard let self = self else { return }
                if receiptsToDelete.isEmpty {
                    onDone(true, nil)
                    return
                }
                
                let chunkSize = 250
                var chunks: [[Shared.Receipt]] = []
                var currentChunk: [Shared.Receipt] = []
                for r in receiptsToDelete {
                    currentChunk.append(r)
                    if currentChunk.count == chunkSize {
                        chunks.append(currentChunk)
                        currentChunk = []
                    }
                }
                if !currentChunk.isEmpty {
                    chunks.append(currentChunk)
                }
                
                var remaining = chunks.count
                var anyFailure: String? = nil
                
                for chunk in chunks {
                    let batch = self.db.batch()
                    for r in chunk {
                        let monthFolder = self.receiptMonthFolder(dateStr: r.date)
                        let monthRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                            .collection(self.FISLER).document(r.category.isEmpty ? "diger" : r.category)
                            .collection(monthFolder).document(r.id)
                        let pendingRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                            .collection(self.BEKLEYEN_FISLER).document(r.id)
                        
                        batch.deleteDocument(monthRef)
                        batch.deleteDocument(pendingRef)
                    }
                    
                    batch.commit { err in
                        if let err = err {
                            anyFailure = err.localizedDescription
                        }
                        remaining -= 1
                        if remaining == 0 {
                            onDone(KotlinBoolean(value: anyFailure == nil), anyFailure)
                        }
                    }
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
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            observePendingReceipts: { [weak self] workspaceId, onReceipts in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.BEKLEYEN_FISLER)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onReceipts([])
                            return
                        }
                        onReceipts(documents.compactMap { self.docToReceipt(doc: $0) })
                    }
            },
            fetchReceiptsForWorkspacesMonth: { [weak self] workspaceIds, monthFolder, onResult in
                onResult([:])
            },
            fetchAllReceiptsAllTime: { [weak self] workspaceId, onResult in
                guard let self = self else { return }
                let months = self.candidateMonthFolders()
                let categories = ["fuel", "meal", "transport", "material"]
                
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
                let categories = ["fuel", "meal", "transport", "material"]
                
                var repaired = 0
                var pending = months.count * categories.count
                if pending == 0 {
                    onDone(0)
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
            receiptErrors: [:]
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
                let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
                let projId = cleanName.replacingOccurrences(of: "/", with: "-")
                let data: [String: Any] = [
                    "id": projId,
                    "name": cleanName,
                    "order": Int32(Date().timeIntervalSince1970),
                    "createdAt": FieldValue.serverTimestamp()
                ]
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projId).setData(data) { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
                        }
                    }
            },
            deleteProject: { [weak self] workspaceId, projectId, onDone in
                guard let self = self else { return }
                
                func deleteCategoryAndAllTasks(projectId: String, categoryId: String, completion: @escaping (Bool) -> Void) {
                    let catRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                        .collection(self.GOREV_KATEGORILERI).document(projectId)
                        .collection("Kategoriler").document(categoryId)
                        
                    catRef.collection(self.AKTIF_GOREVLER).getDocuments { activeSnap, _ in
                        catRef.collection(self.TAMAMLANAN_GOREVLER).getDocuments { completedSnap, _ in
                            let allTasks = (activeSnap?.documents ?? []) + (completedSnap?.documents ?? [])
                            let group = DispatchGroup()
                            
                            for taskDoc in allTasks {
                                group.enter()
                                taskDoc.reference.collection(self.MESAJLAR).getDocuments { msgSnap, _ in
                                    let msgGroup = DispatchGroup()
                                    for msgDoc in msgSnap?.documents ?? [] {
                                        msgGroup.enter()
                                        msgDoc.reference.delete { _ in msgGroup.leave() }
                                    }
                                    msgGroup.notify(queue: .main) {
                                        taskDoc.reference.delete { _ in group.leave() }
                                    }
                                }
                            }
                            
                            group.notify(queue: .main) {
                                catRef.delete { err in
                                    completion(err == nil)
                                }
                            }
                        }
                    }
                }
                
                let projRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    
                projRef.collection("Kategoriler").getDocuments { catsSnap, err in
                    guard let documents = catsSnap?.documents, !documents.isEmpty else {
                        projRef.delete { err in
                            if let err = err {
                                onDone(false, err.localizedDescription)
                            } else {
                                onDone(true, nil)
                            }
                        }
                        return
                    }
                    
                    let group = DispatchGroup()
                    var success = true
                    for doc in documents {
                        group.enter()
                        deleteCategoryAndAllTasks(projectId: projectId, categoryId: doc.documentID) { ok in
                            if !ok { success = false }
                            group.leave()
                        }
                    }
                    
                    group.notify(queue: .main) {
                        projRef.delete { err in
                            if let err = err {
                                onDone(false, err.localizedDescription)
                            } else {
                                onDone(KotlinBoolean(value: success), success ? nil : "Bazı kategoriler silinemedi")
                            }
                        }
                    }
                }
            },
            renameProject: { [weak self] workspaceId, projectId, newName, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .updateData(["name": newName.trimmingCharacters(in: .whitespacesAndNewlines)]) { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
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
                let id = "cat_\(Int.random(in: 100000...999999))"
                let data: [String: Any] = [
                    "id": id,
                    "name": name,
                    "order": 0,
                    "createdAt": FieldValue.serverTimestamp()
                ]
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(id).setData(data) { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
                        }
                    }
            },
            deleteCategory: { [weak self] workspaceId, projectId, categoryId, onDone in
                guard let self = self else { return }
                let catRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                
                catRef.collection(self.AKTIF_GOREVLER).getDocuments { activeSnap, _ in
                    catRef.collection(self.TAMAMLANAN_GOREVLER).getDocuments { completedSnap, _ in
                        let allTasks = (activeSnap?.documents ?? []) + (completedSnap?.documents ?? [])
                        let group = DispatchGroup()
                        
                        for taskDoc in allTasks {
                            group.enter()
                            taskDoc.reference.collection(self.MESAJLAR).getDocuments { msgSnap, _ in
                                let msgGroup = DispatchGroup()
                                for msgDoc in msgSnap?.documents ?? [] {
                                    msgGroup.enter()
                                    msgDoc.reference.delete { _ in msgGroup.leave() }
                                }
                                msgGroup.notify(queue: .main) {
                                    taskDoc.reference.delete { _ in group.leave() }
                                }
                            }
                        }
                        
                        group.notify(queue: .main) {
                            catRef.delete { err in
                                if let err = err {
                                    onDone(false, err.localizedDescription)
                                } else {
                                    onDone(true, nil)
                                }
                            }
                        }
                    }
                }
            },
            renameCategory: { [weak self] workspaceId, projectId, categoryId, newName, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                    .updateData(["name": newName]) { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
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
                
                var projectListeners: [String: ListenerRegistration] = [:]
                var categoryListeners: [String: ListenerRegistration] = [:]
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
                        
                        for projId in projectListeners.keys {
                            if !currentProjectIds.contains(projId) {
                                projectListeners.removeValue(forKey: projId)?.remove()
                                for catKey in categoryListeners.keys where catKey.hasPrefix("\(projId)/") {
                                    categoryListeners.removeValue(forKey: catKey)?.remove()
                                }
                                for taskKey in taskListeners.keys where taskKey.hasPrefix("\(projId)/") {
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
                                    for catKey in categoryListeners.keys where catKey.hasPrefix(catPrefix) {
                                        let catId = String(catKey.dropFirst(catPrefix.count))
                                        if !currentCatIds.contains(catId) {
                                            categoryListeners.removeValue(forKey: catKey)?.remove()
                                            
                                            let activeKey = "\(projId)/\(catId)/aktif"
                                            let compKey = "\(projId)/\(catId)/completed"
                                            taskListeners.removeValue(forKey: activeKey)?.remove()
                                            taskListeners.removeValue(forKey: compKey)?.remove()
                                            tasksMap.removeValue(forKey: activeKey)
                                            tasksMap.removeValue(forKey: compKey)
                                        }
                                    }
                                    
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
            },
            saveTask: { [weak self] workspaceId, projectId, categoryId, task, onDone in
                guard let self = self else { return }
                
                let docId = task.id.isEmpty ? (task.title.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "/", with: "-").isEmpty ? "gorev_\(Int64(Date().timeIntervalSince1970 * 1000))" : task.title.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "/", with: "-")) : task.id
                
                var data = self.taskToData(task)
                data["id"] = docId
                data["projectId"] = projectId
                data["categoryId"] = categoryId
                
                let targetColl = task.status == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let sourceColl = task.status == "completed" ? self.AKTIF_GOREVLER : self.TAMAMLANAN_GOREVLER
                
                let refCat = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                
                let batch = self.db.batch()
                batch.setData(data, forDocument: refCat.collection(targetColl).document(docId))
                batch.deleteDocument(refCat.collection(sourceColl).document(docId))
                
                batch.commit { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        self.migrateTaskMessages(refCat: refCat, sourceColl: sourceColl, targetColl: targetColl, taskId: docId)
                        onDone(true, nil)
                    }
                }
            },
            deleteTask: { [weak self] workspaceId, projectId, categoryId, taskId, onDone in
                guard let self = self else { return }
                
                let refCat = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                
                let batch = self.db.batch()
                batch.deleteDocument(refCat.collection(self.AKTIF_GOREVLER).document(taskId))
                batch.deleteDocument(refCat.collection(self.TAMAMLANAN_GOREVLER).document(taskId))
                
                batch.commit { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        self.deleteTaskMessages(refCat: refCat, coll: self.AKTIF_GOREVLER, taskId: taskId)
                        self.deleteTaskMessages(refCat: refCat, coll: self.TAMAMLANAN_GOREVLER, taskId: taskId)
                        onDone(true, nil)
                    }
                }
            },
            uploadEvidencePhoto: { _, _, _, _, _, _, _, _, onDone in
                onDone("https://picsum.photos/200/300", nil)
            },
            deleteEvidencePhoto: { _, _, _, _, _, onDone in
                onDone(true, nil)
            },
            observeProgressUpdates: { [weak self] workspaceId, projectId, categoryId, taskId, taskStatus, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let coll = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let listener = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                    .collection(coll).document(taskId).collection(self.MESAJLAR)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUpdate([])
                            return
                        }
                        onUpdate(documents.compactMap { self.docToProgressUpdate(doc: $0) })
                    }
                return {
                    listener.remove()
                    return Shared.KotlinUnit()
                }
            },
            addProgressUpdate: { [weak self] workspaceId, projectId, categoryId, taskId, taskStatus, update, senderRole, onDone in
                guard let self = self else { return }
                let coll = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let data: [String: Any] = [
                    "id": update.id,
                    "authorEmail": update.authorEmail,
                    "authorName": update.authorName,
                    "text": update.text,
                    "photoUrl": update.photoUrl,
                    "timestamp": FieldValue.serverTimestamp(),
                    "stamp": update.stamp
                ]
                
                let refCat = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                
                let msgRef = refCat.collection(coll).document(taskId).collection(self.MESAJLAR).document(update.id)
                
                msgRef.setData(data) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        // Update last message fields on the task document
                        refCat.collection(coll).document(taskId).updateData([
                            "lastMessageAt": update.timestamp,
                            "lastMessageByEmail": update.authorEmail,
                            "lastMessageByName": update.authorName,
                            "lastMessageByRole": senderRole
                        ])
                        onDone(true, nil)
                    }
                }
            },
            newMessageId: { _, _, _, _, _ in
                return "msg_\(Int.random(in: 100000...999999))"
            },
            clearTaskConversation: { [weak self] workspaceId, projectId, categoryId, taskId, taskStatus, onDone in
                guard let self = self else { return }
                let coll = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let msgsRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(projectId)
                    .collection("Kategoriler").document(categoryId)
                    .collection(coll).document(taskId).collection(self.MESAJLAR)
                
                msgsRef.getDocuments { snap, err in
                    guard let docs = snap?.documents, !docs.isEmpty else {
                        onDone(true, nil)
                        return
                    }
                    let batch = self.db.batch()
                    for doc in docs {
                        batch.deleteDocument(doc.reference)
                    }
                    batch.commit { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
                        }
                    }
                }
            },
            uploadProgressPhoto: { _, _, _, _, _, _, _, _, onDone in
                onDone("https://picsum.photos/200/300", nil)
            },
            unassignUserFromActiveTasks: { _, _, onDone in
                onDone(0, nil)
            },
            taskErrors: [:],
            messageErrors: [:]
        )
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
        
        let createdAt = data["createdAt"] as? String ?? ""
        let approvedAt = data["approvedAt"] as? String ?? ""
        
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
            isActive: true,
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
            pendingSinceMillis: pendingSinceMillis.mapValues { KotlinLong(value: $0.int64Value) }
        )
    }
    
    private func userToData(_ user: Shared.User, isServerTimestamp: Bool = false) -> [String: Any] {
        var data: [String: Any] = [
            "adSoyad": "\(user.name) \(user.surname)".trimmingCharacters(in: .whitespacesAndNewlines),
            "uid": user.uid,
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
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createWorkspaceIos(
            id: id,
            name: name,
            inviteCode: inviteCode,
            creatorEmail: creatorEmail,
            createdAt: createdAt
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
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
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
            createdAt: createdAt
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
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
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
            isPending: false
        )
    }

    private func docToProject(doc: DocumentSnapshot) -> Shared.Project? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let name = data["name"] as? String ?? ""
        let order = data["order"] as? Int32 ?? 0
        let ts = data["createdAt"] as? Timestamp
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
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

    private func deleteTaskMessages(refCat: DocumentReference, coll: String, taskId: String) {
        let msgsRef = refCat.collection(coll).document(taskId).collection(self.MESAJLAR)
        msgsRef.getDocuments { snap, _ in
            guard let docs = snap?.documents, !docs.isEmpty else { return }
            let batch = self.db.batch()
            for doc in docs {
                batch.deleteDocument(doc.reference)
            }
            batch.commit()
        }
    }

    private func docToTaskCategory(doc: DocumentSnapshot, projectId: String) -> Shared.TaskCategory? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let name = data["name"] as? String ?? ""
        let order = data["order"] as? Int32 ?? 0
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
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
        let description = data["description"] as? String ?? ""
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
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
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
            isPending: false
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
            "description": task.description,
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
            "createdAt": task.createdAt == 0 ? FieldValue.serverTimestamp() : task.createdAt,
            "resolvedByName": task.resolvedByName,
            "resolvedByEmail": task.resolvedByEmail,
            "resolvedAt": task.resolvedAt,
            "revisionNote": task.revisionNote,
            "lastMessageAt": task.lastMessageAt,
            "lastMessageByEmail": task.lastMessageByEmail,
            "lastMessageByName": task.lastMessageByName,
            "lastMessageByRole": task.lastMessageByRole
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
        let timestamp = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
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

    private func receiptMonthFolder(dateStr: String) -> String {
        let parts = dateStr.components(separatedBy: ".")
        if parts.count == 3 {
            return "\(parts[1])_\(parts[2])"
        }
        return "unknown"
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
            let folder = String(format: "%02d_%04d", month, year)
            folders.append(folder)
            if let prevDate = calendar.date(byAdding: .month, value: -1, to: date) {
                date = prevDate
            }
        }
        return folders
    }
}
