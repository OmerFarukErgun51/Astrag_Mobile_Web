import Foundation
import FirebaseAuth
import FirebaseFirestore
import FirebaseStorage
import Network

/// Durable, account-bound uploads. A failed upload keeps its private local copy for retry.
final class IosReceiptPhotoQueue {
    static let shared = IosReceiptPhotoQueue()
    private struct Job: Codable {
        var email: String
        var uid: String
        let receipt: String
        let mirror: String
        let month: String
        let originalPath: String
        let file: String
        let sourceReceipt: String?
    }
    private let work = DispatchQueue(label: "astrag.receipt.photos")
    private let monitor = NWPathMonitor()
    private var uploads: [String: StorageUploadTask] = [:]
    private var active: Set<String> = []
    private func key(_ job: Job) -> String { job.uid + "|" + job.receipt }
    private var directory: URL {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("AstraGReceiptUploads", isDirectory: true)
    }
    private var index: URL { directory.appendingPathComponent("jobs.json") }

    private init() {
        monitor.pathUpdateHandler = { [weak self] path in if path.status == .satisfied { self?.retryPending() } }
        monitor.start(queue: work)
        _ = Auth.auth().addStateDidChangeListener { [weak self] _, user in
            guard let self = self else { return }
            self.work.async {
                for (key, upload) in self.uploads where user == nil || !key.hasPrefix(user!.uid + "|") { upload.cancel() }
                self.retryPending()
            }
        }
    }
    private func load() throws -> [Job] {
        guard FileManager.default.fileExists(atPath: index.path) else { return [] }
        return try JSONDecoder().decode([Job].self, from: Data(contentsOf: index))
    }
    private func save(_ jobs: [Job]) throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try JSONEncoder().encode(jobs).write(to: index, options: .atomic)
    }
    func enqueue(_ path: String, receipt: String, mirror: String, month: String) throws {
        guard !path.isEmpty else { return }
        let url = URL(string: path)
        let sourceReceipt = relocationSource(url, destination: receipt)
        guard sourceReceipt != nil || url?.scheme == nil || url?.isFileURL == true else { return }
        guard let user = Auth.auth().currentUser, let email = user.email?.lowercased() else {
            throw NSError(domain: "AstraG", code: 401, userInfo: [NSLocalizedDescriptionKey: "Fotoğraf için oturum gerekli."])
        }
        try work.sync {
            var jobs = try load()
            if jobs.contains(where: { $0.receipt == receipt && $0.originalPath == path && $0.uid == user.uid }) { return }
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            let copy = directory.appendingPathComponent(UUID().uuidString + ".jpg")
            let source = url?.isFileURL == true ? url! : URL(fileURLWithPath: path)
            if sourceReceipt == nil { try FileManager.default.copyItem(at: source, to: copy) }
            let obsolete = jobs.filter { $0.receipt == receipt && $0.uid == user.uid }
            jobs.removeAll { $0.receipt == receipt && $0.uid == user.uid }
            jobs.append(Job(email: email, uid: user.uid, receipt: receipt, mirror: mirror, month: month, originalPath: path, file: copy.path, sourceReceipt: sourceReceipt))
            do { try save(jobs) } catch { try? FileManager.default.removeItem(at: copy); throw error }
            uploads[user.uid + "|" + receipt]?.cancel()
            for job in obsolete { try? FileManager.default.removeItem(atPath: job.file) }
        }
        retryPending()
    }
    private func relocationSource(_ url: URL?, destination: String) -> String? {
        guard let url = url, url.scheme == "https", url.host == "firebasestorage.googleapis.com",
              let bucket = Storage.storage().reference().bucket.removingPercentEncoding,
              let encoded = URLComponents(url: url, resolvingAgainstBaseURL: false)?.percentEncodedPath
        else { return nil }
        let prefix = "/v0/b/\(bucket)/o/"
        guard encoded.hasPrefix(prefix),
              let path = String(encoded.dropFirst(prefix.count)).removingPercentEncoding,
              path.hasSuffix(".jpg") else { return nil }
        let source = String(path.dropLast(4))
        let from = source.split(separator: "/")
        let to = destination.split(separator: "/")
        guard from.count == 6, to.count == 6, from.prefix(3) == to.prefix(3),
              from[5] == to[5], source != destination else { return nil }
        return source
    }

    func rebind(from email: String, to user: FirebaseAuth.User) {
        work.async {
            do {
                let jobs = try self.load().map { job -> Job in
                    var changed = job
                    if job.email == email.lowercased() { changed.email = user.email?.lowercased() ?? job.email; changed.uid = user.uid }
                    return changed
                }
                try self.save(jobs)
                self.retryPending()
            } catch { NSLog("Receipt photo account binding will need retry.") }
        }
    }
    func retryPending() {
        work.async {
            guard let user = Auth.auth().currentUser else { return }
            do {
                for job in try self.load() where job.uid == user.uid && job.email == user.email?.lowercased() && !self.active.contains(self.key(job)) {
                    self.start(job)
                }
            } catch { NSLog("Receipt photo queue could not be read; originals retained.") }
        }
    }
    private func start(_ job: Job) {
        let db = Firestore.firestore()
        let receipt = db.document(job.receipt)
        guard active.insert(key(job)).inserted else { return }
        receipt.getDocument(source: .server) { snapshot, error in
            self.work.async {
                guard error == nil, Auth.auth().currentUser?.uid == job.uid else { self.finish(job, success: false); return }
                let savedPath = snapshot?.data()?["photoPath"] as? String
                guard savedPath == job.originalPath else {
                    if let savedPath, let source = job.sourceReceipt,
                       self.relocationSource(URL(string: savedPath), destination: source) == job.receipt {
                        self.removeRelocationSource(job, db: db)
                    } else {
                        self.finish(job, success: true)
                    }
                    return
                }
                do {
                    guard try self.load().contains(where: { $0.file == job.file }) else { self.finish(job, success: true); return }
                } catch { self.finish(job, success: false); return }
                if let source = job.sourceReceipt {
                    Storage.storage().reference().child(source + ".jpg").getData(maxSize: 10 * 1024 * 1024) { data, error in
                        self.work.async {
                            guard let data, error == nil, Auth.auth().currentUser?.uid == job.uid else {
                                self.finish(job, success: false)
                                return
                            }
                            self.upload(job, db: db, receipt: receipt, data: data)
                        }
                    }
                } else {
                    self.upload(job, db: db, receipt: receipt)
                }
            }
        }
    }
    private func upload(_ job: Job, db: Firestore, receipt: DocumentReference, data: Data? = nil) {
        let metadata = StorageMetadata()
        metadata.contentType = "image/jpeg"
        metadata.customMetadata = ["uploadedBy": job.email]
        let reference = Storage.storage().reference().child(job.receipt + ".jpg")
        let complete: (StorageMetadata?, Error?) -> Void = { _, error in
            if error != nil { self.finish(job, success: false); return }
            reference.downloadURL { url, error in
                guard let url = url, error == nil else { self.finish(job, success: false); return }
                db.runTransaction({ transaction, pointer in
                    do {
                        guard Auth.auth().currentUser?.uid == job.uid else { throw NSError(domain: "AstraG", code: 401) }
                        let saved = try transaction.getDocument(receipt).data()
                        guard let saved = saved, saved["photoPath"] as? String == job.originalPath else { return nil }
                        let mirror = db.document(job.mirror)
                        let pending = try transaction.getDocument(mirror).data()
                        transaction.updateData(["photoPath": url.absoluteString], forDocument: receipt)
                        if pending?["monthFolder"] as? String == job.month && pending?["photoPath"] as? String == job.originalPath {
                            transaction.updateData(["photoPath": url.absoluteString], forDocument: mirror)
                        }
                        return nil
                    } catch { pointer?.pointee = error as NSError; return nil }
                }) { _, error in
                    if error == nil && job.sourceReceipt != nil {
                        self.startCleanupIfCurrent(job, receipt: receipt, expectedURL: url.absoluteString, db: db)
                    } else {
                        self.finish(job, success: error == nil)
                    }
                }
            }
        }
        uploads[key(job)] = data.map { reference.putData($0, metadata: metadata, completion: complete) }
            ?? reference.putFile(from: URL(fileURLWithPath: job.file), metadata: metadata, completion: complete)
    }
    private func startCleanupIfCurrent(_ job: Job, receipt: DocumentReference, expectedURL: String, db: Firestore) {
        receipt.getDocument(source: .server) { saved, error in
            guard error == nil else { self.finish(job, success: false); return }
            guard saved?.data()?["photoPath"] as? String == expectedURL else { self.finish(job, success: true); return }
            self.removeRelocationSource(job, db: db)
        }
    }

    private func removeRelocationSource(_ job: Job, db: Firestore) {
        guard let path = job.sourceReceipt, Auth.auth().currentUser?.uid == job.uid else {
            finish(job, success: false)
            return
        }
        let source = db.document(path)
        source.getDocument(source: .server) { snapshot, error in
            guard error == nil, Auth.auth().currentUser?.uid == job.uid else { self.finish(job, success: false); return }
            guard snapshot?.data()?["photoPath"] as? String == job.originalPath else { self.finish(job, success: true); return }
            Storage.storage().reference().child(path + ".jpg").delete { error in
                if let error, (error as NSError).code != StorageErrorCode.objectNotFound.rawValue {
                    self.finish(job, success: false)
                    return
                }
                db.runTransaction({ transaction, pointer in
                    do {
                        if try transaction.getDocument(source).data()?["photoPath"] as? String == job.originalPath {
                            transaction.deleteDocument(source)
                        }
                    } catch { pointer?.pointee = error as NSError }
                    return nil
                }) { _, error in self.finish(job, success: error == nil) }
            }
        }
    }

    private func finish(_ job: Job, success: Bool) {
        work.async {
            self.uploads.removeValue(forKey: self.key(job))
            self.active.remove(self.key(job))
            guard success else {
                if let jobs = try? self.load(), jobs.contains(where: { self.key($0) == self.key(job) && $0.file != job.file }) { self.retryPending() }
                return
            }
            do {
                var jobs = try self.load()
                jobs.removeAll { $0.uid == job.uid && $0.receipt == job.receipt && $0.file == job.file }
                try self.save(jobs)
                try? FileManager.default.removeItem(atPath: job.file)
                if jobs.contains(where: { self.key($0) == self.key(job) && $0.file != job.file }) { self.retryPending() }
            } catch { NSLog("Receipt photo queue cleanup will retry.") }
        }
    }
}
