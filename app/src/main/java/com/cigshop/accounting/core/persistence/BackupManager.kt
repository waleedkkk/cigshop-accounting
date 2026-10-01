package com.cigshop.accounting.core.persistence

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.cigshop.accounting.core.data.*
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {

    fun createBackupJson(): String = StorePersistence.exportAll()

    fun shareBackup(context: Context) {
        val json = createBackupJson()
        val sdf = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        val filename = "CIGShop_backup_${sdf.format(Date())}.json"
        val file = java.io.File(context.cacheDir, filename)
        file.writeText(json)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "نسخة احتياطية — CIGShop")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "حفظ النسخة الاحتياطية"))
    }

    fun restoreFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val reader = BufferedReader(InputStreamReader(inputStream))
            val json = reader.readText()
            reader.close()
            val result = StorePersistence.importAll(json)
            if (result) reloadAllStores()
            result
        } catch (_: Exception) { false }
    }

    private fun reloadAllStores() {
        TransactionStore.loadFromDisk()
        ExpenseStore.loadFromDisk()
        InventoryStore.loadFromDisk()
        PartyStore.loadFromDisk()
        PaymentStore.loadFromDisk()
    }

    fun clearAllData() {
        StorePersistence.clearAll()
        clearInMemoryStores()
    }

    fun clearAllDataExceptUsers() {
        StorePersistence.clearAllExceptUsers()
        clearInMemoryStores()
    }

    private fun clearInMemoryStores() {
        TransactionStore.transactions.clear()
        ExpenseStore.expenses.clear()
        InventoryStore.products.clear()
        PartyStore.customers.clear()
        PartyStore.suppliers.clear()
        PaymentStore.payments.clear()
        PartyStore.ensureCashCustomer()
    }
}
