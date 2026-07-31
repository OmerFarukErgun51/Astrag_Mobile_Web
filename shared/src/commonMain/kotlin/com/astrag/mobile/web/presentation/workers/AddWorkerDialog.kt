package com.astrag.mobile.web.presentation.workers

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
import com.astrag.mobile.web.domain.model.Worker
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun AddWorkerDialog(
    lang: String,
    onDismiss: () -> Unit,
    onSave: (Worker) -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    var roleInput by remember { mutableStateOf(if (lang == "en") "Worker" else "İşçi") }
    var wageInput by remember { mutableStateOf("1200") } // Varsayılan 1200 TL yevmiye

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Localization.t("Yeni Personel Kaydı", lang),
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
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(Localization.t("Personel Adı Soyadı", lang)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = roleInput,
                    onValueChange = { roleInput = it },
                    label = { Text(Localization.t("Görevi / Rolü", lang)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = wageInput,
                    onValueChange = { wageInput = it },
                    label = { Text(Localization.t("Günlük Yevmiye Ücreti (TL)", lang)) },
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
                    val parsedWage = wageInput.toDoubleOrNull() ?: 1200.0
                    if (nameInput.isNotEmpty()) {
                        onSave(
                            Worker(
                                id = "wk_${(1000..9999).random()}",
                                name = nameInput,
                                role = roleInput,
                                dailyWage = parsedWage,
                                workDaysCount = 0
                            )
                        )
                    }
                }
            ) {
                Text(Localization.t("Kaydet", lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Vazgeç", lang), color = Color.Red)
            }
        },
        containerColor = Color.White
    )
}