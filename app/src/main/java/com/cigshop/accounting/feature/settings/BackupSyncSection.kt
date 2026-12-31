package com.cigshop.accounting.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.data.AuditLogStore
import com.cigshop.accounting.core.persistence.BackupManager
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.core.sync.CloudSyncManager
import com.cigshop.accounting.core.sync.SupabaseSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun CloudSyncSection(
    context: Context,
    scope: CoroutineScope,
    isSyncing: Boolean,
    syncMessage: String,
    onIsSyncingChange: (Boolean) -> Unit,
    onSyncMessageChange: (String) -> Unit,
    onOpenAutoSyncDialog: () -> Unit
) {
    SettingsSection(
        title = "المزامنة السحابية",
        icon = "☁️",
        iconColors = Pair(Color(0xFF64B5F6), Color(0xFF1976D2)),
        description = "رفع واستعادة البيانات، المزامنة التلقائية",
        settingsCount = 2
    ) {
        if (FeatureFlagManager.isEnabled("cloud_sync")) {
            Text(
                if (syncMessage.isNotEmpty()) syncMessage else "آخر مزامنة: ${SettingsStore.lastSyncTime}",
                style = MaterialTheme.typography.bodySmall,
                color = if (syncMessage.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (!isSyncing) {
                            onIsSyncingChange(true)
                            onSyncMessageChange("جاري الرفع...")
                            scope.launch {
                                SupabaseSyncService.resetFailureCount()
                                val ok = CloudSyncManager.push(context)
                                val failures = SupabaseSyncService.syncFailureCount.intValue
                                if (ok && failures == 0) {
                                    SettingsStore.lastSyncTime = CloudSyncManager.lastSyncLabel()
                                    onSyncMessageChange("✓ تم الرفع بنجاح")
                                } else if (ok) {
                                    SettingsStore.lastSyncTime = CloudSyncManager.lastSyncLabel()
                                    onSyncMessageChange("⚠ تم الرفع مع $failures خطأ")
                                } else {
                                    onSyncMessageChange("✗ فشل الرفع — تحقق من الاتصال")
                                }
                                onIsSyncingChange(false)
                                delay(3000)
                                onSyncMessageChange("")
                            }
                        }
                    },
                    enabled = !isSyncing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) { Text("رفع ☁️", style = MaterialTheme.typography.labelMedium) }

                OutlinedButton(
                    onClick = {
                        if (!isSyncing) {
                            onIsSyncingChange(true)
                            onSyncMessageChange("جاري الاستعادة...")
                            scope.launch {
                                val ok = CloudSyncManager.pull(context)
                                if (ok) {
                                    SettingsStore.lastSyncTime = CloudSyncManager.lastSyncLabel()
                                    onSyncMessageChange("✓ تم الاستعادة بنجاح")
                                } else {
                                    onSyncMessageChange("✗ فشل الجلب — لا يوجد نسخة سحابية أو لا اتصال")
                                }
                                onIsSyncingChange(false)
                                delay(3000)
                                onSyncMessageChange("")
                            }
                        }
                    },
                    enabled = !isSyncing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("استعادة ⬇️", style = MaterialTheme.typography.labelMedium) }
            }
            if (isSyncing) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            // Show sync errors for debugging
            val failCount = SupabaseSyncService.syncFailureCount.intValue
            val lastErr = SupabaseSyncService.lastSyncError.value
            if (failCount > 0 || lastErr.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "⚠ أخطاء مزامنة: $failCount" + if (lastErr.isNotBlank()) "\n$lastErr" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start,
                    maxLines = 4
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
            )
            EditableRow(
                label = "فترة المزامنة التلقائية",
                value = when (SettingsStore.autoSyncMinutes) {
                    0 -> "يدوي فقط"
                    5 -> "كل 5 دقائق"
                    15 -> "كل 15 دقيقة"
                    30 -> "كل 30 دقيقة"
                    60 -> "كل ساعة"
                    else -> "كل ${SettingsStore.autoSyncMinutes} دقيقة"
                }
            ) { onOpenAutoSyncDialog() }
        } else if (!FeatureFlagManager.isHidden("cloud_sync")) {
            Text(
                "🔒 المزامنة السحابية غير متاحة في خطتك",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Supabase migration guidance
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    "💡 تحسين المزامنة",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "لدعم الباركودات المتعددة، أضف هذا العمود في Supabase SQL Editor:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.height(4.dp))
                SelectionContainer {
                    Text(
                        "ALTER TABLE products ADD COLUMN IF NOT EXISTS extra_barcodes TEXT DEFAULT '';",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}

@Composable
internal fun DataBackupSection(
    context: Context,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
    onRestoreBackup: () -> Unit,
    onShowClearDataDialog: () -> Unit,
    onShowAuditLogDialog: () -> Unit
) {
    SettingsSection(
        title = "البيانات",
        icon = "💾",
        iconColors = Pair(Color(0xFFE57373), Color(0xFFD32F2F)),
        description = "التصدير، النسخ الاحتياطي",
        settingsCount = 4
    ) {
        if (!FeatureFlagManager.isHidden("data_export")) {
            if (FeatureFlagManager.isEnabled("data_export")) {
                OutlinedButton(
                    onClick = { BackupManager.shareBackup(context) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("تصدير البيانات")
                }
            } else {
                OutlinedButton(
                    onClick = { scope.launch { snackbarHostState.showSnackbar("هذه الميزة غير متاحة في خطتك الحالية") } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("🔒 تصدير البيانات (غير متاح)") }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (!FeatureFlagManager.isHidden("data_backup")) {
            if (FeatureFlagManager.isEnabled("data_backup")) {
                OutlinedButton(
                    onClick = onRestoreBackup,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("استعادة نسخة احتياطية") }
            } else {
                OutlinedButton(
                    onClick = { scope.launch { snackbarHostState.showSnackbar("هذه الميزة غير متاحة في خطتك الحالية") } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("🔒 استعادة نسخة احتياطية (غير متاح)") }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = onShowClearDataDialog,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Text("مسح جميع البيانات")
        }
        if (!FeatureFlagManager.isHidden("audit_log")) {
            Spacer(modifier = Modifier.height(4.dp))
            if (FeatureFlagManager.isEnabled("audit_log")) {
                OutlinedButton(
                    onClick = onShowAuditLogDialog,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("سجل النشاطات") }
            } else {
                OutlinedButton(
                    onClick = { scope.launch { snackbarHostState.showSnackbar("هذه الميزة غير متاحة في خطتك الحالية") } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("🔒 سجل النشاطات (غير متاح)") }
            }
        }
    }
}

@Composable
internal fun AuditLogDialog(onDismiss: () -> Unit) {
    val entries = AuditLogStore.recentEntries(50)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("سجل النشاطات", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) },
        text = {
            if (entries.isEmpty()) {
                Text(
                    "لا توجد نشاطات مسجلة",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(entries.size) { index ->
                        val entry = entries[index]
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(entry.timestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(entry.userName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium))
                            }
                            Text("${entry.action}: ${entry.target}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                            if (entry.details.isNotEmpty()) {
                                Text(entry.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(top = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}
