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
    val errorMessage: String = "",
    val mode: String = "discount", // "discount" | "upgrade"
    val grantedPlan: String = "",
    val durationDays: Int = 0,
    val endDate: String = "",
    val message: String = ""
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

    val effectivePlan: String
        get() = SubscriptionCalculator.effectivePlan(current.plan, current.status, current.endDate)

    val daysRemaining: Long?
        get() = SubscriptionCalculator.daysRemaining(current.endDate)

    val isTrial: Boolean
        get() = SubscriptionCalculator.isTrial(current.plan, current.paymentMethod)

    val planLabel: String get() = when {
        isTrial && isActive -> "🎁 تجريبية احترافية"
        current.plan == "pro" -> "💎 احترافية"
        current.plan == "business" -> "🏢 أعمال"
        else -> "🆓 مجانية"
    }

    val statusLabel: String get() = when {
        isExpired() && current.plan != "free" -> "⏰ منتهي"
        current.status == "active" -> "✅ نشط"
        current.status == "expired" -> "⏰ منتهي"
        current.status == "cancelled" -> "❌ ملغي"
        else -> current.status
    }

    val isActive: Boolean get() = current.status == "active" && !isExpired()
    val isFree: Boolean get() = effectivePlan == "free"
    val isPro: Boolean get() = effectivePlan == "pro"
    val isBusiness: Boolean get() = effectivePlan == "business"

    private fun isExpired(): Boolean = SubscriptionCalculator.isExpired(current.endDate)

    // --- Limit checks (enforced dynamically for free, pro, and business) ---

    private fun rawProductLimit(): Int =
        SubscriptionCalculator.limitFor(effectivePlan, effectiveMaxProducts, proMaxProducts, bizMaxProducts)

    private fun rawTxLimit(): Int =
        SubscriptionCalculator.limitFor(effectivePlan, effectiveMaxTx, proMaxTx, bizMaxTx)

    private fun rawUserLimit(): Int =
        SubscriptionCalculator.limitFor(effectivePlan, effectiveMaxUsers, proMaxUsers, bizMaxUsers)

    fun canAddProduct(): Boolean =
        SubscriptionCalculator.isWithinLimit(InventoryStore.products.size, rawProductLimit())

    fun canAddTransaction(): Boolean =
        SubscriptionCalculator.isWithinLimit(transactionsThisMonth(), rawTxLimit())

    fun canSync(): Boolean = !isFree

    fun canAddUser(): Boolean =
        SubscriptionCalculator.isWithinLimit(
            com.cigshop.accounting.core.auth.UserAccountStore.users.size,
            rawUserLimit()
        )

    val productLimit: Int get() = rawProductLimit().let { if (it < 0) Int.MAX_VALUE else it }
    val txMonthlyLimit: Int get() = rawTxLimit().let { if (it < 0) Int.MAX_VALUE else it }
    val userLimit: Int get() = rawUserLimit().let { if (it < 0) Int.MAX_VALUE else it }
    val productCount: Int get() = InventoryStore.products.size
    val txThisMonthCount: Int get() = transactionsThisMonth()
    val userCount: Int get() = com.cigshop.accounting.core.auth.UserAccountStore.users.size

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

    /** Fetch free subscription created server-side during registration */
    suspend fun createFreeSubscription(phone: String, name: String): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "createFreeSubscription: phone=$phone, name=$name")
            isCloudSynced = false

            // Subscriptions are created server-side by the auth-register Edge Function
            // (direct client INSERT is blocked by RLS).
            val exists = fetchFromCloud(phone)
            if (exists) {
                Log.d(TAG, "createFreeSubscription: fetched from cloud")
                isCloudSynced = true
                return@withContext true
            }
            setFreeLocally(phone, name)
            false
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

    /** Validate or redeem a promo code via the server-side redeem-promo-code Edge Function. */
    suspend fun validatePromoCode(code: String, plan: String): PromoCodeResult = redeemPromoCode(code)

    suspend fun redeemPromoCode(code: String): PromoCodeResult {
        val clean = code.trim().uppercase(Locale.US)
        if (clean.isBlank()) return PromoCodeResult(false, errorMessage = "الكود فارغ")
        return withContext(Dispatchers.IO) {
            try {
                val payload = com.google.gson.JsonObject().apply {
                    addProperty("code", clean)
                }.toString()
                val res = SupabaseClient.invokeEdgeFunction("redeem-promo-code", payload, useAuthToken = true)
                    ?: return@withContext PromoCodeResult(false, errorMessage = "تعذر الاتصال بالخادم")
                val (httpCode, body) = res
                val json = try {
                    com.google.gson.JsonParser.parseString(body).asJsonObject
                } catch (_: Exception) {
                    null
                }
                if (httpCode !in 200..299 || json == null) {
                    val errMsg = json?.get("error")?.takeIf { !it.isJsonNull }?.asString
                        ?: "تعذر التحقق من الكود ($httpCode)"
                    return@withContext PromoCodeResult(false, errorMessage = errMsg)
                }

                val mode = json.get("mode")?.takeIf { !it.isJsonNull }?.asString ?: "discount"
                val message = json.get("message")?.takeIf { !it.isJsonNull }?.asString ?: ""
                if (mode == "upgrade") {
                    val subObj = json.getAsJsonObject("subscription")
                    if (subObj != null) {
                        val updated = gson.fromJson(subObj, Subscription::class.java)
                        if (updated != null) {
                            current = updated.safe()
                            isCloudSynced = true
                            saveToCache()
                        }
                    }
                    PromoCodeResult(
                        valid = true,
                        mode = "upgrade",
                        grantedPlan = json.get("granted_plan")?.takeIf { !it.isJsonNull }?.asString ?: "",
                        durationDays = json.get("duration_days")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        endDate = json.get("end_date")?.takeIf { !it.isJsonNull }?.asString ?: "",
                        message = message
                    )
                } else {
                    PromoCodeResult(
                        valid = true,
                        discountPercent = json.get("discount_percent")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        mode = "discount",
                        message = message
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "redeemPromoCode: ${e.message}")
                PromoCodeResult(false, errorMessage = "خطأ في التحقق من الكود")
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
