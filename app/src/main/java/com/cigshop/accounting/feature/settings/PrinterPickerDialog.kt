package com.cigshop.accounting.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cigshop.accounting.core.printing.PairedPrinter
import com.cigshop.accounting.core.printing.ThermalPrinterManager

@Composable
fun PrinterPickerDialog(
    onDismiss: () -> Unit,
    onSelected: (PairedPrinter) -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(ThermalPrinterManager.hasBluetoothPermission(context)) }
    var printers by remember(hasPermission) {
        mutableStateOf(if (hasPermission) ThermalPrinterManager.getPairedPrinters(context) else emptyList())
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        printers = if (granted) ThermalPrinterManager.getPairedPrinters(context) else emptyList()
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختيار طابعة بلوتوث مقترنة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!hasPermission) {
                    Text(
                        "يجب منح إذن البلوتوث لعرض الطابعات المقترنة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("منح إذن البلوتوث") }
                } else if (printers.isEmpty()) {
                    Text(
                        "لا توجد طابعات مقترنة.\nتأكد من تفعيل البلوتوث وإقران الطابعة من إعدادات الهاتف أولاً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(printers, key = { it.mac }) { printer ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelected(printer) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (SettingsStore.printerMac == printer.mac) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(printer.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        Text(printer.mac, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (SettingsStore.printerMac == printer.mac) {
                                        Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (hasPermission) {
                TextButton(onClick = { printers = ThermalPrinterManager.getPairedPrinters(context) }) {
                    Text("تحديث القائمة")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
