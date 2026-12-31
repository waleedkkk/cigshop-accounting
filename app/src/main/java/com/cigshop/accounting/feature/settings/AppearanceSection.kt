package com.cigshop.accounting.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.ui.theme.AppColorScheme
import com.cigshop.accounting.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun AppearanceSection(
    prefsRepo: UserPreferencesRepository,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
    onThemeChange: (String) -> Unit,
    onColorSchemeChange: (String) -> Unit
) {
    SettingsSection(
        title = "المظهر والألوان",
        icon = "🎨",
        iconColors = Pair(Color(0xFFAB47BC), Color(0xFF7B1FA2)),
        description = "السمة، نظام الألوان",
        settingsCount = 2
    ) {
        if (FeatureFlagManager.isEnabled("themes")) {
            Text(
                "وضع المظهر:",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("نظام التشغيل", "فاتح", "غامق").forEach { theme ->
                    FilterChip(
                        selected = SettingsStore.theme == theme,
                        onClick = {
                            SettingsStore.theme = theme
                            onThemeChange(theme)
                            scope.launch {
                                prefsRepo.setThemeMode(
                                    when (theme) {
                                        "فاتح" -> ThemeMode.LIGHT
                                        "غامق" -> ThemeMode.DARK
                                        else -> ThemeMode.SYSTEM
                                    }
                                )
                                snackbarHostState.showSnackbar("تم تغيير المظهر إلى: $theme")
                            }
                        },
                        label = { Text(theme) },
                        leadingIcon = if (SettingsStore.theme == theme) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "الألوان:",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )
            Spacer(modifier = Modifier.height(8.dp))
            val colorSchemes = AppColorScheme.entries
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colorSchemes.take(2).forEach { scheme ->
                        FilterChip(
                            selected = SettingsStore.colorScheme == scheme.name,
                            onClick = {
                                SettingsStore.colorScheme = scheme.name
                                onColorSchemeChange(scheme.name)
                                scope.launch {
                                    prefsRepo.setColorScheme(scheme.name)
                                    snackbarHostState.showSnackbar("تم تغيير الألوان: ${scheme.label}")
                                }
                            },
                            label = { Text(scheme.label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = if (SettingsStore.colorScheme == scheme.name) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colorSchemes.drop(2).forEach { scheme ->
                        FilterChip(
                            selected = SettingsStore.colorScheme == scheme.name,
                            onClick = {
                                SettingsStore.colorScheme = scheme.name
                                onColorSchemeChange(scheme.name)
                                scope.launch {
                                    prefsRepo.setColorScheme(scheme.name)
                                    snackbarHostState.showSnackbar("تم تغيير الألوان: ${scheme.label}")
                                }
                            },
                            label = { Text(scheme.label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = if (SettingsStore.colorScheme == scheme.name) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else if (!FeatureFlagManager.isHidden("themes")) {
            Text(
                "🔒 هذه الميزة غير متاحة في خطتك الحالية",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun FabCustomizationSection(
    prefsRepo: UserPreferencesRepository,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope
) {
    SettingsSection(
        title = "الزر العائم",
        icon = "⚡",
        iconColors = Pair(Color(0xFFFFA726), Color(0xFFE65100)),
        description = "الإجراءات السريعة",
        settingsCount = 7
    ) {
        if (FeatureFlagManager.isEnabled("fab_actions")) {
            NotificationRow(
                label = "تفعيل الزر العائم",
                checked = SettingsStore.fabEnabled,
                onCheckedChange = {
                    SettingsStore.fabEnabled = it
                    scope.launch {
                        prefsRepo.setFabEnabled(it)
                        snackbarHostState.showSnackbar(if (it) "تم تفعيل الزر العائم" else "تم إيقاف الزر العائم")
                    }
                }
            )
            if (SettingsStore.fabEnabled) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                )
                Text(
                    "اختر الإجراءات السريعة:",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start
                )
                Spacer(modifier = Modifier.height(4.dp))

                val allActions = listOf(
                    "pos" to "⚡ بيع سريع (POS)",
                    "sale" to "💵 بيع سريع",
                    "purchase" to "📦 شراء سريع",
                    "expense" to "🧾 مصروف سريع",
                    "product" to "📦 إضافة منتج",
                    "party" to "👤 إضافة زبون/مورد",
                    "delivery" to "🚚 توصيلة جديدة",
                    "checks" to "🧾 الشيكات المؤجلة",
                    "stocktake" to "📋 الجرد والتوالف"
                )
                val enabledSet = SettingsStore.fabActions.split(",").filter { it.isNotBlank() }.toMutableSet()

                allActions.forEach { (id, label) ->
                    NotificationRow(
                        label = label,
                        checked = id in enabledSet,
                        onCheckedChange = { checked ->
                            if (checked) enabledSet.add(id) else enabledSet.remove(id)
                            val newActions = enabledSet.joinToString(",")
                            SettingsStore.fabActions = newActions
                            scope.launch {
                                prefsRepo.setFabActions(newActions)
                            }
                        }
                    )
                }
            }
        } else {
            Text(
                "🔒 الأزرار السريعة غير متاحة في خطتك الحالية",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
