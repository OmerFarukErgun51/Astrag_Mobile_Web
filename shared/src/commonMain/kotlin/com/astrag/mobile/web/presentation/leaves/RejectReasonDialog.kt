package com.astrag.mobile.web.presentation.leaves

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.navigation.Localization

/**
 * İzin talebini reddederken sebebini yazdıran pencere.
 * Yazılan sebep talep sahibine bildirim olarak iletilir.
 */
@Composable
fun RejectReasonDialog(
    workerName: String,
    lang: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Localization.t("İzin Talebini Reddet", lang),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        },
        text = {
            Column {
                Text(
                    text = "$workerName ${Localization.t("adlı çalışanın talebini reddediyorsunuz. Sebebini yazın; çalışan bu mesajı görecek.", lang)}",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(Localization.t("Reddetme Sebebi", lang)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black,
                        focusedLabelColor = Color(0xFFC62828),
                        unfocusedLabelColor = Color.Gray,
                        focusedBorderColor = Color(0xFFC62828),
                        unfocusedBorderColor = Color.LightGray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (reason.isNotBlank()) onConfirm(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                enabled = reason.isNotBlank()
            ) {
                Text(Localization.t("Reddet", lang), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Localization.t("Vazgeç", lang), color = Color.Gray)
            }
        },
        containerColor = Color.White
    )
}
