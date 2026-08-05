package com.astrag.mobile.web.presentation.login

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import astraguygulama.shared.generated.resources.Res
import astraguygulama.shared.generated.resources.astrag_logo
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.sin
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.auth.rememberGoogleAuthClient

// Giriş ekranı marka renkleri (elektrik/fiber teması) — tema toggle'ından bağımsız,
// giriş her zaman koyu markalı arka planda gösterilir.
private val BgTop = Color(0xFF0A1E30)      // derin elektrik lacivert
private val BgBottom = Color(0xFF050D16)   // neredeyse siyah
private val FiberCyan = Color(0xFF29B6F6)  // fiber/enerji hattı
private val FiberGlow = Color(0xFF64FFDA)  // akan ışık parıltısı
private val BrandRed = Color(0xFFFF2E00)   // AstraG kırmızısı
private val PanelBg = Color(0xFF0E2033)    // form paneli (düz, cam değil)
private val PanelBorder = Color(0xFF1E4460)
private val TextPrimary = Color(0xFFECF4FB)
private val TextSecondary = Color(0xFF8FA9BE)

// Kısa, benzersiz, aranabilir kullanıcı kodu (6 hane). Karışan 0/O/1/I çıkarıldı.
private fun generateShortId(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..6).map { chars.random() }.joinToString("")
}

