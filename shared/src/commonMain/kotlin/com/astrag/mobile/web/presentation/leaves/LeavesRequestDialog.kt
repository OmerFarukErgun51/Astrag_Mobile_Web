package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.LeaveRequest // YENİ IMPORT

@Composable
fun LeaveRequestDialog(
    user: User,
    onDismiss: () -> Unit,
    onSend: (LeaveRequest) -> Unit
) {
    var tempStartDate by remember { mutableStateOf("2026-08-01") }
    var tempEndDate by remember { mutableStateOf("2026-08-03") }
    var tempReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Yeni İzin Talebi",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = tempStartDate,
                    onValueChange = { tempStartDate = it },
                    label = { Text("Başlangıç Tarihi") },
                    placeholder = { Text("YYYY-MM-DD") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = tempEndDate,
                    onValueChange = { tempEndDate = it },
                    label = { Text("Bitiş Tarihi") },
                    placeholder = { Text("YYYY-MM-DD") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = tempReason,
                    onValueChange = { tempReason = it },
                    label = { Text("İzin Nedeni / Gerekçesi") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tempReason.isNotEmpty()) {
                        onSend(
                            LeaveRequest(
                                id = "lv_${(1000..9999).random()}",
                                workerName = user.name,
                                role = user.role,
                                startDate = tempStartDate,
                                endDate = tempEndDate,
                                reason = tempReason,
                                status = "pending"
                            )
                        )
                    }
                }
            ) {
                Text("Talebi Gönder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal", color = Color.Red)
            }
        },
        containerColor = Color.White
    )
}