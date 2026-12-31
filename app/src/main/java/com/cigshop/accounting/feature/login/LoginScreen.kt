package com.cigshop.accounting.feature.login

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.cigshop.accounting.R
import com.cigshop.accounting.core.auth.AuthStartState
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.subscription.SubscriptionManager
import com.cigshop.accounting.feature.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LoginScreen(
    authState: AuthStartState,
    onAuthenticated: () -> Unit,
    onRetryInternet: () -> Unit = {},
    onPinSet: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showRegister by remember { mutableStateOf(false) }
    var pendingWelcomeName by remember { mutableStateOf<String?>(null) }

    // Welcome dialog after registration
    val welcomeMsg = com.cigshop.accounting.core.subscription.SubscriptionManager.welcomeMessage
    if (pendingWelcomeName != null && welcomeMsg.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { pendingWelcomeName = null; onAuthenticated() },
            title = { Text("👋 مرحباً ${pendingWelcomeName}!", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
            text = { Text(welcomeMsg, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(onClick = { pendingWelcomeName = null; onAuthenticated() }, modifier = Modifier.fillMaxWidth()) {
                    Text("ابدأ الآن")
                }
            }
        )
        return
    }

    when {
        authState == AuthStartState.NEEDS_INTERNET -> NoInternetScreen(onRetry = onRetryInternet, modifier = modifier)
        authState == AuthStartState.FIRST_SETUP && !showRegister -> WelcomeScreen(
            onRegister = { showRegister = true },
            modifier = modifier
        )
        // Register screen — accessible from both FIRST_SETUP and HAS_USERS
        showRegister -> RegisterScreen(
            onRegistered = { name, phone, password, cloudResult ->
                // Clear any leftover data from previous user on this device while preserving new session
                val newSession = cloudResult?.session
                CurrentUser.logout()
                if (newSession != null) {
                    com.cigshop.accounting.core.auth.AuthSessionManager.saveSession(newSession)
                }
                val newUser = if (cloudResult?.user != null) {
                    UserAccountStore.replaceFromCloud(cloudResult.shopUsers.ifEmpty { listOf(cloudResult.user) })
                    cloudResult.user
                } else {
                    UserAccountStore.addLocalOnly(
                        com.cigshop.accounting.core.auth.UserAccount(
                            id = "1",
                            name = name,
                            phone = phone,
                            password = UserAccountStore.hashPassword(password),
                            role = "سوبر أدمن",
                            ownerPhone = phone
                        )
                    )
                }
                CurrentUser.user = newUser
                onPinSet(phone)
                // Show welcome message if available, otherwise navigate directly
                val msg = com.cigshop.accounting.core.subscription.SubscriptionManager.welcomeMessage
                if (msg.isNotBlank()) pendingWelcomeName = name
                else onAuthenticated()
            },
            onBack = { showRegister = false },
            modifier = modifier
        )
        authState == AuthStartState.HAS_USERS -> LoginFormScreen(
            onAuthenticated = onAuthenticated,
            onRegister = { showRegister = true },
            modifier = modifier
        )
        else -> LoginFormScreen(
            onAuthenticated = onAuthenticated,
            onRegister = { showRegister = true },
            modifier = modifier
        )
    }
}

@Composable
private fun LoginFormScreen(
    onAuthenticated: () -> Unit,
    onRegister: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefsRepo = remember { UserPreferencesRepository(context) }
    val scope = rememberCoroutineScope()

    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    // Load saved credentials asynchronously
    LaunchedEffect(Unit) {
        val savedPhone = prefsRepo.rememberedPhone.first()
        val savedPassword = prefsRepo.rememberedPassword.first()
        if (savedPhone.isNotBlank()) {
            val localUser = UserAccountStore.findByCredentials(savedPhone, savedPassword)
            if (localUser == null) {
                // Saved user no longer exists locally — clear stale credentials
                prefsRepo.clearRememberedPhone()
                prefsRepo.clearRememberedPassword()
            } else {
                phone = savedPhone
                password = savedPassword
                rememberMe = true
            }
        }
    }

    // Entrance animation
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val cardAlpha by animateFloatAsState(if (appeared) 1f else 0f, tween(600), label = "cardAlpha")
    val cardOffset by animateFloatAsState(if (appeared) 0f else 60f, tween(500), label = "cardOffset")

    // Logo animations
    val logoAlpha by animateFloatAsState(if (appeared) 1f else 0f, tween(800), label = "logoAlpha")
    val logoOffset by animateFloatAsState(if (appeared) 0f else -40f, tween(700), label = "logoOffset")
    val logoScale by animateFloatAsState(if (appeared) 1f else 0.5f, tween(700), label = "logoScale")

    // Floating animation for logo
    val infiniteTransition = rememberInfiniteTransition(label = "float")
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatOffset"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF000613), // Navy
                        Color(0xFF001F3F), // DeepNavy
                        Color(0xFF00335A)  // Lighter navy
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(20.dp))

            // Logo area with animations
            Image(
                painter = painterResource(id = R.drawable.login_header),
                contentDescription = "متجري",
                modifier = Modifier
                    .size(180.dp)
                    .graphicsLayer {
                        alpha = logoAlpha
                        translationY = logoOffset + floatOffset
                        scaleX = logoScale
                        scaleY = logoScale
                    },
                contentScale = ContentScale.Fit
            )

            Spacer(Modifier.height(12.dp))
            Text(
                SettingsStore.shopName,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                ),
                color = Color.White,
                modifier = Modifier.graphicsLayer {
                    alpha = logoAlpha
                    translationY = logoOffset
                }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "نظام إدارة الحسابات",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFAAC7FF),
                modifier = Modifier.graphicsLayer {
                    alpha = logoAlpha
                    translationY = logoOffset
                }
            )

            Spacer(Modifier.height(28.dp))

            // Login card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = cardAlpha
                        translationY = cardOffset
                    }
                    .shadow(16.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "تسجيل الدخول",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(24.dp))

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                        label = { Text("رقم الهاتف") },
                        placeholder = { Text("0590000000") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFFF7A2E),
                            focusedLabelColor = Color(0xFFFF7A2E)
                        )
                    )
                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; error = "" },
                        label = { Text("كلمة المرور") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(
                                    if (passwordVisible) "إخفاء" else "إظهار",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFF7A2E)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFFF7A2E),
                            focusedLabelColor = Color(0xFFFF7A2E)
                        )
                    )

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text("تذكرني", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = rememberMe,
                            onCheckedChange = { rememberMe = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = Color(0xFFFF7A2E),
                                checkedThumbColor = Color.White
                            )
                        )
                    }

                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                error,
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Start
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            isLoading = true
                            scope.launch {
                                val trimmedPhone = phone.trim()
                                val isConfigured = com.cigshop.accounting.core.sync.SupabaseClient.isConfigured()
                                val hasInternet = if (isConfigured) {
                                    withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.cigshop.accounting.core.sync.SupabaseClient.isNetworkAvailable(context)
                                    }
                                } else false

                                val lastVerified = prefsRepo.getLastVerifiedAt()
                                val daysSinceVerified = (System.currentTimeMillis() - lastVerified) / (1000 * 60 * 60 * 24)
                                val GRACE_DAYS = 30L

                                if (isConfigured && hasInternet) {
                                    val res = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.cigshop.accounting.core.auth.AuthSessionManager.loginBlocking(trimmedPhone, password)
                                    }
                                    if (res.ok && res.user != null) {
                                        val authenticatedUser = if (res.user.password.startsWith("v3:")) {
                                            res.user
                                        } else {
                                            res.user.copy(password = UserAccountStore.hashPassword(password))
                                        }
                                        val mergedUsers = res.shopUsers.ifEmpty { listOf(authenticatedUser) }.map { u ->
                                            if (u.phone == authenticatedUser.phone) authenticatedUser else u
                                        }
                                        UserAccountStore.replaceFromCloud(mergedUsers)

                                        val ownerPhone = authenticatedUser.ownerPhone.ifBlank { authenticatedUser.phone }
                                        prefsRepo.setLastVerifiedAt(System.currentTimeMillis())
                                        SubscriptionManager.fetchFromCloud(ownerPhone)
                                        SubscriptionManager.fetchPlatformLimits()
                                        com.cigshop.accounting.core.subscription.FeatureFlagManager.fetchFlags()

                                        if (rememberMe) {
                                            prefsRepo.setRememberedPhone(trimmedPhone)
                                            prefsRepo.setRememberedPassword(password)
                                        } else {
                                            prefsRepo.clearRememberedPhone()
                                            prefsRepo.clearRememberedPassword()
                                        }

                                        CurrentUser.user = authenticatedUser
                                        onAuthenticated()
                                        return@launch
                                    } else if (!res.isNetworkError) {
                                        if (res.statusCode == 403) {
                                            UserAccountStore.users.firstOrNull { it.phone == trimmedPhone }?.let {
                                                UserAccountStore.removeLocalOnly(it.id)
                                            }
                                            prefsRepo.clearRememberedPhone()
                                            prefsRepo.clearRememberedPassword()
                                        }
                                        error = res.errorMessage.ifBlank { "رقم الهاتف أو كلمة المرور غير صحيحة" }
                                        isLoading = false
                                        return@launch
                                    }
                                    // If network error despite connectivity flag, fall through to offline check within grace period
                                }

                                // Offline fallback (or unconfigured offline-only build)
                                val localUser = UserAccountStore.findByCredentials(trimmedPhone, password)
                                if (localUser == null) {
                                    error = if (isConfigured && !hasInternet) {
                                        "تعذر التحقق دون إنترنت — تحقق من رقم الهاتف وكلمة المرور أو اتصل بالإنترنت"
                                    } else {
                                        "رقم الهاتف أو كلمة المرور غير صحيحة"
                                    }
                                    isLoading = false
                                    return@launch
                                }
                                if (isConfigured && (lastVerified == 0L || daysSinceVerified > GRACE_DAYS)) {
                                    error = "يرجى الاتصال بالإنترنت لتسجيل الدخول لأول مرة أو تجديد الجلسة."
                                    isLoading = false
                                    return@launch
                                }

                                if (rememberMe) {
                                    prefsRepo.setRememberedPhone(trimmedPhone)
                                    prefsRepo.setRememberedPassword(password)
                                } else {
                                    prefsRepo.clearRememberedPhone()
                                    prefsRepo.clearRememberedPassword()
                                }

                                CurrentUser.user = localUser
                                onAuthenticated()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF7A2E)
                        ),
                        enabled = !isLoading && phone.isNotBlank()
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text(
                                "دخول",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Forgot password
            TextButton(onClick = {
                val msg = "مرحبا، نسيت كلمة المرور لحسابي في تطبيق متجري.\nرقم الهاتف: ${phone.ifBlank { "غير محدد" }}"
                val url = "https://wa.me/972598096294?text=${java.net.URLEncoder.encode(msg, "UTF-8")}"
                try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (_: Exception) {}
            }) {
                Text("🔑 نسيت كلمة المرور؟", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFFFF7A2E))
            }

            // Register link
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "مستخدم جديد؟",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8899BB)
                )
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onRegister) {
                    Text(
                        "إنشاء حساب",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFFF7A2E)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "متجري v1.0",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF667A99)
            )
        }
    }
}

