import FirebaseAuth
import FirebaseFirestore
import FirebaseStorage
import QuickLook
import Shared
import UIKit
import UniformTypeIdentifiers

final class IosPersonnel {
    private let db = Firestore.firestore()
    private let storage = Storage.storage()
    private var personnel: CollectionReference { db.collection("Personeller") }
    private var actor: String { Auth.auth().currentUser?.email?.lowercased() ?? "" }

    static func install() {
        let repository = IosPersonnel()
        IosRepositoryRegistry.shared.personnelRepository = repository.makeRepository()
        IosPersonnelPdfPicker.shared.pick = { selected, failure in
            PersonnelPdfPresenter.shared.pick(
                selected: { _ = selected($0) }, failed: { _ = failure($0) }
            )
        }
        IosPersonnelPdfPicker.shared.discard = { PersonnelPdfPresenter.shared.discard($0) }
    }

    private func makeRepository() -> PersonnelRepository {
        PersonnelRepository(
            observeEmployees: { user, result, failure in
                let scopes = PersonnelPermissionsKt.personnelWorkspaceIds(user: user)
                let roles = ["boss", "manager", "hr", "engineer", "foreman"]
                guard roles.contains(user.role), user.role == "boss" || !scopes.isEmpty else {
                    _ = result([])
                    return { KotlinUnit() }
                }
                let queries: [Query] = user.role == "boss" ? [self.personnel] : scopes.flatMap { workspace in
                    [self.personnel.whereField("workspaceId", isEqualTo: workspace),
                     self.personnel.whereField("workspaceIds", arrayContains: workspace)]
                }
                var byQuery: [Int: [Employee]] = [:]
                var cancelled = false
                let listeners = queries.enumerated().map { index, base in
                    let query = user.role == "foreman" ? base.whereField("foremanEmail", isEqualTo: user.email.lowercased()) : base
                    return query.addSnapshotListener { snapshot, error in
                        guard !cancelled else { return }
                        byQuery[index] = snapshot?.documents.map(self.employee) ?? []
                        var seen: Set<String> = []
                        let employees = byQuery.values.flatMap { $0 }.filter { seen.insert($0.id).inserted }
                        _ = result(employees.sorted { $0.fullName.localizedCaseInsensitiveCompare($1.fullName) == .orderedAscending })
                        if let error = error { _ = failure(error.localizedDescription) }
                    }
                }
                return {
                    cancelled = true
                    listeners.forEach { $0.remove() }
                    return KotlinUnit()
                }
            },
            saveEmployee: { employee, done in
                self.save(employee) { _ = done(KotlinBoolean(value: $0 == nil), $0?.localizedDescription) }
            },
            observeHistory: { id, result, failure in
                let listener = self.personnel.document(id).collection("Gecmis")
                    .order(by: "createdAt", descending: true).limit(to: 100)
                    .addSnapshotListener { snapshot, error in
                        _ = result(snapshot?.documents.map(self.history) ?? [])
                        if let error = error { _ = failure(error.localizedDescription) }
                    }
                return { listener.remove(); return KotlinUnit() }
            },
            observeDocuments: { id, result, failure in
                let listener = self.personnel.document(id).collection("Belgeler").addSnapshotListener { snapshot, error in
                    let documents = snapshot?.documents.compactMap { self.document($0, employeeId: id) } ?? []
                    _ = result(documents.sorted { $0.createdAt == $1.createdAt ? $0.id > $1.id : $0.createdAt > $1.createdAt })
                    if let error = error { _ = failure(error.localizedDescription) }
                }
                return { listener.remove(); return KotlinUnit() }
            },
            uploadDocument: { employee, draft, pdf, progress, done in
                self.upload(employee, draft: draft, pdf: pdf, progress: { _ = progress(KotlinFloat(value: $0)) }) {
                    _ = done(KotlinBoolean(value: $0 == nil), $0?.localizedDescription)
                }
            },
            finishDocumentUpload: { document, done in
                self.storage.reference().child(document.storagePath).getMetadata { metadata, error in
                    guard let metadata = metadata, metadata.size == document.sizeBytes, metadata.contentType == "application/pdf" else {
                        _ = done(KotlinBoolean(value: false), error?.localizedDescription ?? "PDF boyutu veya türü kayıtla uyuşmuyor.")
                        return
                    }
                    self.reference(document).updateData(["status": "ready"]) { error in
                        _ = done(KotlinBoolean(value: error == nil), error?.localizedDescription)
                    }
                }
            },
            archiveDocument: { document, archived, done in
                self.reference(document).updateData([
                    "archived": archived.boolValue, "archivedBy": self.actor, "archivedAt": FieldValue.serverTimestamp()
                ]) { error in _ = done(KotlinBoolean(value: error == nil), error?.localizedDescription) }
            },
            openDocument: { document, done in
                let requester = self.actor
                guard !requester.isEmpty else { _ = done(KotlinBoolean(value: false), "Oturum açın."); return }
                let pdf = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".pdf")
                self.storage.reference().child(document.storagePath).write(toFile: pdf) { _, error in
                    DispatchQueue.main.async {
                        guard error == nil, self.actor == requester, PersonnelPdfPresenter.shared.preview(pdf) else {
                            try? FileManager.default.removeItem(at: pdf)
                            _ = done(KotlinBoolean(value: false), error?.localizedDescription ?? "PDF açılamadı. Oturumunuzu kontrol edin.")
                            return
                        }
                        _ = done(KotlinBoolean(value: true), nil)
                    }
                }
            }
        )
    }

    private func save(_ employee: Employee, completion: @escaping (Error?) -> Void) {
        let date = DateFormatter()
        date.locale = Locale(identifier: "en_US_POSIX")
        date.dateFormat = "yyyy-MM-dd"
        if let message = PersonnelPermissionsKt.employeeValidationError(employee: employee, today: date.string(from: Date())) {
            completion(failure(message))
            return
        }
        let email = actor
        guard !email.isEmpty else { completion(failure("Oturum açın.")); return }

        let ref = employee.id.isEmpty ? personnel.document() : personnel.document(employee.id)
        let event = ref.collection("Gecmis").document()
        func fields(_ previous: [String: Any]?) -> ([String: Any], [String: Any]) {
            let previousWorkspace = previous?["workspaceId"] as? String ?? ""
            let previousScopes = ([previousWorkspace] + (previous?["workspaceIds"] as? [String] ?? []))
                .filter { !$0.isEmpty }.reduce(into: [String]()) { if !$0.contains($1) { $0.append($1) } }
            return ([
                "name": employee.name.trimmingCharacters(in: .whitespacesAndNewlines),
                "surname": employee.surname.trimmingCharacters(in: .whitespacesAndNewlines),
                "jobTitle": employee.jobTitle.trimmingCharacters(in: .whitespacesAndNewlines),
                "phone": employee.phone.trimmingCharacters(in: .whitespacesAndNewlines),
                "hireDate": employee.hireDate, "birthDate": employee.birthDate,
                "workspaceId": employee.workspaceId, "workspaceIds": employee.assignedWorkspaceIds,
                "foremanEmail": employee.foremanEmail.lowercased(), "archived": employee.archived,
                "createdBy": previous?["createdBy"] ?? email,
                "createdAt": previous?["createdAt"] ?? FieldValue.serverTimestamp(),
                "updatedBy": email, "updatedAt": FieldValue.serverTimestamp(), "lastEventId": event.documentID
            ], [
                "actorEmail": email, "createdAt": FieldValue.serverTimestamp(),
                "action": previous == nil ? "created" : "updated",
                "workspaceId": employee.workspaceId, "workspaceIds": employee.assignedWorkspaceIds,
                "foremanEmail": employee.foremanEmail.lowercased(), "archived": employee.archived,
                "previousWorkspaceId": previousWorkspace, "previousWorkspaceIds": previousScopes,
                "previousForemanEmail": previous?["foremanEmail"] as? String ?? ""
            ])
        }

        if employee.id.isEmpty {
            let (record, history) = fields(nil)
            let batch = db.batch()
            batch.setData(record, forDocument: ref)
            batch.setData(history, forDocument: event)
            batch.commit(completion: completion)
            return
        }
        db.runTransaction({ transaction, errorPointer in
            do {
                guard let previous = try transaction.getDocument(ref).data() else {
                    throw self.failure("Personel kaydı bulunamadı.")
                }
                let (record, history) = fields(previous)
                transaction.setData(record, forDocument: ref)
                transaction.setData(history, forDocument: event)
                return nil
            } catch {
                errorPointer?.pointee = error as NSError
                return nil
            }
        }) { _, error in completion(error) }
    }

    private func upload(
        _ employee: Employee, draft: DocumentDraft, pdf: SelectedPdf,
        progress: @escaping (Float) -> Void, completion: @escaping (Error?) -> Void
    ) {
        let local = URL(fileURLWithPath: pdf.localPath)
        let values = try? local.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey])
        let email = actor
        guard !email.isEmpty, !employee.id.isEmpty, values?.isRegularFile == true,
              let size = values?.fileSize, Int64(size) == pdf.sizeBytes,
              (1...PersonnelDocumentKt.MAX_PERSONNEL_PDF_BYTES).contains(pdf.sizeBytes) else {
            completion(failure("PDF bulunamadı veya 10 MB sınırını aşıyor."))
            return
        }
        let ref = personnel.document(employee.id).collection("Belgeler").document()
        let path = ref.path + ".pdf"
        ref.setData([
            "employeeId": employee.id, "groupId": draft.groupId.isEmpty ? ref.documentID : draft.groupId,
            "previousVersionId": draft.previousVersionId, "title": draft.title.trimmingCharacters(in: .whitespacesAndNewlines),
            "category": draft.category, "documentDate": draft.documentDate, "expiresOn": draft.expiresOn,
            "storagePath": path, "fileName": pdf.fileName, "sizeBytes": pdf.sizeBytes,
            "uploadedBy": email, "createdAt": FieldValue.serverTimestamp(), "status": "uploading", "archived": false
        ]) { error in
            if let error = error { completion(error); return }
            let metadata = StorageMetadata()
            metadata.contentType = "application/pdf"
            let upload = self.storage.reference().child(path).putFile(from: local, metadata: metadata) { _, error in
                if let error = error {
                    ref.updateData(["status": "failed"])
                    completion(error)
                    return
                }
                ref.updateData(["status": "ready"]) { error in
                    guard error == nil else {
                        completion(self.failure("PDF yüklendi. Belgedeki Tamamla düğmesini kullanın."))
                        return
                    }
                    PersonnelPdfPresenter.shared.discard(pdf.localPath)
                    completion(nil)
                }
            }
            upload.observe(.progress) { snapshot in
                progress(Float(snapshot.progress?.fractionCompleted ?? 0))
            }
        }
    }

    private func employee(_ snapshot: QueryDocumentSnapshot) -> Employee {
        let row = snapshot.data()
        return Employee(
            id: snapshot.documentID, name: text(row, "name"), surname: text(row, "surname"),
            jobTitle: text(row, "jobTitle"), phone: text(row, "phone"), hireDate: text(row, "hireDate"),
            birthDate: text(row, "birthDate"), workspaceId: text(row, "workspaceId"),
            foremanEmail: text(row, "foremanEmail"), archived: row["archived"] as? Bool ?? false,
            createdBy: text(row, "createdBy"), createdAt: millis(row, "createdAt"), updatedAt: millis(row, "updatedAt"),
            workspaceIds: row["workspaceIds"] as? [String] ?? []
        )
    }

    private func history(_ snapshot: QueryDocumentSnapshot) -> EmployeeHistoryEntry {
        let row = snapshot.data()
        return EmployeeHistoryEntry(
            id: snapshot.documentID, actorEmail: text(row, "actorEmail"), action: text(row, "action"),
            createdAt: millis(row, "createdAt"), workspaceId: text(row, "workspaceId"),
            foremanEmail: text(row, "foremanEmail"), previousWorkspaceId: text(row, "previousWorkspaceId"),
            previousForemanEmail: text(row, "previousForemanEmail"), archived: row["archived"] as? Bool ?? false,
            workspaceIds: row["workspaceIds"] as? [String] ?? [], previousWorkspaceIds: row["previousWorkspaceIds"] as? [String] ?? []
        )
    }

    private func document(_ snapshot: QueryDocumentSnapshot, employeeId: String) -> PersonnelDocument? {
        let row = snapshot.data()
        guard let path = row["storagePath"] as? String else { return nil }
        return PersonnelDocument(
            id: snapshot.documentID, employeeId: employeeId, groupId: row["groupId"] as? String ?? snapshot.documentID,
            previousVersionId: text(row, "previousVersionId"), title: text(row, "title"),
            category: text(row, "category"), documentDate: text(row, "documentDate"), expiresOn: text(row, "expiresOn"),
            storagePath: path, fileName: text(row, "fileName"), sizeBytes: (row["sizeBytes"] as? NSNumber)?.int64Value ?? 0,
            uploadedBy: text(row, "uploadedBy"), createdAt: millis(row, "createdAt"),
            status: row["status"] as? String ?? "uploading", archived: row["archived"] as? Bool ?? false
        )
    }

    private func text(_ row: [String: Any], _ key: String) -> String { row[key] as? String ?? "" }

    private func millis(_ row: [String: Any], _ key: String) -> Int64 {
        guard let timestamp = row[key] as? Timestamp else { return 0 }
        return Int64(timestamp.dateValue().timeIntervalSince1970 * 1000)
    }

    private func reference(_ document: PersonnelDocument) -> DocumentReference {
        personnel.document(document.employeeId).collection("Belgeler").document(document.id)
    }

    private func failure(_ message: String) -> NSError {
        NSError(domain: "Astrag.Personnel", code: 1, userInfo: [NSLocalizedDescriptionKey: message])
    }
}

