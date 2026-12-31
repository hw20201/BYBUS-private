package com.example.limbuszhcn

import android.content.Context
import com.example.limbuszhcn.automation.CruiseSettings

internal object LauncherFeatureMigration {
    fun disableRetiredFeatures(context: Context) {
        val preferences = context.getSharedPreferences("home_experience", Context.MODE_PRIVATE)
        val changes = preferences.edit().remove("portrait")
        preferences.all.keys.filter { it.startsWith("ticket_cruise:") }.forEach { changes.remove(it) }
        changes.apply()
        if (!BuildConfig.CRUISE_AVAILABLE) CruiseSettings(context).enabled = false
    }
}
