package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.assignableRolesFor
import com.astrag.mobile.web.domain.canDeleteWorkers
import com.astrag.mobile.web.domain.visiblePeopleFor
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization

private fun roleName(role: String): String = when (role) {
    "manager" -> "Yönetici"
    "hr" -> "İK"
    "foreman" -> "Formen"
    "engineer" -> "Mühendis"
    "worker" -> "İşçi"
    else -> "Atanmadı"
}

private fun fullName(person: User): String = "${person.name} ${person.surname}".trim()

@Composable
fun WorkersScreen(
    user: User,
    lang: String,
    people: List<User>,
    onApprove: (User, String) -> Unit,
    onDelete: (User) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    // Önce rol bazlı görünürlük: kullanıcı yalnızca yetkisi dahilindekileri görür.
    val visible = visiblePeopleFor(user, people)
    // Bu kullanıcının onay sırasında atayabileceği roller (etiketleriyle).
    val assignable = assignableRolesFor(user.role).map { it to roleName(it) }
    val canDelete = canDeleteWorkers(user.role)

    val filtered = visible.filter { p ->
        fullName(p).contains(searchQuery, ignoreCase = true) ||
            p.email.contains(searchQuery, ignoreCase = true) ||
            p.shortId.contains(searchQuery, ignoreCase = true) ||
            roleName(p.role).contains(searchQuery, ignoreCase = true)
    }
    // Onay bekleyenler ayrı üst grup; onaylılar role göre 4 kategoriye ayrılır (İK, Mühendis, Formen, İşçi).
    // Hangi kategorilerin görüneceği zaten visiblePeopleFor ile yetkiye göre sınırlıdır.
    val pending = filtered.filter { it.workspaceStatus == "pending" || it.role.isBlank() }
    val approved = filtered.filter { !(it.workspaceStatus == "pending" || it.role.isBlank()) }
    val roleOrder = listOf("hr", "engineer", "foreman", "worker")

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
                    text = if (visible.isEmpty())
                        Localization.t("Henüz görüntülenecek çalışan yok.", lang)
                    else Localization.t("Aranan kriterlere uygun çalışan bulunamadı.", lang),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Onay bekleyenler (rolü henüz atanmamış) — üstte
                if (pending.isNotEmpty()) {
                    item { CategoryHeader(Localization.t("Onay Bekleyen", lang), pending.size, Color(0xFFFF7043)) }
                    items(pending) { person ->
                        PersonCard(person, lang, assignable, canDelete,
                            onApprove = { role -> onApprove(person, role) }, onDelete = { onDelete(person) })
                    }
                }
                // Rol kategorileri (yalnız içinde kişi olanlar görünür)
                roleOrder.forEach { role ->
                    val group = approved.filter { it.role == role }
                    if (group.isNotEmpty()) {
                        item { CategoryHeader(roleName(role), group.size, roleColor(role)) }
                        items(group) { person ->
                            PersonCard(person, lang, assignable, canDelete,
                                onApprove = { role2 -> onApprove(person, role2) }, onDelete = { onDelete(person) })
                        }
                    }
                }
            }
        }
    }
}

/** Rolün ayırt edici rengi (kategori başlığı + ManagerPanel sayılarıyla tutarlı). */
private fun roleColor(role: String): Color = when (role) {
    "engineer" -> Color(0xFF1E88E5)
    "hr" -> Color(0xFFBA68C8)
    "foreman" -> Color(0xFF26A69A)
    "worker" -> Color(0xFFFFA726)
    else -> Color(0xFF90A4AE)
}

/** Kategori başlığı: renkli rozet içinde "Kategori • sayı". */
@Composable
private fun CategoryHeader(title: String, count: Int, accent: Color) {
    Box(
        modifier = Modifier
            .background(accent.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = "$title  •  $count",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun PersonCard(
    person: User,
    lang: String,
    assignableRoles: List<Pair<String, String>>,
    canDelete: Boolean,
    onApprove: (String) -> Unit,
    onDelete: () -> Unit
) {
    val isPending = person.workspaceStatus == "pending"
    var showConfirm by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf<String?>(null) }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(Localization.t("Çalışanı sil", lang)) },
            text = { Text("${fullName(person)} ${Localization.t("kaydını silmek istediğine emin misin?", lang)}") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; onDelete() }) {
                    Text(Localization.t("Sil", lang), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(Localization.t("İptal", lang))
                }
            }
        )
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (isPending) Color(0xFFFFA726) else null
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = fullName(person),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isPending) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFFFA726).copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = Localization.t("Onay bekliyor", lang),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFA726)
                        )
                    }
                } else {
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
                if (canDelete) {
                    IconButton(onClick = { showConfirm = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = Localization.t("Sil", lang),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            InfoRow(label = Localization.t("Gmail", lang), value = person.email)
            if (person.phone.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                InfoRow(label = Localization.t("Telefon", lang), value = person.phone)
            }
            if (person.createdAt.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                InfoRow(label = Localization.t("Kayıt Tarihi", lang), value = person.createdAt)
            }
            if (person.shortId.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                InfoRow(label = Localization.t("ID", lang), value = person.shortId)
            }

            // Onay bekleyen için: rol seç + Onayla
            if (isPending) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = Localization.t("Rol ata ve onayla:", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    assignableRoles.chunked(2).forEach { rowRoles ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowRoles.forEach { (roleKey, roleLabel) ->
                                val isSel = roleKey == selectedRole
                                Button(
                                    onClick = { selectedRole = roleKey },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSel) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
                                    ),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    Text(roleLabel, fontSize = 12.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                            if (rowRoles.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { selectedRole?.let { onApprove(it) } },
                    enabled = selectedRole != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(Localization.t("Onayla ve Gruba Al", lang), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(text = "$label: ", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
    }
}
