package com.habitly.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object AppLanguage {
    const val ENGLISH = "en-US"
    const val RUSSIAN = "ru-RU"

    private fun preferences(context: Context) =
        context.getSharedPreferences("app_language", Context.MODE_PRIVATE)

    fun selected(context: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return if (!locales.isEmpty && locales[0].language == "ru") RUSSIAN else ENGLISH
        }
        return preferences(context).getString("language", ENGLISH) ?: ENGLISH
    }

    fun localized(context: Context): Context {
        val locale = Locale.forLanguageTag(selected(context))
        if (context.resources.configuration.locales[0] == locale) return context
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }

    fun initialize(context: Context) {
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = context.getSystemService(LocaleManager::class.java)
            if (manager.applicationLocales.isEmpty) {
                val previous = preferences(context).getString("language", ENGLISH)
                manager.applicationLocales = LocaleList.forLanguageTags(previous)
            }
        }
    }

    fun select(activity: Activity, tag: String) {
        require(tag == ENGLISH || tag == RUSSIAN)
        if (tag == selected(activity)) return
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            preferences(activity).edit().putString("language", tag).apply()
            activity.recreate()
        }
    }
}
