package com.cigshop.accounting.core.subscription

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cigshop.accounting.core.data.InventoryStore
import com.cigshop.accounting.core.data.TransactionStore
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PromoCodeResult(
    val valid: Boolean,
    val discountPercent: Int = 0,
    val errorMessage: String = ""
)

data class Subscription(
    val id: String = "",
    val userPhone: String = "",
    val userName: String = "",
    val plan: String = "free",       // free | pro | business
    val status: String = "active",   // active | expired | cancelled
    val paymentMethod: String = "",
    val startDate: String = "",
    val endDate: String = "",        // empty = lifetime
    val amountPaid: Double = 0.0,
    val currency: String = "ILS",
    val promoCode: String = "",
    val notes: String = ""
)

/**
 * Manages subscription state — fetches from Supabase, caches locally, enforces plan limits.
 *
 * Plan limits:
 * - free: 1 user, 30 products, 50 transactions/month, no cloud sync
 * - pro/business: unlimited
 */
object SubscriptionManager {
    private const val TAG = "SubscriptionManager"
    private const val CACHE_KEY = "subscription_cache"

    private val gson: Gson = GsonBuilder()
        .setFieldNamingPolicy(com.google.gson.FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .create()

    var current by mutableStateOf(Subscription())
        private set

    /** True if the current subscription was successfully saved in Supabase */
    var isCloudSynced by mutableStateOf(false)
        private set

    var adminPhone by mutableStateOf("")
        private set

    var adminWhatsApp by mutableStateOf("")
        private set

    var welcomeMessage by mutableStateOf("")
        private set

    private const val FREE_MAX_PRODUCTS = 30
    private const val FREE_MAX_TX_PER_MONTH = 50
    private const val FREE_MAX_USERS = 1

    // Dynamic limits fetched from platform_settings (override hardcoded defaults)
    private var dynamicFreeLimits by mutableStateOf<Map<String, Int>>(emptyMap())
    private var dynamicProLimits  by mutableStateOf<Map<String, Int>>(emptyMap())
    private var dynamicBizLimits  by mutableStateOf<Map<String, Int>>(emptyMap())

    // Free plan
    val effectiveMaxProducts: Int get() = dynamicFreeLimits["products"] ?: FREE_MAX_PRODUCTS
    val effectiveMaxTx: Int get() = dynamicFreeLimits["transactions"] ?: FREE_MAX_TX_PER_MONTH
    val effectiveMaxUsers: Int get() = dynamicFreeLimits["users"] ?: FREE_MAX_USERS

    // Pro plan (-1 = unlimited)
    val proMaxProducts: Int  get() = dynamicProLimits["products"]     ?: -1
    val proMaxTx: Int        get() = dynamicProLimits["transactions"]  ?: -1
    val proMaxUsers: Int     get() = dynamicProLimits["users"]         ?: -1

    // Business plan (-1 = unlimited)
    val bizMaxProducts: Int  get() = dynamicBizLimits["products"]     ?: -1
    val bizMaxTx: Int        get() = dynamicBizLimits["transactions"]  ?: -1
    val bizMaxUsers: Int     get() = dynamicBizLimits["users"]         ?: -1

    val planLabel: String get() = when (current.plan) {
        "pro" -> "💎 احترافية"
        "business" -> "🏢 أعمال"
        else -> "🆓 مجانية"
    }

    val statusLabel: String get() = when (current.status) {
        "active" -> "✅ نشط"
        "expired" -> "⏰ منتهي"
        "cancelled" -> "❌ ملغي"
        else -> current.status
    }

    val isActive: Boolean get() = current.status == "active" && !isExpired()
    val isFree: Boolean get() = current.plan == "free"
    val isPro: Boolean get() = current.plan == "pro" && isActive
    val isBusiness: Boolean get() = current.plan == "business" && isActive

    private fun isExpired(): Boolean {
        if (current.endDate.isBlank()) return false
        return try {
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
            val end = sdf.parse(current.endDate)
            end != null && end.before(Date())
        } catch (_: Exception) { false }
    }

    // --- Limit checks ---

    fun canAddProduct(): Boolean {
        if (!isFree) return true
        return InventoryStore.products.size < effectiveMaxProducts
    }

    fun canAddTransaction(): Boolean {
        if (!isFree) return true
        return transactionsThisMonth() < effectiveMaxTx
    }

    fun canSync(): Boolean = !isFree

    fun canAddUser(): Boolean {
        if (!isFree) return true
        return com.cigshop.accounting.core.auth.UserAccountStore.users.size < effectiveMaxUsers
    }

    val productLimit: Int get() = if (isFree) effectiveMaxProducts else Int.MAX_VALUE
    val txMonthlyLimit: Int get() = if (isFree) effectiveMaxTx else Int.MAX_VALUE
    val productCount: Int get() = InventoryStore.products.size
    val txThisMonthCount: Int get() = transactionsThisMonth()

    private fun transactionsThisMonth(): Int {
        val cal = Calendar.getInstance()
        val month = cal.get(Calendar.MONTH)
        val year = cal.get(Calendar.YEAR)
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return TransactionStore.transactions.count {
            try {
                val d = sdf.parse(it.date)
                if (d != null) { cal.time = d; cal.get(Calendar.MONTH) == month && cal.get(Calendar.YEAR) == year }
                else false
            } catch (_: Exception) { false }
        }
    }

    // --- Cache ---

    fun loadFromCache() {
        try {
            val json = StorePersistence.load<String>(CACHE_KEY)
            if (!json.isNullOrBlank()) {
                val sub = gson.fromJson(json, Subscription::class.java)
                if (sub != null) current = sub.safe()
            }
        } catch (e: Exception) {
            Log.e(TAG, "loadFromCache: ${e.message}")
        }
    }

    private fun saveToCache() {
        try {
            StorePersistence.save(CACHE_KEY, gson.toJson(current))
        } catch (e: Exception) {
            Log.e(TAG, "saveToCache: ${e.message}")
        }
    }

    /** Sanitize a Subscription to ensure no Gson-nulled String fields cause NPEs */
    private fun Subscription.safe() = copy(
        id            = id            ?: "",
        userPhone     = userPhone     ?: "",
        userName      = userName      ?: "",
        plan          = plan          ?: "free",
        status        = status        ?: "active",
        paymentMethod = paymentMethod ?: "",
        startDate     = startDate     ?: "",
        endDate       = endDate       ?: "",
        currency      = currency      ?: "ILS",
        promoCode     = promoCode     ?: "",
        notes         = notes         ?: ""
    )

    /** Fetch subscription from Supabase by phone number */
    suspend fun fetchFromCloud(phone: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val raw = SupabaseClient.fetchRows("subscriptions", mapOf("user_phone" to phone))
            if (raw.isNullOrBlank()) return@withContext false
            val listType = object : TypeToken<List<Subscription>>() {}.type
            val subs: List<Subscription> = gson.fromJson(raw, listType)
            val active = subs.firstOrNull { it.status == "active" } ?: subs.firstOrNull()
            if (active != null) {
                current = active.safe()
                if (isExpired() && current.status == "active") {
                    current = current.copy(status = "expired")
                }
                saveToCache()
                return@withContext true
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "fetchFromCloud: ${e.message}")
            false
        }
    }

