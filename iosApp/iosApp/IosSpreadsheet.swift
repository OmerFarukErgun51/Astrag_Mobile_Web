import Foundation

enum IosSpreadsheet {
    enum Cell {
        case text(String)
        case number(Double)
    }

    static func workbook(_ rows: [[Cell]]) -> Data {
        let schema = "http://schemas.openxmlformats.org"
        let sheet = "\(schema)/spreadsheetml/2006/main"
        let package = "\(schema)/package/2006"
        let office = "\(schema)/officeDocument/2006/relationships"
        let xmlRows = rows.enumerated().map { index, row in
            let number = index + 1
            let cells = row.enumerated().map { column, cell in
                let position = "\(columnName(column))\(number)"
                switch cell {
                case .number(let value) where value.isFinite:
                    return "<c r=\"\(position)\"><v>\(value)</v></c>"
                case .number:
                    return ""
                case .text(let value):
                    return "<c r=\"\(position)\" t=\"inlineStr\"><is><t xml:space=\"preserve\">\(xml(value))</t></is></c>"
                }
            }.joined()
            return "<row r=\"\(number)\">\(cells)</row>"
        }.joined()
        return zip([
            ("[Content_Types].xml", """
            <Types xmlns="\(package)/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            </Types>
            """),
            ("_rels/.rels", """
            <Relationships xmlns="\(package)/relationships"><Relationship Id="rId1" Type="\(office)/officeDocument" Target="xl/workbook.xml"/></Relationships>
            """),
            ("xl/workbook.xml", """
            <workbook xmlns="\(sheet)" xmlns:r="\(office)"><sheets><sheet name="AstraG" sheetId="1" r:id="rId1"/></sheets></workbook>
            """),
            ("xl/_rels/workbook.xml.rels", """
            <Relationships xmlns="\(package)/relationships"><Relationship Id="rId1" Type="\(office)/worksheet" Target="worksheets/sheet1.xml"/></Relationships>
            """),
            ("xl/worksheets/sheet1.xml", "<worksheet xmlns=\"\(sheet)\"><sheetData>\(xmlRows)</sheetData></worksheet>")
        ])
    }

    private static func columnName(_ index: Int) -> String {
        var index = index + 1
        var letters = ""
        while index > 0 {
            index -= 1
            letters = String(UnicodeScalar(65 + index % 26)!) + letters
            index /= 26
        }
        return letters
    }

    private static func xml(_ value: String) -> String {
        let valid = value.unicodeScalars.filter { $0.value >= 32 || [9, 10, 13].contains($0.value) }
        return String(String.UnicodeScalarView(valid))
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
    }

    // XLSX is a ZIP container. The entries are stored without compression.
    private static func zip(_ entries: [(String, String)]) -> Data {
        var archive = Data()
        var directory = Data()
        for (path, xml) in entries {
            let name = Data(path.utf8)
            let data = Data(xml.utf8)
            let size = UInt32(data.count)
            let crc = data.reduce(UInt32.max) { (crc, byte) in
                (crc >> 8) ^ crcTable[Int((crc ^ UInt32(byte)) & 0xFF)]
            } ^ UInt32.max
            let offset = UInt32(archive.count)

            archive.appendZIP(UInt32(0x04034B50))
            [20, 0, 0, 0, 33].forEach { archive.appendZIP(UInt16($0)) }
            [crc, size, size].forEach { archive.appendZIP($0) }
            [name.count, 0].forEach { archive.appendZIP(UInt16($0)) }
            archive.append(name)
            archive.append(data)

            directory.appendZIP(UInt32(0x02014B50))
            [20, 20, 0, 0, 0, 33].forEach { directory.appendZIP(UInt16($0)) }
            [crc, size, size].forEach { directory.appendZIP($0) }
            [name.count, 0, 0, 0, 0].forEach { directory.appendZIP(UInt16($0)) }
            [0, offset].forEach { directory.appendZIP($0) }
            directory.append(name)
        }
        let offset = UInt32(archive.count)
        archive.append(directory)
        archive.appendZIP(UInt32(0x06054B50))
        [0, 0, entries.count, entries.count].forEach { archive.appendZIP(UInt16($0)) }
        archive.appendZIP(UInt32(directory.count))
        archive.appendZIP(offset)
        archive.appendZIP(UInt16(0))
        return archive
    }

    private static let crcTable: [UInt32] = (0..<256).map { byte in
        (0..<8).reduce(UInt32(byte)) { value, _ in
            value & 1 == 0 ? value >> 1 : (value >> 1) ^ 0xEDB88320
        }
    }
}

private extension Data {
    mutating func appendZIP<T: FixedWidthInteger>(_ value: T) {
        var littleEndian = value.littleEndian
        Swift.withUnsafeBytes(of: &littleEndian) { append(contentsOf: $0) }
    }
}
