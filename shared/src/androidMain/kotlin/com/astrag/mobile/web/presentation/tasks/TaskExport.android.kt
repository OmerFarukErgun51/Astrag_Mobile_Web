package com.astrag.mobile.web.presentation.tasks

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import com.astrag.mobile.web.domain.model.Task
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

/**
 * Excel'de ilk tamamlanan görev ilk satırda, sonra tamamlananlar altına eklensin diye
 * completedAt'e ("d.M.yyyy" biçimi, saat yok) göre ARTAN sırada dizer. Aynı gün tamamlanan
 * görevler arasında (saat bilgisi tutulmadığı için) orijinal sıra korunur (stabil sıralama).
 */
private fun List<Task>.sortedByCompletionOrder(): List<Task> =
    sortedBy { task ->
        val parts = task.completedAt.split(".")
        if (parts.size == 3) {
            val d = parts[0].toIntOrNull() ?: 0
            val m = parts[1].toIntOrNull() ?: 0
            val y = parts[2].toIntOrNull() ?: 0
            y * 10000 + m * 100 + d
        } else 0
    }

@Composable
actual fun rememberTaskExporter(
    onResult: (Boolean, String) -> Unit
): TaskExporter {
    val context = LocalContext.current
    // UI'a (startActivity + onResult) ana iş parçacığından dokunmak için
    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    return remember {
        object : TaskExporter {
            override fun open(tasks: List<Task>) {
                val completedTasks = tasks.filter { it.status == "completed" }.sortedByCompletionOrder()
                if (completedTasks.isEmpty()) {
                    onResult(false, "Dışa aktarılacak tamamlanmış görev bulunmuyor.")
                    return
                }
                // AÇ: dosyayı ARKA PLANDA üretir (büyük görev listesi ana iş parçacığını dondurup
                // ANR yaratabiliyordu), sonra ana iş parçacığında görüntüleyicide açar.
                Thread {
                    try {
                        val dir = File(context.cacheDir, "export").apply { mkdirs() }
                        val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
                        val categoryName = completedTasks.firstOrNull { it.category.isNotBlank() }?.category?.replace(" ", "_") ?: "Astrag_Gorevler"
                        val file = File(dir, "${today}_$categoryName.xlsx")
                        writeTasksXlsx(file, completedTasks)

                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        mainHandler.post {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, XLSX_MIME)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                })
                                onResult(true, "")
                            } catch (e: ActivityNotFoundException) {
                                onResult(false, "Excel (.xlsx) açacak bir uygulama bulunamadı. Google E-Tablolar gibi bir uygulama yükleyin.")
                            } catch (e: Exception) {
                                onResult(false, e.message ?: "Dosya açılamadı.")
                            }
                        }
                    } catch (e: Exception) {
                        mainHandler.post { onResult(false, e.message ?: "Dosya oluşturulamadı.") }
                    }
                }.start()
            }

            override fun download(tasks: List<Task>) {
                val completedTasks = tasks.filter { it.status == "completed" }.sortedByCompletionOrder()
                if (completedTasks.isEmpty()) {
                    onResult(false, "Dışa aktarılacak tamamlanmış görev bulunmuyor.")
                    return
                }
                // İNDİR: dosyayı ARKA PLANDA üretir ve İndirilenler klasörüne kaydeder.
                Thread {
                    try {
                        val dir = File(context.cacheDir, "export").apply { mkdirs() }
                        val today = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date())
                        val categoryName = completedTasks.firstOrNull { it.category.isNotBlank() }?.category?.replace(" ", "_") ?: "Astrag_Gorevler"
                        val displayName = "${today}_$categoryName.xlsx"
                        val tmp = File(dir, displayName)
                        writeTasksXlsx(tmp, completedTasks)

                        val saved = saveToDownloads(context, tmp, displayName)
                        tmp.delete()

                        mainHandler.post {
                            onResult(true, "Excel İndirilenler klasörüne indirildi → $saved")
                        }
                    } catch (e: Exception) {
                        mainHandler.post { onResult(false, e.message ?: "İndirme sırasında hata oluştu.") }
                    }
                }.start()
            }
        }
    }
}

