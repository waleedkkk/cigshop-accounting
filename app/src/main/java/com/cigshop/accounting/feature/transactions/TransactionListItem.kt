package com.cigshop.accounting.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.data.TxItem
import com.cigshop.accounting.core.i18n.MoneyFormatter
import com.cigshop.accounting.ui.components.animateListItem
import com.cigshop.accounting.ui.components.pressEffect
import java.math.BigDecimal

@Composable
internal fun TransactionRow(
    tx: TxItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onInvoice: () -> Unit,
    onPayment: () -> Unit = {},
    onShowHistory: () -> Unit = {},
    showEdit: Boolean = true,
    showDelete: Boolean = true,
    index: Int = 0
) {
    val accentColor = when (tx.type) {
        "بيع" -> Color(0xFF2E7D32)
        "مرتجع" -> Color(0xFFE65100)
        else -> Color(0xFF1565C0)
    }
    val statusColor = when (tx.status) {
        "FULL" -> Color(0xFF2E7D32)
        "PARTIAL" -> Color(0xFFE65100)
        else -> Color(0xFFC62828)
    }

    Card(
        modifier = Modifier.fillMaxWidth().animateListItem(index).pressEffect().clickable(onClick = onInvoice).shadow(2.dp, RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accentColor, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)))
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                // Row 1: Party + Type badge + Total + Date + Actions
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tx.party, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        tx.type,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                        color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(accentColor).padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(MoneyFormatter.format(tx.total), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                        val origTotal = tx.originalTotal
                        if (tx.isForeignCurrency && origTotal != null) {
                            Text(
                                MoneyFormatter.formatInCurrency(origTotal, tx.safeCurrencyCode),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                // Row 2: Date + Employee + Info tags
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tx.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    if (tx.safeCreatedByName.isNotBlank()) {
                        Text("👤 ${tx.safeCreatedByName}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.primary)
                    }
                    val partyBalance = remember(tx.party, TransactionStore.transactions.size) { TransactionStore.partyBalance(tx.party) }
                    if (partyBalance > BigDecimal.ZERO && partyBalance.compareTo(tx.due) != 0) {
                        Text("إجمالي الدين: ${MoneyFormatter.format(partyBalance)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color(0xFFD32F2F))
                    }
                    if (tx.due > BigDecimal.ZERO) {
                        Text("متبقي: ${MoneyFormatter.format(tx.due)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.error)
                    }
                    if (tx.discount > BigDecimal.ZERO) {
                        Text("خصم: ${MoneyFormatter.format(tx.discount)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.secondary)
                    }
                    if (tx.tax > BigDecimal.ZERO) {
                        Text("ض: ${MoneyFormatter.format(tx.tax)}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.outline)
                    }
                }
                // Row 3: Status badge + Action buttons
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tx.statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                        color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(statusColor).padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (tx.status != "FULL" && tx.due > BigDecimal.ZERO) {
                        TextButton(onClick = onShowHistory, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                            Text("📋", fontSize = 14.sp)
                        }
                        TextButton(onClick = onPayment, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("+ دفعة", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp), color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (showDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (showEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Edit, "تعديل", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

internal fun formatKiloStock(grams: Int): String {
    val kg = grams / 1000.0
    return if (kg == kg.toLong().toDouble()) "${kg.toLong()} كيلو" else "${"%.2f".format(kg).trimEnd('0').trimEnd('.')} كيلو"
}
