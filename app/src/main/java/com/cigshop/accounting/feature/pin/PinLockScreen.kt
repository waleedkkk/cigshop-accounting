package com.cigshop.accounting.feature.pin

import android.content.Context
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.cigshop.accounting.feature.settings.SettingsStore

@Composable
fun PinLockScreen(
    onUnlocked: () -> Unit,
    savedPin: String,
    showBiometric: Boolean = false,
    context: Context? = null,
    modifier: Modifier = Modifier
) {
    var enteredPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    // Auto-trigger biometric on first composition
    LaunchedEffect(showBiometric) {
        if (showBiometric && context != null) {
            showBiometricPrompt(context, onUnlocked)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            SettingsStore.shopName,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "أدخل رمز PIN",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(24.dp))

        // PIN dots
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) { index ->
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (index < enteredPin.length) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        if (error.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(32.dp))

        // Number pad
        val buttons = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(if (showBiometric) "🔒" else "", "0", "⌫")
        )

        buttons.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { label ->
                    if (label.isEmpty()) {
                        Spacer(Modifier.size(72.dp))
                    } else {
                        FilledTonalButton(
                            onClick = {
                                error = ""
                                when (label) {
                                    "⌫" -> {
                                        if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                    }
                                    "🔒" -> {
                                        if (context != null) showBiometricPrompt(context, onUnlocked)
                                    }
                                    else -> {
                                        if (enteredPin.length < 4) {
                                            enteredPin += label
                                            if (enteredPin.length == 4) {
                                                if (enteredPin == savedPin) {
                                                    onUnlocked()
                                                } else {
                                                    error = "رمز PIN غير صحيح"
                                                    enteredPin = ""
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(72.dp),
                            shape = CircleShape
                        ) {
                            Text(
                                label,
                                fontSize = if (label == "⌫" || label == "🔒") 20.sp else 24.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun BiometricLockScreen(
    context: Context,
    onUnlocked: () -> Unit,
    onFallbackToPin: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var errorMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        showBiometricPrompt(context, onUnlocked, onError = { errorMessage = it })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            SettingsStore.shopName,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text("🔒", fontSize = 48.sp)
        Spacer(Modifier.height(16.dp))
        Text(
            "استخدم البصمة للدخول",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (errorMessage.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(32.dp))
        OutlinedButton(onClick = { showBiometricPrompt(context, onUnlocked, onError = { errorMessage = it }) }) {
            Text("إعادة المحاولة")
        }

        if (onFallbackToPin != null) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onFallbackToPin) {
                Text("استخدم PIN بدلاً")
            }
        }
    }
}

private fun showBiometricPrompt(context: Context, onSuccess: () -> Unit, onError: ((String) -> Unit)? = null) {
    val activity = context as? FragmentActivity ?: return
    val executor = ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onSuccess()
        }
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                onError?.invoke(errString.toString())
            }
        }
        override fun onAuthenticationFailed() {
            onError?.invoke("فشل التحقق — حاول مرة أخرى")
        }
    })
    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle("تسجيل الدخول")
        .setSubtitle("استخدم البصمة للدخول إلى ${SettingsStore.shopName}")
        .setNegativeButtonText("إلغاء")
        .build()
    prompt.authenticate(promptInfo)
}
