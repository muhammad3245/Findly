package com.findly.app

import android.app.Application
import com.findly.app.data.FindlyDatabase
import com.findly.app.data.FindlyPreferences
import com.findly.app.security.FindlyCrypto
import com.findly.app.services.DeviceDiscoveryEngine
import com.findly.app.services.FindlyNotificationChannels
import org.osmdroid.config.Configuration

class FindlyApplication : Application() {

    lateinit var database: FindlyDatabase
        private set
    lateinit var preferences: FindlyPreferences
        private set
    lateinit var crypto: FindlyCrypto
        private set
    lateinit var discoveryEngine: DeviceDiscoveryEngine
        private set

    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().userAgentValue = packageName
        FindlyNotificationChannels.createAll(this)

        database = FindlyDatabase.getInstance(this)
        preferences = FindlyPreferences(this)
        crypto = FindlyCrypto(this)
        discoveryEngine = DeviceDiscoveryEngine(
            context = this,
            dao = database.dao(),
            preferences = preferences,
            crypto = crypto
        )
    }
}