@Composable
private fun WelcomeScreen(
    onRegister: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF000613), Color(0xFF001F3F), Color(0xFF00335A))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(60.dp))

            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFF7A2E), Color(0xFFA04100)))),
                contentAlignment = Alignment.Center
            ) { Text("🏪", fontSize = 48.sp) }

            Spacer(Modifier.height(16.dp))
            Text(
                "مرحباً بك في متجري",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "نظام إدارة المحلات والحسابات",
                style = MaterialTheme.typography.bodyLarge, color = Color(0xFFAAC7FF),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(40.dp))

            // Feature highlights
            val features = listOf(
                "📦" to "إدارة المخزون والمنتجات",
                "💰" to "تتبع المبيعات والمشتريات",
                "📊" to "تقارير وإحصائيات مفصلة",
                "📱" to "يعمل بدون إنترنت"
            )
            features.forEach { (icon, text) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(icon, fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(text, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                }
            }

            Spacer(Modifier.height(40.dp))

            Button(
                onClick = onRegister,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7A2E))
            ) {
                Text("إنشاء حساب جديد", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "🆓 ابدأ مجاناً — بدون رسوم",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF88AADD),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))
            Text("متجري v1.0", style = MaterialTheme.typography.bodySmall, color = Color(0xFF667A99))
        }
    }
}

