package io.github.hamzatadlaoui.socialgraph

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Which language the app speaks: the phone's own, or one picked in Settings.
 *
 * From Android 13 the choice belongs to the system - it is the same setting
 * as Settings > Apps > Social Graph > Language, which `locales_config.xml`
 * fills in - so it survives a reinstall and the system restarts the screen
 * itself. Before that there is no such setting, so the choice is kept here
 * and applied to the activity as it starts; see [wrap].
 */
object AppLanguage {

    /** "" for the phone's own language, then each one the app is translated into. */
    val choices: List<String> = listOf("", "en", "fr", "ar")

    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (locales.isEmpty) "" else locales[0].language
        } else {
            prefs(context).getString(KEY, "").orEmpty()
        }

    fun set(activity: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            prefs(activity).edit().putString(KEY, tag).apply()
            activity.recreate()
        }
    }

    /**
     * The activity's context, speaking the language picked in Settings, on
     * the versions of Android that cannot be told to do that themselves.
     * Setting the locale this way sets the layout direction with it, which
     * is what turns every screen round for Arabic.
     */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = prefs(base).getString(KEY, "").orEmpty()
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("language", Context.MODE_PRIVATE)

    private const val KEY = "tag"
}
