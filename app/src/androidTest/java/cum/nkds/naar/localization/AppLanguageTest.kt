package cum.nkds.naar.localization

import android.content.res.Configuration
import android.content.res.Resources
import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cum.nkds.naar.ExternalMediaActivity
import cum.nkds.naar.MainActivity
import cum.nkds.naar.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test
    fun selectionUpdatesActivitiesAndApplicationMessagesAndSurvivesRelaunch() {
        var original = LocaleListCompat.getEmptyLocaleList()
        var originalSettings = "Settings"
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    original = AppCompatDelegate.getApplicationLocales()
                    originalSettings = it.getString(R.string.settings)
                }
                scenario.onActivity { AppLanguage.Russian.apply() }
                awaitSettingsLanguage("Настройки")
                scenario.onActivity {
                    assertEquals(AppLanguage.Russian, AppLanguage.current())
                    assertEquals("Настройки", it.getString(R.string.settings))
                    assertEquals("Папка создана: Test", it.application.localizedString(R.string.folder_created, "Test"))
                }
            }
            ActivityScenario.launch(ExternalMediaActivity::class.java).use { external ->
                external.onActivity { assertEquals("Сведения о файле", it.getString(R.string.media_information)) }
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    assertEquals(AppLanguage.Russian, AppLanguage.current())
                    assertEquals("Настройки", it.getString(R.string.settings))
                }
                scenario.onActivity { AppLanguage.English.apply() }
                awaitSettingsLanguage("Settings")
                scenario.onActivity {
                    assertEquals(AppLanguage.English, AppLanguage.current())
                    assertEquals("Settings", it.getString(R.string.settings))
                }
                var systemSettings = "Settings"
                scenario.onActivity { activity ->
                    systemSettings = activity.createConfigurationContext(Configuration(activity.resources.configuration).apply {
                        setLocales(Resources.getSystem().configuration.locales)
                    }).getString(R.string.settings)
                    AppLanguage.System.apply()
                }
                awaitSettingsLanguage(systemSettings)
                scenario.onActivity { activity ->
                    assertEquals(AppLanguage.System, AppLanguage.current())
                    assertEquals(systemSettings, activity.getString(R.string.settings))
                }
            }
        } finally {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { AppCompatDelegate.setApplicationLocales(original) }
                awaitSettingsLanguage(originalSettings)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertEquals(original.toLanguageTags(), AppCompatDelegate.getApplicationLocales().toLanguageTags()) }
        }
    }

    private fun awaitSettingsLanguage(expected: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            var matches = false
            instrumentation.runOnMainSync {
                matches = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<MainActivity>().any { it.getString(R.string.settings) == expected }
            }
            if (matches) return
            SystemClock.sleep(50)
        }
        throw AssertionError("MainActivity did not resume in the expected language: $expected")
    }
}
