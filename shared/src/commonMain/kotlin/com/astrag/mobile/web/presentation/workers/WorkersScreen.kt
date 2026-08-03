package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.navigation.Localization

private fun roleName(role: String): String = when (role) {
    "manager" -> "Yönetici"
    "hr" -> "İK"
    "foreman" -> "Formen"
    "engineer" -> "Mühendis"
    "worker" -> "İşçi"
    else -> role
}

@Composable
fun WorkersScreen(user: User, lang: String, people: List<User>) {
    var searchQuery by remember { mutableStateOf("") }

    val filtered = people.filter { p ->
        p.name.contains(searchQuery, ignoreCase = true) ||
            p.email.contains(searchQuery, ignoreCase = true) ||
            roleName(p.role).contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        WorkersHeader(lang = lang)

        WorkersSearchBar(
            query = searchQuery,
            lang = lang,
            onQueryChange = { searchQuery = it }
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (people.isEmpty())
                        Localization.t("Henüz kayıtlı çalışan yok.", lang)
                    else Localization.t("Aranan kriterlere uygun çalışan bulunamadı.", lang),
                    color = Color.Gray,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered) { person ->
                    PersonCard(person = person, lang = lang)
                }
            }
        }
    }
}

@Composable
private fun PersonCard(person: User, lang: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
        border = BorderStroke(1.dp, Color(0xFF333333))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = person.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = roleName(person.role),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            InfoRow(label = Localization.t("Gmail", lang), value = person.email)
            if (person.phone.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                InfoRow(label = Localization.t("Telefon", lang), value = person.phone)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(text = "$label: ", fontSize = 13.sp, color = Color.Gray)
        Text(text = value, fontSize = 13.sp, color = Color.LightGray, fontWeight = FontWeight.Medium)
    }
}
