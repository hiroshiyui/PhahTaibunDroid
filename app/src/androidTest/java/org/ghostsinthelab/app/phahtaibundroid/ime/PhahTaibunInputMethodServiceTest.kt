package org.ghostsinthelab.app.phahtaibundroid.ime

import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.ghostsinthelab.app.phahtaibundroid.MainActivity
import org.ghostsinthelab.app.phahtaibundroid.R
import org.ghostsinthelab.app.phahtaibundroid.SettingsSnapshot
import org.ghostsinthelab.app.phahtaibundroid.core.engine.OutputMode
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.FuzzyRule
import org.ghostsinthelab.app.phahtaibundroid.core.romanization.RomanSystem
import org.ghostsinthelab.app.phahtaibundroid.settings.ImePreferences
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.StringWriter
import java.util.concurrent.CopyOnWriteArrayList

/**
 * End to end through the real input method: the IME is selected system-wide, the "Try it" field
 * in [MainActivity] is focused, and keys of the on-screen keyboard are tapped with UI Automator,
 * so input travels through the system exactly as a user's touches would.
 *
 * Everything goes through UI Automator rather than a Compose test rule: the keyboard runs in this
 * same process, and a Compose test rule would also take over the keyboard's compositions.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class PhahTaibunInputMethodServiceTest {
    // Taken before the activity starts, so it holds the settings as they were before the test.
    private val snapshot = SettingsSnapshot()

    @get:Rule
    val activity = ActivityScenarioRule(MainActivity::class.java)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val prefs = ImePreferences(context)

    private fun string(@StringRes id: Int) = context.getString(id)

    @Before
    fun setUp() {
        // Read by the service when the field gets focus.
        prefs.outputMode = OutputMode.HANLO
        prefs.romanSystem = RomanSystem.TAILO
        // Rankings below assume the default fuzzy rules, whatever the device was left with.
        prefs.fuzzyRules = FuzzyRule.DEFAULTS
        prefs.tolerateMisspelling = true
        openTab(R.string.settings_try)
        showKeyboard()
        // The hint replaces the loading message once the lexicon is ready.
        assertTrue(
            "The lexicon did not load",
            device.wait(Until.hasObject(By.text(string(R.string.keyboard_toggle_hint))), LOAD_TIMEOUT),
        )
    }

    @After
    fun tearDown() {
        // Hide the keyboard, so it doesn't linger over whatever test runs next.
        device.pressBack()
        snapshot.restore()
    }

    @Test
    fun setupStepsShowDone() {
        openTab(R.string.settings_tab_general)
        scrollTo(By.text("✓ " + string(R.string.settings_enable)), Direction.UP)
        scrollTo(By.text("✓ " + string(R.string.settings_select)), Direction.UP)
    }

    @Test
    fun choosingCandidateCommitsHanlo() {
        type("taigi")
        candidate("台語").click()
        awaitFieldText("台語")
    }

    @Test
    fun nearSpellingAndSlipFindTheWord() {
        type("dageho")
        candidate("逐家好").click()
        awaitFieldText("逐家好")
        type("kmasia")
        candidate("感謝").click()
        awaitFieldText("逐家好感謝")
    }

    @Test
    fun strictSpellingTakesEffectWhenTheKeyboardReturns() {
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.desc(string(R.string.key_space))), TIMEOUT))
        prefs.tolerateMisspelling = false
        showKeyboard()
        assertTrue(device.wait(Until.hasObject(By.text(string(R.string.keyboard_toggle_hint))), LOAD_TIMEOUT))
        type("kmasia")
        awaitFieldText("kmasia")
        assertTrue(device.findObjects(By.text("感謝")).isEmpty())
    }

    @Test
    fun spaceCommitsTopCandidate() {
        type("taigi")
        button("台語")
        keyDescribed(R.string.key_space).click()
        awaitFieldText("台語")
    }

    @Test
    fun tappingInputBufferSwitchesToRomanization() {
        type("taigi")
        button("台語")
        // The input buffer bar: the composition, romanized, next to the output mode label.
        poll("Input buffer") {
            device.findObjects(By.clickable(true).hasChild(By.text("漢"))).singleOrNull { it.childCount == 2 }
        }.click()
        // The space bar shows the new mode too.
        button("Tâi-lô")
        candidate("Tâi-gí").click()
        awaitFieldText("Tâi-gí")
        assertEquals(OutputMode.ROMAN, prefs.outputMode)
    }

    @Test
    fun backspaceEditsCompositionThenText() {
        type("taigi")
        awaitFieldText("tai-gi")
        repeat(5) { keyDescribed(R.string.key_delete).click() }
        // Composition emptied: nothing was committed.
        awaitFieldText("")
        type("a")
        keyDescribed(R.string.key_enter).click()
        awaitFieldText("a")
        // Nothing being composed: deletes from the editor.
        keyDescribed(R.string.key_delete).click()
        awaitFieldText("")
    }

    @Test
    fun addressAndPasswordFieldsGetTheCharactersOnTheKeys() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_URI, InputType.TYPE_TEXT_VARIATION_PASSWORD)) {
            val field = openEditor(InputType.TYPE_CLASS_TEXT or variation)
            for (key in listOf("a", ".", ",")) button(key).click()
            keyDescribed(R.string.key_layer_symbols).click()
            for (key in listOf("!", "?", ":")) button(key).click()
            poll("Half-width punctuation") { editorText(field).takeIf { it == "a.,!?:" } }
        }
    }

    @Test
    fun punctuationIsFullWidthInHanlo() {
        val field = openEditor(InputType.TYPE_CLASS_TEXT)
        for (key in listOf(".", ",")) button(key).click()
        poll("Full-width punctuation") { editorText(field).takeIf { it == "。，" } }
    }

    @Test
    fun enterKeyShowsWhatItDoes() {
        openEditor(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE)
        keyDescribed(R.string.key_done)
        val field = openEditor(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
        )
        keyDescribed(R.string.key_enter).click()
        poll("New line") { editorText(field).takeIf { it == "\n" } }
    }

    @Test
    fun incognitoFieldsTeachNothing() {
        val history = HistoryRepository.history(context)
        val before = history.boost("台語", "Tai5-gi2")
        openEditor(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).let { field ->
            type("taigi")
            candidate("台語").click()
            awaitText(field, "台語")
        }
        assertEquals(before, history.boost("台語", "Tai5-gi2"))

        // The same choice elsewhere is learned.
        openEditor(InputType.TYPE_CLASS_TEXT).let { field ->
            type("taigi")
            candidate("台語").click()
            awaitText(field, "台語")
        }
        assertTrue(history.boost("台語", "Tai5-gi2") > before)
    }

    @Test
    fun passwordsAreNeitherConvertedNorLearned() {
        val history = HistoryRepository.history(context)
        val before = StringWriter().also { history.save(it) }.toString()
        val field = openEditor(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        type("taigi")
        button("-").click()
        keyDescribed(R.string.key_space).click()
        awaitText(field, "taigi- ")
        assertEquals(before, StringWriter().also { history.save(it) }.toString())
    }

    @Test
    fun numberFieldsOpenWithSymbols() {
        openEditor(InputType.TYPE_CLASS_NUMBER)
        keyDescribed(R.string.key_layer_letters)
        openEditor(InputType.TYPE_CLASS_TEXT)
        keyDescribed(R.string.key_layer_symbols)
    }

    @Test
    fun movingTheCursorKeepsTheTextAndEndsTheComposition() {
        val field = openEditor(InputType.TYPE_CLASS_TEXT)
        type("taigi")
        awaitText(field, "tai-gi")
        activity.scenario.onActivity { field.setSelection(0) }
        // The candidates go away with the composition.
        assertTrue(device.wait(Until.gone(By.text("台語")), TIMEOUT))
        type("a")
        awaitText(field, "atai-gi")
        keyDescribed(R.string.key_delete).click()
        awaitText(field, "tai-gi")
    }

    @Test
    fun digitsAreTonesOnlyAfterASyllable() {
        val field = openEditor(InputType.TYPE_CLASS_TEXT)
        toneKey("5").click()
        awaitText(field, "5")
        type("tai")
        toneKey("5").click()
        awaitText(field, "5tâi")
    }

    @Test
    fun questionMarkIsAWildcardOnlyWhileComposing() {
        val field = openEditor(InputType.TYPE_CLASS_TEXT)
        keyDescribed(R.string.key_layer_symbols).click()
        button("?").click()
        awaitText(field, "？")
        keyDescribed(R.string.key_layer_letters).click()
        type("s")
        keyDescribed(R.string.key_layer_symbols).click()
        button("?").click()
        keyDescribed(R.string.key_layer_letters).click()
        type("ah")
        awaitText(field, "？s?ah")
        candidate("煞").click()
        awaitText(field, "？煞")
    }

    @Test
    fun enterCommitsFirstAndThenPerformsTheAction() {
        val actions = CopyOnWriteArrayList<Int>()
        val field = openEditor(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH)
        activity.scenario.onActivity {
            field.setOnEditorActionListener { _, action, _ -> actions.add(action) }
        }
        type("taigi")
        awaitText(field, "tai-gi")
        keyDescribed(R.string.key_search).click()
        // Composition committed: the candidates are gone and nothing was searched for yet.
        assertTrue(device.wait(Until.gone(By.text("台語")), TIMEOUT))
        assertEquals(emptyList<Int>(), actions)
        keyDescribed(R.string.key_search).click()
        poll("Editor action") { actions.toList().takeIf { it == listOf(EditorInfo.IME_ACTION_SEARCH) } }
        awaitText(field, "tai-gi")
    }

    /** Replaces the settings screen with a text field of the given kind, and focuses it. */
    private fun openEditor(inputType: Int, imeOptions: Int = EditorInfo.IME_ACTION_UNSPECIFIED): EditText {
        lateinit var field: EditText
        activity.scenario.onActivity { activity ->
            field = EditText(activity)
            field.inputType = inputType
            field.imeOptions = imeOptions
            activity.setContentView(FrameLayout(activity).apply {
                setPadding(0, EDITOR_TOP, 0, 0)
                addView(field)
            })
            field.requestFocus()
        }
        // The new content takes a moment to reach the accessibility tree UI Automator reads.
        assertTrue("The text field did not appear", device.wait(Until.hasObject(By.clazz(EDIT_TEXT)), TIMEOUT))
        showKeyboard()
        // The keyboard may still be showing for the previous field.
        poll("Connection to the field") {
            var active = false
            activity.scenario.onActivity { active = it.getSystemService(InputMethodManager::class.java).isActive(field) }
            true.takeIf { active }
        }
        device.waitForIdle()
        return field
    }

    private fun awaitText(field: EditText, expected: String) {
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (editorText(field) != expected && System.currentTimeMillis() < deadline) device.waitForIdle(POLL_INTERVAL)
        assertEquals(expected, editorText(field))
    }

    private fun editorText(field: EditText): String {
        var text = ""
        activity.scenario.onActivity { text = field.text.toString() }
        return text
    }

    /**
     * Focuses the "Try it" field until the keyboard shows. Right after the IME has been selected
     * (or its process restarted) the first request may get lost while the system binds it.
     */
    private fun showKeyboard() {
        val space = By.desc(string(R.string.key_space))
        repeat(SHOW_ATTEMPTS) {
            field().click()
            if (device.wait(Until.hasObject(space), TIMEOUT)) return
        }
        throw AssertionError("Keyboard did not appear")
    }

    private fun openTab(@StringRes label: Int) {
        val tab = device.wait(Until.findObject(By.pkg(context.packageName).text(string(label))), TIMEOUT)
            ?: throw AssertionError("Tab ${string(label)} not found")
        tab.click()
    }

    /** The "Try it" field, scrolled into view (the keyboard may have covered it). */
    private fun field(): UiObject2 = scrollTo(By.clazz(EDIT_TEXT), Direction.DOWN)

    private fun scrollTo(selector: BySelector, direction: Direction): UiObject2 {
        device.findObject(selector)?.let { return it }
        val scrollable = device.findObject(By.pkg(context.packageName).scrollable(true))
            ?: throw AssertionError("Settings screen not shown")
        return scrollable.scrollUntil(direction, Until.findObject(selector))
            ?: throw AssertionError("$selector not found")
    }

    /** Taps the letter keys spelling [text]. */
    private fun type(text: String) = text.forEach { button(it.toString()).click() }

    /**
     * A key or candidate labelled [label]: a clickable node whose only child is the label. Tone
     * keys also show a letter, as their hint, and the input buffer bar may show the same text as
     * a candidate; both have a second child.
     */
    private fun button(label: String): UiObject2 = poll("Button $label") {
        device.findObjects(By.clickable(true).hasChild(By.text(label))).singleOrNull { it.childCount == 1 }
    }

    /**
     * The candidate [label]. A word may be offered in another place after each key, and UI
     * Automator may still know it by the old one: tapping that chooses whatever is there now. So
     * it looks at the screen anew, and checks that the place found still shows [label].
     */
    private fun candidate(label: String): UiObject2 {
        device.waitForIdle(TIMEOUT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        }
        return poll("Candidate $label") {
            val found = button(label)
            // Reading an object's text updates it from the screen.
            val shown = found.children.singleOrNull()?.text
            Log.i(TAG, "Candidate $label at ${found.visibleBounds.toShortString()} shows $shown")
            found.takeIf { shown == label }
        }
    }

    /** A key of the tone row: a digit and a letter showing its tone mark. */
    private fun toneKey(digit: String): UiObject2 = poll("Tone key $digit") {
        device.findObjects(By.clickable(true).hasChild(By.text(digit))).singleOrNull()
    }

    private fun keyDescribed(@StringRes description: Int): UiObject2 =
        device.wait(Until.findObject(By.desc(string(description))), TIMEOUT)
            ?: throw AssertionError("Key ${string(description)} not found")

    /** Retries [find] until it returns something, as the keyboard window updates asynchronously. */
    private fun <T : Any> poll(what: String, find: () -> T?): T {
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (true) {
            find()?.let { return it }
            if (System.currentTimeMillis() > deadline) throw AssertionError("$what not found")
            device.waitForIdle(POLL_INTERVAL)
        }
    }

    private fun awaitFieldText(expected: String) {
        var actual: String? = null
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            actual = field().text.orEmpty()
            if (actual == expected) return
            device.waitForIdle(POLL_INTERVAL)
        }
        assertEquals(expected, actual)
    }

    companion object {
        private const val TAG = "ImeTest"
        private const val TIMEOUT = 5_000L
        private const val LOAD_TIMEOUT = 30_000L
        private const val POLL_INTERVAL = 100L
        private const val SHOW_ATTEMPTS = 3
        private const val EDITOR_TOP = 300
        private const val EDIT_TEXT = "android.widget.EditText"
        private const val IME_ID =
            "org.ghostsinthelab.app.phahtaibundroid/.ime.PhahTaibunInputMethodService"

        private var originalIme: String? = null

        private fun shell(command: String) {
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).executeShellCommand(command)
        }

        @JvmStatic
        @BeforeClass
        fun selectIme() {
            val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
            originalIme = Settings.Secure.getString(resolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            shell("ime enable $IME_ID")
            shell("ime set $IME_ID")
        }

        @JvmStatic
        @AfterClass
        fun restoreIme() {
            originalIme?.takeIf { it.isNotEmpty() && it != IME_ID }?.let { shell("ime set $it") }
        }
    }
}
