package com.astrag.mobile.web.presentation.receipts

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.astrag.mobile.web.domain.model.Receipt
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

actual fun loadReceiptImage(path: String): ImageBitmap? {
    if (path.isBlank()) return null
    return decodeUprightBitmap(path, 2)?.asImageBitmap()
}

/**
 * Fotoğrafı EXIF yön bilgisine göre dik (doğru) çevirerek çözer.
 * Kamera fotoğrafları sensör yönünde kaydedildiğinden EXIF uygulanmazsa yatık görünür.
 */
private fun decodeUprightBitmap(path: String, sample: Int): Bitmap? {
    if (path.isBlank()) return null
    return try {
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
        val orientation = try {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) bmp
        else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
    } catch (e: Exception) {
        null
    }
}

@Composable
actual fun rememberReceiptExporter(
    onResult: (Boolean, String) -> Unit
): ReceiptExporter {
    val context = LocalContext.current
    // "İndir" akışında üretilip kullanıcının seçtiği konuma yazılacak dosya
    val pendingFile = remember { mutableStateOf<File?>(null) }

    // Sistem "Farklı Kaydet" penceresi: kullanıcı telefon hafızasında konumu kendi seçer
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val f = pendingFile.value
        if (uri != null && f != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    f.inputStream().use { it.copyTo(out) }
                }
                onResult(true, "Dosya seçtiğin konuma kaydedildi.")
            } catch (e: Exception) {
                onResult(false, e.message ?: "Kaydetme sırasında hata oluştu.")
            }
        }
        // uri == null → kullanıcı iptal etti, sessiz geç
    }

    // Fişleri istenen biçimde cache'e üretir (dosya + mime). Liste boşsa null.
    fun generate(receipts: List<Receipt>, categoryLabel: String, format: String): Pair<File, String>? {
        if (receipts.isEmpty()) {
            onResult(false, "Dışa aktarılacak fiş bulunmuyor.")
            return null
        }
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        // Dosya adı: bugünün tarihi + kategori, ör. 31.07.2026_Astrag_Yemek
        val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
        val baseName = "${today}_Astrag_$categoryLabel"
        return if (format == "pdf") {
            val out = uniqueFile(dir, baseName, ".pdf")
            writeReceiptsPdf(out, receipts, categoryLabel) to "application/pdf"
        } else {
            val out = uniqueFile(dir, baseName, ".xlsx")
            writeReceiptsXlsx(out, receipts) to
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        }
    }

    return ReceiptExporter(
        // AÇ: dosyayı üret ve görüntüleyici uygulamada aç (indirmeden önizleme)
        open = open@{ receipts, categoryLabel, format ->
            val (file, mime) = generate(receipts, categoryLabel, format) ?: return@open
            try {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
                onResult(true, "") // görüntüleyici açıldı — ekranda bildirim gösterme
            } catch (e: ActivityNotFoundException) {
                onResult(
                    false,
                    if (format == "pdf") "PDF açacak bir uygulama bulunamadı."
                    else "Excel (.xlsx) açacak bir uygulama bulunamadı. Bir tablo uygulaması (ör. Google E-Tablolar) yükleyin."
                )
            } catch (e: Exception) {
                onResult(false, e.message ?: "Dosya açılamadı.")
            }
        },
        // İNDİR: dosyayı üret ve sistem kaydetme penceresini aç (kullanıcı konumu seçer)
        download = download@{ receipts, categoryLabel, format ->
            val (file, _) = generate(receipts, categoryLabel, format) ?: return@download
            pendingFile.value = file
            saveLauncher.launch(file.name) // önerilen dosya adı .xlsx / .pdf uzantılı
        }
    )
}

/**
 * Gerçek .xlsx üretir (ekstra kütüphane yok, elle OOXML zip).
 * Sütunlar: ID, İsim, Tarih, Tutar. Sütun genişlikleri içeriğe göre otomatik ayarlanır.
 */
