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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import com.astrag.mobile.web.domain.PRIVACY_POLICY_URL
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

// Giriş ekranı BEYAZ arka planlı; marka + fiber/elektrik kimliği açık tonlarda korunur.
private val PageBg = Color(0xFFFFFFFF)
private val Ink = Color(0xFF10222F)        // ana koyu metin
private val InkSoft = Color(0xFF5B7183)    // ikincil metin
private val AccentBlue = Color(0xFF0288D1) // elektrik mavisi
private val FiberSoft = Color(0xFF29B6F6)  // arka plan fiber çizgisi (düşük alpha)
private val BrandRed = Color(0xFFFF2E00)   // AstraG kırmızısı
private val FieldBg = Color(0xFFF3F6F9)
private val LineSoft = Color(0xFFE1E8EE)

// Kısa, benzersiz, aranabilir kullanıcı kodu (6 hane). Karışan 0/O/1/I çıkarıldı.
private fun generateShortId(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..6).map { chars.random() }.joinToString("")
}

@Composable
fun LoginScreen(
    // Girişte bulut doğrulaması (bayat listeye güvenme). onResult(user, error):
    // error==null&&user!=null → var; error==null&&user==null → yok; error!=null → okuma başarısız.
    lookupUser: (email: String, onResult: (User?, String?) -> Unit) -> Unit,
    onRegister: (User, (Boolean, String?) -> Unit) -> Unit,
    onLoginSuccess: (User) -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var isRegisterMode by remember { mutableStateOf(false) }
    // Google ile giriş yapıldı ama kayıt bulunamadıysa, kayıt formunu bu bilgilerle önden doldur.
    var prefillEmail by remember { mutableStateOf("") }
    var prefillFirstName by remember { mutableStateOf("") }
    var prefillLastName by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize().background(PageBg)) {
        LoginBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(40.dp))

            // Marka amblemi (gerçek logo) — yumuşak kırmızı halka parıltısıyla
            Box(
                modifier = Modifier
                    .size(168.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(BrandRed.copy(alpha = 0.14f), Color.Transparent)
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(Res.drawable.astrag_logo),
                    contentDescription = "AstraG",
                    modifier = Modifier.size(140.dp),
                    contentScale = ContentScale.Fit
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "AstraG",
                fontSize = 52.sp,
                fontWeight = FontWeight.Black,
                color = Ink,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Elektrik · Fiber · Metro Altyapı",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = AccentBlue,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                text = if (isRegisterMode) "Kayıt Ol" else "Şantiye Yönetim Sistemi",
                fontSize = 14.sp,
                color = InkSoft,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (isRegisterMode) {
                RegisterForm(
                    initialEmail = prefillEmail,
                    initialFirstName = prefillFirstName,
                    initialLastName = prefillLastName,
                    onRegister = onRegister,
                    onBackToLogin = { isRegisterMode = false }
                )
            } else {
                GoogleButton(
                    lookupUser = lookupUser,
                    onLoginSuccess = onLoginSuccess,
                    onNeedRegister = { email, firstName, lastName ->
                        prefillEmail = email
                        prefillFirstName = firstName
                        prefillLastName = lastName
                        isRegisterMode = true
                    }
                )
            }

            Spacer(modifier = Modifier.height(28.dp))
            TextButton(onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) }) {
                Text("Gizlilik Politikası", color = InkSoft)
            }
            Text(
                text = "Metro projelerinde elektrik & fiber altyapı",
                fontSize = 11.sp,
                color = InkSoft,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/**
 * Beyaz zemin üzerinde çok hafif fiber/enerji motifi: üst bölgede soluk mavi
 * dalgalar ve yavaşça akan küçük ışık noktaları. Marka kimliğini korur, sade kalır.
 */
@Composable
private fun LoginBackdrop() {
    val transition = rememberInfiniteTransition(label = "flow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val twoPi = 2f * PI.toFloat()
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val amp = h * 0.05f          // daha büyük dalgalar
        val steps = 90
        val lineCount = 6

        for (line in 0 until lineCount) {
            val baseY = h * (0.10f + 0.145f * line)   // ekranın geneline yayılır
            val freq = 1.1f + line * 0.35f
            val phaseOffset = line * 0.9f
            // Dalga zamanla yatay kayar → akan enerji hissi
            val travel = phase * twoPi

            val path = Path()
            for (i in 0..steps) {
                val x = w * i / steps
                val y = baseY + amp * sin((i.toFloat() / steps) * twoPi * freq + phaseOffset + travel)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            // Daha belirgin: enine gradyanlı, kalın çizgi
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    listOf(
                        FiberSoft.copy(alpha = 0.10f),
                        AccentBlue.copy(alpha = 0.32f),
                        FiberSoft.copy(alpha = 0.10f)
                    )
                ),
                style = Stroke(width = 3.5f)
            )

            // Hat boyunca akan parlak ışık noktası (parıltılı)
            val p = (phase + line * 0.16f) % 1f
            val gx = w * p
            val gy = baseY + amp * sin(p * twoPi * freq + phaseOffset + travel)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AccentBlue.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(gx, gy),
                    radius = 24f
                ),
                radius = 24f,
                center = Offset(gx, gy)
            )
            drawCircle(color = AccentBlue, radius = 4.5f, center = Offset(gx, gy))
        }
    }
}

