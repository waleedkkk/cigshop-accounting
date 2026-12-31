package com.cigshop.accounting.core.sync

import android.util.Log
import com.cigshop.accounting.BuildConfig
import com.cigshop.accounting.core.auth.AuthSessionManager
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object SupabaseClient {
    private val baseUrl = BuildConfig.SUPABASE_URL
    private val apiKey = BuildConfig.SUPABASE_KEY

    @Volatile private var authToken: String? = null

    /** Last HTTP error from any upsertRow/insertRow call (for debugging sync issues). */
    @Volatile var lastError: String = ""
        private set

    fun setAuthToken(token: String?) {
        authToken = token?.takeIf { it.isNotBlank() }
    }

    fun clearAuthToken() {
        authToken = null
    }

    internal fun isConfigured(): Boolean = baseUrl.isNotBlank() && apiKey.isNotBlank()

    private fun applyAuthHeaders(conn: HttpURLConnection, useAuthToken: Boolean = true) {
        conn.setRequestProperty("apikey", apiKey)
        val bearer = if (useAuthToken) authToken?.takeIf { it.isNotBlank() } ?: apiKey else apiKey
        conn.setRequestProperty("Authorization", "Bearer $bearer")
    }

    fun buildSyncPayload(id: String, dataJson: String): String {
        val root = JsonObject()
        root.addProperty("id", id)
        root.add("data", JsonParser.parseString(dataJson))
        return root.toString()
    }

    fun encodeFilterValue(value: String): String =
        URLEncoder.encode(value, "UTF-8")

    /**
     * Call a Supabase Edge Function via POST.
     * Returns (statusCode, responseBody), or null on network error / unconfigured build.
     */
    fun invokeEdgeFunction(
        functionName: String,
        jsonBody: String,
        useAuthToken: Boolean = true
    ): Pair<Int, String>? {
        if (!isConfigured()) return null
        if (useAuthToken) {
            AuthSessionManager.ensureValidTokenBlocking()
        }
        return try {
            val url = URL("$baseUrl/functions/v1/$functionName")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn, useAuthToken = useAuthToken)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).use { r -> r.readText() } } ?: ""
            conn.disconnect()
            code to body
        } catch (e: Exception) {
            Log.e("SupabaseClient", "invokeEdgeFunction($functionName) failed: ${e.message}")
            null
        }
    }

    /**
     * Refresh a Supabase Auth session using a refresh token.
     * Does NOT call ensureValidTokenBlocking() to avoid recursion.
     */
    fun refreshAuthToken(refreshToken: String): Pair<Int, String>? {
        if (!isConfigured()) return null
        return try {
            val url = URL("$baseUrl/auth/v1/token?grant_type=refresh_token")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("apikey", apiKey)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val payload = JsonObject().apply { addProperty("refresh_token", refreshToken) }.toString()
            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).use { r -> r.readText() } } ?: ""
            conn.disconnect()
            code to body
        } catch (e: Exception) {
            Log.e("SupabaseClient", "refreshAuthToken failed: ${e.message}")
            null
        }
    }

    /**
     * Upsert a row into app_sync table.
     * Uses POST with Prefer: resolution=merge-duplicates
     */
    fun upsertSync(id: String, dataJson: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val body = buildSyncPayload(id, dataJson)
            val url = URL("$baseUrl/rest/v1/app_sync")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            conn.doOutput = true
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
            writer.write(body)
            writer.flush()
            writer.close()
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e("SupabaseClient", "upsertSync($id) failed: ${e.message}")
            false
        }
    }

    /**
     * Fetch the latest sync data for a given id.
     * Returns the JSON string of the `data` field, or null on failure.
     */
    fun fetchSync(id: String): String? {
        if (!isConfigured()) return null
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/app_sync?id=eq.${encodeFilterValue(id)}&select=data")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.e("SupabaseClient", "fetchSync HTTP error: $code")
                conn.disconnect()
                return null
            }
            val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val response = reader.readText()
            reader.close()
            conn.disconnect()
            Log.d("SupabaseClient", "fetchSync response length: ${response.length}")
            // Parse with Gson for robustness
            val jsonArray = JsonParser.parseString(response).asJsonArray
            if (jsonArray.size() == 0) {
                Log.w("SupabaseClient", "fetchSync: empty array returned")
                return null
            }
            val dataElement = jsonArray[0].asJsonObject.get("data")
            if (dataElement == null || dataElement.isJsonNull) {
                Log.w("SupabaseClient", "fetchSync: data field is null")
                return null
            }
            val result = dataElement.toString()
            Log.d("SupabaseClient", "fetchSync data length: ${result.length}")
            result
        } catch (e: Exception) {
            Log.e("SupabaseClient", "fetchSync exception", e)
            null
        }
    }

    /**
     * Pure INSERT (no upsert/merge). Use for new records where id is auto-generated by Supabase.
     */
    fun insertRow(table: String, jsonBody: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Prefer", "return=minimal")
            conn.doOutput = true
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
            writer.write(jsonBody)
            writer.flush()
            writer.close()
            val code = conn.responseCode
            if (code !in 200..299) {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                Log.e("SupabaseClient", "insertRow($table) HTTP $code: $errorBody")
            }
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e("SupabaseClient", "insertRow($table) exception: ${e.message}")
            false
        }
    }

    /** Like insertRow but returns error message on failure, null on success */
    fun insertRowDetailed(table: String, jsonBody: String): String? {
        if (!isConfigured()) return "Supabase is not configured"
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Prefer", "return=minimal")
            conn.doOutput = true
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
            writer.write(jsonBody)
            writer.flush()
            writer.close()
            val code = conn.responseCode
            if (code in 200..299) {
                conn.disconnect()
                null
            } else {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                conn.disconnect()
                Log.e("SupabaseClient", "insertRowDetailed($table) HTTP $code: $errorBody")
                "HTTP $code: $errorBody"
            }
        } catch (e: Exception) {
            Log.e("SupabaseClient", "insertRowDetailed($table) exception: ${e.message}")
            "Exception: ${e.message}"
        }
    }

    /** Insert and return the created row JSON (with server-generated id). Returns null on failure. */
    fun insertRowReturning(table: String, jsonBody: String): String? {
        if (!isConfigured()) return null
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Prefer", "return=representation")
            conn.doOutput = true
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
            writer.write(jsonBody)
            writer.flush()
            writer.close()
            val code = conn.responseCode
            if (code in 200..299) {
                val body = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).readText()
                conn.disconnect()
                body
            } else {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                conn.disconnect()
                Log.e("SupabaseClient", "insertRowReturning($table) HTTP $code: $errorBody")
                null
            }
        } catch (e: Exception) {
            Log.e("SupabaseClient", "insertRowReturning($table) exception: ${e.message}")
            null
        }
    }

    /**
     * Generic upsert: POST with merge-duplicates to any table.
     * jsonBody must be a complete JSON object string.
     */
    fun upsertRow(table: String, jsonBody: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            conn.doOutput = true
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
            writer.write(jsonBody)
            writer.flush()
            writer.close()
            val code = conn.responseCode
            if (code !in 200..299) {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                val errorMsg = "HTTP $code ($table): $errorBody"
                lastError = errorMsg
                Log.e("SupabaseClient", "upsertRow($table) HTTP $code: $errorBody")
                Log.e("SupabaseClient", "upsertRow($table) body was: $jsonBody")
            }
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            lastError = "Exception ($table): ${e.message}"
            Log.e("SupabaseClient", "upsertRow($table) exception: ${e.message}")
            false
        }
    }

    /**
     * Batch upsert: POST a JSON array of objects with merge-duplicates to any table.
     */
    fun upsertRowsBatch(table: String, jsonArrayBody: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            conn.doOutput = true
            conn.connectTimeout = 20000
            conn.readTimeout = 20000
            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(jsonArrayBody)
                writer.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                lastError = "HTTP $code ($table batch): $errorBody"
                Log.e("SupabaseClient", "upsertRowsBatch($table) HTTP $code: $errorBody")
            }
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            lastError = "Exception ($table batch): ${e.message}"
            Log.e("SupabaseClient", "upsertRowsBatch($table) exception: ${e.message}")
            false
        }
    }

    /**
     * Delete a row by id from any table.
     */
    fun deleteRow(table: String, id: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table?id=eq.${encodeFilterValue(id)}")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "DELETE"
            applyAuthHeaders(conn)
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e("SupabaseClient", "deleteRow($table, $id) failed: ${e.message}")
            false
        }
    }

    fun deleteByColumn(table: String, column: String, value: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/rest/v1/$table?$column=eq.${encodeFilterValue(value)}")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "DELETE"
            applyAuthHeaders(conn)
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e("SupabaseClient", "deleteByColumn($table, $column) failed: ${e.message}")
            false
        }
    }

    /**
     * Delete all rows from a table (used during full sync).
     */
    fun deleteAll(table: String, ownerPhone: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        if (ownerPhone.isBlank()) {
            Log.e("SupabaseClient", "deleteAll($table) blocked: ownerPhone is blank")
            return false
        }
        return try {
            val filter = "owner_phone=eq.${encodeFilterValue(ownerPhone)}"
            val url = URL("$baseUrl/rest/v1/$table?$filter")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "DELETE"
            applyAuthHeaders(conn)
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e("SupabaseClient", "deleteAll($table) failed: ${e.message}")
            false
        }
    }

    /**
     * Fetch rows from a table with optional delta filter (updated_at > sinceUpdatedAt).
     */
    fun fetchRowsSince(
        table: String,
        filters: Map<String, String>? = null,
        sinceUpdatedAt: Long = 0L
    ): String? {
        if (!isConfigured()) return null
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val parts = mutableListOf<String>()
            filters?.entries?.forEach { parts.add("${it.key}=eq.${encodeFilterValue(it.value)}") }
            if (sinceUpdatedAt > 0L) {
                parts.add("updated_at=gt.$sinceUpdatedAt")
            }
            val filterQuery = parts.joinToString("&")
            val separator = if (filterQuery.isNotEmpty()) "&" else ""
            val url = URL("$baseUrl/rest/v1/$table?select=*$separator$filterQuery")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val code = conn.responseCode
            if (code !in 200..299) {
                val errorBody = try {
                    conn.errorStream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).readText() } ?: "no error body"
                } catch (_: Exception) { "could not read error" }
                Log.e("SupabaseClient", "fetchRowsSince($table) HTTP $code: $errorBody")
                conn.disconnect()
                return null
            }
            val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val response = reader.readText().trim()
            reader.close()
            conn.disconnect()
            Log.d("SupabaseClient", "fetchRowsSince($table, since=$sinceUpdatedAt): ${response.length} chars")
            if (response == "[]" || response.isEmpty()) "" else response
        } catch (e: Exception) {
            Log.e("SupabaseClient", "fetchRowsSince($table) exception", e)
            null
        }
    }

    /**
     * Fetch all rows from a table.
     * Returns null on network/HTTP error.
     * Returns empty string on success with no rows.
     * Returns JSON array string on success with rows.
     */
    fun fetchRows(table: String, filters: Map<String, String>? = null): String? =
        fetchRowsSince(table, filters, sinceUpdatedAt = 0L)

    /**
     * Download a file from a public URL. Returns raw bytes or null on failure.
     */
    fun downloadFileFromUrl(url: String): ByteArray? {
        return try {
            val conn = java.net.URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.e("SupabaseClient", "downloadFileFromUrl HTTP $code for $url")
                conn.disconnect()
                return null
            }
            val bytes = conn.inputStream.readBytes()
            conn.disconnect()
            bytes
        } catch (e: Exception) {
            Log.e("SupabaseClient", "downloadFileFromUrl failed: ${e.message}")
            null
        }
    }

    fun isNetworkAvailable(context: android.content.Context): Boolean {
        return try {
            val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } else {
                @Suppress("DEPRECATION")
                val network = cm.activeNetworkInfo
                network != null && network.isConnected
            }
        } catch (e: Exception) {
            Log.e("SupabaseClient", "isNetworkAvailable failed: ${e.message}")
            false
        }
    }

    /** Upload a file to Supabase Storage and return its public URL */
    fun uploadFile(bucket: String, path: String, data: ByteArray): String? {
        if (!isConfigured()) return null
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/storage/v1/object/$bucket/$path")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Content-Type", "image/jpeg")
            conn.setRequestProperty("x-upsert", "true")
            conn.doOutput = true
            conn.connectTimeout = 30000
            conn.readTimeout = 30000
            conn.outputStream.write(data)
            conn.outputStream.flush()
            conn.outputStream.close()
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) {
                "$baseUrl/storage/v1/object/public/$bucket/$path"
            } else {
                Log.e("SupabaseClient", "uploadFile HTTP $code for $bucket/$path")
                null
            }
        } catch (e: Exception) {
            Log.e("SupabaseClient", "uploadFile failed: ${e.message}")
            null
        }
    }

    /** Delete a file from Supabase Storage */
    fun deleteFile(bucket: String, path: String): Boolean {
        if (!isConfigured()) return false
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val url = URL("$baseUrl/storage/v1/object/$bucket/$path")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "DELETE"
            applyAuthHeaders(conn)
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            Log.e("SupabaseClient", "deleteFile($bucket/$path) failed: ${e.message}")
            false
        }
    }

    /**
     * Fetch notifications for a specific phone number.
     * Returns notifications where target_phone matches OR target_phone is null (broadcast).
     * Returns empty list on no results, null on network error.
     */
    fun fetchNotificationsForPhone(phone: String): List<Map<String, String>>? {
        if (!isConfigured()) return emptyList()
        AuthSessionManager.ensureValidTokenBlocking()
        return try {
            val encodedPhone = encodeFilterValue(phone)
            val url = URL("$baseUrl/rest/v1/notifications?or=(target_phone.eq.$encodedPhone,target_phone.is.null)&order=created_at.desc&limit=50")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            applyAuthHeaders(conn)
            conn.setRequestProperty("Accept", "application/json")
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            if (code !in 200..299) { conn.disconnect(); return null }
            val response = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).readText().trim()
            conn.disconnect()
            if (response == "[]" || response.isEmpty()) return emptyList()
            val arr = JsonParser.parseString(response).asJsonArray
            arr.map { el ->
                val obj = el.asJsonObject
                mapOf(
                    "id" to (obj.get("id")?.asString ?: ""),
                    "title" to (obj.get("title")?.asString ?: ""),
                    "body" to (obj.get("body")?.asString ?: ""),
                    "created_at" to (obj.get("created_at")?.asString ?: "")
                )
            }
        } catch (e: Exception) {
            Log.e("SupabaseClient", "fetchNotificationsForPhone failed: ${e.message}")
            null
        }
    }
}
