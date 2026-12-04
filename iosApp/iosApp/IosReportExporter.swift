import ImageIO
import Shared
import UIKit

enum IosReportExporter {
    private typealias Cell = IosSpreadsheet.Cell
    private typealias ReportCallback = (KotlinBoolean, String) -> KotlinUnit

    static func install() {
        IosExport.shared.tasks = { tasks, done in
            guard !tasks.isEmpty else { _ = done(KotlinBoolean(value: false), "Dışa aktarılacak görev yok."); return }
            let headings = ["#", "Yapılacak İş", "Açıklama / Notlar", "İlgili", "Proje", "Kategori",
                            "İş Açılış Tarihi", "İşe Başlama Tarihi", "Tamamlanma Tarihi"]
            let formatter = dateFormatter()
            let rows = tasks.enumerated().map { index, task in
                let created = task.createdAt > 0
                    ? formatter.string(from: Date(timeIntervalSince1970: Double(task.createdAt) / 1000)) : "-"
                return [String(index + 1), task.title, task.description_, task.assigneeName,
                        task.projectName.isEmpty ? task.category : task.projectName, task.category,
                        created, task.startedAt.isEmpty ? "-" : task.startedAt,
                        task.completedAt.isEmpty ? "-" : task.completedAt].map(Cell.text)
            }
            share(IosSpreadsheet.workbook([headings.map(Cell.text)] + rows), name: "Astrag_Gorevler.xlsx", done: done)
        }
        IosExport.shared.leaves = { leaves, done in
            guard !leaves.isEmpty else { _ = done(KotlinBoolean(value: false), "Dışa aktarılacak izin kaydı yok."); return }
            let headings = ["ID", "İsim", "Rol", "Başlangıç", "Bitiş", "Gün", "İzin Türü"]
            let rows = leaves.map { leave in
                [leave.id, leave.workerName, RolePermissionsKt.roleDisplayName(role: leave.role, lang: "tr"),
                 leave.startDate, leave.endDate, String(leave.totalDays), leave.leaveType].map(Cell.text)
            }
            share(IosSpreadsheet.workbook([headings.map(Cell.text)] + rows), name: "Astrag_Izinler.xlsx", done: done)
        }
        IosExport.shared.receipts = { receipts, category, format, done in
            guard !receipts.isEmpty else { _ = done(KotlinBoolean(value: false), "Dışa aktarılacak fiş yok."); return }
            if format == "pdf" {
                _Concurrency.Task { @MainActor in
                    var images: [Data?] = []
                    for receipt in receipts { images.append(await thumbnail(receipt.photoPath)) }
                    share(receiptsPDF(receipts, images: images, category: category), name: "Astrag_Fisler.pdf", done: done)
                }
                return
            }
            let headings = ["ID", "İsim", "Kategori", "Tarih", "Tutar (TL)", "İşçi / Yükleyen"]
            let rows: [[Cell]] = receipts.map { receipt in
                let role = RolePermissionsKt.roleDisplayName(role: receipt.uploaderRole, lang: "tr")
                let uploader = role.isEmpty ? receipt.uploadedBy : "\(receipt.uploadedBy) (\(role))"
                let authors = receipt.employeeId.isEmpty ? uploader : "\(receipt.employeeName) [\(receipt.employeeId)] / \(uploader)"
                return [.text(receipt.id), .text(receipt.vendor), .text(ReceiptCategoryKt.receiptCategoryExportLabel(id: receipt.category)),
                        .text(receipt.date), .number(receipt.amount), .text(authors)]
            }
            share(IosSpreadsheet.workbook([headings.map(Cell.text)] + rows), name: "Astrag_Fisler.xlsx", done: done)
        }
    }

