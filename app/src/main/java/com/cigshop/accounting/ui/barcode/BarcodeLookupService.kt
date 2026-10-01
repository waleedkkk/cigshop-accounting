package com.cigshop.accounting.ui.barcode

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks up product info from Open Food Facts API by barcode.
 * Returns product name if found, null otherwise.
 */
object BarcodeLookupService {

    data class LookupResult(
        val name: String?,
        val brand: String? = null
    )

    suspend fun lookup(barcode: String): LookupResult? = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://world.openfoodfacts.org/api/v0/product/$barcode.json")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.setRequestProperty("User-Agent", "CIGShop-Android/1.0")

            if (conn.responseCode != 200) return@withContext null

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            if (json.optInt("status") != 1) return@withContext null

            val product = json.optJSONObject("product") ?: return@withContext null

            // Try Arabic name first, then generic, then English
            val name = product.optString("product_name_ar").takeIf { it.isNotBlank() }
                ?: product.optString("product_name").takeIf { it.isNotBlank() }
                ?: product.optString("product_name_en").takeIf { it.isNotBlank() }

            val brand = product.optString("brands").takeIf { it.isNotBlank() }

            if (name == null) return@withContext null

            LookupResult(
                name = if (brand != null && !name.contains(brand, ignoreCase = true)) "$name - $brand" else name,
                brand = brand
            )
        } catch (_: Exception) {
            null
        }
    }
}