@Composable
private fun GoogleButton(
    lookupUser: (email: String, onResult: (User?, String?) -> Unit) -> Unit,
    onLoginSuccess: (User) -> Unit,
    onNeedRegister: (email: String, firstName: String, lastName: String) -> Unit
) {
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val googleAuth = rememberGoogleAuthClient { authUser, error ->
        when {
            error != null -> { isLoading = false; errorMessage = error }
            authUser != null -> {
                // Soyad TEK kelime (son kelime); isim ÇOK kelimeli olabilir (öncesi hepsi).
                // Ör. "Ahmet Can Yıldız" → isim "Ahmet Can", soyad "Yıldız".
                val parts = authUser.displayName.trim().split(" ").filter { it.isNotBlank() }
                val firstName = if (parts.size > 1) parts.dropLast(1).joinToString(" ") else (parts.firstOrNull() ?: "")
                val lastName = if (parts.size > 1) parts.last() else ""
                // Giriş kararını BELLEKTEKİ listeye değil, buluttan TAZE okumaya dayandır.
                // Böylece kendi hesabını silen kullanıcı, bayat kayıtla eşleşip onaysız giremez.
                lookupUser(authUser.email) { fresh, readError ->
                    isLoading = false
                    when {
                        // Bulut hatası kayıt yok demek değildir; eski hesapla veya boş kayıtla ilerleme.
                        readError != null -> {
                            errorMessage = "Kullanıcı kaydı kontrol edilemedi. Tekrar deneyin. $readError"
                        }
                        fresh != null && !fresh.isActive -> {
                            errorMessage = "Hesabınız devre dışı. Yöneticinizle iletişime geçin."
                        }
                        fresh != null && com.astrag.mobile.web.domain.needsRegistrationDetails(fresh) ->
                            onNeedRegister(authUser.email, fresh.name.ifBlank { firstName }, fresh.surname.ifBlank { lastName })
                        // Bulutta kayıt var → giriş.
                        fresh != null -> onLoginSuccess(fresh)
                        // Bulutta kayıt yok (silinmiş/hiç yok) → kaydol (onay bekler).
                        else -> onNeedRegister(authUser.email, firstName, lastName)
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = { errorMessage = ""; isLoading = true; googleAuth.signIn() },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, LineSoft),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = AccentBlue,
                    strokeWidth = 2.5.dp
                )
            } else {
                Text("G", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF4285F4))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Google ile Giriş Yap", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = Color(0xFFD32F2F),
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
    onRegister: (User, (Boolean, String?) -> Unit) -> Unit,
    onBackToLogin: () -> Unit
) {
    var firstName by remember { mutableStateOf(initialFirstName) }
    var lastName by remember { mutableStateOf(initialLastName) }
    var phone by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    // E-posta Google'dan gelir ve DEĞİŞTİRİLEMEZ (güvenlik: kimse başkasının adresiyle kaydolamaz).
    val email = initialEmail

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Ink,
        unfocusedTextColor = Ink,
        disabledTextColor = InkSoft,
        focusedBorderColor = AccentBlue,
        unfocusedBorderColor = LineSoft,
        disabledBorderColor = LineSoft,
        focusedLabelColor = AccentBlue,
        unfocusedLabelColor = InkSoft,
        disabledLabelColor = InkSoft,
        cursorColor = AccentBlue,
        focusedContainerColor = FieldBg,
        unfocusedContainerColor = FieldBg,
        disabledContainerColor = Color(0xFFEDF1F4)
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
            // Sadece rakam kabul edilir, 11 haneyle sınırlıdır (0 + 10 hane) — harf veya
            // rastgele uzunlukta bir "numara" ile kayıt olunamasın diye girişte filtrelenir.
            value = phone,
            onValueChange = { input -> phone = input.filter { it.isDigit() }.take(11); errorMessage = "" },
            label = { Text("Telefon Numarası") }, placeholder = { Text("05xx xxx xx xx") },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(), colors = fieldColors
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Rolünü ve onayını yöneticin verecek. Kayıt sonrası onay bekleme ekranına yönlendirileceksin.",
            fontSize = 12.sp,
            color = InkSoft
        )

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = Color(0xFFD32F2F),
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
                    !mail.contains("@") || !mail.contains(".") || mail.contains(" ") || mail.length < 5 ->
                        errorMessage = "Geçerli bir e-posta adresi girin."
                    phone.isBlank() -> errorMessage = "Telefon numarası zorunludur."
                    phone.length != 11 || !phone.startsWith("0") ->
                        errorMessage = "Geçerli bir telefon numarası girin (0 ile başlayan 11 haneli)."
                    else -> {
                        isSaving = true
                        onRegister(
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
                        ) { success, error ->
                            isSaving = false
                            if (!success) errorMessage = error ?: "Kayıt kaydedilemedi. Tekrar deneyin."
                        }
                    }
                }
            },
            enabled = !isSaving,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(if (isSaving) "Kaydediliyor…" else "Kayıt Ol", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        TextButton(onClick = onBackToLogin, enabled = !isSaving, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Girişe dön", color = AccentBlue)
        }
    }
}
