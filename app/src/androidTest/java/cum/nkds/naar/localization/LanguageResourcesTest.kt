package cum.nkds.naar.localization

import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.R
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageResourcesTest {
    private fun resources(languageTags: String) = InstrumentationRegistry.getInstrumentation().targetContext.let { context ->
        context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags(languageTags))
        }).resources
    }

    @Test
    fun russianIsSelectedForRegionalVariantsAndSupportedSystemLanguageLists() {
        for (languageTags in listOf("ru-RU", "ru-KZ", "fr-FR,ru-RU,en-US")) {
            val resources = resources(languageTags)
            assertEquals(languageTags, "Настройки", resources.getString(R.string.settings))
            assertEquals("Предоставить доступ", resources.getString(R.string.welcome_grant_permission))
            assertEquals("Язык приложения", resources.getString(R.string.app_language))
        }
    }

    @Test
    fun englishIsUsedForEnglishAndUnsupportedSystemLanguages() {
        for (languageTags in listOf("en-US", "en-GB", "de-DE", "en-US,ru-RU", "de-DE,en-US,ru-RU")) {
            assertEquals(languageTags, "Settings", resources(languageTags).getString(R.string.settings))
        }
    }

    @Test
    fun russianCountsUseTheCorrectPluralForms() {
        val resources = resources("ru-RU")
        for ((count, noun) in listOf(0 to "файлов", 1 to "файл", 2 to "файла", 5 to "файлов",
            11 to "файлов", 21 to "файл", 22 to "файла", 25 to "файлов", 101 to "файл")) {
            assertEquals("$count $noun", resources.getQuantityString(R.plurals.media_count, count, count))
        }
        assertEquals("2 из 5", resources.getString(R.string.photo_position, 2, 5))
        assertEquals("Загрузка обновления… 50%", resources.getString(R.string.update_downloading, 50))
    }
}
