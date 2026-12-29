package org.ghostsinthelab.app.phahtaibundroid.settings

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ghostsinthelab.app.phahtaibundroid.R
import org.ghostsinthelab.app.phahtaibundroid.SettingsSnapshot
import org.ghostsinthelab.app.phahtaibundroid.core.engine.OutputMode
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImePreferencesTest {
    private val snapshot = SettingsSnapshot()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val stored = context.getSharedPreferences(ImePreferences.NAME, Context.MODE_PRIVATE)
    private val language = AppLanguage.get(context)

    @After
    fun tearDown() {
        AppLanguage.set(context, language)
        snapshot.restore()
    }

    @Test
    fun freshInstallHasDefaults() {
        stored.edit(commit = true) { clear() }
        val prefs = ImePreferences(context)
        assertEquals(RomanSystem.TAILO, prefs.romanSystem)
        assertEquals(OutputMode.HANLO, prefs.outputMode)
        assertEquals(FuzzyRule.DEFAULTS, prefs.fuzzyRules)
        assertTrue(prefs.tolerateMisspelling)
    }

    /** Settings written by a version that had other choices must not break the keyboard. */
    @Test
    fun unknownStoredValuesAreIgnored() {
        stored.edit(commit = true) {
            putString("roman_system", "GONE")
            putString("output_mode", "GONE")
            putStringSet("fuzzy_rules", setOf("GONE", FuzzyRule.NASAL.name))
        }
        val prefs = ImePreferences(context)
        assertEquals(RomanSystem.TAILO, prefs.romanSystem)
        assertEquals(OutputMode.HANLO, prefs.outputMode)
        assertEquals(setOf(FuzzyRule.NASAL), prefs.fuzzyRules)
    }

    @Test
    fun turningEveryFuzzyRuleOffIsKept() {
        ImePreferences(context).fuzzyRules = emptySet()
        assertEquals(emptySet<FuzzyRule>(), ImePreferences(context).fuzzyRules)
    }

    @Test
    fun chosenLanguageAppliesToWrappedContexts() {
        val titles = listOf("en-US", "zh-TW", "nan-Hant-TW").map { tag ->
            AppLanguage.set(context, tag)
            assertEquals(tag, AppLanguage.get(context))
            AppLanguage.wrap(context).getString(R.string.settings_select)
        }
        assertEquals("$titles", titles.size, titles.distinct().size)

        AppLanguage.set(context, "")
        assertSame(context, AppLanguage.wrap(context))
    }
}
