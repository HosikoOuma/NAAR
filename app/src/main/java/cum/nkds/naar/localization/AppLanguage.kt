package cum.nkds.naar.localization

import android.content.Context
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import cum.nkds.naar.R

enum class AppLanguage(val languageTag: String, @param:StringRes val label: Int) {
    System("", R.string.language_system),
    English("en", R.string.language_english),
    Russian("ru", R.string.language_russian);

    fun apply() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
    }

    companion object {
        fun current(): AppLanguage {
            val language = AppCompatDelegate.getApplicationLocales()[0]?.language
            return entries.firstOrNull { it.languageTag == language } ?: System
        }
    }
}

/** Application contexts also need the selected app language on Android 12. */
fun Context.localizedString(@StringRes resource: Int, vararg arguments: Any): String =
    ContextCompat.getContextForLanguage(this).resources.getString(resource, *arguments)
