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

    func initialize() {
        // Kotlin registry tarafına bağla
        Shared.IosRepositoryRegistry.shared.usersRepository = createUsersRepository()
        Shared.IosRepositoryRegistry.shared.workspaceRepository = createWorkspaceRepository()
        Shared.IosRepositoryRegistry.shared.leavesRepository = createLeavesRepository()
        Shared.IosRepositoryRegistry.shared.receiptsRepository = createReceiptsRepository()
        Shared.IosRepositoryRegistry.shared.tasksRepository = createTasksRepository()
        
        // Google Giriş köprüsünü bağla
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
            removeUserFromAllWorkspaces: { [weak self] email, onDone in
                guard let self = self else { return }
                let ref = self.db.collection(self.KULLANICILAR).document(email.lowercased())
                ref.updateData([
                    "workspaceId": "",
                    "status": "",
                    "workspaceIds": "",
                    "approvedWorkspaceIds": ""
                ]) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            bossExists: { [weak self] onResult in
                guard let self = self else { return }
                self.db.collection(self.KULLANICILAR).whereField("role", isEqualTo: "boss").getDocuments { snapshot, err in
                    if let docs = snapshot?.documents, !docs.isEmpty {
                        onResult(true)
                    } else {
                        onResult(false)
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
                    createdAt: Int64(Date().timeIntervalSince1970 * 1000),
                    isMigrating: false
                )
                let data: [String: Any] = [
                    "id": id,
                    "name": name,
                    "inviteCode": inviteCode,
                    "creatorEmail": creatorEmail,
                    "createdAt": FieldValue.serverTimestamp(),
                    "isMigrating": false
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
            }
        )
    }

    // MARK: - Receipts Repository
    private func createReceiptsRepository() -> Shared.ReceiptsRepository {
        return Shared.ReceiptsRepository(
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
            receiptErrors: [:]
        )
    }

    // MARK: - Tasks Repository
    private func createTasksRepository() -> Shared.TasksRepository {
        return Shared.TasksRepository(
            observeCategories: { [weak self] workspaceId, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let listener = self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.GOREV_KATEGORILERI)
                    .addSnapshotListener { snapshot, error in
                        guard let documents = snapshot?.documents else {
                            onUpdate([])
                            return
                        }
                        let categories = documents.compactMap { self.docToTaskCategory(doc: $0) }
                        onUpdate(categories)
                    }
                return {
                    listener.remove()
                    return Shared.KotlinUnit()
                }
            },
            addCategory: { [weak self] workspaceId, name, onDone in
                guard let self = self else { return }
                let id = "cat_\(Int.random(in: 100000...999999))"
                let data: [String: Any] = [
                    "id": id,
                    "name": name,
                    "order": 0,
                    "createdAt": FieldValue.serverTimestamp()
                ]
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.GOREV_KATEGORILERI).document(id).setData(data) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            deleteCategory: { [weak self] workspaceId, categoryId, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.GOREV_KATEGORILERI).document(categoryId).delete { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            renameCategory: { [weak self] workspaceId, categoryId, newName, onDone in
                guard let self = self else { return }
                self.db.collection(self.SANTIYELER).document(workspaceId).collection(self.GOREV_KATEGORILERI).document(categoryId)
                    .updateData(["name": newName]) { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
                        }
                    }
            },
            observeTasks: { [weak self] workspaceId, categoryId, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let activeRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId).collection(self.AKTIF_GOREVLER)
                let completedRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId).collection(self.TAMAMLANAN_GOREVLER)
                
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
            observeAllTasks: { workspaceId, onUpdate in
                onUpdate([])
            },
            saveTask: { [weak self] workspaceId, categoryId, task, onDone in
                guard let self = self else { return }
                let data = self.taskToData(task)
                let coll = task.status == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                
                self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId)
                    .collection(coll).document(task.id).setData(data) { err in
                        if let err = err {
                            onDone(false, err.localizedDescription)
                        } else {
                            onDone(true, nil)
                        }
                    }
            },
            deleteTask: { [weak self] workspaceId, categoryId, taskId, onDone in
                guard let self = self else { return }
                let batch = self.db.batch()
                let activeRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId).collection(self.AKTIF_GOREVLER).document(taskId)
                let completedRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId).collection(self.TAMAMLANAN_GOREVLER).document(taskId)
                
                batch.deleteDocument(activeRef)
                batch.deleteDocument(completedRef)
                
                batch.commit { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            uploadEvidencePhoto: { _, _, _, _, _, _, _, onDone in
                onDone("https://picsum.photos/200/300", nil)
            },
            deleteEvidencePhoto: { _, _, _, _, onDone in
                onDone(true, nil)
            },
            observeProgressUpdates: { [weak self] workspaceId, categoryId, taskId, taskStatus, onUpdate in
                guard let self = self else { return { Shared.KotlinUnit() } }
                let coll = taskStatus == "completed" ? self.TAMAMLANAN_GOREVLER : self.AKTIF_GOREVLER
                let listener = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId)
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
            addProgressUpdate: { [weak self] workspaceId, categoryId, taskId, taskStatus, update, senderRole, onDone in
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
                
                let msgRef = self.db.collection(self.SANTIYELER).document(workspaceId)
                    .collection(self.GOREV_KATEGORILERI).document(categoryId)
                    .collection(coll).document(taskId).collection(self.MESAJLAR).document(update.id)
                
                msgRef.setData(data) { err in
                    if let err = err {
                        onDone(false, err.localizedDescription)
                    } else {
                        onDone(true, nil)
                    }
                }
            },
            newMessageId: { _, _, _, _ in
                return "msg_\(Int.random(in: 100000...999999))"
            },
            clearTaskConversation: { [weak self] workspaceId, categoryId, taskId, taskStatus, onDone in
                onDone(true, nil)
            },
            uploadProgressPhoto: { _, _, _, _, _, _, _, onDone in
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
        let isMigrating = data["isMigrating"] as? Bool ?? false
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createWorkspaceIos(
            id: id,
            name: name,
            inviteCode: inviteCode,
            creatorEmail: creatorEmail,
            createdAt: createdAt,
            isMigrating: isMigrating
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

    private func docToTaskCategory(doc: DocumentSnapshot) -> Shared.TaskCategory? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let name = data["name"] as? String ?? ""
        let order = data["order"] as? Int32 ?? 0
        
        let ts = data["createdAt"] as? Timestamp
        let createdAt = Int64((ts?.dateValue().timeIntervalSince1970 ?? 0.0) * 1000)
        
        return Shared.ModelHelpers_iosKt.createTaskCategoryIos(
            id: id,
            name: name,
            order: order,
            createdAt: createdAt
        )
    }

    private func docToTask(doc: DocumentSnapshot) -> Shared.Task? {
        guard doc.exists, let data = doc.data() else { return nil }
        let id = data["id"] as? String ?? doc.documentID
        let title = data["title"] as? String ?? ""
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
}
