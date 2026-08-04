package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.navigation.Localization

/** İzin Excel dışa aktarma kapsamı (fişlerdeki mantık gibi). */
enum class LeaveExportScope { ALL, WORKER_FOREMAN, ENGINEER }

private fun scopeLabel(scope: LeaveExportScope, lang: String): String = when (scope) {
    LeaveExportScope.ALL -> if (lang == "en") "All" else "Tümü"
    LeaveExportScope.WORKER_FOREMAN -> if (lang == "en") "Worker + Foreman" else "İşçi + Formen"
    LeaveExportScope.ENGINEER -> if (lang == "en") "Engineers only" else "Sadece Mühendis"
}

/** Role göre seçilebilir kapsamlar: yönetici/İK üç seçenek, mühendis sadece işçi+formen. */
private fun availableScopes(userRole: String): List<LeaveExportScope> = when (userRole) {
    "manager", "hr" -> listOf(LeaveExportScope.ALL, LeaveExportScope.WORKER_FOREMAN, LeaveExportScope.ENGINEER)
    "engineer" -> listOf(LeaveExportScope.WORKER_FOREMAN)
    else -> listOf(LeaveExportScope.ALL)
}

/**
 * İzin kayıtlarını Excel (.xlsx) olarak dışa aktarma penceresi.
 * Üstte role göre kapsam seçimi, altta "Görüntüle" (açar, klon yok) ve "İndir" (İndirilenler).
 */
@Composable
fun ExcelExportDialog(
    lang: String,
    userRole: String,
    onOpen: (LeaveExportScope) -> Unit,
    onDownload: (LeaveExportScope) -> Unit,
    onDismiss: () -> Unit
) {
    val scopes = remember(userRole) { availableScopes(userRole) }
    var scope by remember { mutableStateOf(scopes.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Localization.t("Dışa Aktar", lang),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        },
        text = {
            Column {
                Text(
                    text = if (lang == "en") "Which records to export?" else "Hangi kayıtlar aktarılsın?",
                    fontSize = 13.sp,
                    color = Color.DarkGray
                )
                Spacer(Modifier.height(8.dp))
                if (scopes.size == 1) {
                    // Tek kapsam (mühendis): bilgi metni
                    Text(
                        text = scopeLabel(scopes.first(), lang),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E88E5)
                    )
                } else {
                    scopes.forEach { s ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scope = s }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = scope == s, onClick = { scope = s })
                            Text(
                                text = scopeLabel(s, lang),
                                fontSize = 14.sp,
                                fontWeight = if (scope == s) FontWeight.Bold else FontWeight.Normal,
                                color = Color.Black
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onOpen(scope) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Localization.t("Excel Görüntüle", lang), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onDownload(scope) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Localization.t("Excel İndir", lang), fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(Localization.t("Vazgeç", lang), color = Color.Gray)
                }
            }
        },
        containerColor = Color.White
    )
}
