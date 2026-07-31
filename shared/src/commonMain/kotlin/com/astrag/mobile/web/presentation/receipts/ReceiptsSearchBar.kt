package com.astrag.mobile.web.presentation.receipts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.astrag.mobile.web.presentation.navigation.Localization

/** Fişleri isim (işletme) veya ID (FIS-xxxxx) ile filtrelemek için koyu temalı arama alanı. */
@Composable
fun ReceiptsSearchBar(query: String, onQueryChange: (String) -> Unit, lang: String) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(Localization.t("İsim veya ID ile ara", lang), color = Color.Gray) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
        singleLine = true,
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = Color(0xFF262626),
            unfocusedContainerColor = Color(0xFF262626),
            focusedBorderColor = Color(0xFF1E88E5),
            unfocusedBorderColor = Color(0xFF333333),
            cursorColor = Color(0xFF1E88E5)
        ),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    )
}