@Composable
fun LoginScreen(
    registeredUsers: List<User>,
    onRegister: (User) -> Unit,
    onLoginSuccess: (User) -> Unit
) {
    var isRegisterMode by remember { mutableStateOf(false) }
    // Google ile giriş yapıldı ama kayıt bulunamadıysa, kayıt formunu bu bilgilerle önden doldur.
    var prefillEmail by remember { mutableStateOf("") }
    var prefillFirstName by remember { mutableStateOf("") }
    var prefillLastName by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        ElectricBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(48.dp))

            // Marka amblemi (gerçek logo) — hafif kırmızı halka parıltısıyla
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(BrandRed.copy(alpha = 0.28f), Color.Transparent)
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(Res.drawable.astrag_logo),
                    contentDescription = "AstraG",
                    modifier = Modifier.size(88.dp),
                    contentScale = ContentScale.Fit
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "AstraG",
                fontSize = 40.sp,
                fontWeight = FontWeight.Black,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Elektrik · Fiber · Metro Altyapı",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = FiberGlow,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                text = if (isRegisterMode) "Kayıt Ol" else "Şantiye Yönetim Sistemi",
                fontSize = 14.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 28.dp)
            )

            // Form paneli (düz koyu panel — cam değil)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PanelBg)
                    .border(1.dp, PanelBorder, RoundedCornerShape(18.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isRegisterMode) {
                    RegisterForm(
                        initialEmail = prefillEmail,
                        initialFirstName = prefillFirstName,
                        initialLastName = prefillLastName,
                        onRegister = onRegister,
                        onBackToLogin = { isRegisterMode = false }
                    )
                } else {
                    LoginForm(
                        registeredUsers = registeredUsers,
                        onLoginSuccess = onLoginSuccess,
                        onNeedRegister = { email, firstName, lastName ->
                            prefillEmail = email
                            prefillFirstName = firstName
                            prefillLastName = lastName
                            isRegisterMode = true
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Güvenli giriş: yalnızca Google hesabıyla.",
                fontSize = 11.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Elektrik/fiber temalı arka plan: koyu gradyan üzerinde akan enerji hatları (sinüs
 * eğrileri) ve hatlar boyunca kayan parlak ışık noktaları. Kablolardan geçen elektriği/
 * fiber optik veri akışını çağrıştırır. Hafif ve sürekli animasyonlu.
 */
@Composable
private fun ElectricBackground() {
    val transition = rememberInfiniteTransition(label = "flow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val lineCount = 6
            val amp = h * 0.035f
            val steps = 64

            for (line in 0 until lineCount) {
                val baseY = h * (0.12f + 0.15f * line)
                val freq = 1.4f + line * 0.25f
                val phaseOffset = line * 0.7f

                // Hat (soluk fiber çizgisi)
                val path = Path()
                for (i in 0..steps) {
                    val x = w * i / steps
                    val y = baseY + amp * sin((i.toFloat() / steps) * 2f * PI.toFloat() * freq + phaseOffset)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = FiberCyan.copy(alpha = 0.14f),
                    style = Stroke(width = 2f)
                )

                // Kayan parlak ışık noktası (elektrik/veri akışı)
                val p = (phase + line * 0.16f) % 1f
                val gx = w * p
                val gy = baseY + amp * sin(p * 2f * PI.toFloat() * freq + phaseOffset)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(FiberGlow.copy(alpha = 0.9f), Color.Transparent),
                        center = Offset(gx, gy),
                        radius = 26f
                    ),
                    radius = 26f,
                    center = Offset(gx, gy)
                )
                drawCircle(color = FiberGlow, radius = 3f, center = Offset(gx, gy))
            }
        }
    }
}

@Composable
private fun LoginForm(
    registeredUsers: List<User>,
    onLoginSuccess: (User) -> Unit,
    onNeedRegister: (email: String, firstName: String, lastName: String) -> Unit
) {
    var errorMessage by remember { mutableStateOf("") }

    // Google ile giriş: başarıda kayıtlılarla eşle; yoksa kayıt formuna yönlendir.
    val googleAuth = rememberGoogleAuthClient { authUser, error ->
        when {
            error != null -> errorMessage = error
            authUser != null -> {
                val match = registeredUsers.firstOrNull {
                    it.email.equals(authUser.email, ignoreCase = true)
                }
                if (match != null) {
                    onLoginSuccess(match)
                } else {
                    val parts = authUser.displayName.trim().split(" ")
                    val firstName = parts.firstOrNull() ?: ""
                    val lastName = if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
                    onNeedRegister(authUser.email, firstName, lastName)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Devam etmek için Google hesabınla giriş yap. Kayıtlı değilsen bir sonraki adımda hesabın oluşturulur.",
            fontSize = 12.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Button(
            onClick = { errorMessage = ""; googleAuth.signIn() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1F1F1F))
        ) {
            Text("G", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF4285F4))
            Spacer(modifier = Modifier.width(10.dp))
            Text("Google ile Giriş Yap", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = Color(0xFFFF8A80),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Start).padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun RegisterForm(
    initialEmail: String = "",
    initialFirstName: String = "",
    initialLastName: String = "",
    onRegister: (User) -> Unit,
    onBackToLogin: () -> Unit
) {
    var firstName by remember { mutableStateOf(initialFirstName) }
    var lastName by remember { mutableStateOf(initialLastName) }
    var phone by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    // E-posta Google'dan gelir ve DEĞİŞTİRİLEMEZ (güvenlik: kimse başkasının adresiyle kaydolamaz).
    val email = initialEmail

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        disabledTextColor = TextSecondary,
        focusedBorderColor = FiberCyan,
        unfocusedBorderColor = PanelBorder,
        disabledBorderColor = PanelBorder,
        focusedLabelColor = FiberCyan,
        unfocusedLabelColor = TextSecondary,
        disabledLabelColor = TextSecondary,
        cursorColor = FiberCyan,
        focusedContainerColor = Color(0xFF0B1A29),
        unfocusedContainerColor = Color(0xFF0B1A29),
        disabledContainerColor = Color(0xFF0B1A29)
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // Google hesabı (kilitli)
        OutlinedTextField(
            value = email, onValueChange = {}, enabled = false,
            label = { Text("Google Hesabı") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = firstName, onValueChange = { firstName = it; errorMessage = "" },
            label = { Text("İsim") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = lastName, onValueChange = { lastName = it; errorMessage = "" },
            label = { Text("Soyisim") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = phone, onValueChange = { phone = it; errorMessage = "" },
            label = { Text("Telefon Numarası") }, placeholder = { Text("05xx xxx xx xx") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Rolünü ve onayını yöneticin verecek. Kayıt sonrası onay bekleme ekranına yönlendirileceksin.",
            fontSize = 12.sp,
            color = TextSecondary
        )

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = Color(0xFFFF8A80),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val mail = email.trim()
                when {
                    firstName.isBlank() || lastName.isBlank() -> errorMessage = "İsim ve soyisim zorunludur."
                    !mail.endsWith("@gmail.com") -> errorMessage = "Geçerli bir Google hesabı gerekli."
                    phone.isBlank() -> errorMessage = "Telefon numarası zorunludur."
                    else -> onRegister(
                        User(
                            username = mail.substringBefore("@"),
                            email = mail,
                            name = firstName.trim(),
                            surname = lastName.trim(),
                            role = "", // rolü yönetici atayacak
                            phone = phone.trim(),
                            hireDate = "",
                            shortId = generateShortId()
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Kayıt Ol", fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onBackToLogin, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Girişe dön", color = FiberGlow)
        }
    }
}
