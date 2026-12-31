package com.cigshop.accounting.core.persistence

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonSerializer
import com.google.gson.JsonPrimitive
import com.google.gson.reflect.TypeToken
import java.io.File
import java.math.BigDecimal

object StorePersistence {
    private lateinit var appContext: Context
    @PublishedApi internal val gson: Gson = GsonBuilder()
        .setPrettyPrinting()
        .registerTypeAdapter(BigDecimal::class.java, JsonSerializer<BigDecimal> { src, _, _ ->
            JsonPrimitive(src?.toPlainString() ?: "0")
        })
        .registerTypeAdapter(BigDecimal::class.java, JsonDeserializer { json, _, _ ->
            try {
                BigDecimal(json.asString)
            } catch (_: Exception) {
                try { BigDecimal(json.asDouble) } catch (_: Exception) { BigDecimal.ZERO }
            }
        })
        .create()

    // Increment this when demo data must be wiped on existing installs
    private const val DATA_VERSION = 3
    private const val DATA_VERSION_KEY = "data_version"

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Call once on app start. Clears all persisted data if the stored version
     * is older than DATA_VERSION (used to wipe demo data from old installs).
     * Returns true if data was cleared (caller should also wipe Supabase).
     */
    fun clearDemoDataIfNeeded(): Boolean {
        val stored = load<Int>(DATA_VERSION_KEY) ?: 0
        if (stored < DATA_VERSION) {
            Log.w("StorePersistence", "clearDemoDataIfNeeded: stored=$stored < current=$DATA_VERSION — wiping data")
            save(DATA_VERSION_KEY, DATA_VERSION)
            dataDir().listFiles()?.forEach { file ->
                if (file.nameWithoutExtension != "user_accounts" &&
                    file.nameWithoutExtension != DATA_VERSION_KEY) {
                    file.delete()
                }
            }
            return true
        }
        Log.d("StorePersistence", "clearDemoDataIfNeeded: version OK ($stored)")
        return false
    }

    @PublishedApi internal fun dataDir(): File {
        val dir = File(appContext.filesDir, "store_data")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    @PublishedApi
    internal fun decodeStoredPayload(raw: String): String {
        val cipherBytes = LocalCrypto.decodeEnvelope(raw)
        return if (cipherBytes != null) {
            LocalCrypto.decryptWithKeystore(cipherBytes)
        } else {
            raw
        }
    }

    fun <T> save(key: String, data: T) {
        try {
            val file = File(dataDir(), "$key.json")
            val tmpFile = File(dataDir(), "$key.json.tmp")
            val plainJson = gson.toJson(data)
            val encrypted = LocalCrypto.encryptWithKeystore(plainJson)
            tmpFile.writeText(LocalCrypto.encodeEnvelope(encrypted))
            if (!tmpFile.renameTo(file)) {
                // renameTo fails on some systems if target exists; fallback to copy+delete
                file.delete()
                if (!tmpFile.renameTo(file)) {
                    tmpFile.copyTo(file, overwrite = true)
                    tmpFile.delete()
                }
            }
        } catch (e: Exception) {
            Log.e("StorePersistence", "save($key) failed: ${e.message}", e)
        }
    }

    inline fun <reified T> load(key: String): T? {
        return try {
            val file = File(dataDir(), "$key.json")
            if (!file.exists()) {
                Log.d("StorePersistence", "load($key): file not found")
                return null
            }
            val raw = file.readText()
            val json = decodeStoredPayload(raw)
            val result = gson.fromJson<T>(json, object : TypeToken<T>() {}.type)
            Log.d("StorePersistence", "load($key): success (${json.length} chars)")
            result
        } catch (e: Exception) {
            Log.e("StorePersistence", "load($key) failed: ${e.message}", e)
            null
        }
    }

    fun exportAll(): String {
        val allData = mutableMapOf<String, String>()
        val dir = dataDir()
        dir.listFiles()?.filter { it.extension == "json" && it.nameWithoutExtension != "auth_session" }?.forEach { file ->
            allData[file.nameWithoutExtension] = decodeStoredPayload(file.readText())
        }
        return gson.toJson(allData)
    }

    fun importAll(json: String): Boolean {
        return try {
            val allData: Map<String, String> = gson.fromJson(json, object : TypeToken<Map<String, String>>() {}.type)
            Log.d("StorePersistence", "importAll: ${allData.size} keys: ${allData.keys}")

            // Phase 1: Write all temp files (no real data touched yet)
            val tempFiles = mutableListOf<Pair<File, File>>() // (tmpFile, targetFile)
            try {
                allData.forEach { (key, value) ->
                    val file = File(dataDir(), "$key.json")
                    val tmpFile = File(dataDir(), "$key.json.import_tmp")
                    val payloadToWrite = if (value.startsWith(LocalCrypto.ENVELOPE_PREFIX)) {
                        value
                    } else {
                        LocalCrypto.encodeEnvelope(LocalCrypto.encryptWithKeystore(value))
                    }
                    tmpFile.writeText(payloadToWrite)
                    tempFiles.add(tmpFile to file)
                }
            } catch (e: Exception) {
                // Phase 1 failed — clean up all temp files, real data untouched
                tempFiles.forEach { (tmp, _) -> try { tmp.delete() } catch (_: Exception) {} }
                throw e
            }

            // Phase 2: Atomically move all temp files to final
            tempFiles.forEach { (tmpFile, file) ->
                if (!tmpFile.renameTo(file)) {
                    file.delete()
                    if (!tmpFile.renameTo(file)) {
                        tmpFile.copyTo(file, overwrite = true)
                        tmpFile.delete()
                    }
                }
                Log.d("StorePersistence", "importAll: wrote ${file.nameWithoutExtension} (${file.length()} bytes)")
            }
            true
        } catch (e: Exception) {
            Log.e("StorePersistence", "importAll failed", e)
            false
        }
    }

    fun clearAll() {
        dataDir().listFiles()?.forEach { it.delete() }
    }

    fun clearAllExceptUsers() {
        dataDir().listFiles()?.forEach { file ->
            if (file.nameWithoutExtension != "user_accounts") {
                file.delete()
            }
        }
    }

    fun exists(key: String): Boolean = File(dataDir(), "$key.json").exists()

    fun delete(key: String) {
        try {
            File(dataDir(), "$key.json").delete()
        } catch (e: Exception) {
            Log.e("StorePersistence", "delete($key) failed: ${e.message}", e)
        }
    }
}