@Composable
private fun RegisterScreen(
    onRegistered: (name: String, phone: String, password: String, cloudResult: com.cigshop.accounting.core.auth.AuthResult?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF000613), Color(0xFF001F3F), Color(0xFF00335A))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(20.dp))

            // Back button
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onBack) {
                    Text("→ رجوع", color = Color(0xFFAAC7FF), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier.size(80.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFF7A2E), Color(0xFFA04100)))),
                contentAlignment = Alignment.Center
            ) { Text("📝", fontSize = 36.sp) }

            Spacer(Modifier.height(12.dp))
            Text(
                SettingsStore.shopName,
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text("إنشاء حساب جديد", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFAAC7FF))

            Spacer(Modifier.height(24.dp))

            Card(
                modifier = Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("بيانات الحساب", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(4.dp))
                    Text("سيتم إنشاء حسابك بخطة مجانية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))

                    OutlinedTextField(
                        value = name, onValueChange = { name = it; error = "" },
                        label = { Text("اسم صاحب المحل") },
                        leadingIcon = { Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFF7A2E), focusedLabelColor = Color(0xFFFF7A2E))
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                        label = { Text("رقم الهاتف") }, placeholder = { Text("0590000000") },
                        leadingIcon = { Icon(Icons.Default.Phone, null, tint = MaterialTheme.colorScheme.primary) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFF7A2E), focusedLabelColor = Color(0xFFFF7A2E))
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it; error = "" },
                        label = { Text("كلمة المرور") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary) },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = { TextButton(onClick = { passwordVisible = !passwordVisible }) { Text(if (passwordVisible) "إخفاء" else "إظهار", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF7A2E)) } },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFF7A2E), focusedLabelColor = Color(0xFFFF7A2E))
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPassword, onValueChange = { confirmPassword = it; error = "" },
                        label = { Text("تأكيد كلمة المرور") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFFF7A2E), focusedLabelColor = Color(0xFFFF7A2E))
                    )

                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), shape = RoundedCornerShape(10.dp)) {
                            Text(error, modifier = Modifier.padding(12.dp).fillMaxWidth(), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Start)
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // Free plan info card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1929)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("🆓 الخطة المجانية تشمل:", style = MaterialTheme.typography.labelLarge, color = Color(0xFFAAC7FF))
                            Spacer(Modifier.height(8.dp))
                            Text("• حتى 30 منتج", style = MaterialTheme.typography.bodySmall, color = Color(0xFF88AADD))
                            Text("• حتى 50 معاملة شهرياً", style = MaterialTheme.typography.bodySmall, color = Color(0xFF88AADD))
                            Text("• مستخدم واحد", style = MaterialTheme.typography.bodySmall, color = Color(0xFF88AADD))
                            Text("• بدون مزامنة سحابية", style = MaterialTheme.typography.bodySmall, color = Color(0xFF88AADD))
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            when {
                                name.isBlank() -> error = "أدخل الاسم"
                                phone.isBlank() -> error = "أدخل رقم الهاتف"
                                phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                                password.length < 6 -> error = "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
                                password != confirmPassword -> error = "كلمة المرور غير متطابقة"
                                else -> {
                                    isLoading = true
                                    scope.launch {
                                        val trimmedName = name.trim()
                                        val trimmedPhone = phone.trim()
                                        val isConfigured = com.cigshop.accounting.core.sync.SupabaseClient.isConfigured()
                                        if (isConfigured) {
                                            if (!com.cigshop.accounting.core.sync.SupabaseClient.isNetworkAvailable(context)) {
                                                error = "يجب الاتصال بالإنترنت لإنشاء حساب جديد"
                                                isLoading = false
                                                return@launch
                                            }
                                            val res = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                com.cigshop.accounting.core.auth.AuthSessionManager.registerShopBlocking(
                                                    trimmedName,
                                                    trimmedPhone,
                                                    password
                                                )
                                            }
                                            if (!res.ok) {
                                                error = res.errorMessage.ifBlank { "فشل إنشاء الحساب — تحقق من الاتصال بالإنترنت" }
                                                isLoading = false
                                                return@launch
                                            }
                                            UserPreferencesRepository(context).setLastVerifiedAt(System.currentTimeMillis())
                                            SubscriptionManager.fetchFromCloud(trimmedPhone)
                                            SubscriptionManager.fetchPlatformLimits()
                                            com.cigshop.accounting.core.subscription.FeatureFlagManager.fetchFlags()
                                            onRegistered(trimmedName, trimmedPhone, password, res)
                                        } else {
                                            SubscriptionManager.setFreeLocally(trimmedPhone, trimmedName)
                                            onRegistered(trimmedName, trimmedPhone, password, null)
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7A2E)),
                        enabled = !isLoading
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text("إنشاء الحساب والدخول", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoInternetScreen(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    var isRetrying by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF000613), Color(0xFF001F3F), Color(0xFF00335A))
                )
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("📡", fontSize = 64.sp)
            Spacer(Modifier.height(24.dp))
            Text(
                "مطلوب الاتصال بالإنترنت",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "يجب الاتصال بالإنترنت عند تشغيل التطبيق لأول مرة على هذا الجهاز لجلب بيانات الحسابات من السحابة.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFAAC7FF),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = { isRetrying = true; onRetry() },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7A2E)),
                enabled = !isRetrying
            ) {
                if (isRetrying) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                }
                Text("إعادة المحاولة", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
            }
        }
    }
}