    /** Create a free subscription for new registration */
    suspend fun createFreeSubscription(phone: String, name: String): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "createFreeSubscription: phone=$phone, name=$name")
            isCloudSynced = false

            // Check if subscription already exists in cloud
            val exists = fetchFromCloud(phone)
            if (exists) { Log.d(TAG, "createFreeSubscription: already exists"); isCloudSynced = true; return@withContext true }

            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
            val today = sdf.format(Date())
            val json = """{"user_phone":"$phone","user_name":"$name","plan":"free","status":"active","payment_method":"free","start_date":"$today","end_date":"","amount_paid":0,"currency":"ILS","notes":"تسجيل ذاتي"}"""
            Log.d(TAG, "createFreeSubscription: inserting to Supabase")
            val ok = SupabaseClient.insertRow("subscriptions", json)
            Log.d(TAG, "createFreeSubscription: insertRow result=$ok")
            if (ok) {
                fetchFromCloud(phone)
                isCloudSynced = true
            }
            ok
        } catch (e: Exception) {
            Log.e(TAG, "createFreeSubscription: ${e.message}")
            false
        }
    }

    /** Set free plan locally without cloud (fallback) */
    fun setFreeLocally(phone: String, name: String) {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        current = Subscription(
            id = "free_$phone", userPhone = phone, userName = name,
            plan = "free", status = "active", paymentMethod = "free",
            startDate = sdf.format(Date())
        )
        saveToCache()
    }

    /** Validate a promo code against Supabase: checks expiry, usage, applicable plan */
    suspend fun validatePromoCode(code: String, plan: String): PromoCodeResult {
        if (code.isBlank()) return PromoCodeResult(false, errorMessage = "الكود فارغ")
        return withContext(Dispatchers.IO) {
            try {
                val raw = SupabaseClient.fetchRows(
                    "promo_codes",
                    mapOf("code" to code.uppercase(), "is_active" to "true")
                ) ?: return@withContext PromoCodeResult(false, errorMessage = "تعذر الاتصال")

                val list: List<Map<String, Any>> = gson.fromJson(
                    raw, object : TypeToken<List<Map<String, Any>>>() {}.type
                ) ?: emptyList()
                if (list.isEmpty()) return@withContext PromoCodeResult(false, errorMessage = "الكود غير صحيح أو غير فعّال")

                val promo = list[0]
                val validUntil = promo["valid_until"] as? String
                if (!validUntil.isNullOrBlank()) {
                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    val expiry = sdf.parse(validUntil)
                    if (expiry != null && expiry.before(Date())) {
                        return@withContext PromoCodeResult(false, errorMessage = "انتهت صلاحية الكود")
                    }
                }
                val maxUses = (promo["max_uses"] as? Double)?.toInt()
                val usedCount = (promo["used_count"] as? Double)?.toInt() ?: 0
                if (maxUses != null && usedCount >= maxUses) {
                    return@withContext PromoCodeResult(false, errorMessage = "تم استنفاد هذا الكود")
                }
                val applicablePlans = promo["applicable_plans"] as? String ?: "all"
                if (applicablePlans != "all" && applicablePlans != plan) {
                    return@withContext PromoCodeResult(false, errorMessage = "الكود غير صالح لهذه الخطة")
                }

                val discountPercent = (promo["discount_percent"] as? Double)?.toInt() ?: 0
                PromoCodeResult(true, discountPercent)
            } catch (e: Exception) {
                Log.e(TAG, "validatePromoCode: ${e.message}")
                PromoCodeResult(false, errorMessage = "خطأ في التحقق")
            }
        }
    }

    /** Fetch plan limits from platform_settings table (admin-configurable) */
    suspend fun fetchPlatformLimits() {
        withContext(Dispatchers.IO) {
            try {
                val raw = SupabaseClient.fetchRows(
                    "platform_settings",
                    mapOf("key" to "limits")
                ) ?: return@withContext

                val list: List<Map<String, Any>> = gson.fromJson(
                    raw, object : TypeToken<List<Map<String, Any>>>() {}.type
                ) ?: return@withContext
                if (list.isEmpty()) return@withContext

                val value = list[0]["value"] as? String ?: return@withContext
                val limitsMap: Map<String, Map<String, Any>> = gson.fromJson(
                    value, object : TypeToken<Map<String, Map<String, Any>>>() {}.type
                ) ?: return@withContext
                val free = limitsMap["free"] ?: return@withContext
                dynamicFreeLimits = mapOf(
                    "products" to ((free["products"] as? Double)?.toInt() ?: FREE_MAX_PRODUCTS),
                    "transactions" to ((free["transactions"] as? Double)?.toInt() ?: FREE_MAX_TX_PER_MONTH),
                    "users" to ((free["users"] as? Double)?.toInt() ?: FREE_MAX_USERS)
                )
                limitsMap["pro"]?.let { pro ->
                    dynamicProLimits = mapOf(
                        "products"     to ((pro["products"]     as? Double)?.toInt() ?: -1),
                        "transactions" to ((pro["transactions"] as? Double)?.toInt() ?: -1),
                        "users"        to ((pro["users"]        as? Double)?.toInt() ?: -1)
                    )
                }
                limitsMap["business"]?.let { biz ->
                    dynamicBizLimits = mapOf(
                        "products"     to ((biz["products"]     as? Double)?.toInt() ?: -1),
                        "transactions" to ((biz["transactions"] as? Double)?.toInt() ?: -1),
                        "users"        to ((biz["users"]        as? Double)?.toInt() ?: -1)
                    )
                }
                Log.d(TAG, "fetchPlatformLimits: free=$dynamicFreeLimits pro=$dynamicProLimits biz=$dynamicBizLimits")
            } catch (e: Exception) {
                Log.w(TAG, "fetchPlatformLimits failed: ${e.message}")
            }

            // Fetch admin contact info
            try {
                val raw = SupabaseClient.fetchRows(
                    "platform_settings",
                    mapOf("key" to "admin_contact")
                ) ?: return@withContext
                val list: List<Map<String, Any>> = gson.fromJson(
                    raw, object : TypeToken<List<Map<String, Any>>>() {}.type
                ) ?: return@withContext
                if (list.isEmpty()) return@withContext
                val value = list[0]["value"] as? String ?: return@withContext
                val contact: Map<String, String> = gson.fromJson(value, object : com.google.gson.reflect.TypeToken<Map<String, String>>() {}.type) ?: return@withContext
                adminPhone    = contact["phone"]    ?: ""
                adminWhatsApp = contact["whatsapp"] ?: ""
                Log.d(TAG, "adminPhone=$adminPhone adminWhatsApp=$adminWhatsApp")
            } catch (e: Exception) {
                Log.w(TAG, "fetchAdminContact failed: ${e.message}")
            }

            // Fetch welcome message from content settings
            try {
                val raw = SupabaseClient.fetchRows(
                    "platform_settings",
                    mapOf("key" to "content")
                ) ?: return@withContext
                val list: List<Map<String, Any>> = gson.fromJson(
                    raw, object : TypeToken<List<Map<String, Any>>>() {}.type
                ) ?: return@withContext
                if (list.isEmpty()) return@withContext
                val value = list[0]["value"] as? String ?: return@withContext
                val content: Map<String, String> = gson.fromJson(value, object : com.google.gson.reflect.TypeToken<Map<String, String>>() {}.type) ?: return@withContext
                welcomeMessage = content["welcome_message"] ?: ""
            } catch (e: Exception) {
                Log.w(TAG, "fetchWelcomeMessage failed: ${e.message}")
            }
        }
    }

    fun reset() {
        current = Subscription()
        try { StorePersistence.save(CACHE_KEY, "") } catch (_: Exception) {}
    }
}