private fun writeReceiptsXlsx(out: File, receipts: List<Receipt>): File {
    val headers = listOf("ID", "İsim", "Tarih", "Tutar (TL)")

    // İçeriğe göre sütun genişliği (karakter sayısı bazlı)
    val colChars = IntArray(headers.size) { headers[it].length }
    receipts.forEach { r ->
        colChars[0] = maxOf(colChars[0], r.id.length)
        colChars[1] = maxOf(colChars[1], r.vendor.length)
        colChars[2] = maxOf(colChars[2], r.date.length)
        colChars[3] = maxOf(colChars[3], r.amount.toString().length)
    }
    val cols = StringBuilder("<cols>")
    colChars.forEachIndexed { i, len ->
        val width = (len * 1.15 + 3).coerceIn(8.0, 60.0)
        cols.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"${String.format(Locale.US, "%.2f", width)}\" customWidth=\"1\"/>")
    }
    cols.append("</cols>")

    // Sayfa verisi
    val data = StringBuilder("<sheetData>")
    data.append("<row r=\"1\">")
    headers.forEachIndexed { i, h ->
        data.append("<c r=\"${colLetter(i)}1\" t=\"inlineStr\"><is><t>${xmlEscape(h)}</t></is></c>")
    }
    data.append("</row>")
    receipts.forEachIndexed { idx, r ->
        val row = idx + 2
        data.append("<row r=\"$row\">")
        data.append("<c r=\"A$row\" t=\"inlineStr\"><is><t>${xmlEscape(r.id)}</t></is></c>")
        data.append("<c r=\"B$row\" t=\"inlineStr\"><is><t>${xmlEscape(r.vendor)}</t></is></c>")
        data.append("<c r=\"C$row\" t=\"inlineStr\"><is><t>${xmlEscape(r.date)}</t></is></c>")
        data.append("<c r=\"D$row\"><v>${r.amount}</v></c>") // tutar sayısal
        data.append("</row>")
    }
    data.append("</sheetData>")

    val decl = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    val sheetXml = decl +
        "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
        cols + data + "</worksheet>"
    val contentTypes = decl +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
        "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
        "</Types>"
    val rels = decl +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
        "</Relationships>"
    val workbook = decl +
        "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
        "<sheets><sheet name=\"Fisler\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
    val workbookRels = decl +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
        "</Relationships>"

    ZipOutputStream(FileOutputStream(out)).use { zip ->
        fun put(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        put("[Content_Types].xml", contentTypes)
        put("_rels/.rels", rels)
        put("xl/workbook.xml", workbook)
        put("xl/_rels/workbook.xml.rels", workbookRels)
        put("xl/worksheets/sheet1.xml", sheetXml)
    }
    return out
}

// Aynı gün tekrar üretilirse çakışmayı önler: base.ext, base(1).ext, base(2).ext ...
// Her seferinde yeni ad = görüntüleyicinin/indirenin güncel içeriği alması garanti.
private fun uniqueFile(dir: File, baseName: String, ext: String): File {
    var candidate = File(dir, "$baseName$ext")
    var n = 1
    while (candidate.exists()) {
        candidate = File(dir, "$baseName($n)$ext")
        n++
    }
    return candidate
}

private fun colLetter(index: Int): String = ('A' + index).toString() // 0->A, 1->B ...

private fun xmlEscape(s: String): String = s
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

/** ID + isim/tarih/fiyat + her fişin DİK fotoğrafı gömülü PDF raporu (A4, otomatik sayfalama). */
private fun writeReceiptsPdf(out: File, receipts: List<Receipt>, categoryLabel: String): File {
    val pdf = PdfDocument()
    val pageW = 595
    val pageH = 842
    val margin = 40f

    val titlePaint = Paint().apply { color = Color.BLACK; textSize = 20f; isFakeBoldText = true }
    val namePaint = Paint().apply { color = Color.parseColor("#1E88E5"); textSize = 14f; isFakeBoldText = true }
    val idPaint = Paint().apply { color = Color.GRAY; textSize = 11f }
    val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 12f }
    val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

    var pageNo = 1
    var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
    var canvas = page.canvas
    var y = margin

    canvas.drawText("AstraG Fiş Raporu — $categoryLabel", margin, y + 12, titlePaint)
    y += 44

    for ((i, r) in receipts.withIndex()) {
        val photo = if (r.photoPath.isNotBlank()) decodeUprightBitmap(r.photoPath, 2) else null

        val photoW = 150f
        val photoH = if (photo != null && photo.width > 0) photoW * photo.height / photo.width else 0f
        val blockH = maxOf(96f, photoH) + 16f

        // Sayfaya sığmıyorsa yeni sayfa
        if (y + blockH > pageH - margin) {
            pdf.finishPage(page)
            pageNo++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            canvas = page.canvas
            y = margin
        }

        canvas.drawText("${i + 1}. ${r.vendor}", margin, y + 14, namePaint)
        canvas.drawText("ID: ${r.id}", margin, y + 32, idPaint)
        canvas.drawText("Tarih: ${r.date}", margin, y + 50, bodyPaint)
        canvas.drawText("Tutar: ${r.amount} TL", margin, y + 68, bodyPaint)
        canvas.drawText("Yükleyen: ${r.uploadedBy}", margin, y + 86, bodyPaint)

        if (photo != null) {
            val left = pageW - margin - photoW
            canvas.drawBitmap(photo, null, RectF(left, y, left + photoW, y + photoH), null)
        }

        y += blockH
        canvas.drawLine(margin, y, pageW - margin, y, linePaint)
        y += 12
    }

    pdf.finishPage(page)
    FileOutputStream(out).use { pdf.writeTo(it) }
    pdf.close()
    return out
}
