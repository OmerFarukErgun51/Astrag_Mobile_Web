package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.LeaveRequest
import com.astrag.mobile.web.presentation.navigation.Localization

private fun roleNameTr(role: String): String = when (role) {
    "manager" -> "Yönetici"
    "hr" -> "İK"
    "engineer" -> "Mühendis"
    "foreman" -> "Formen"
    "worker" -> "İşçi"
    else -> "Atanmadı"
}

@Composable
fun LeaveHistoryCard(
    request: LeaveRequest,
    isAdmin: Boolean,
    lang: String,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    canOverride: Boolean = false, // onaylı izni üst makam reddedebilir mi
    onEdit: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = "Tarih",
                        tint = Color(0xFFFFA726),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${request.startDate} - ${request.endDate}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val (statusText, statusBg, statusTextCol) = when (request.status) {
                    "approved" -> Triple(Localization.t("ONAYLANDI", lang), Color(0xFFE8F5E9).copy(alpha = 0.1f), Color(0xFF2E7D32))
                    "rejected" -> Triple(Localization.t("REDDEDİLDİ", lang), Color(0xFFFFEBEE).copy(alpha = 0.1f), Color(0xFFC62828))
                    else -> Triple(Localization.t("BEKLİYOR", lang), Color(0xFFFFF9C4).copy(alpha = 0.1f), Color(0xFFFFA726))
                }

                Box(
                    modifier = Modifier
                        .background(statusBg, RoundedCornerShape(4.dp))
                        .border(1.dp, statusTextCol.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusTextCol
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Çalışan • rütbe • izin türü • toplam gün
            Text(
                text = "${request.workerName}  •  ${roleNameTr(request.role)}  •  ${Localization.t(request.leaveType, lang)}  •  ${request.totalDays} ${Localization.t("gün", lang)}",
                fontSize = 12.sp,
                color = Color(0xFFBDBDBD)
            )

            // Açıklama yalnızca izin türünden farklı ek bir not girilmişse gösterilir
            if (request.employeeId.isNotBlank()) Text("İşçi no: ${request.employeeId} · Kaydeden: ${request.recordedByName}", fontSize = 11.sp, color = Color(0xFFBDBDBD))
            if (request.reason.isNotBlank() && request.reason != request.leaveType) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(6.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "${Localization.t("Açıklama", lang)}: ${request.reason}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Reddedildiyse yöneticinin yazdığı sebep (talep sahibi de görür)
            if (request.status == "rejected" && request.rejectionReason.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFC62828).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(0xFFC62828).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "${Localization.t("Reddetme Sebebi", lang)}: ${request.rejectionReason}",
                        fontSize = 13.sp,
                        color = Color(0xFFEF9A9A)
                    )
                }
            }

            when {
                // Bekleyen talep + yetkili → Onayla / Reddet butonları
                request.status == "pending" && isAdmin -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onReject,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(Localization.t("Reddet", lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = onApprove,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(Localization.t("Onayla", lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                // Karar verilmiş → butonlar yerine net sonuç çubuğu
                request.status != "pending" -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    val (barText, barColor) = if (request.status == "approved") {
                        Localization.t("Bu izin onaylandı", lang) to Color(0xFF2E7D32)
                    } else {
                        Localization.t("Bu izin reddedildi", lang) to Color(0xFFC62828)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(barColor.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                            .border(1.dp, barColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(barText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = barColor)
                        if (request.decidedBy.isNotBlank()) {
                            val whoLabel = if (request.status == "approved")
                                Localization.t("Onaylayan", lang) else Localization.t("Reddeden", lang)
                            val rankSuffix = if (request.decidedByRole.isNotBlank())
                                " • ${roleNameTr(request.decidedByRole)}" else ""
                            Text(
                                text = "$whoLabel: ${request.decidedBy}$rankSuffix",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = barColor.copy(alpha = 0.85f),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        // Üst makam: onaylı izni reddedebilir (gerekçeli/gerekçesiz)
                        if (request.status == "approved" && canOverride) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onReject,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(Localization.t("Reddet", lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                // Bekleyen talep + talep sahibi → onay bekleniyor bilgisi
                else -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFFA726).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                            .border(1.dp, Color(0xFFFFA726).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(Localization.t("Onay bekleniyor", lang), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFA726))
                    }
                }
            }

            if (onEdit != null && (request.status == "pending" || request.status == "approved")) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onEdit,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (lang == "en") "Edit Leave Dates" else "İzin Tarihlerini Düzenle", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
