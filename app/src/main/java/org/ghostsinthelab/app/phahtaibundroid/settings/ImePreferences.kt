package org.ghostsinthelab.app.phahtaibundroid.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.ghostsinthelab.app.phahtaibundroid.core.engine.OutputMode
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem

/** User settings shared by the settings screen and the IME service. */
class ImePreferences(context: Context) {
    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var romanSystem: RomanSystem
        get() = enumOrNull<RomanSystem>(prefs.getString(KEY_ROMAN_SYSTEM, null)) ?: RomanSystem.TAILO
        set(value) = prefs.edit { putString(KEY_ROMAN_SYSTEM, value.name) }

    /** The output mode last chosen, either in settings or by toggling on the keyboard. */
    var outputMode: OutputMode
        get() = enumOrNull<OutputMode>(prefs.getString(KEY_OUTPUT_MODE, null)) ?: OutputMode.HANLO
        set(value) = prefs.edit { putString(KEY_OUTPUT_MODE, value.name) }

    var fuzzyRules: Set<FuzzyRule>
        get() = prefs.getStringSet(KEY_FUZZY_RULES, null)
            ?.mapNotNull { enumOrNull<FuzzyRule>(it) }?.toSet()
            ?: FuzzyRule.DEFAULTS
        set(value) = prefs.edit { putStringSet(KEY_FUZZY_RULES, value.map { it.name }.toSet()) }

    /** Also offer words spelled nearly like the input (typing slips, fuzzy rules not chosen). */
    var tolerateMisspelling: Boolean
        get() = prefs.getBoolean(KEY_TOLERATE_MISSPELLING, true)
        set(value) = prefs.edit { putBoolean(KEY_TOLERATE_MISSPELLING, value) }

    /** Calls [onChange] after any setting changes, until the returned function is called. */
    fun observe(onChange: () -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        // The preferences hold the listener weakly; the returned function keeps it alive.
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
        enumValues<T>().firstOrNull { it.name == name }

    companion object {
        /** Shared preferences file, also used by [AppLanguage] on Android 12 and lower. */
        const val NAME = "settings"

        private const val KEY_ROMAN_SYSTEM = "roman_system"
        private const val KEY_OUTPUT_MODE = "output_mode"
        private const val KEY_FUZZY_RULES = "fuzzy_rules"
        private const val KEY_TOLERATE_MISSPELLING = "tolerate_misspelling"
    }
}