final class PersonnelPdfPresenter: NSObject, UIDocumentPickerDelegate, QLPreviewControllerDataSource, QLPreviewControllerDelegate {
    static let shared = PersonnelPdfPresenter()
    private var selected: ((SelectedPdf) -> Void)?
    private var failed: ((String) -> Void)?
    private var previewFile: URL?
    private var inbox: URL { FileManager.default.temporaryDirectory.appendingPathComponent("astrag-selected-pdfs", isDirectory: true) }

    func pick(selected: @escaping (SelectedPdf) -> Void, failed: @escaping (String) -> Void) {
        guard let presenter = Self.presenter else { failed("PDF seçici açılamadı."); return }
        self.selected = selected
        self.failed = failed
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.pdf], asCopy: false)
        picker.delegate = self
        presenter.present(picker, animated: true)
    }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        defer { selected = nil; failed = nil }
        guard let file = urls.first else { return }
        let accessed = file.startAccessingSecurityScopedResource()
        defer { if accessed { file.stopAccessingSecurityScopedResource() } }
        let target = inbox.appendingPathComponent(UUID().uuidString + ".pdf")
        do {
            let size = Int64(try file.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0)
            guard (1...PersonnelDocumentKt.MAX_PERSONNEL_PDF_BYTES).contains(size) else {
                failed?("PDF dosyası 10 MB sınırını aşıyor veya boş.")
                return
            }
            try FileManager.default.createDirectory(at: inbox, withIntermediateDirectories: true)
            try FileManager.default.copyItem(at: file, to: target)
            selected?(SelectedPdf(localPath: target.path, fileName: file.lastPathComponent, sizeBytes: size))
        } catch {
            failed?(error.localizedDescription)
        }
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        selected = nil
        failed = nil
    }

    func discard(_ path: String) {
        let file = URL(fileURLWithPath: path).standardizedFileURL
        guard file.deletingLastPathComponent().path == inbox.standardizedFileURL.path else { return }
        try? FileManager.default.removeItem(at: file)
    }

    func preview(_ file: URL) -> Bool {
        guard previewFile == nil, let presenter = Self.presenter else { return false }
        let controller = QLPreviewController()
        controller.dataSource = self
        controller.delegate = self
        previewFile = file
        presenter.present(controller, animated: true)
        return true
    }

    func numberOfPreviewItems(in controller: QLPreviewController) -> Int { previewFile == nil ? 0 : 1 }

    func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> any QLPreviewItem {
        (previewFile ?? FileManager.default.temporaryDirectory) as NSURL
    }

    func previewControllerDidDismiss(_ controller: QLPreviewController) {
        if let file = previewFile { try? FileManager.default.removeItem(at: file) }
        previewFile = nil
    }

    static var presenter: UIViewController? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }
        var top = scene?.windows.first(where: { $0.isKeyWindow })?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }
}
