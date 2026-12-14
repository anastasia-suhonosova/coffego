package ru.coffeego.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration

open class CoffeeActivity : Activity() {
    override fun attachBaseContext(base: Context) {
        val prefs = base.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val config = Configuration(base.resources.configuration)
        if (prefs.contains("dark")) {
            val night = if(prefs.getBoolean("dark",false)) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
        super.attachBaseContext(base.createConfigurationContext(config))
    }
}
