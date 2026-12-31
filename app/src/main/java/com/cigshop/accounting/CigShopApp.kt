package com.cigshop.accounting

import android.app.Application
import com.cigshop.accounting.core.crash.CrashHandler
import com.cigshop.accounting.core.persistence.StorePersistence
import java.util.Locale

class CigShopApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Install crash handler before anything else
        CrashHandler.install(this)
        // Force Arabic locale with Western (Latin) digits globally
        val arabicLocale = Locale.Builder()
            .setLanguage("ar")
            .setExtension(Locale.UNICODE_LOCALE_EXTENSION, "nu-latn")
            .build()
        Locale.setDefault(arabicLocale)
        // Initialize persistence so WorkManager workers can access data
        // even when MainActivity hasn't been opened (e.g., after process death)
        StorePersistence.init(applicationContext)
        com.cigshop.accounting.core.db.LocalDatabaseManager.init(applicationContext)
        com.cigshop.accounting.core.auth.AuthSessionManager.loadFromDisk()
    }
}
