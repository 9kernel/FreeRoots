package org.freeroots.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import org.freeroots.app.field.CareNotifications

val Context.settings by preferencesDataStore("field_settings")

class FreeRootsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(getSharedPreferences("display", MODE_PRIVATE).getInt("night_mode", androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM))
        CareNotifications.schedule(this)
    }
}
