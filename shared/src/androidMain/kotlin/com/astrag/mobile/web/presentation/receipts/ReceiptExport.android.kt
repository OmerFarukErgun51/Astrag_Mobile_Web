package com.astrag.mobile.web.presentation.receipts

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.astrag.mobile.web.domain.model.Receipt
import java.io.File
import java.io.FileOutputStream

actual fun loadReceiptImage(path: String): ImageBitmap? {
    if (path.isBlank()) return null
    return try {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 } // belleği korumak için yarı çözünürlük
        BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

@Composable
actual fun rememberReceiptExporter(
    onResult: (Boolean, String) -> Unit
): (List<Receipt>, String, String) -> Unit {
    val context = LocalContext.current
    return export@{ receipts, categoryLabel, format ->
        if (receipts.isEmpty()) {
            onResult(false, "Dışa aktarılacak fiş bulunmuyor.")
            return@export
        }
        try {
            val dir = File(context.cacheDir, "export").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // eski çıktıları temizle
            val authority = "${context.packageName}.fileprovider"

            val file: File
            val mime: String
            if (format == "pdf") {
                file = writeReceiptsPdf(dir, receipts, categoryLabel) // fotoğraflar gömülü
                mime = "application/pdf"
            } else {
                file = writeReceiptsCsv(dir, receipts, categoryLabel) // sadece isim/tarih/fiyat
                mime = "text/csv"
            }
            val uri = FileProvider.getUriForFile(context, authority, file)

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Fişleri Dışa Aktar"))
            onResult(
                true,
                if (format == "pdf") "PDF raporu (fotoğraflı) hazır, paylaşım menüsü açıldı."
                else "Excel listesi hazır, paylaşım menüsü açıldı."
            )
        } catch (e: Exception) {
            onResult(false, e.message ?: "Dışa aktarma sırasında hata oluştu.")
        }
    }
}

/** Sadece isim (işletme), tarih ve fiyat içeren, Excel'de açılan CSV (; ayraç + UTF-8 BOM). */
private fun writeReceiptsCsv(dir: File, receipts: List<Receipt>, categoryLabel: String): File {
    val sb = StringBuilder()
    sb.append('﻿') // Türkçe karakterler için BOM
    sb.append("İsim;Tarih;Tutar (TL)\n")
    receipts.forEach { r ->
        val name = r.vendor.replace(';', ',').replace("\n", " ")
        val price = r.amount.toString().replace('.', ',') // Türkçe Excel ondalık ayıracı
        sb.append("$name;${r.date};$price\n")
    }
    val out = File(dir, "AstragFisleri_$categoryLabel.csv")
    out.writeText(sb.toString(), Charsets.UTF_8)
    return out
}

/** İsim/tarih/fiyat + her fişin fotoğrafı gömülü PDF raporu (A4, otomatik sayfalama). */
private fun writeReceiptsPdf(dir: File, receipts: List<Receipt>, categoryLabel: String): File {
    val pdf = PdfDocument()
    val pageW = 595
    val pageH = 842
    val margin = 40f

    val titlePaint = Paint().apply { color = Color.BLACK; textSize = 20f; isFakeBoldText = true }
    val namePaint = Paint().apply { color = Color.parseColor("#1E88E5"); textSize = 14f; isFakeBoldText = true }
    val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 12f }
    val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

    var pageNo = 1
    var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
    var canvas = page.canvas
    var y = margin

    canvas.drawText("AstraG Fiş Raporu — $categoryLabel", margin, y + 12, titlePaint)
    y += 44

    for ((i, r) in receipts.withIndex()) {
        val photo = if (r.photoPath.isNotBlank()) {
            try { BitmapFactory.decodeFile(r.photoPath, BitmapFactory.Options().apply { inSampleSize = 2 }) } catch (e: Exception) { null }
        } else null

        val photoW = 150f
        val photoH = if (photo != null && photo.width > 0) photoW * photo.height / photo.width else 0f
        val blockH = maxOf(78f, photoH) + 16f

        // Sayfaya sığmıyorsa yeni sayfa
        if (y + blockH > pageH - margin) {
            pdf.finishPage(page)
            pageNo++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            canvas = page.canvas
            y = margin
        }

        canvas.drawText("${i + 1}. ${r.vendor}", margin, y + 14, namePaint)
        canvas.drawText("Tarih: ${r.date}", margin, y + 36, bodyPaint)
        canvas.drawText("Tutar: ${r.amount} TL", margin, y + 54, bodyPaint)
        canvas.drawText("Yükleyen: ${r.uploadedBy}", margin, y + 72, bodyPaint)

        if (photo != null) {
            val left = pageW - margin - photoW
            canvas.drawBitmap(photo, null, RectF(left, y, left + photoW, y + photoH), null)
        }

        y += blockH
        canvas.drawLine(margin, y, pageW - margin, y, linePaint)
        y += 12
    }

    pdf.finishPage(page)
    val out = File(dir, "AstragFisleri_$categoryLabel.pdf")
    FileOutputStream(out).use { pdf.writeTo(it) }
    pdf.close()
    return out
}
