package com.cigshop.accounting.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.UserAccount
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.core.subscription.SubscriptionManager

@Composable
internal fun UserManagementSection(
    onAddUserClick: () -> Unit,
    onEditUser: (UserAccount) -> Unit,
    onDeleteUser: (UserAccount) -> Unit,
    onSubscriptionLimit: (String) -> Unit
) {
    SettingsSection(
        title = "إدارة المستخدمين",
        icon = "👥",
        iconColors = Pair(Color(0xFF5C6BC0), Color(0xFF283593)),
        description = "إضافة وتعديل المستخدمين",
        settingsCount = UserAccountStore.users.size
    ) {
        if (FeatureFlagManager.isEnabled("multi_user")) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    if (!SubscriptionManager.canAddUser()) {
                        onSubscriptionLimit("⚠️ الباقة المجانية تسمح بمستخدم واحد فقط. تواصل مع المسؤول للترقية.")
                    } else {
                        onAddUserClick()
                    }
                }) { Text("+ إضافة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary) }
            }
            Spacer(Modifier.height(8.dp))
            UserAccountStore.users.forEach { user ->
                // Manager can't see/edit super admin users (unless it's themselves)
                val isSuperAdminUser = user.role == "سوبر أدمن"
                if (isSuperAdminUser && !CurrentUser.isSuperAdmin && user.id != CurrentUser.user?.id) return@forEach
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), textAlign = TextAlign.Start)
                        Text(user.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
                    }
                    if (user.id != CurrentUser.user?.id && !(isSuperAdminUser && !CurrentUser.isSuperAdmin)) {
                        IconButton(onClick = { onEditUser(user) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteUser(user) }, modifier = Modifier.size(32.dp)) {
                            Text("✕", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                        }
                    }
                }
                if (user != UserAccountStore.users.last()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        } else {
            Text(
                "🔒 تعدد المستخدمين غير متاح في خطتك الحالية",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun AddUserDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, password: String, role: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("بائع") }
    var error by remember { mutableStateOf("") }
    val roles = if (CurrentUser.isSuperAdmin) listOf("مدير", "محاسب", "بائع", "مشاهد") else listOf("محاسب", "بائع", "مشاهد")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة مستخدم", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = "" }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                    label = { Text("رقم الهاتف") },
                    placeholder = { Text("0590000000") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = "" },
                    label = { Text("كلمة المرور") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Text("الصلاحية:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                roles.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { role = r }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = role == r, onClick = { role = r })
                        Spacer(Modifier.width(8.dp))
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "أدخل الاسم"
                    phone.isBlank() -> error = "أدخل رقم الهاتف"
                    phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                    UserAccountStore.phoneExists(phone.trim()) -> error = "رقم الهاتف مستخدم مسبقاً"
                    password.length < 6 -> error = "كلمة المرور 6 أحرف على الأقل"
                    else -> onConfirm(name.trim(), phone.trim(), password, role)
                }
            }) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
internal fun EditUserDialog(
    user: UserAccount,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, password: String, role: String) -> Unit
) {
    var name by remember { mutableStateOf(user.name) }
    var phone by remember { mutableStateOf(user.phone) }
    var password by remember { mutableStateOf(user.password) }
    var role by remember { mutableStateOf(user.role) }
    var error by remember { mutableStateOf("") }
    val roles = if (CurrentUser.isSuperAdmin) listOf("مدير", "محاسب", "بائع", "مشاهد") else listOf("محاسب", "بائع", "مشاهد")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل المستخدم", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; error = "" }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 10) { phone = it; error = "" } },
                    label = { Text("رقم الهاتف") },
                    placeholder = { Text("0590000000") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = "" },
                    label = { Text("كلمة المرور") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Text("الصلاحية:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                roles.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { role = r }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = role == r, onClick = { role = r })
                        Spacer(Modifier.width(8.dp))
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "أدخل الاسم"
                    phone.isBlank() -> error = "أدخل رقم الهاتف"
                    phone.trim().length != 10 || !phone.trim().startsWith("0") -> error = "رقم الهاتف يجب أن يكون 10 أرقام ويبدأ بـ 0"
                    phone.trim() != user.phone && UserAccountStore.phoneExists(phone.trim()) -> error = "رقم الهاتف مستخدم مسبقاً"
                    password.length < 6 -> error = "كلمة المرور 6 أحرف على الأقل"
                    else -> onSave(name.trim(), phone.trim(), password, role)
                }
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