    private static func thumbnail(_ path: String) async -> Data? {
        guard !path.isEmpty else { return nil }
        let source: CGImageSource?
        if let url = URL(string: path), url.scheme == "https" {
            guard let (data, response) = try? await URLSession.shared.data(from: url),
                  let http = response as? HTTPURLResponse, http.statusCode == 200 else { return nil }
            source = CGImageSourceCreateWithData(data as CFData, nil)
        } else {
            let url = URL(string: path).flatMap { $0.isFileURL ? $0 : nil } ?? URL(fileURLWithPath: path)
            source = CGImageSourceCreateWithURL(url as CFURL, nil)
        }
        guard let source = source,
              let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: 400
              ] as CFDictionary) else { return nil }
        return UIImage(cgImage: thumbnail).jpegData(compressionQuality: 0.65)
    }

    private static func receiptsPDF(_ receipts: [Receipt], images: [Data?], category: String) -> Data {
        let page = CGRect(x: 0, y: 0, width: 595, height: 842)
        return UIGraphicsPDFRenderer(bounds: page).pdfData { context in
            let title = UIFont.boldSystemFont(ofSize: 20)
            let body = UIFont.systemFont(ofSize: 12)
            func draw(_ text: String, y: CGFloat, font: UIFont) {
                (text as NSString).draw(with: CGRect(x: 40, y: y, width: 345, height: 28),
                                        options: [.usesLineFragmentOrigin, .truncatesLastVisibleLine],
                                        attributes: [.font: font], context: nil)
            }
            context.beginPage()
            draw("AstraG Fiş Raporu · \(category)", y: 40, font: title)
            var top: CGFloat = 88
            for (index, receipt) in receipts.enumerated() {
                let image = images[index].flatMap { UIImage(data: $0) }
                let height = max(126, image.map { min(280, 150 * $0.size.height / max(1, $0.size.width)) + 12 } ?? 0)
                if top + height > 802 { context.beginPage(); top = 40 }
                draw("\(index + 1). \(receipt.vendor)", y: top, font: .boldSystemFont(ofSize: 14))
                let lines = ["ID: \(receipt.id) · \(ReceiptCategoryKt.receiptCategoryName(id: receipt.category))",
                             "Tarih: \(receipt.date)", "Tutar: \(receipt.amount) TL", "Yükleyen: \(receipt.uploadedBy)",
                             receipt.employeeId.isEmpty ? "" : "İşçi: \(receipt.employeeName) [\(receipt.employeeId)]"]
                for (offset, line) in lines.enumerated() { draw(line, y: top + 23 + CGFloat(offset) * 17, font: body) }
                if let image = image {
                    let scale = min(150 / max(1, image.size.width), 280 / max(1, image.size.height))
                    image.draw(in: CGRect(x: 405, y: top, width: image.size.width * scale, height: image.size.height * scale))
                }
                top += height
                context.cgContext.setFillColor(UIColor.lightGray.cgColor)
                context.cgContext.fill(CGRect(x: 40, y: top - 4, width: 515, height: 0.5))
            }
        }
    }

    private static func dateFormatter() -> DateFormatter {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "dd.MM.yyyy"
        return formatter
    }

    private static func share(_ data: Data, name: String, done: @escaping ReportCallback) {
        guard let presenter = PersonnelPdfPresenter.presenter else {
            _ = done(KotlinBoolean(value: false), "Paylaşma ekranı açılamadı.")
            return
        }
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        let file = directory.appendingPathComponent(dateFormatter().string(from: Date()) + "_" + name)
        do {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            let activity = UIActivityViewController(activityItems: [file], applicationActivities: nil)
            if let popover = activity.popoverPresentationController, let view = presenter.view {
                popover.sourceView = view
                popover.sourceRect = CGRect(origin: CGPoint(x: view.bounds.midX, y: view.bounds.midY), size: .zero)
            }
            activity.completionWithItemsHandler = { _, _, _, _ in try? FileManager.default.removeItem(at: directory) }
            presenter.present(activity, animated: true) {
                _ = done(KotlinBoolean(value: true), "Dosya paylaşmaya hazır: \(file.lastPathComponent)")
            }
        } catch {
            try? FileManager.default.removeItem(at: directory)
            _ = done(KotlinBoolean(value: false), error.localizedDescription)
        }
    }
}