private fun saveToDownloads(context: Context, file: File, displayName: String): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, XLSX_MIME)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("Kayıt konumu oluşturulamadı")
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        "İndirilenler/${queryDisplayName(resolver, uri) ?: displayName}"
    } else {
        val dl = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val base = displayName.substringBeforeLast('.')
        val ext = "." + displayName.substringAfterLast('.')
        val dst = uniqueFile(dl, base, ext)
        file.copyTo(dst, overwrite = true)
        "İndirilenler/${dst.name}"
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? {
    return try {
        resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }
}

private fun uniqueFile(dir: File, baseName: String, ext: String): File {
    var candidate = File(dir, "$baseName$ext")
    var n = 1
    while (candidate.exists()) {
        candidate = File(dir, "$baseName($n)$ext")
        n++
    }
    return candidate
}

private fun priorityLabel(priority: String): String = when (priority) {
    "low" -> "Düşük"
    "medium" -> "Orta"
    "high" -> "Yüksek"
    "urgent" -> "Acil"
    else -> priority
}

private fun statusLabel(status: String): String = when (status) {
    "pending" -> "Yapılacak"
    "in_progress" -> "Devam Ediyor"
    "blocked" -> "Sorun Var / Engellendi"
    "review" -> "Onay Bekliyor"
    "completed" -> "Tamamlandı"
    else -> status
}

private fun writeTasksXlsx(out: File, tasks: List<Task>): File {
    val categoryHeader = tasks.firstOrNull { it.category.isNotBlank() }?.category ?: "Görev Tanımı"
    val headers = listOf(
        "Sıra No",
        categoryHeader,
        "Birim",
        "Miktar",
        "Kim Tarafından Yapıldı",
        "Kim Görevlendirdi",
        "Görev Başlangıç Tarihi",
        "Görev Bitiş Tarihi",
        "Son Teslim Tarihi"
    )

    val rows = tasks.mapIndexed { idx, t ->
        listOf(
            (idx + 1).toString(),
            t.title + if (t.description.isNotBlank()) " (${t.description})" else "",
            if (t.isNumerical) t.unit else "-",
            if (t.isNumerical) t.targetValue.toString() else "-",
            t.assigneeName,
            t.creatorName,
            if (t.startedAt.isNotBlank()) t.startedAt else "-",
            if (t.completedAt.isNotBlank()) t.completedAt else "-",
            t.deadline
        )
    }

    // Auto-calculate column widths
    val colChars = IntArray(headers.size) { headers[it].length }
    rows.forEach { row ->
        row.forEachIndexed { i, cell -> colChars[i] = maxOf(colChars[i], cell.length) }
    }
    val cols = StringBuilder("<cols>")
    colChars.forEachIndexed { i, len ->
        val width = (len * 1.15 + 3).coerceIn(8.0, 60.0)
        cols.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"${String.format(Locale.US, "%.2f", width)}\" customWidth=\"1\"/>")
    }
    cols.append("</cols>")

    val data = StringBuilder("<sheetData>")
    data.append("<row r=\"1\">")
    headers.forEachIndexed { i, h ->
        data.append("<c r=\"${colLetter(i)}1\" t=\"inlineStr\"><is><t>${xmlEscape(h)}</t></is></c>")
    }
    data.append("</row>")
    rows.forEachIndexed { idx, row ->
        val rowNo = idx + 2
        data.append("<row r=\"$rowNo\">")
        row.forEachIndexed { i, cell ->
            // Try to write as number if possible for columns 0 (Sıra No) and 3 (Miktar)
            val isNumber = (i == 0 || i == 2) && cell.toDoubleOrNull() != null
            if (isNumber) {
                data.append("<c r=\"${colLetter(i)}$rowNo\"><v>$cell</v></c>")
            } else {
                data.append("<c r=\"${colLetter(i)}$rowNo\" t=\"inlineStr\"><is><t>${xmlEscape(cell)}</t></is></c>")
            }
        }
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
        "<sheets><sheet name=\"Gorevler\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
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

private fun colLetter(index: Int): String {
    return if (index < 26) {
        ('A' + index).toString()
    } else {
        ('A' + (index / 26 - 1)).toString() + ('A' + (index % 26)).toString()
    }
}

private fun xmlEscape(s: String): String = s
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

@Composable
actual fun TaskNetworkImage(url: String, modifier: androidx.compose.ui.Modifier) {
    var imageBitmap by remember(url) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var isLoading by remember(url) { mutableStateOf(true) }

    LaunchedEffect(url) {
        if (url.isBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val isHttp = url.startsWith("http://") || url.startsWith("https://")
                val bmp = if (isHttp) {
                    val conn = java.net.URL(url).openConnection()
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    val bytes = conn.getInputStream().use { it.readBytes() }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else {
                    android.graphics.BitmapFactory.decodeFile(url)
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    imageBitmap = bmp?.asImageBitmap()
                    isLoading = false
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isLoading = false
                }
                e.printStackTrace()
            }
        }
    }

    Box(modifier = modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        val bitmap = imageBitmap
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = androidx.compose.ui.Modifier.fillMaxSize()
            )
        } else if (isLoading) {
            androidx.compose.material3.CircularProgressIndicator(modifier = androidx.compose.ui.Modifier.size(24.dp))
        } else {
            androidx.compose.material3.Text("Resim yüklenemedi", fontSize = 11.sp, color = androidx.compose.ui.graphics.Color.Gray)
        }
    }
}
