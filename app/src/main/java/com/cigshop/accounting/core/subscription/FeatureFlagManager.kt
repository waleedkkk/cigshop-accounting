package com.cigshop.accounting.core.subscription

import android.util.Log
import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FeatureFlagManager {

    private const val TAG = "FeatureFlags"

    val ALL_FEATURES = listOf(
        "barcode_scanner", "barcode_generator", "support", "deliveries",
        "reports", "invoices", "expenses", "recurring_expenses",
        "cloud_sync", "multi_user", "notifications", "tax_system",
        "pin_lock", "biometric_lock", "product_images", "search",
        "fab_actions", "themes",
        "whatsapp_reminders", "sms_reminders", "data_export", "data_backup",
        "audit_log", "party_statements", "debt_management"
    )

    const val ENABLED = "enabled"
    const val HIDDEN = "hidden"
    const val DISABLED = "disabled"

    private val gson: Gson = GsonBuilder()
        .setFieldNamingPolicy(com.google.gson.FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .create()

    private var planFlags: Map<String, Map<String, String>> = emptyMap()
    private var overrides: Map<String, Map<String, String>> = emptyMap()
    private var resolved: Map<String, String> = emptyMap()

    suspend fun fetchFlags() {
        withContext(Dispatchers.IO) {
            try {
                // Fetch ALL platform_settings rows (we need two keys)
                val raw = SupabaseClient.fetchRows("platform_settings", null)
                if (raw.isNullOrEmpty()) {
                    Log.d(TAG, "No platform_settings rows found")
                    return@withContext
                }

                val listType = object : TypeToken<List<Map<String, Any>>>() {}.type
                val rows: List<Map<String, Any>> = gson.fromJson(raw, listType) ?: return@withContext

                val nestedMapType = object : TypeToken<Map<String, Map<String, String>>>() {}.type

                for (row in rows) {
                    val key = row["key"] as? String ?: continue
                    val value = row["value"] as? String ?: continue
                    when (key) {
                        "feature_flags_plans" -> {
                            planFlags = try { gson.fromJson(value, nestedMapType) } catch (e: Exception) {
                                Log.w(TAG, "Failed to parse feature_flags_plans: ${e.message}")
                                emptyMap()
                            }
                        }
                        "feature_flags_overrides" -> {
                            overrides = try { gson.fromJson(value, nestedMapType) } catch (e: Exception) {
                                Log.w(TAG, "Failed to parse feature_flags_overrides: ${e.message}")
                                emptyMap()
                            }
                        }
                    }
                }
                Log.d(TAG, "Loaded plan flags for ${planFlags.size} plans, overrides for ${overrides.size} subscribers")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch feature flags", e)
            }

            // Resolve for current user
            val phone = SubscriptionManager.current.userPhone
            val plan = SubscriptionManager.current.plan
            resolve(phone, plan)
        }
    }

    fun resolve(phone: String, plan: String) {
        val result = mutableMapOf<String, String>()
        val planConfig = planFlags[plan] ?: emptyMap()
        val userOverrides = overrides[phone] ?: emptyMap()

        for (feature in ALL_FEATURES) {
            result[feature] = when {
                userOverrides.containsKey(feature) -> userOverrides[feature]!!
                planConfig.containsKey(feature) -> planConfig[feature]!!
                else -> ENABLED
            }
        }
        resolved = result
        Log.d(TAG, "Resolved flags for phone=$phone plan=$plan: non-enabled=${result.filter { it.value != ENABLED }}")
    }

    fun getState(key: String): String = resolved[key] ?: ENABLED
    fun isEnabled(key: String): Boolean = getState(key) == ENABLED
    fun isHidden(key: String): Boolean = getState(key) == HIDDEN
    fun isDisabled(key: String): Boolean = getState(key) == DISABLED
}