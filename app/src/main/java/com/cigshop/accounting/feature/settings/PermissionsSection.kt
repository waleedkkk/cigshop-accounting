package com.cigshop.accounting.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy

@Composable
internal fun PermissionsSection() {
    SettingsSection(
        title = "صلاحيات الأدوار",
        icon = "🔐",
        iconColors = Pair(Color(0xFFFF8F00), Color(0xFFE65100)),
        description = "تعديل صلاحيات المدير والبائع",
        settingsCount = PermissionPolicy.allPermissions.size
    ) {
        val roles = listOf("مدير", "محاسب", "بائع")
        var selectedRole by remember { mutableStateOf("مدير") }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            roles.forEach { r ->
                FilterChip(
                    selected = selectedRole == r,
                    onClick = { selectedRole = r },
                    label = { Text(r, fontSize = 12.sp) }
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                val current = SettingsStore.permissionOverrides.toMutableMap()
                current.remove(selectedRole)
                SettingsStore.permissionOverrides = current
                SettingsStore.savePermissionOverrides()
                SettingsStore.syncToCloud()
            }) {
                Text("↺ افتراضي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }

        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        Spacer(Modifier.height(4.dp))

        val roleEnum = Role.fromString(selectedRole)
        val overrides = SettingsStore.permissionOverrides[selectedRole] ?: emptyMap()

        PermissionPolicy.allPermissions.forEach { (key, label) ->
            val isEnabled = overrides[key] ?: PermissionPolicy.defaultFor(roleEnum, key)
            val isOverridden = overrides.containsKey(key)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                    if (isOverridden) {
                        Text("معدّل", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Switch(checked = isEnabled, onCheckedChange = { enabled ->
                    val current = SettingsStore.permissionOverrides.toMutableMap()
                    val rolePerms = (current[selectedRole] ?: emptyMap()).toMutableMap()
                    rolePerms[key] = enabled
                    current[selectedRole] = rolePerms
                    SettingsStore.permissionOverrides = current
                    SettingsStore.savePermissionOverrides()
                    SettingsStore.syncToCloud()
                })
            }
        }
    }
}
